package com.ensar.aenpu.client.screen;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.calc.Plan;
import com.ensar.aenpu.calc.PlanChoices;
import com.ensar.aenpu.calc.PlanContext;
import com.ensar.aenpu.calc.PlanTree;
import com.ensar.aenpu.calc.Planner;
import com.ensar.aenpu.calc.RecipeSource;
import com.ensar.aenpu.calc.mc.NpuPlanning;
import com.ensar.aenpu.client.jei.JeiHooks;
import com.ensar.aenpu.calc.mc.VanillaRecipeSource;
import com.ensar.aenpu.net.KeyInfoPayload;
import com.ensar.aenpu.terminal.EncodeStep;
import com.ensar.aenpu.terminal.PatternEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side planning state of one open terminal: target, player choices, what the server told us about the
 * network, and the current plan + tree. Planning runs on the client (JEI knows every recipe there); the server
 * only answers stock/pattern queries and encodes.
 */
public final class PlanSession {
    // kept while the game runs, so reopening a terminal shows its last plan (one per terminal kind)
    private static @Nullable PlanSession last, lastNeural;

    @Nullable AEKey target;
    long amount = 1;
    PlanChoices<AEKey> choices = new PlanChoices<>();
    boolean respectPatterns = true;
    boolean respectStock = false;
    final Map<String, Boolean> collapse = new HashMap<>();

    // server knowledge
    final Map<AEKey, KeyInfoPayload.Entry> info = new HashMap<>();
    long blanks;
    boolean online = true;
    boolean infoReceived;
    // encode guard: a request is in flight / the steps last sent
    boolean encodePending;
    List<EncodeStep> lastEncoded = List.of();
    // Encoding Terminal: the edit-slot pattern whose plan is loaded (so reopening keeps unsaved changes)
    net.minecraft.world.item.ItemStack loadedFrom = net.minecraft.world.item.ItemStack.EMPTY;

    @Nullable Plan<AEKey> plan;
    @Nullable PlanTree<AEKey> tree;
    private @Nullable RecipeSource<AEKey> source;

    static PlanSession get(boolean neural) {
        PlanSession s;
        if (neural) {
            if (lastNeural == null) {
                lastNeural = new PlanSession();
            }
            s = lastNeural;
        } else {
            if (last == null) {
                last = new PlanSession();
            }
            s = last;
        }
        s.info.clear();
        s.infoReceived = false;
        s.encodePending = false;
        return s;
    }

    /** load the plan saved in a Neural Pattern (Encoding Terminal) */
    void load(com.ensar.aenpu.pattern.PlanSpec spec) {
        target = spec.target();
        amount = Math.max(1, spec.amount());
        choices = spec.choices();
        respectPatterns = spec.respectPatterns();
        respectStock = spec.respectStock();
        collapse.clear();
        lastEncoded = List.of();
    }

    /** the current plan as Neural Pattern plan data */
    @Nullable
    com.ensar.aenpu.pattern.PlanSpec spec() {
        return target == null ? null
                : com.ensar.aenpu.pattern.PlanSpec.of(target, amount, choices, respectPatterns, respectStock);
    }

    /** recipes changed (datapack reload, other world, JEI restarted): index again on next plan */
    public static void invalidateRecipes() {
        if (last != null) {
            last.source = null;
        }
        if (lastNeural != null) {
            lastNeural.source = null;
        }
    }

    private RecipeSource<AEKey> source() {
        if (source == null) {
            var mc = Minecraft.getInstance();
            RecipeSource<AEKey> vanilla = new VanillaRecipeSource(mc.level.getRecipeManager(), mc.level.registryAccess());
            RecipeSource<AEKey> jei = ModList.get().isLoaded("jei") ? JeiHooks.recipeSource() : null;
            source = jei == null ? vanilla : RecipeSource.combined(vanilla, jei);
        }
        return source;
    }

    void setTarget(AEKey key) {
        if (!key.equals(target)) {
            target = key;
            choices = new PlanChoices<>();
            collapse.clear();
        }
    }

    boolean hasPattern(AEKey k) {
        var e = info.get(k);
        return respectPatterns && e != null && e.craftable();
    }

    long stock(AEKey k) {
        var e = info.get(k);
        return e == null ? 0 : e.stock();
    }

