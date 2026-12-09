package com.ensar.aenpu.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEBlocks;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.calc.Plan;
import com.ensar.aenpu.calc.PlanChoices;
import com.ensar.aenpu.calc.Planner;
import com.ensar.aenpu.calc.mc.NpuPlanning;
import com.ensar.aenpu.calc.mc.VanillaRecipeSource;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.part.NeuralEncodingTerminalPart;
import com.ensar.aenpu.part.SynapseBusPart;
import com.ensar.aenpu.pattern.NeuralPatternContents;
import com.ensar.aenpu.pattern.PlanSpec;
import com.ensar.aenpu.registry.NpuRegistries;
import com.ensar.aenpu.terminal.EncodeStep;
import com.ensar.aenpu.terminal.PatternEncoder;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M6: Neural Encoding Terminal — encode a whole plan into one Neural Pattern, load it again, run it. */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NeuralEncodeGameTests {
    private static final IActionSource SRC = IActionSource.empty();

    private NeuralEncodeGameTests() {
    }

    private static AEKey key(net.minecraft.world.item.Item item) {
        return AEItemKey.of(item);
    }

    /** sticks from oak logs: planks (crafting) → sticks (crafting), oak planks chosen for the stick recipe */
    private static PlanChoices<AEKey> stickChoices() {
        return new PlanChoices<AEKey>()
                .chooseRecipe(key(Items.STICK), "minecraft:stick")
                .chooseVariant("minecraft:stick", 0, key(Items.OAK_PLANKS))
                .chooseVariant("minecraft:stick", 1, key(Items.OAK_PLANKS))
                .stopAt(key(Items.OAK_LOG), true);
    }

    private static Plan<AEKey> plan(GameTestHelper h, AEKey target, long amount, PlanChoices<AEKey> choices) {
        var level = h.getLevel();
        return new Planner<>(new VanillaRecipeSource(level.getRecipeManager(), level.registryAccess()),
                NpuPlanning.context(null, false)).plan(target, amount, choices);
    }

    private static Set<String> recipeIds(List<EncodeStep> steps) {
        return steps.stream().map(EncodeStep::recipeId).collect(Collectors.toSet());
    }

    /** Plan data survives saving: loaded choices give the same steps again. */
    @GameTest(template = "empty")
    public static void planSpecRoundTrip(GameTestHelper h) {
        var choices = stickChoices();
        var plan = plan(h, key(Items.STICK), 8, choices);
        var steps = EncodeStep.of(plan);
        PlanSpec spec = PlanSpec.of(key(Items.STICK), 8, choices, true, false);

        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var tag = PlanSpec.CODEC.encodeStart(ops, spec).getOrThrow();
        PlanSpec back = PlanSpec.CODEC.parse(ops, tag).getOrThrow();
        if (!back.target().equals(key(Items.STICK)) || back.amount() != 8) {
            throw new GameTestAssertException("target/amount lost: " + back);
        }
        var again = EncodeStep.of(plan(h, back.target(), back.amount(), back.choices()));
        if (!recipeIds(again).equals(recipeIds(steps)) || again.size() != steps.size()) {
            throw new GameTestAssertException("steps differ: " + recipeIds(steps) + " vs " + recipeIds(again));
        }
        // a recipe id that no longer exists falls back to the default recipe instead of breaking the plan
        var broken = back.choices().chooseRecipe(key(Items.OAK_PLANKS), "nonexistent:recipe");
        if (EncodeStep.of(plan(h, key(Items.STICK), 8, broken)).size() != steps.size()) {
            throw new GameTestAssertException("unknown recipe id broke the plan");
        }
        h.succeed();
    }

    /** Old saves (bare entry list) still load; the plan is optional. */
    @GameTest(template = "empty")
    public static void contentsCodecCompatible(GameTestHelper h) {
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var entry = new NeuralPatternContents.Entry(new ItemStack(Items.STONE), "minecraft:smelting");
        var oldTag = NeuralPatternContents.Entry.CODEC.listOf().encodeStart(ops, List.of(entry)).getOrThrow();
        var old = NeuralPatternContents.CODEC.parse(ops, oldTag).getOrThrow();
        if (old.entries().size() != 1 || old.plan().isPresent()) {
            throw new GameTestAssertException("old format: " + old);
        }
        var spec = PlanSpec.of(key(Items.STICK), 4, stickChoices(), true, false);
        var full = new NeuralPatternContents(List.of(entry), java.util.Optional.of(spec));
        var back = NeuralPatternContents.CODEC.parse(ops, NeuralPatternContents.CODEC.encodeStart(ops, full)
                .getOrThrow()).getOrThrow();
        if (!back.plan().map(PlanSpec::target).equals(java.util.Optional.of(key(Items.STICK)))) {
            throw new GameTestAssertException("plan lost: " + back);
        }
        h.succeed();
    }

    /**
     * The whole M6 chain in a gametest: plan → encode one Neural Pattern (takes one Blank Neural Pattern) →
     * Cortex → Synapse Bus → Molecular Assembler → sticks in storage.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void encodedNeuralPatternRuns(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("minecraft:crafting");
        h.setBlock(4, 1, 1, AEBlocks.MOLECULAR_ASSEMBLER.block());
        net.cable(new BlockPos(3, 1, 1));

        var choices = stickChoices();
        var steps = EncodeStep.of(plan(h, key(Items.STICK), 4, choices));
        if (steps.size() != 2) {
            throw new GameTestAssertException("expected planks + sticks: " + steps);
        }
        var spec = PlanSpec.of(key(Items.STICK), 4, choices, true, false);
        AEKey blank = AEItemKey.of(NpuRegistries.BLANK_NEURAL_PATTERN.get());
        boolean[] encoded = {false};
        h.onEachTick(() -> {
            var g = net.grid();
            if (encoded[0] || g == null || !net.cortex.getMainNode().isActive()) {
                return;
            }
            g.getStorageService().getInventory().insert(blank, 1, Actionable.MODULATE, SRC);
            var r = PatternEncoder.encodeNeural(h.getLevel(), g, SRC, steps, false, spec, true);
            if (r.pattern() == null) {
                throw new GameTestAssertException("not encoded: " + r.errors());
            }
            if (net.stored(blank) != 0) {
                throw new GameTestAssertException("blank not taken");
            }
            var contents = NeuralPatternItem.contents(r.pattern());
            if (contents.entries().size() != steps.size() || contents.plan().isEmpty()) {
                throw new GameTestAssertException("contents: " + contents.entries().size() + " entries");
            }
            net.cortex.setPattern(0, r.pattern());
            encoded[0] = true;
        });
        net.run(List.of(new GenericStack(key(Items.OAK_LOG), 1)), key(Items.STICK), 4, () -> {
        });
    }

    /** All or nothing: one broken step refuses the pattern and keeps the blank. */
    @GameTest(template = "empty")
    public static void brokenStepRefusesNeuralPattern(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        AEKey blank = AEItemKey.of(NpuRegistries.BLANK_NEURAL_PATTERN.get());
        var good = new EncodeStep("minecraft:oak_planks", PatternEncoder.CRAFTING, true,
                List.of(new GenericStack(key(Items.OAK_LOG), 1)), new GenericStack(key(Items.OAK_PLANKS), 4));
        var bad = new EncodeStep("minecraft:does_not_exist", PatternEncoder.CRAFTING, true,
                List.of(new GenericStack(key(Items.OAK_LOG), 1)), new GenericStack(key(Items.STICK), 4));
        h.succeedWhen(() -> {
            var g = net.grid();
            if (g == null || !net.cortex.getMainNode().isActive()) {
                throw new GameTestAssertException("grid not ready");
            }
            if (net.stored(blank) == 0) {
                g.getStorageService().getInventory().insert(blank, 1, Actionable.MODULATE, SRC);
            }
            var r = PatternEncoder.encodeNeural(h.getLevel(), g, SRC, List.of(good, bad), false, null, true);
            if (r.pattern() != null || r.errors().isEmpty()) {
                throw new GameTestAssertException("broken step accepted");
            }
            if (net.stored(blank) != 1) {
                throw new GameTestAssertException("blank taken although refused");
            }
        });
    }

    /** "Use existing patterns" must not count the sub-patterns of Neural Patterns in a Cortex. */
    @GameTest(template = "empty")
    public static void skipIgnoresCortexPatterns(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        var step = new EncodeStep("minecraft:oak_planks", PatternEncoder.CRAFTING, true,
                List.of(new GenericStack(key(Items.OAK_LOG), 1)), new GenericStack(key(Items.OAK_PLANKS), 4));
        var built = PatternEncoder.build(h.getLevel(), step);
        net.cortex.setPattern(0, NeuralPatternItem.create(new NeuralPatternContents(List.of(
                new NeuralPatternContents.Entry(built.pattern(), PatternEncoder.CRAFTING)))));
        h.succeedWhen(() -> {
            var g = net.grid();
            if (g == null || !g.getCraftingService().isCraftable(key(Items.OAK_PLANKS))) {
                throw new GameTestAssertException("cortex pattern not registered yet");
            }
            if (PatternEncoder.hasPlainPattern(g, key(Items.OAK_PLANKS))) {
                throw new GameTestAssertException("cortex pattern counted as existing");
            }
            var r = PatternEncoder.encodeNeural(h.getLevel(), g, SRC, List.of(step), true, null, false);
            if (r.skipped() != 0 || r.pattern() == null) {
                throw new GameTestAssertException("step skipped: " + r.skipped() + " " + r.errors());
            }
        });
    }

    /** The edit slot is saved with the terminal and dropped when it is broken. */
    @GameTest(template = "empty")
    public static void editSlotPersists(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        NeuralEncodingTerminalPart part = PartHelper.setPart(h.getLevel(), pos, Direction.NORTH, null,
                NpuRegistries.NEURAL_ENCODING_TERMINAL.get());
        if (part == null || !part.isNeural()) {
            throw new GameTestAssertException("terminal not placed");
        }
        var p = NeuralPatternItem.create(new NeuralPatternContents(List.of()));
        part.setEdit(p);
        var tag = new CompoundTag();
        part.writeToNBT(tag, h.getLevel().registryAccess());
        part.clearContent();
        part.readFromNBT(tag, h.getLevel().registryAccess());
        if (!(part.edit().getItem() instanceof NeuralPatternItem)) {
            throw new GameTestAssertException("edit slot lost");
        }
        List<ItemStack> drops = new java.util.ArrayList<>();
        part.addAdditionalDrops(drops, false);
        if (drops.stream().noneMatch(s -> s.getItem() instanceof NeuralPatternItem)) {
            throw new GameTestAssertException("edit slot not dropped");
        }
        h.succeed();
    }
}
