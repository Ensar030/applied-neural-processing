package com.ensar.aenpu.gametest;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderTarget;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.part.SynapseBusPart;
import java.util.List;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Synapse Bus with Mekanism machines (sided item handlers, side config). */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekanismBusGameTests {
    private MekanismBusGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pushIntoEnrichmentChamber(GameTestHelper h) {
        var chamberBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism:enrichment_chamber"));
        var dust = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:dust_iron"));
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("mekanism:enriching");
        h.setBlock(4, 1, 1, chamberBlock);
        // like placing it by hand: the item's default side config goes into the machine
        h.getBlockEntity(new BlockPos(4, 1, 1)).applyComponentsFromItemStack(new net.minecraft.world.item.ItemStack(chamberBlock));
        var details = PatternDetailsHelper.decodePattern(SpikeGameTests.processing(
                List.of(SpikeGameTests.item(Items.IRON_ORE, 1)),
                List.of(new appeng.api.stacks.GenericStack(AEItemKey.of(dust), 2))), h.getLevel());
        boolean[] pushed = {false};
        h.succeedWhen(() -> {
            if (!bus.isActive()) {
                throw new GameTestAssertException("bus not active");
            }
            BlockPos pos = h.absolutePos(new BlockPos(4, 1, 1));
            var be = h.getLevel().getBlockEntity(pos);
            StringBuilder faces = new StringBuilder();
            for (Direction d : Direction.values()) {
                var t = PatternProviderTarget.get(h.getLevel(), pos, be, d, IActionSource.empty());
                faces.append(d).append('=').append(t == null ? "none"
                        : t.insert(AEItemKey.of(Items.IRON_ORE), 1, Actionable.SIMULATE)).append(' ');
            }
            StringBuilder caps = new StringBuilder();
            for (Direction d : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH,
                    Direction.WEST, Direction.EAST}) {
                IItemHandler c = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, d);
                caps.append(d).append('=').append(c == null ? "null" : c.getSlots() + " slots"
                        + (c == null ? "" : " ins0=" + c.insertItem(0, new net.minecraft.world.item.ItemStack(Items.IRON_ORE), true)
                        + " ins1=" + c.insertItem(1, new net.minecraft.world.item.ItemStack(Items.IRON_ORE), true))).append(' ');
            }
            AeNpu.LOG.info("[mek] chamber {} state {} faces: {} caps: {}", be, be.getBlockState(), faces, caps);
            KeyCounter in = new KeyCounter();
            in.add(AEItemKey.of(Items.IRON_ORE), 1);
            if (!pushed[0]) {
                if (!bus.push(details, new KeyCounter[] {in})) {
                    throw new GameTestAssertException("push refused; caps " + caps);
                }
                pushed[0] = true;
            }
            IItemHandler all = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            boolean inMachine = false;
            for (int i = 0; i < all.getSlots(); i++) {
                inMachine |= all.getStackInSlot(i).is(Items.IRON_ORE);
            }
            if (!inMachine) {
                throw new GameTestAssertException("iron ore not in the chamber");
            }
        });
    }

    /** osmium + redstone infusion (chemical): the item and the chemical may go in through different faces */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pushIntoMetallurgicInfuser(GameTestHelper h) {
        var infuserBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism:metallurgic_infuser"));
        var osmium = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:ingot_osmium"));
        var circuit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:basic_control_circuit"));
        var redstone = me.ramidzkh.mekae2.ae2.MekanismKey.of(
                new mekanism.api.chemical.ChemicalStack(TestGasser.chemical("redstone"), 1));
        var net = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = net.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType(SynapseBusPart.ANY_TYPE);
        h.setBlock(4, 1, 1, infuserBlock);
        h.getBlockEntity(new BlockPos(4, 1, 1)).applyComponentsFromItemStack(new net.minecraft.world.item.ItemStack(infuserBlock));
        var details = PatternDetailsHelper.decodePattern(SpikeGameTests.processing(
                List.of(SpikeGameTests.item(osmium, 1), new appeng.api.stacks.GenericStack(redstone, 20)),
                List.of(SpikeGameTests.item(circuit, 1))), h.getLevel());
        boolean[] pushed = {false};
        h.succeedWhen(() -> {
            if (!bus.isActive()) {
                throw new GameTestAssertException("bus not active");
            }
            if (!pushed[0]) {
                KeyCounter in = new KeyCounter();
                in.add(AEItemKey.of(osmium), 1);
                in.add(redstone, 20);
                if (!bus.push(details, new KeyCounter[] {in})) {
                    throw new GameTestAssertException("push refused");
                }
                pushed[0] = true;
            }
            BlockPos pos = h.absolutePos(new BlockPos(4, 1, 1));
            IItemHandler all = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            boolean osmiumIn = false;
            for (int i = 0; i < all.getSlots(); i++) {
                osmiumIn |= all.getStackInSlot(i).is(osmium);
            }
            if (!osmiumIn) {
                throw new GameTestAssertException("osmium not in the infuser");
            }
        });
    }

    /** a cable that joins the branch of a second Cortex: the bus turns red and stops; cut it and it runs again */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void secondCortexStopsBus(GameTestHelper h) {
        var nw = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = nw.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        h.setBlock(4, 2, 0, com.ensar.aenpu.registry.NpuRegistries.NEURAL_CORTEX.get()); // on the bus's cable
        int[] stage = {0};
        h.succeedWhen(() -> {
            if (stage[0] == 0) {
                if (!bus.isActive() || !bus.hasCortexConflict() || bus.canAcceptWork()) {
                    throw new GameTestAssertException("waiting for the conflict: active " + bus.isActive());
                }
                if (!syncedRed(h, bus)) {
                    throw new GameTestAssertException("red light not synced yet");
                }
                stage[0] = 1;
                h.setBlock(4, 2, 0, net.minecraft.world.level.block.Blocks.AIR);
                throw new GameTestAssertException("second cortex removed");
            }
            if (bus.hasCortexConflict() || !bus.canAcceptWork() || bus.ownCortex() != nw.cortex) {
                throw new GameTestAssertException("bus still stopped");
            }
            if (syncedRed(h, bus)) {
                throw new GameTestAssertException("red light still synced");
            }
        });
    }

    /**
     * Cortexes in a row on one network (user drawing, 2026-12-09): each bus belongs to the Cortex it hangs behind,
     * other Cortexes of the network do not count.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void cortexesInRowEachOwnBuses(GameTestHelper h) {
        var nw = SpikeGameTests.Net.build(h); // energy, crafting storage, drive, cortex A at x=3
        SynapseBusPart busA = nw.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        h.setBlock(3, 1, 1, com.ensar.aenpu.registry.NpuRegistries.NEURAL_CORTEX.get()); // cortex B behind A
        var cortexB = (com.ensar.aenpu.blockentity.NeuralCortexBlockEntity) h.getBlockEntity(new BlockPos(3, 1, 1));
        nw.cable(new BlockPos(3, 1, 2));
        SynapseBusPart busB = nw.cableWithBus(new BlockPos(3, 1, 3), Direction.SOUTH);
        h.succeedWhen(() -> {
            if (!busA.isActive() || !busB.isActive()) {
                throw new GameTestAssertException("buses not active");
            }
            if (busA.ownCortex() != nw.cortex || busB.ownCortex() != cortexB) {
                throw new GameTestAssertException("wrong owners: A " + busA.reachableCortexes().size() + ", B "
                        + busB.reachableCortexes().size());
            }
            if (!busA.canAcceptWork() || !busB.canAcceptWork() || syncedRed(h, busA) || syncedRed(h, busB)) {
                throw new GameTestAssertException("a bus is stopped");
            }
        });
    }

    /** the whole way: crafting job → Neural Cortex → Synapse Bus → Enrichment Chamber → back into storage */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void enrichmentJobThroughCortex(GameTestHelper h) {
        var chamberBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekanism:enrichment_chamber"));
        var dust = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:dust_iron"));
        var nw = SpikeGameTests.Net.build(h);
        SynapseBusPart bus = nw.cableWithBus(new BlockPos(4, 1, 0), Direction.SOUTH);
        bus.addRecipeType("mekanism:enriching");
        h.setBlock(4, 1, 1, chamberBlock);
        h.getBlockEntity(new BlockPos(4, 1, 1)).applyComponentsFromItemStack(new net.minecraft.world.item.ItemStack(chamberBlock));
        BlockPos pos = h.absolutePos(new BlockPos(4, 1, 1));
        h.onEachTick(() -> { // power the machine from any face that takes energy
            for (Direction d : Direction.values()) {
                var e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, d);
                if (e != null && e.receiveEnergy(100_000, false) > 0) {
                    break;
                }
            }
        });
        nw.load(SpikeGameTests.entry(SpikeGameTests.processing(List.of(SpikeGameTests.item(Items.IRON_ORE, 1)),
                List.of(SpikeGameTests.item(dust, 2))), "mekanism:enriching"));
        nw.run(List.of(SpikeGameTests.item(Items.IRON_ORE, 2)), AEItemKey.of(dust), 4, () -> {
        });
    }

    /** the flag the client gets for the red status light (last byte of the part's stream data) */
    private static boolean syncedRed(GameTestHelper h, SynapseBusPart bus) {
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
                h.getLevel().registryAccess());
        bus.writeToStream(buf);
        return buf.getBoolean(buf.writerIndex() - 1);
    }
}
