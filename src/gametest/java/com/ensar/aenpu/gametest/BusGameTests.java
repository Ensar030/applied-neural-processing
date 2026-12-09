package com.ensar.aenpu.gametest;

import static com.ensar.aenpu.gametest.SpikeGameTests.entry;
import static com.ensar.aenpu.gametest.SpikeGameTests.fluid;
import static com.ensar.aenpu.gametest.SpikeGameTests.item;
import static com.ensar.aenpu.gametest.SpikeGameTests.processing;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.part.SynapseBusPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M5: Synapse Bus behaviour with several machines, blocking mode and outputs that never come. */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BusGameTests {
    private static final String MIX = "aenpu_test:mix";

    private BusGameTests() {
    }

    private static SynapseBusPart mixerWithBus(SpikeGameTests.Net net, GameTestHelper h, int x) {
        SynapseBusPart bus = net.cableWithBus(new BlockPos(x, 1, 0), Direction.SOUTH);
        bus.addRecipeType(MIX);
        h.setBlock(x, 1, 1, TestMixer.BLOCK);
        return bus;
    }

    private static GenericStack lava(long mb) {
        return new GenericStack(AEFluidKey.of(Fluids.LAVA), mb);
    }

    private static void parallel(GameTestHelper h, boolean blocking) {
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart a = mixerWithBus(net, h, 4);
        SynapseBusPart b = mixerWithBus(net, h, 5);
        a.setBlocking(blocking);
        b.setBlocking(blocking);
        net.load(entry(processing(List.of(item(Items.COBBLESTONE, 1), fluid(1000)),
                List.of(item(Items.STONE, 1), lava(250))), MIX));
        net.run(List.of(item(Items.COBBLESTONE, 6), fluid(6000)), AEItemKey.of(Items.STONE), 6, () -> {
            if (a.pushCount() == 0 || b.pushCount() == 0) {
                throw new GameTestAssertException("both machines must work: " + a.pushCount() + " / " + b.pushCount());
            }
            if (a.pushCount() + b.pushCount() != 6) {
                throw new GameTestAssertException("6 pushes expected: " + a.pushCount() + " + " + b.pushCount());
            }
        });
    }

    /** Two identical machines behind two buses: the Cortex hands out the steps round robin. */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void parallelMachinesShareWork(GameTestHelper h) {
        parallel(h, false);
    }

    /** Same with blocking mode: each machine gets one step at a time, the job still finishes. */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void parallelMachinesBlocking(GameTestHelper h) {
        parallel(h, true);
    }

    /**
     * A pattern lists a byproduct the machine never makes. After the job the bus still expects it, but in
     * blocking mode it must take new work (no job requests the byproduct) and the entry expires later.
     */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void strayByproductDoesNotBlock(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = mixerWithBus(net, h, 4);
        bus.setBlocking(true);
        net.load(entry(processing(List.of(item(Items.COBBLESTONE, 1), fluid(1000)),
                List.of(item(Items.STONE, 1), lava(250), item(Items.DIAMOND, 1))), MIX));
        AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
        // two crafts on one blocking machine: the second push only happens if the missing diamond does not block
        net.run(List.of(item(Items.COBBLESTONE, 2), fluid(2000)), AEItemKey.of(Items.STONE), 2, () -> {
            if (bus.pushCount() != 2) {
                throw new GameTestAssertException("2 pushes expected, got " + bus.pushCount());
            }
            if (bus.pendingAmount(diamond) != 2) {
                throw new GameTestAssertException("bus should still expect 2 diamonds: " + bus.pendingAmount(diamond));
            }
            if (!bus.canAcceptWork()) {
                throw new GameTestAssertException("stray byproduct must not block");
            }
            if (bus.expireStaleAfter(SynapseBusPart.PENDING_EXPIRY_TICKS - 100)) {
                throw new GameTestAssertException("expired too early");
            }
            if (!bus.expireStaleAfter(SynapseBusPart.PENDING_EXPIRY_TICKS) || bus.pendingAmount(diamond) != 0) {
                throw new GameTestAssertException("diamond should expire: " + bus.pendingAmount(diamond));
            }
        });
    }

    /** Gas in, gas out (Applied Mekanistics key type): 1 cobblestone + 200 mB hydrogen -> 1 stone + 100 mB oxygen. */
    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void gasesInAndOut(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        var drive = (appeng.blockentity.storage.DriveBlockEntity) h.getBlockEntity(new BlockPos(2, 1, 0));
        var cell = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("appmek", "chemical_storage_cell_1k"));
        drive.getInternalInventory().insertItem(2, new ItemStack(cell), false);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("aenpu_test:gas");
        h.setBlock(4, 1, 1, TestGasser.BLOCK);

        var hydrogen = me.ramidzkh.mekae2.ae2.MekanismKey.of(new mekanism.api.chemical.ChemicalStack(TestGasser.chemical("hydrogen"), 1));
        var oxygen = me.ramidzkh.mekae2.ae2.MekanismKey.of(new mekanism.api.chemical.ChemicalStack(TestGasser.chemical("oxygen"), 1));
        net.load(entry(processing(List.of(item(Items.COBBLESTONE, 1), new GenericStack(hydrogen, 200)),
                List.of(item(Items.STONE, 1), new GenericStack(oxygen, 100))), "aenpu_test:gas"));
        net.run(List.of(item(Items.COBBLESTONE, 2), new GenericStack(hydrogen, 400)), AEItemKey.of(Items.STONE), 2, () -> {
            long o = net.stored(oxygen);
            if (o < 200) {
                throw new GameTestAssertException("oxygen returned: " + o + " / 200 mB");
            }
        });
    }

    /**
     * A crafting job keeps the pattern objects it planned with. After the Cortex's slots change (and the patterns are
     * decoded again) a bus that takes the step by recipe type must still get the push.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void typeSubscriptionSurvivesSlotChange(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = mixerWithBus(net, h, 4); // subscribed to MIX, no single patterns selected
        net.load(entry(processing(List.of(item(Items.COBBLESTONE, 1)), List.of(item(Items.STONE, 1))), MIX));
        h.succeedWhen(() -> {
            if (!bus.canAcceptWork()) {
                throw new GameTestAssertException("bus not ready yet");
            }
            var planned = net.cortex.getAvailablePatterns().get(0);
            // another Neural Pattern goes into slot 2: everything is decoded again
            net.cortex.setPattern(1, com.ensar.aenpu.item.NeuralPatternItem.create(
                    new com.ensar.aenpu.pattern.NeuralPatternContents(List.of(entry(processing(
                            List.of(item(Items.SAND, 1)), List.of(item(Items.GLASS, 1))), MIX)))));
            if (net.cortex.getAvailablePatterns().get(0) == planned) {
                throw new GameTestAssertException("test needs freshly decoded patterns");
            }
            var in = new appeng.api.stacks.KeyCounter();
            in.add(AEItemKey.of(Items.COBBLESTONE), 1);
            if (!net.cortex.pushPattern(planned, new appeng.api.stacks.KeyCounter[] { in })) {
                throw new GameTestAssertException("push with the planned pattern object was refused");
            }
        });
    }

    /** Capacity cards raise the pushes per tick: 1, 8, 64. */
    @GameTest(template = "empty")
    public static void capacityCardsRaisePushLimit(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = mixerWithBus(net, h, 4);
        if (bus.pushesPerTick() != 1) {
            throw new GameTestAssertException("base limit: " + bus.pushesPerTick());
        }
        bus.getUpgrades().addItems(appeng.core.definitions.AEItems.CAPACITY_CARD.stack());
        if (bus.pushesPerTick() != 8) {
            throw new GameTestAssertException("one card: " + bus.pushesPerTick());
        }
        bus.getUpgrades().addItems(appeng.core.definitions.AEItems.CAPACITY_CARD.stack());
        bus.getUpgrades().addItems(appeng.core.definitions.AEItems.CAPACITY_CARD.stack()); // only 2 fit
        if (bus.pushesPerTick() != 64 || bus.getInstalledUpgrades(appeng.core.definitions.AEItems.CAPACITY_CARD) != 2) {
            throw new GameTestAssertException("two cards: " + bus.pushesPerTick());
        }
        h.succeed();
    }

    /** The Cortex takes only Neural Patterns; priority and patterns survive save/load. */
    @GameTest(template = "empty")
    public static void cortexInventoryAndPriority(GameTestHelper h) {
        var net = SpikeGameTests.Net.build(h);
        var cortex = net.cortex;
        var inv = cortex.getPatternInventory();
        var plain = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:blank_pattern")));
        if (inv.addItems(plain).isEmpty()) {
            throw new GameTestAssertException("plain AE2 item accepted");
        }
        var neural = com.ensar.aenpu.item.NeuralPatternItem.create(new com.ensar.aenpu.pattern.NeuralPatternContents(
                List.of(entry(processing(List.of(item(Items.COBBLESTONE, 1)), List.of(item(Items.STONE, 1))), MIX))));
        if (!inv.addItems(neural).isEmpty()) {
            throw new GameTestAssertException("neural pattern refused");
        }
        cortex.setPriority(7);
        var tag = cortex.saveWithoutMetadata(h.getLevel().registryAccess());
        var copy = new com.ensar.aenpu.blockentity.NeuralCortexBlockEntity(cortex.getBlockPos(), cortex.getBlockState());
        copy.loadWithComponents(tag, h.getLevel().registryAccess());
        if (copy.getPriority() != 7 || copy.getPatternPriority() != 7) {
            throw new GameTestAssertException("priority lost: " + copy.getPriority());
        }
        if (copy.getPattern(0).isEmpty()) {
            throw new GameTestAssertException("pattern lost");
        }
        h.succeed();
    }
}