    /** Re-plan with the current choices and knowledge; the tree is laid out for {@code geom}. */
    void replan(PlanTree.Geom geom) {
        if (target == null) {
            plan = null;
            tree = null;
            return;
        }
        var ctx = new PlanContext<AEKey>(NpuPlanning::isBase, this::hasPattern, this::stock, respectStock,
                PatternEncoder.MAX_STEPS);
        long t0 = System.nanoTime();
        plan = new Planner<>(source(), ctx).plan(target, Math.max(1, amount), choices);
        tree = PlanTree.build(plan);
        relayout(geom);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (ms > 20) {
            AeNpu.LOG.debug("Planning {} took {} ms ({} nodes, {} tree nodes)", target, ms, plan.nodes().size(),
                    tree.builtCount());
        }
    }

    void relayout(PlanTree.Geom geom) {
        if (tree != null) {
            tree.applyCollapse(collapse, PlanTree.SOFT_CAP);
            tree.layout(geom);
        }
    }

    /** keys of the plan the server has not told us about yet */
    List<AEKey> unknownKeys() {
        Set<AEKey> out = new LinkedHashSet<>();
        if (plan != null) {
            for (AEKey k : plan.nodes().keySet()) {
                if (!info.containsKey(k)) {
                    out.add(k);
                }
            }
        }
        return new ArrayList<>(out);
    }

    List<AEKey> allKeys() {
        return plan == null ? List.of() : new ArrayList<>(plan.nodes().keySet());
    }

    void receive(KeyInfoPayload p) {
        for (var e : p.entries()) {
            info.put(e.key(), e);
        }
        blanks = p.blanks();
        online = p.online();
        infoReceived = true;
    }

    List<EncodeStep> encodeSteps() {
        return plan == null ? List.of() : EncodeStep.of(plan);
    }

    int patternCount() {
        return plan == null ? 0 : plan.steps().size();
    }

    /** raw materials of the plan (BASE, STOPPED, NO_RECIPE), largest first */
    List<Plan.Node<AEKey>> rawMaterials() {
        if (plan == null) {
            return List.of();
        }
        List<Plan.Node<AEKey>> out = new ArrayList<>();
        for (var n : plan.nodes().values()) {
            if (n.status() == Plan.Status.BASE || n.status() == Plan.Status.STOPPED) {
                out.add(n);
            }
        }
        out.sort((a, b) -> Long.compare(b.amount(), a.amount()));
        return out;
    }

    // ---- machine names ------------------------------------------------------------------------

    private static final Map<String, String> MACHINES = Map.ofEntries(
            Map.entry(VanillaRecipeSource.CRAFTING, "Assembler"),
            Map.entry(VanillaRecipeSource.SMELTING, "Furnace"),
            Map.entry("minecraft:blasting", "Blast Furnace"),
            Map.entry("minecraft:smoking", "Smoker"),
            Map.entry("minecraft:campfire_cooking", "Campfire"),
            Map.entry(VanillaRecipeSource.STONECUTTING, "Stonecutter"),
            Map.entry("minecraft:smithing", "Smithing Table"),
            Map.entry(VanillaRecipeSource.INSCRIBER, "Inscriber"),
            Map.entry(VanillaRecipeSource.CHARGER, "Charger"),
            Map.entry("ae2:transform", "In-World"),
            Map.entry("ae2:entropy", "Entropy Manipulator"),
            Map.entry("advanced_ae:reaction", "Reaction Chamber"),
            Map.entry("aenpu:reaction", "Reaction Chamber"));

    static String machineName(String type) {
        String n = MACHINES.get(type);
        if (n != null) {
            return n;
        }
        String jei = ModList.get().isLoaded("jei") ? JeiHooks.categoryTitle(type) : null;
        if (jei != null) {
            return jei;
        }
        String path = type.substring(type.indexOf(':') + 1).replace('/', ' ').replace('_', ' ');
        StringBuilder b = new StringBuilder();
        for (String w : path.split(" ")) {
            if (!w.isEmpty()) {
                b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return b.toString();
    }

    static String badge(String type) {
        if (type.equals(VanillaRecipeSource.CRAFTING) || type.equals(VanillaRecipeSource.STONECUTTING)) {
            return "crafting";
        }
        if (type.equals(VanillaRecipeSource.SMELTING) || type.equals("minecraft:blasting") || type.equals("minecraft:smoking")) {
            return "smelting";
        }
        if (type.equals(VanillaRecipeSource.INSCRIBER)) {
            return "inscriber";
        }
        if (type.equals(VanillaRecipeSource.CHARGER)) {
            return "charger";
        }
        if (type.contains("reaction")) {
            return "reaction";
        }
        return "machine";
    }
}
