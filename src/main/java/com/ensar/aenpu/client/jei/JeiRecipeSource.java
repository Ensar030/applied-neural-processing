package com.ensar.aenpu.client.jei;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.calc.CalcRecipe;
import com.ensar.aenpu.calc.RecipeSource;
import com.ensar.aenpu.calc.mc.NpuPlanning;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side recipe source over everything JEI shows, from any mod. Recipe type = JEI category id,
 * recipe id = the source recipe id (falls back to category + index). Combine it after
 * {@code VanillaRecipeSource} so known types keep the exact server interpretation.
 */
public final class JeiRecipeSource implements RecipeSource<AEKey> {
    /** Categories that are not recipes a machine can run. */
    public static final Set<String> EXCLUDED = Set.of(
            "minecraft:information", "jei:information", "minecraft:anvil", "minecraft:fuel",
            "minecraft:compostable", "minecraft:brewing", "minecraft:tag_recipes", "jei:tag_recipes");
    /**
     * AE2 world interactions (throw into water, entropy manipulator, P2P attunement, budding growth, condenser):
     * no pattern provider can run them, so their outputs stay raw materials.
     */
    private static final Set<String> AE2_WORLD = Set.of("transform", "item_transformation", "entropy",
            "entropy_manipulator", "attunement", "certus_growth", "condenser");

    static boolean excluded(String type) {
        if (EXCLUDED.contains(type)) {
            return true;
        }
        int c = type.indexOf(':');
        String ns = c < 0 ? "" : type.substring(0, c);
        return (ns.equals("ae2") || ns.equals("ae2jeiintegration")) && AE2_WORLD.contains(type.substring(c + 1));
    }
    private static final Set<String> CRAFTING_TYPES = Set.of("minecraft:crafting", "minecraft:stonecutting");

    private final IJeiRuntime jei;
    private final boolean converters = ModList.get().isLoaded("ae2jeiintegration");
    private final Map<AEKey, List<CalcRecipe<AEKey>>> cache = new HashMap<>();
    /** JEI's own layout per recipe id, for the hover preview */
    final Map<String, IRecipeLayoutDrawable<?>> layouts = new HashMap<>();

    public JeiRecipeSource(IJeiRuntime jei) {
        this.jei = jei;
    }

    /** The JEI source if JEI is running, else null. */
    public static @Nullable JeiRecipeSource create() {
        IJeiRuntime rt = NpuJeiPlugin.runtime();
        return rt == null ? null : new JeiRecipeSource(rt);
    }

    @Override
    public List<CalcRecipe<AEKey>> recipesFor(AEKey output) {
        return cache.computeIfAbsent(output, this::lookup);
    }

