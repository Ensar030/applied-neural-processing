package com.ensar.aenpu.gametest;

import com.ensar.aenpu.AeNpu;
import com.mojang.serialization.MapCodec;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Test-only machine for gases (gametest source set, needs Mekanism + Applied Mekanistics in run/mods):
 * 1 cobblestone + 200 mB hydrogen → 1 stone + 100 mB oxygen after 10 ticks.
 */
@EventBusSubscriber(modid = AeNpu.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class TestGasser {
    public static Block BLOCK;
    public static BlockEntityType<GasserBE> TYPE;

    private TestGasser() {
    }

    public static Chemical chemical(String path) {
        return MekanismAPI.CHEMICAL_REGISTRY.get(ResourceLocation.fromNamespaceAndPath("mekanism", path));
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, h -> {
            BLOCK = new GasserBlock(BlockBehaviour.Properties.of());
            h.register(AeNpu.id("test_gasser"), BLOCK);
        });
        event.register(Registries.BLOCK_ENTITY_TYPE, h -> {
            TYPE = BlockEntityType.Builder.of(GasserBE::new, BLOCK).build(null);
            h.register(AeNpu.id("test_gasser"), TYPE);
        });
    }

    @SubscribeEvent
    public static void caps(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, TYPE, (be, side) -> be.items);
        event.registerBlockEntity(Capabilities.CHEMICAL.block(), TYPE, (be, side) -> be.chemicals);
    }

    static final class GasserBlock extends BaseEntityBlock {
        GasserBlock(Properties p) {
            super(p);
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return simpleCodec(GasserBlock::new);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new GasserBE(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide || type != TYPE ? null : (l, p, s, be) -> ((GasserBE) be).tick();
        }
    }

    public static final class GasserBE extends BlockEntity {
        static final long CAP = 4000;
        /** slot 0 input, slot 1 output */
        final ItemStackHandler inv = new ItemStackHandler(2);
        ChemicalStack hydrogen = ChemicalStack.EMPTY;
        ChemicalStack oxygen = ChemicalStack.EMPTY;
        int progress;

        final IItemHandler items = new IItemHandler() {
            public int getSlots() {
                return 2;
            }

            public ItemStack getStackInSlot(int s) {
                return inv.getStackInSlot(s);
            }

            public ItemStack insertItem(int s, ItemStack st, boolean sim) {
                return s == 0 && st.is(Items.COBBLESTONE) ? inv.insertItem(0, st, sim) : st;
            }

            public ItemStack extractItem(int s, int a, boolean sim) {
                return s == 1 ? inv.extractItem(1, a, sim) : ItemStack.EMPTY;
            }

            public int getSlotLimit(int s) {
                return 64;
            }

            public boolean isItemValid(int s, ItemStack st) {
                return s == 0 && st.is(Items.COBBLESTONE);
            }
        };

        /** tank 0: hydrogen in (insert only), tank 1: oxygen out (extract only) */
        final IChemicalHandler chemicals = new IChemicalHandler() {
            public int getChemicalTanks() {
                return 2;
            }

            public ChemicalStack getChemicalInTank(int t) {
                return t == 0 ? hydrogen : oxygen;
            }

            public void setChemicalInTank(int t, ChemicalStack s) {
                if (t == 0) {
                    hydrogen = s;
                } else {
                    oxygen = s;
                }
            }

            public long getChemicalTankCapacity(int t) {
                return CAP;
            }

            public boolean isValid(int t, ChemicalStack s) {
                return t == 0 && s.getChemical() == chemical("hydrogen");
            }

            public ChemicalStack insertChemical(int t, ChemicalStack s, Action a) {
                if (t != 0 || s.isEmpty() || !isValid(0, s)) {
                    return s;
                }
                long room = CAP - hydrogen.getAmount();
                long in = Math.min(room, s.getAmount());
                if (in <= 0) {
                    return s;
                }
                if (a == Action.EXECUTE) {
                    hydrogen = new ChemicalStack(s.getChemical(), hydrogen.getAmount() + in);
                }
                return in == s.getAmount() ? ChemicalStack.EMPTY : new ChemicalStack(s.getChemical(), s.getAmount() - in);
            }

            public ChemicalStack extractChemical(int t, long amount, Action a) {
                if (t != 1 || oxygen.isEmpty() || amount <= 0) {
                    return ChemicalStack.EMPTY;
                }
                long out = Math.min(amount, oxygen.getAmount());
                Chemical c = oxygen.getChemical();
                if (a == Action.EXECUTE) {
                    long left = oxygen.getAmount() - out;
                    oxygen = left == 0 ? ChemicalStack.EMPTY : new ChemicalStack(c, left);
                }
                return new ChemicalStack(c, out);
            }
        };

        GasserBE(BlockPos pos, BlockState state) {
            super(TYPE, pos, state);
        }

        void tick() {
            boolean ready = inv.getStackInSlot(0).getCount() >= 1 && hydrogen.getAmount() >= 200
                    && inv.getStackInSlot(1).getCount() < 64 && CAP - oxygen.getAmount() >= 100;
            if (!ready) {
                progress = 0;
                return;
            }
            if (++progress < 10) {
                return;
            }
            progress = 0;
            inv.extractItem(0, 1, false);
            long left = hydrogen.getAmount() - 200;
            hydrogen = left == 0 ? ChemicalStack.EMPTY : new ChemicalStack(hydrogen.getChemical(), left);
            inv.insertItem(1, new ItemStack(Items.STONE), false);
            oxygen = new ChemicalStack(chemical("oxygen"), oxygen.getAmount() + 100);
        }
    }
}
