package com.ensar.aenpu.gametest;

import appeng.api.inventories.InternalInventory;
import appeng.blockentity.misc.ChargerBlockEntity;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.registry.NpuRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M2: the NPU chain works with the real AE2 machines (water transform, charger, inscriber). */
@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeGameTests {
    private RecipeGameTests() {
    }

    @GameTest(template = "empty")
    public static void allRecipesLoaded(GameTestHelper h) {
        var rm = h.getLevel().getRecipeManager();
        for (String id : new String[] {"transform/neural_crystal", "charger/charged_neural_crystal",
                "inscriber/neural_processor_press", "inscriber/neural_processor_press_copy",
                "inscriber/printed_neural_circuit", "inscriber/neural_processor",
                "crafting/blank_neural_pattern", "crafting/neural_cortex", "crafting/synapse_bus"}) {
            h.assertTrue(rm.byKey(AeNpu.id(id)).isPresent(), "recipe missing: " + id);
        }
        // only with AdvancedAE installed
        boolean aae = ModList.get().isLoaded("advanced_ae");
        h.assertTrue(rm.byKey(AeNpu.id("reaction/charged_neural_crystal")).isPresent() == aae,
                "reaction chamber recipe must exist exactly when AdvancedAE is loaded");
        h.succeed();
    }

    /** Amethyst + fluix + sky stone dust thrown into water become two Neural Crystals. */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void neuralCrystalFromWater(GameTestHelper h) {
        h.setBlock(1, 1, 1, Blocks.WATER);
        drop(h, Items.AMETHYST_SHARD);
        drop(h, AEItems.FLUIX_CRYSTAL.asItem());
        drop(h, AEItems.SKY_DUST.asItem());
        h.succeedWhen(() -> {
            int n = countItems(h, NpuRegistries.NEURAL_CRYSTAL.get());
            if (n != 2) {
                throw new GameTestAssertException("neural crystals in world: " + n);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void chargerChargesNeuralCrystal(GameTestHelper h) {
        h.setBlock(0, 1, 0, AEBlocks.CREATIVE_ENERGY_CELL.block());
        h.setBlock(1, 1, 0, AEBlocks.CHARGER.block());
        ChargerBlockEntity charger = (ChargerBlockEntity) h.getBlockEntity(new BlockPos(1, 1, 0));
        ItemStack rest = charger.getInternalInventory().insertItem(0, new ItemStack(NpuRegistries.NEURAL_CRYSTAL.get()), false);
        h.assertTrue(rest.isEmpty(), "charger refused the neural crystal");
        h.succeedWhen(() -> {
            ItemStack s = charger.getInternalInventory().getStackInSlot(0);
            if (!s.is(NpuRegistries.CHARGED_NEURAL_CRYSTAL.get())) {
                throw new GameTestAssertException("charger holds " + s);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void inscriberMakesPress(GameTestHelper h) {
        inscribe(h, AEItems.CALCULATION_PROCESSOR_PRESS.asItem(), NpuRegistries.CHARGED_NEURAL_CRYSTAL.get(),
                AEItems.ENGINEERING_PROCESSOR_PRESS.asItem(), NpuRegistries.NEURAL_PROCESSOR_PRESS.get());
    }

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void inscriberMakesCircuit(GameTestHelper h) {
        inscribe(h, NpuRegistries.NEURAL_PROCESSOR_PRESS.get(), NpuRegistries.CHARGED_NEURAL_CRYSTAL.get(),
                null, NpuRegistries.PRINTED_NEURAL_CIRCUIT.get());
    }

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void inscriberMakesNeuralProcessor(GameTestHelper h) {
        inscribe(h, NpuRegistries.PRINTED_NEURAL_CIRCUIT.get(), Items.REDSTONE,
                AEItems.SILICON_PRINT.asItem(), NpuRegistries.NEURAL_PROCESSOR.get());
    }

    // ---- helpers ---------------------------------------------------------------------------

    /** Inscriber inventory: 0 top, 1 bottom, 2 middle, 3 output. */
    private static void inscribe(GameTestHelper h, Item top, Item middle, Item bottom, Item expected) {
        h.setBlock(0, 1, 0, AEBlocks.CREATIVE_ENERGY_CELL.block());
        h.setBlock(1, 1, 0, AEBlocks.INSCRIBER.block());
        InscriberBlockEntity inscriber = (InscriberBlockEntity) h.getBlockEntity(new BlockPos(1, 1, 0));
        InternalInventory inv = inscriber.getInternalInventory();
        put(h, inv, 0, top);
        put(h, inv, 2, middle);
        if (bottom != null) {
            put(h, inv, 1, bottom);
        }
        h.succeedWhen(() -> {
            ItemStack out = inv.getStackInSlot(3);
            if (!out.is(expected)) {
                throw new GameTestAssertException("inscriber output " + out + ", slots: top=" + inv.getStackInSlot(0)
                        + " bottom=" + inv.getStackInSlot(1) + " middle=" + inv.getStackInSlot(2));
            }
        });
    }

    private static void put(GameTestHelper h, InternalInventory inv, int slot, Item item) {
        ItemStack rest = inv.insertItem(slot, new ItemStack(item), false);
        h.assertTrue(rest.isEmpty(), "inscriber slot " + slot + " refused " + item);
    }

    private static void drop(GameTestHelper h, Item item) {
        Vec3 p = Vec3.atCenterOf(h.absolutePos(new BlockPos(1, 1, 1)));
        ItemEntity e = new ItemEntity(h.getLevel(), p.x, p.y, p.z, new ItemStack(item));
        e.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(e);
    }

    private static int countItems(GameTestHelper h, Item item) {
        AABB box = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(4);
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(item))
                .stream().mapToInt(e -> e.getItem().getCount()).sum();
    }
}