    private List<CalcRecipe<AEKey>> lookup(AEKey output) {
        IFocus<?> focus = focusFor(output);
        if (focus == null) {
            return List.of();
        }
        var rm = jei.getRecipeManager();
        IFocusGroup group = jei.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(focus));
        List<CalcRecipe<AEKey>> out = new ArrayList<>();
        rm.createRecipeCategoryLookup().limitFocus(List.of(focus)).get().forEach(cat -> {
            String type = cat.getRecipeType().getUid().toString();
            if (!excluded(type)) {
                collect(cat, group, focus, type, out);
            }
        });
        return out;
    }

    private <T> void collect(IRecipeCategory<T> cat, IFocusGroup group, IFocus<?> focus, String type,
            List<CalcRecipe<AEKey>> out) {
        var rm = jei.getRecipeManager();
        int[] index = {0};
        rm.createRecipeLookup(cat.getRecipeType()).limitFocus(List.of(focus)).get().forEach(recipe -> {
            int i = index[0]++;
            try {
                rm.createRecipeLayoutDrawable(cat, recipe, group).ifPresent(layout -> {
                    List<ResourceLocation> ids = layout.getSourceRecipeIds();
                    ResourceLocation reg = cat.getRegistryName(recipe);
                    String id = !ids.isEmpty() ? ids.get(0).toString()
                            : reg != null ? reg.toString() : type + "#" + i;
                    layouts.putIfAbsent(id, layout);
                    CalcRecipe<AEKey> r = convert(id, type, layout.getRecipeSlotsView().getSlotViews());
                    if (r != null) {
                        out.add(r);
                    }
                });
            } catch (RuntimeException e) {
                AeNpu.LOG.debug("JEI recipe {} #{} skipped", type, i, e);
            }
        });
    }

    private @Nullable CalcRecipe<AEKey> convert(String id, String type, List<IRecipeSlotView> slots) {
        Map<List<AEKey>, Long> inputs = new LinkedHashMap<>();
        Map<AEKey, Long> outputs = new LinkedHashMap<>();
        List<AEKey> catalysts = new ArrayList<>();
        List<AEItemKey> extraItems = new ArrayList<>(); // every item in catalyst slots (Mekanism "extra" input)
        for (IRecipeSlotView slot : slots) {
            RecipeIngredientRole role = slot.getRole();
            if (role == RecipeIngredientRole.RENDER_ONLY || slot.isEmpty()) {
                continue;
            }
            List<GenericStack> options = new ArrayList<>();
            for (ITypedIngredient<?> ing : slot.getAllIngredientsList()) {
                GenericStack g = toGeneric(ing);
                if (g != null && g.amount() > 0 && options.stream().noneMatch(o -> o.what().equals(g.what()))) {
                    options.add(g);
                }
            }
            if (options.isEmpty()) {
                if (role == RecipeIngredientRole.INPUT) {
                    return null; // an input we cannot represent: unusable
                }
                continue;
            }
            switch (role) {
                case INPUT -> {
                    if (allOres(slot)) {
                        return null; // ore processing is mining, not a plan step
                    }
                    inputs.merge(options.stream().map(GenericStack::what).toList(), options.get(0).amount(), Long::sum);
                }
                case OUTPUT -> outputs.merge(options.get(0).what(), options.get(0).amount(), Long::sum);
                case CATALYST -> {
                    catalysts.add(options.get(0).what());
                    options.forEach(o -> {
                        if (o.what() instanceof AEItemKey k) {
                            extraItems.add(k);
                        }
                    });
                }
                default -> {
                }
            }
        }
        if (inputs.isEmpty() || outputs.isEmpty()) {
            return null;
        }
        List<CalcRecipe.Ingredient<AEKey>> ins = new ArrayList<>();
        inputs.forEach((opts, n) -> ins.add(withItemSources(opts, n, extraItems)));
        List<CalcRecipe.Output<AEKey>> outs = new ArrayList<>();
        outputs.forEach((k, n) -> outs.add(new CalcRecipe.Output<>(k, n)));
        return new CalcRecipe<>(id, type, ins, outs, catalysts, CRAFTING_TYPES.contains(type));
    }

    /**
     * A chemical input (Mekanism infusing, ...) the machine also takes as items: the recipe's extra slot lists those
     * items, the conversion recipes say how much chemical one item gives. They become variants with their own amount
     * (20 mB Redstone = 2 Redstone).
     */
    private CalcRecipe.Ingredient<AEKey> withItemSources(List<AEKey> opts, long n, List<AEItemKey> extraItems) {
        AEKey first = opts.get(0);
        if (extraItems.isEmpty() || first instanceof AEItemKey || first instanceof AEFluidKey) {
            return new CalcRecipe.Ingredient<>(opts, n);
        }
        List<AEKey> all = new ArrayList<>(opts);
        Map<AEKey, Long> per = new LinkedHashMap<>();
        conversions(first).forEach((item, ratio) -> {
            if (extraItems.contains(item) && !all.contains(item)) {
                long items = ratio[0] * ((n + ratio[1] - 1) / ratio[1]);
                all.add(item);
                per.put(item, Math.max(1, items));
            }
        });
        return new CalcRecipe.Ingredient<>(all, n, per);
    }

    private final Map<AEKey, Map<AEItemKey, long[]>> conversionCache = new HashMap<>();

    /** item → {items, chemical} from JEI categories that convert items into {@code chemical} */
    private Map<AEItemKey, long[]> conversions(AEKey chemical) {
        return conversionCache.computeIfAbsent(chemical, c -> {
            Map<AEItemKey, long[]> out = new LinkedHashMap<>();
            IFocus<?> focus = focusFor(c);
            if (focus == null) {
                return out;
            }
            var rm = jei.getRecipeManager();
            IFocusGroup group = jei.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(focus));
            rm.createRecipeCategoryLookup().limitFocus(List.of(focus)).get().forEach(cat -> {
                if (cat.getRecipeType().getUid().getPath().contains("conversion")) {
                    collectConversions(cat, group, focus, c, out);
                }
            });
            return out;
        });
    }

    private <T> void collectConversions(IRecipeCategory<T> cat, IFocusGroup group, IFocus<?> focus, AEKey chemical,
            Map<AEItemKey, long[]> out) {
        var rm = jei.getRecipeManager();
        rm.createRecipeLookup(cat.getRecipeType()).limitFocus(List.of(focus)).get().forEach(recipe -> {
            try {
                rm.createRecipeLayoutDrawable(cat, recipe, group).ifPresent(layout -> {
                    long made = 0;
                    List<GenericStack> in = new ArrayList<>();
                    for (IRecipeSlotView slot : layout.getRecipeSlotsView().getSlotViews()) {
                        for (ITypedIngredient<?> ing : slot.getAllIngredientsList()) {
                            GenericStack g = toGeneric(ing);
                            if (g == null) {
                                continue;
                            }
                            if (slot.getRole() == RecipeIngredientRole.OUTPUT && g.what().equals(chemical)) {
                                made = Math.max(made, g.amount());
                            } else if (slot.getRole() == RecipeIngredientRole.INPUT && g.what() instanceof AEItemKey) {
                                in.add(g);
                            }
                        }
                    }
                    if (made > 0) {
                        for (GenericStack g : in) {
                            out.putIfAbsent((AEItemKey) g.what(), new long[] {Math.max(1, g.amount()), made});
                        }
                    }
                });
            } catch (RuntimeException e) {
                AeNpu.LOG.debug("JEI conversion recipe skipped", e);
            }
        });
    }

    private static boolean allOres(IRecipeSlotView slot) {
        List<ItemStack> items = slot.getItemStacks().toList();
        return !items.isEmpty() && items.stream().allMatch(s -> s.is(NpuPlanning.ORES));
    }

    private @Nullable GenericStack toGeneric(ITypedIngredient<?> ing) {
        Optional<ItemStack> item = ing.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) {
            ItemStack s = item.get();
            AEItemKey k = AEItemKey.of(s);
            return k == null ? null : new GenericStack(k, s.getCount());
        }
        Optional<FluidStack> fluid = ing.getIngredient(NeoForgeTypes.FLUID_STACK);
        if (fluid.isPresent()) {
            FluidStack f = fluid.get();
            AEFluidKey k = AEFluidKey.of(f);
            return k == null ? null : new GenericStack(k, f.getAmount());
        }
        return converters ? bridge(ing) : null;
    }

    private static <T> @Nullable GenericStack bridge(ITypedIngredient<T> ing) {
        return AeJeiBridge.toGeneric(ing.getType(), ing.getIngredient());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private @Nullable IFocus<?> focusFor(AEKey key) {
        var ff = jei.getJeiHelpers().getFocusFactory();
        if (key instanceof AEItemKey item) {
            return ff.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, item.toStack());
        }
        if (key instanceof AEFluidKey fluid) {
            return ff.createFocus(RecipeIngredientRole.OUTPUT, NeoForgeTypes.FLUID_STACK, fluid.toStack(1000));
        }
        if (converters) {
            Object[] typed = AeJeiBridge.fromGeneric(new GenericStack(key, 1000));
            if (typed != null) {
                return ff.createFocus(RecipeIngredientRole.OUTPUT, (IIngredientType) typed[0], typed[1]);
            }
        }
        return null;
    }

    /** dev: logs every JEI recipe for {@code output} with its raw slots and what we make of it */
    public static void dump(AEKey output) {
        JeiRecipeSource src = create();
        IFocus<?> focus = src == null ? null : src.focusFor(output);
        if (focus == null) {
            AeNpu.LOG.info("[jeidump] no focus for {}", output);
            return;
        }
        var rm = src.jei.getRecipeManager();
        IFocusGroup group = src.jei.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(focus));
        rm.createRecipeCategoryLookup().limitFocus(List.of(focus)).get().forEach(cat -> dumpCat(src, cat, group, focus));
        src.recipesFor(output).forEach(r -> AeNpu.LOG.info("[jeidump] converted {}", r));
    }

    private static <T> void dumpCat(JeiRecipeSource src, IRecipeCategory<T> cat, IFocusGroup group, IFocus<?> focus) {
        var rm = src.jei.getRecipeManager();
        rm.createRecipeLookup(cat.getRecipeType()).limitFocus(List.of(focus)).get().forEach(recipe ->
                rm.createRecipeLayoutDrawable(cat, recipe, group).ifPresent(layout -> {
                    AeNpu.LOG.info("[jeidump] {} {}", cat.getRecipeType().getUid(), layout.getSourceRecipeIds());
                    for (IRecipeSlotView slot : layout.getRecipeSlotsView().getSlotViews()) {
                        List<String> ings = new ArrayList<>();
                        for (ITypedIngredient<?> ing : slot.getAllIngredientsList()) {
                            ings.add(ing.getType().getUid() + "=" + ing.getIngredient() + " -> " + src.toGeneric(ing));
                        }
                        AeNpu.LOG.info("[jeidump]   {} {}", slot.getRole(), ings);
                    }
                }));
    }
}
