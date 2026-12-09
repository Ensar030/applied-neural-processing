package com.ensar.aenpu.gametest;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.blockentity.NeuralCortexBlockEntity;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.part.SynapseBusPart;
import com.ensar.aenpu.pattern.NeuralPatternContents;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M1 spike: real AE2 crafting jobs routed through Neural Cortex → Synapse Bus → machine and back.
 *
 * <p>Layout (relative, y = 1): energy cell (0,0) · 1k crafting storage (1,0) · drive (2,0) · cortex (3,0),
 * machine-specific cables and buses next to it.
 */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpikeGameTests {
    private static final IActionSource SRC = IActionSource.empty();

    private SpikeGameTests() {
    }

    // ---- tests -------------------------------------------------------------------------------

    /** Furnace is sided: inputs go in from the top, the bus pulls the ingot out of the bottom face. */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void furnaceThroughCortexAndBus(GameTestHelper h) {
        Net net = Net.build(h);
        net.cable(new BlockPos(3, 2, 0));
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 2, 0), Direction.DOWN);
        bus.addRecipeType("minecraft:smelting");
        bus.setExtractFace(Direction.DOWN);
        h.setBlock(4, 1, 0, Blocks.FURNACE);
        ((FurnaceBlockEntity) h.getBlockEntity(new BlockPos(4, 1, 0))).setItem(1, new ItemStack(Items.COAL, 4));

        net.load(entry(processing(List.of(item(Items.RAW_IRON, 1)), List.of(item(Items.IRON_INGOT, 1))), "minecraft:smelting"));
        net.run(List.of(item(Items.RAW_IRON, 2)), AEItemKey.of(Items.IRON_INGOT), 2, () -> {
        });
    }

    /**
     * Bus below the furnace, no faces set: the furnace takes input only from the top and gives the result only at
     * the bottom, so the bus has to find the top face on its own.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void sidedFurnaceAutoFaces(GameTestHelper h) {
        Net net = Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.UP);
        bus.addRecipeType("minecraft:smelting");
        h.setBlock(4, 2, 0, Blocks.FURNACE);
        ((FurnaceBlockEntity) h.getBlockEntity(new BlockPos(4, 2, 0))).setItem(1, new ItemStack(Items.COAL, 4));

        net.load(entry(processing(List.of(item(Items.RAW_IRON, 1)), List.of(item(Items.IRON_INGOT, 1))), "minecraft:smelting"));
        net.run(List.of(item(Items.RAW_IRON, 2)), AEItemKey.of(Items.IRON_INGOT), 2, () -> {
        });
    }

    /** Two crafting steps (log → planks → sticks) both run in a Molecular Assembler behind one bus. */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void molecularAssemblerChain(GameTestHelper h) {
        Net net = Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("minecraft:crafting");
        h.setBlock(4, 1, 1, AEBlocks.MOLECULAR_ASSEMBLER.block());
        net.cable(new BlockPos(3, 1, 1)); // powers the assembler (touches cortex and assembler)

        ItemStack[] planksGrid = grid9();
        planksGrid[0] = new ItemStack(Items.OAK_LOG);
        ItemStack[] stickGrid = grid9();
        stickGrid[0] = new ItemStack(Items.OAK_PLANKS);
        stickGrid[3] = new ItemStack(Items.OAK_PLANKS);
        net.load(
                entry(crafting(h, "oak_planks", planksGrid, new ItemStack(Items.OAK_PLANKS, 4)), "minecraft:crafting"),
                entry(crafting(h, "stick", stickGrid, new ItemStack(Items.STICK, 4)), "minecraft:crafting"));
        net.run(List.of(item(Items.OAK_LOG, 1)), AEItemKey.of(Items.STICK), 4, () -> {
        });
    }

    /** Item + fluid in, item + fluid out (test mixer). */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void fluidsInAndOut(GameTestHelper h) {
        Net net = Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("aenpu_test:mix");
        h.setBlock(4, 1, 1, TestMixer.BLOCK);

        net.load(entry(processing(
                List.of(item(Items.COBBLESTONE, 1), fluid(1000)),
                List.of(item(Items.STONE, 1), new GenericStack(AEFluidKey.of(Fluids.LAVA), 250))), "aenpu_test:mix"));
        net.run(List.of(item(Items.COBBLESTONE, 2), fluid(2000)), AEItemKey.of(Items.STONE), 2, () -> {
            long lava = net.stored(AEFluidKey.of(Fluids.LAVA));
            if (lava < 500) {
                throw new GameTestAssertException("lava returned: " + lava + " / 500 mB");
            }
        });
    }

    /**
     * A pattern lists an output the machine never makes (like a chance output that did not roll).
     * Documents whether the AE2 CPU still finishes the job.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void missingSecondaryOutput(GameTestHelper h) {
        Net net = Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("aenpu_test:mix");
        h.setBlock(4, 1, 1, TestMixer.BLOCK);

        net.load(entry(processing(
                List.of(item(Items.COBBLESTONE, 1), fluid(1000)),
                List.of(item(Items.STONE, 1), new GenericStack(AEFluidKey.of(Fluids.LAVA), 250), item(Items.DIAMOND, 1))),
                "aenpu_test:mix"));
        int[] settle = {0};
        net.run(List.of(item(Items.COBBLESTONE, 1), fluid(1000)), AEItemKey.of(Items.STONE), 1, () -> {
            if (++settle[0] < 40) {
                throw new GameTestAssertException("waiting 40 ticks after the stone arrived");
            }
            boolean busy = net.grid().getCraftingService().getCpus().stream().anyMatch(ICraftingCPU::isBusy);
            AeNpu.LOG.info("[spike] missing secondary output -> CPU still busy after main output: {}", busy);
            if (busy) {
                throw new GameTestAssertException("CPU stays busy waiting for the never-produced diamond");
            }
        });
    }

    /**
     * Same as above, but the step with the never-produced output is an intermediate: its stone is
     * crafted on into a stone button in a Molecular Assembler behind a second bus.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void missingSecondaryOutputInIntermediateStep(GameTestHelper h) {
        Net net = Net.build(h);
        SynapseBusPart mixBus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        mixBus.addRecipeType("aenpu_test:mix");
        h.setBlock(4, 1, 1, TestMixer.BLOCK);
        SynapseBusPart craftBus = net.cableWithBus(new BlockPos(5, 1, 0), Direction.SOUTH);
        craftBus.addRecipeType("minecraft:crafting");
        h.setBlock(5, 1, 1, AEBlocks.MOLECULAR_ASSEMBLER.block());
        net.cable(new BlockPos(5, 2, 0));
        net.cable(new BlockPos(5, 2, 1)); // powers the assembler from above

        ItemStack[] buttonGrid = grid9();
        buttonGrid[0] = new ItemStack(Items.STONE);
        net.load(
                entry(processing(
                        List.of(item(Items.COBBLESTONE, 1), fluid(1000)),
                        List.of(item(Items.STONE, 1), new GenericStack(AEFluidKey.of(Fluids.LAVA), 250), item(Items.DIAMOND, 1))),
                        "aenpu_test:mix"),
                entry(crafting(h, "stone_button", buttonGrid, new ItemStack(Items.STONE_BUTTON)), "minecraft:crafting"));
        int[] settle = {0};
        net.run(List.of(item(Items.COBBLESTONE, 1), fluid(1000)), AEItemKey.of(Items.STONE_BUTTON), 1, () -> {
            if (++settle[0] < 40) {
                throw new GameTestAssertException("waiting 40 ticks after the button arrived");
            }
            boolean busy = net.grid().getCraftingService().getCpus().stream().anyMatch(ICraftingCPU::isBusy);
            AeNpu.LOG.info("[spike] missing secondary output in intermediate step -> CPU busy: {}, bus still expects diamond: {}",
                    busy, mixBus.pendingAmount(AEItemKey.of(Items.DIAMOND)));
            if (busy) {
                throw new GameTestAssertException("CPU stays busy waiting for the never-produced diamond");
            }
        });
    }

    // ---- network helper ----------------------------------------------------------------------

    static final class Net {
        final GameTestHelper h;
        NeuralCortexBlockEntity cortex;
        private Future<ICraftingPlan> plan;
        private boolean seeded;
        private boolean submitted;
        String lastSubmit = "calculating";

        private Net(GameTestHelper h) {
            this.h = h;
        }

        static Net build(GameTestHelper h) {
            Net net = new Net(h);
            h.setBlock(0, 1, 0, AEBlocks.CREATIVE_ENERGY_CELL.block());
            h.setBlock(1, 1, 0, AEBlocks.CRAFTING_STORAGE_1K.block());
            h.setBlock(2, 1, 0, AEBlocks.DRIVE.block());
            DriveBlockEntity drive = (DriveBlockEntity) h.getBlockEntity(new BlockPos(2, 1, 0));
            drive.getInternalInventory().insertItem(0, AEItems.ITEM_CELL_1K.stack(), false);
            drive.getInternalInventory().insertItem(1, AEItems.FLUID_CELL_1K.stack(), false);
            h.setBlock(3, 1, 0, NpuRegistries.NEURAL_CORTEX.get());
            net.cortex = (NeuralCortexBlockEntity) h.getBlockEntity(new BlockPos(3, 1, 0));
            return net;
        }

        void cable(BlockPos rel) {
            PartHelper.setPart(h.getLevel(), h.absolutePos(rel), null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        }

        SynapseBusPart cableWithBus(BlockPos rel, Direction side) {
            cable(rel);
            SynapseBusPart bus = PartHelper.setPart(h.getLevel(), h.absolutePos(rel), side, null, NpuRegistries.SYNAPSE_BUS.get());
            if (bus == null) {
                throw new GameTestAssertException("could not place Synapse Bus at " + rel);
            }
            return bus;
        }

        void load(NeuralPatternContents.Entry... entries) {
            cortex.setPattern(0, NeuralPatternItem.create(new NeuralPatternContents(List.of(entries))));
        }

        IGrid grid() {
            return cortex.getMainNode().getGrid();
        }

        long stored(AEKey key) {
            IGrid g = grid();
            return g == null ? 0 : g.getStorageService().getCachedInventory().get(key);
        }

        /** Starts a crafting calculation; {@link #submitWhenReady()} submits it once done. */
        static void request(Net net, AEKey target, long amount) {
            net.plan = net.grid().getCraftingService().beginCraftingCalculation(net.h.getLevel(), new ICraftingSimulationRequester() {
                @Override
                public IActionSource getActionSource() {
                    return SRC;
                }

                @Override
                public appeng.api.networking.IGridNode getGridNode() {
                    return net.cortex.getMainNode().getNode();
                }
            }, target, amount, CalculationStrategy.REPORT_MISSING_ITEMS);
        }

        /** True once the requested job runs. */
        boolean submitWhenReady() {
            if (submitted) {
                return true;
            }
            if (plan == null || !plan.isDone()) {
                return false;
            }
            try {
                ICraftingPlan p = plan.get();
                if (!p.missingItems().isEmpty()) {
                    throw new GameTestAssertException("job misses items");
                }
                var r = grid().getCraftingService().submitJob(p, null, null, false, SRC);
                lastSubmit = r.errorCode() + " " + r.errorDetail();
                submitted = r.successful();
            } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
                throw new GameTestAssertException("calculation failed: " + e);
            }
            return submitted;
        }

        /**
         * Waits for the grid, seeds the inputs, requests {@code amount} × {@code target} and succeeds once
         * it is in storage and {@code extraCheck} passes.
         */
        void run(List<GenericStack> seed, AEKey target, long amount, Runnable extraCheck) {
            h.succeedWhen(() -> {
                IGrid g = grid();
                if (g == null || !cortex.getMainNode().isActive()) {
                    throw new GameTestAssertException("grid not ready");
                }
                if (!g.getCraftingService().isCraftable(target)) {
                    throw new GameTestAssertException("cortex patterns not registered yet");
                }
                if (!seeded) {
                    for (GenericStack s : seed) {
                        long in = g.getStorageService().getInventory().insert(s.what(), s.amount(),
                                appeng.api.config.Actionable.MODULATE, SRC);
                        if (in != s.amount()) {
                            throw new GameTestAssertException("could not seed " + s);
                        }
                    }
                    seeded = true;
                }
                if (plan == null) {
                    plan = g.getCraftingService().beginCraftingCalculation(h.getLevel(), new ICraftingSimulationRequester() {
                        @Override
                        public IActionSource getActionSource() {
                            return SRC;
                        }

                        @Override
                        public appeng.api.networking.IGridNode getGridNode() {
                            return cortex.getMainNode().getNode();
                        }
                    }, target, amount,
                            CalculationStrategy.REPORT_MISSING_ITEMS);
                    throw new GameTestAssertException("calculating");
                }
                if (!submitted) {
                    if (!plan.isDone()) {
                        throw new GameTestAssertException("calculating");
                    }
                    ICraftingPlan p;
                    try {
                        p = plan.get();
                    } catch (Exception e) {
                        throw new GameTestAssertException("calculation failed: " + e);
                    }
                    if (!p.missingItems().isEmpty()) {
                        // storage cache updates one tick after seeding: calculate again
                        plan = null;
                        StringBuilder sb = new StringBuilder();
                        p.missingItems().forEach(e -> sb.append(e.getKey()).append('×').append(e.getLongValue()).append(' '));
                        StringBuilder used = new StringBuilder();
                        p.usedItems().forEach(e -> used.append(e.getKey()).append('×').append(e.getLongValue()).append(' '));
                        AeNpu.LOG.info("[spike] plan misses {} | used {} | patterns {} | stored target {} | craftable {}",
                                sb, used, p.patternTimes().size(), stored(target),
                                g.getCraftingService().getCraftingFor(target).size());
                        throw new GameTestAssertException("plan misses " + sb);
                    }
                    ICraftingSubmitResult r = g.getCraftingService().submitJob(p, null, null, false, SRC);
                    if (!r.successful()) {
                        throw new GameTestAssertException("submit failed: " + r.errorCode() + " " + r.errorDetail());
                    }
                    submitted = true;
                }
                long have = stored(target);
                if (have < amount) {
                    throw new GameTestAssertException("job running: " + have + "/" + amount + " " + target);
                }
                extraCheck.run();
            });
        }
    }

    // ---- pattern helpers ---------------------------------------------------------------------

    static GenericStack item(net.minecraft.world.item.Item item, long n) {
        return new GenericStack(AEItemKey.of(item), n);
    }

    static GenericStack fluid(long mb) {
        return new GenericStack(AEFluidKey.of(Fluids.WATER), mb);
    }

    static ItemStack processing(List<GenericStack> in, List<GenericStack> out) {
        return PatternDetailsHelper.encodeProcessingPattern(new ArrayList<>(in), new ArrayList<>(out));
    }

    static ItemStack[] grid9() {
        ItemStack[] g = new ItemStack[9];
        java.util.Arrays.fill(g, ItemStack.EMPTY);
        return g;
    }

    @SuppressWarnings("unchecked")
    static ItemStack crafting(GameTestHelper h, String recipe, ItemStack[] grid, ItemStack out) {
        ServerLevel level = h.getLevel();
        RecipeHolder<CraftingRecipe> holder = (RecipeHolder<CraftingRecipe>) level.getRecipeManager()
                .byKey(ResourceLocation.withDefaultNamespace(recipe))
                .orElseThrow(() -> new GameTestAssertException("missing recipe " + recipe));
        return PatternDetailsHelper.encodeCraftingPattern(holder, grid, out, false, false);
    }

    static NeuralPatternContents.Entry entry(ItemStack pattern, String type) {
        return new NeuralPatternContents.Entry(pattern, type);
    }
}
