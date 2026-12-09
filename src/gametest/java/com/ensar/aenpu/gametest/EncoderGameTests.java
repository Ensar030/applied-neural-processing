package com.ensar.aenpu.gametest;

import net.minecraft.core.Direction;
import appeng.api.parts.PartHelper;
import com.ensar.aenpu.registry.NpuRegistries;
import com.ensar.aenpu.part.NeuralPlanningTerminalPart;
import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.calc.Plan;
import com.ensar.aenpu.calc.PlanChoices;
import com.ensar.aenpu.calc.Planner;
import com.ensar.aenpu.calc.mc.NpuPlanning;
import com.ensar.aenpu.calc.mc.VanillaRecipeSource;
import com.ensar.aenpu.terminal.EncodeStep;
import com.ensar.aenpu.terminal.PatternEncoder;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M4: plan → EncodeStep → standard AE2 pattern, and the encode service on a real network. */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EncoderGameTests {
    private static final IActionSource SRC = IActionSource.empty();

    private EncoderGameTests() {
    }

    private static AEKey key(net.minecraft.world.item.Item item) {
        return AEItemKey.of(item);
    }

    private static IPatternDetails decode(GameTestHelper h, PatternEncoder.Built b) {
        if (b.pattern() == null) {
            throw new GameTestAssertException("not encoded: " + b.error().getString());
        }
        IPatternDetails d = PatternDetailsHelper.decodePattern(b.pattern(), h.getLevel());
        if (d == null) {
            throw new GameTestAssertException("pattern does not decode");
        }
        return d;
    }

    private static boolean accepts(IPatternDetails d, AEKey k, long amount) {
        return Arrays.stream(d.getInputs()).anyMatch(in -> Arrays.stream(in.getPossibleInputs())
                .anyMatch(p -> p.what().equals(k) && p.amount() * in.getMultiplier() == amount));
    }

    /** Shaped crafting with a tag ingredient: the chosen plank variant ends up in the pattern. */
    @GameTest(template = "empty")
    public static void shapedCraftingKeepsVariant(GameTestHelper h) {
        var level = h.getLevel();
        var planner = new Planner<>(new VanillaRecipeSource(level.getRecipeManager(), level.registryAccess()),
                NpuPlanning.context(null, false));
        var choices = new PlanChoices<AEKey>().chooseVariant("minecraft:chest", 0, key(Items.SPRUCE_PLANKS));
        Plan<AEKey> plan = planner.plan(key(Items.CHEST), 2, choices);
        EncodeStep chest = EncodeStep.of(plan).stream().filter(s -> s.output().what().equals(key(Items.CHEST)))
                .findFirst().orElseThrow(() -> new GameTestAssertException("no chest step: " + plan.steps()));
        IPatternDetails d = decode(h, PatternEncoder.build(level, chest));
        h.assertTrue(d.getPrimaryOutput().what().equals(key(Items.CHEST)), "output " + d.getPrimaryOutput());
        h.assertTrue(Arrays.stream(d.getInputs()).allMatch(in -> in.getPossibleInputs()[0].what().equals(key(Items.SPRUCE_PLANKS))),
                "all 8 slots spruce: " + Arrays.toString(d.getInputs()));
        long planks = Arrays.stream(d.getInputs()).mapToLong(in -> in.getPossibleInputs()[0].amount() * in.getMultiplier()).sum();
        h.assertTrue(planks == 8, "8 planks in total, got " + planks);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shapelessCrafting(GameTestHelper h) {
        var step = new EncodeStep("minecraft:oak_planks", PatternEncoder.CRAFTING, true,
                List.of(new GenericStack(key(Items.OAK_LOG), 1)), new GenericStack(key(Items.OAK_PLANKS), 4));
        IPatternDetails d = decode(h, PatternEncoder.build(h.getLevel(), step));
        h.assertTrue(d.getPrimaryOutput().what().equals(key(Items.OAK_PLANKS)) && d.getPrimaryOutput().amount() == 4,
                "output " + d.getPrimaryOutput());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void stonecutting(GameTestHelper h) {
        var step = new EncodeStep("minecraft:stone_bricks_from_stone_stonecutting", PatternEncoder.STONECUTTING, true,
                List.of(new GenericStack(key(Items.STONE), 1)), new GenericStack(key(Items.STONE_BRICKS), 1));
        IPatternDetails d = decode(h, PatternEncoder.build(h.getLevel(), step));
        h.assertTrue(d.getPrimaryOutput().what().equals(key(Items.STONE_BRICKS)), "output " + d.getPrimaryOutput());
        h.assertTrue(accepts(d, key(Items.STONE), 1), "input stone");
        h.succeed();
    }

    /** Any other machine: processing pattern, fluids included, catalysts never part of it. */
    @GameTest(template = "empty")
    public static void processingWithFluid(GameTestHelper h) {
        var step = new EncodeStep("test:mix", "aenpu:test_mixer", false,
                List.of(SpikeGameTests.item(Items.COBBLESTONE, 1), SpikeGameTests.fluid(1000)),
                SpikeGameTests.item(Items.STONE, 1));
        IPatternDetails d = decode(h, PatternEncoder.build(h.getLevel(), step));
        h.assertTrue(accepts(d, SpikeGameTests.fluid(1).what(), 1000), "1000 mB water input");
        h.assertTrue(accepts(d, key(Items.COBBLESTONE), 1), "cobblestone input");
        h.succeed();
    }

    /** The inscriber steps of the Neural Processor plan: press is not an input of the pattern. */
    @GameTest(template = "empty")
    public static void inscriberStepWithoutPress(GameTestHelper h) {
        var level = h.getLevel();
        var planner = new Planner<>(new VanillaRecipeSource(level.getRecipeManager(), level.registryAccess()),
                NpuPlanning.context(null, false));
        Plan<AEKey> plan = planner.plan(key(AEItems.SILICON_PRINT.asItem()), 1, new PlanChoices<>());
        EncodeStep step = EncodeStep.of(plan).stream().filter(s -> s.output().what().equals(key(AEItems.SILICON_PRINT.asItem())))
                .findFirst().orElseThrow();
        IPatternDetails d = decode(h, PatternEncoder.build(level, step));
        h.assertTrue(d.getInputs().length == 1 && accepts(d, key(AEItems.SILICON.asItem()), 1),
                "only silicon as input: " + Arrays.toString(d.getInputs()));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void unknownCraftingRecipeIsRejected(GameTestHelper h) {
        var step = new EncodeStep("somemod:not_there", PatternEncoder.CRAFTING, true,
                List.of(SpikeGameTests.item(Items.DIRT, 1)), SpikeGameTests.item(Items.DIAMOND, 1));
        var b = PatternEncoder.build(h.getLevel(), step);
        h.assertTrue(b.pattern() == null && b.error() != null, "must be rejected");
        h.succeed();
    }

    /** Needs one blank per pattern; refuses the whole batch when short, then encodes into storage. */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void encodeConsumesBlanks(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        var steps = List.of(
                new EncodeStep("a", "aenpu:test_mixer", false, List.of(SpikeGameTests.item(Items.COBBLESTONE, 1)),
                        SpikeGameTests.item(Items.STONE, 1)),
                new EncodeStep("b", "aenpu:test_mixer", false, List.of(SpikeGameTests.item(Items.SAND, 1)),
                        SpikeGameTests.item(Items.GLASS, 1)),
                new EncodeStep("c", "aenpu:test_mixer", false, List.of(SpikeGameTests.item(Items.CLAY_BALL, 1)),
                        SpikeGameTests.item(Items.BRICK, 1)));
        AEKey blank = key(AEItems.BLANK_PATTERN.asItem());
        int[] phase = {0};
        h.succeedWhen(() -> {
            IGrid g = net.grid();
            if (g == null || !net.cortex.getMainNode().isActive()) {
                throw new GameTestAssertException("grid not ready");
            }
            var inv = g.getStorageService().getInventory();
            if (phase[0] == 0) {
                inv.insert(blank, 2, Actionable.MODULATE, SRC);
                var r = PatternEncoder.encodeIntoNetwork(h.getLevel(), g, SRC, steps, false);
                h.assertTrue(r.encoded() == 0 && !r.errors().isEmpty(), "must refuse with 2 blanks: " + r);
                h.assertTrue(inv.extract(blank, 99, Actionable.SIMULATE, SRC) == 2, "blanks untouched");
                inv.insert(blank, 3, Actionable.MODULATE, SRC);
                var ok = PatternEncoder.encodeIntoNetwork(h.getLevel(), g, SRC, steps, false);
                h.assertTrue(ok.encoded() == 3 && ok.leftovers().isEmpty(), "3 encoded: " + ok);
                h.assertTrue(inv.extract(blank, 99, Actionable.SIMULATE, SRC) == 2, "5 - 3 blanks left");
                phase[0] = 1;
            }
            long patterns = 0;
            for (var e : inv.getAvailableStacks()) {
                if (e.getKey() instanceof AEItemKey k && PatternDetailsHelper.isEncodedPattern(k.toStack())) {
                    patterns += e.getLongValue();
                }
            }
            h.assertTrue(patterns == 3, "3 patterns in storage, found " + patterns);
        });
    }

    /**
     * Terminal output stack: encode refuses when the stack has no room (blanks untouched), otherwise the patterns go
     * onto the stack, not into storage; the stack survives save/load, comes out first-in-first-out and drops with the part.
     */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void encodeIntoTerminalOutput(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        net.cable(new BlockPos(2, 1, 1));
        NeuralPlanningTerminalPart term = PartHelper.setPart(h.getLevel(), h.absolutePos(new BlockPos(2, 1, 1)),
                Direction.UP, null, NpuRegistries.NEURAL_PLANNING_TERMINAL.get());
        h.assertTrue(term != null, "terminal placed");
        var steps = List.of(
                new EncodeStep("a", "aenpu:test_mixer", false, List.of(SpikeGameTests.item(Items.COBBLESTONE, 1)),
                        SpikeGameTests.item(Items.STONE, 1)),
                new EncodeStep("b", "aenpu:test_mixer", false, List.of(SpikeGameTests.item(Items.SAND, 1)),
                        SpikeGameTests.item(Items.GLASS, 1)));
        AEKey blank = key(AEItems.BLANK_PATTERN.asItem());
        h.succeedWhen(() -> {
            IGrid g = net.grid();
            if (g == null || !net.cortex.getMainNode().isActive()) {
                throw new GameTestAssertException("grid not ready");
            }
            var inv = g.getStorageService().getInventory();
            inv.insert(blank, 2, Actionable.MODULATE, SRC);
            var full = PatternEncoder.encode(h.getLevel(), g, SRC, steps, false, 1);
            h.assertTrue(full.patterns().isEmpty() && !full.errors().isEmpty(), "must refuse with room 1: " + full);
            h.assertTrue(inv.extract(blank, 99, Actionable.SIMULATE, SRC) == 2, "blanks untouched");

            var r = PatternEncoder.encode(h.getLevel(), g, SRC, steps, false, term.outputRoom());
            h.assertTrue(r.patterns().size() == 2, "2 encoded: " + r);
            term.pushOutput(r.patterns());
            h.assertTrue(inv.extract(blank, 99, Actionable.SIMULATE, SRC) == 0, "blanks used");
            for (var e : inv.getAvailableStacks()) {
                h.assertTrue(!(e.getKey() instanceof AEItemKey k && PatternDetailsHelper.isEncodedPattern(k.toStack())),
                        "no pattern may go into storage");
            }

            var tag = new net.minecraft.nbt.CompoundTag();
            term.writeToNBT(tag, h.getLevel().registryAccess());
            NeuralPlanningTerminalPart copy = new NeuralPlanningTerminalPart(NpuRegistries.NEURAL_PLANNING_TERMINAL.get());
            copy.readFromNBT(tag, h.getLevel().registryAccess());
            h.assertTrue(copy.output().size() == 2, "stack saved: " + copy.output());

            var first = PatternDetailsHelper.decodePattern(term.peekOutput(), h.getLevel());
            h.assertTrue(first != null && first.getPrimaryOutput().what().equals(key(Items.STONE)), "first in, first out");
            var drops = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
            term.addAdditionalDrops(drops, false);
            h.assertTrue(drops.size() == 2, "stack drops with the part");
        });
    }

    /**
     * End to end with plain AE2: our inscriber pattern in a normal Pattern Provider, press already in the
     * Inscriber. The provider must fill the middle slot and the Inscriber must print.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void inscriberPatternRunsInPatternProvider(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        h.setBlock(4, 1, 0, AEBlocks.PATTERN_PROVIDER.block());
        h.setBlock(5, 1, 0, AEBlocks.INSCRIBER.block());
        var provider = (PatternProviderBlockEntity) h.getBlockEntity(new BlockPos(4, 1, 0));
        var inscriber = (InscriberBlockEntity) h.getBlockEntity(new BlockPos(5, 1, 0));
        inscriber.getInternalInventory().insertItem(0, AEItems.SILICON_PRESS.stack(), false);
        var level = h.getLevel();
        var planner = new Planner<>(new VanillaRecipeSource(level.getRecipeManager(), level.registryAccess()),
                NpuPlanning.context(null, false));
        Plan<AEKey> plan = planner.plan(key(AEItems.SILICON_PRINT.asItem()), 1, new PlanChoices<>());
        EncodeStep step = EncodeStep.of(plan).stream().filter(s -> s.output().what().equals(key(AEItems.SILICON_PRINT.asItem())))
                .findFirst().orElseThrow();
        ItemStack pattern = PatternEncoder.build(level, step).pattern();
        provider.getLogic().getPatternInv().insertItem(0, pattern, false);
        provider.getLogic().updatePatterns();
        int[] phase = {0};
        h.succeedWhen(() -> {
            IGrid g = net.grid();
            if (g == null || !g.getCraftingService().isCraftable(key(AEItems.SILICON_PRINT.asItem()))) {
                throw new GameTestAssertException("provider pattern not active yet");
            }
            if (phase[0] == 0) {
                if (!net.cortex.getMainNode().isActive()
                        || g.getStorageService().getInventory().insert(key(AEItems.SILICON.asItem()), 1, Actionable.MODULATE, SRC) < 1) {
                    throw new GameTestAssertException("network not ready for seeding");
                }
                phase[0] = 1;
                throw new GameTestAssertException("seeded");
            }
            if (phase[0] == 1 && net.stored(key(AEItems.SILICON.asItem())) > 0) {
                SpikeGameTests.Net.request(net, key(AEItems.SILICON_PRINT.asItem()), 1);
                phase[0] = 2;
            }
            if (phase[0] < 2) {
                throw new GameTestAssertException("silicon not in storage yet");
            }
            if (!net.submitWhenReady()) {
                throw new GameTestAssertException("not submitted: " + net.lastSubmit);
            }
            var out = inscriber.getInternalInventory().getStackInSlot(3);
            var middle = inscriber.getInternalInventory().getStackInSlot(2);
            if (!out.is(AEItems.SILICON_PRINT.asItem()) && net.stored(key(AEItems.SILICON_PRINT.asItem())) == 0) {
                throw new GameTestAssertException("waiting for print; middle=" + middle + " out=" + out);
            }
        });
    }
}
