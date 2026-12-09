package com.ensar.aenpu.gametest;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.calc.Plan;
import com.ensar.aenpu.calc.PlanChoices;
import com.ensar.aenpu.calc.Planner;
import com.ensar.aenpu.calc.mc.NpuPlanning;
import com.ensar.aenpu.calc.mc.VanillaRecipeSource;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M3: the planner on the real recipe set of the test world (vanilla + AE2 + aenpu). */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlannerGameTests {
    private PlannerGameTests() {
    }

    private static Planner<AEKey> planner(GameTestHelper h) {
        var level = h.getLevel();
        return new Planner<>(new VanillaRecipeSource(level.getRecipeManager(), level.registryAccess()),
                NpuPlanning.context(null, false));
    }

    private static AEKey key(Item item) {
        return AEItemKey.of(item);
    }

    private static String describe(Plan<AEKey> p) {
        return p.nodes().values().stream()
                .map(n -> n.key() + "×" + n.amount() + ":" + n.status()
                        + (n.recipe() == null ? "" : "[" + n.recipe().id() + "]"))
                .collect(Collectors.joining(", "));
    }

    /** Neural Processor: whole M2 chain via inscriber and charger, presses as catalysts. */
    @GameTest(template = "empty")
    public static void neuralProcessorTree(GameTestHelper h) {
        Plan<AEKey> p = planner(h).plan(key(NpuRegistries.NEURAL_PROCESSOR.get()), 2, new PlanChoices<>());
        AeNpu.LOG.info("[planner] neural processor: {}", describe(p));
        var target = p.nodes().get(key(NpuRegistries.NEURAL_PROCESSOR.get()));
        h.assertTrue(target.status() == Plan.Status.CRAFTED && target.recipe().type().equals("ae2:inscriber"),
                "neural processor not planned in the inscriber: " + describe(p));
        var circuit = p.nodes().get(key(NpuRegistries.PRINTED_NEURAL_CIRCUIT.get()));
        h.assertTrue(circuit != null && circuit.amount() == 2, "need 2 printed circuits: " + describe(p));
        // inscribe mode: the press is a catalyst, never an input
        h.assertTrue(circuit.recipe().catalysts().contains(key(NpuRegistries.NEURAL_PROCESSOR_PRESS.get())),
                "press must be a catalyst");
        h.assertTrue(!p.nodes().containsKey(key(NpuRegistries.NEURAL_PROCESSOR_PRESS.get())),
                "press must not be planned: " + describe(p));
        var charged = p.nodes().get(key(NpuRegistries.CHARGED_NEURAL_CRYSTAL.get()));
        h.assertTrue(charged != null && charged.recipe() != null && charged.recipe().type().equals("ae2:charger"),
                "charged crystal must come from the charger: " + describe(p));
        h.succeed();
    }

    /** Storage-block loops: diamonds stay raw, the pickaxe still plans sticks from planks. */
    @GameTest(template = "empty")
    public static void diamondPickaxeStopsAtDiamond(GameTestHelper h) {
        Plan<AEKey> p = planner(h).plan(key(Items.DIAMOND_PICKAXE), 1, new PlanChoices<>());
        AeNpu.LOG.info("[planner] diamond pickaxe: {}", describe(p));
        var diamond = p.nodes().get(key(Items.DIAMOND));
        h.assertTrue(diamond != null && diamond.status() == Plan.Status.BASE && diamond.amount() == 3,
                "3 diamonds as raw material expected: " + describe(p));
        h.assertTrue(!p.nodes().containsKey(key(Items.DIAMOND_BLOCK)), "no diamond block: " + describe(p));
        var stick = p.nodes().get(key(Items.STICK));
        h.assertTrue(stick != null && stick.status() == Plan.Status.CRAFTED, "sticks crafted: " + describe(p));
        h.assertTrue(p.warnings().isEmpty(), "warnings: " + p.warnings());
        h.succeed();
    }

    /** AE2 engineering processor: silicon from smelting, presses as catalysts, ingots are raw. */
    @GameTest(template = "empty")
    public static void engineeringProcessorTree(GameTestHelper h) {
        Plan<AEKey> p = planner(h).plan(key(AEItems.ENGINEERING_PROCESSOR.asItem()), 4, new PlanChoices<>());
        AeNpu.LOG.info("[planner] engineering processor: {}", describe(p));
        h.assertTrue(p.nodes().get(key(AEItems.SILICON_PRINT.asItem())) != null, "printed silicon planned: " + describe(p));
        h.assertTrue(p.nodes().values().stream().noneMatch(n -> n.status() == Plan.Status.NO_RECIPE),
                "no dead ends: " + describe(p));
        var certus = p.nodes().get(key(AEItems.CERTUS_QUARTZ_CRYSTAL.asItem()));
        h.assertTrue(certus != null && certus.status() == Plan.Status.BASE, "certus crystal is raw: " + describe(p));
        h.assertTrue(p.steps().size() >= 3, "at least processor, printed circuit, printed silicon: " + describe(p));
        h.assertTrue(p.steps().get(p.steps().size() - 1).recipe().outputs().get(0).key()
                .equals(key(AEItems.ENGINEERING_PROCESSOR.asItem())), "target is the last step");
        h.succeed();
    }
}
