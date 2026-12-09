package com.ensar.aenpu.gametest;

import com.ensar.aenpu.AeNpu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.RegisterEvent;
import com.mojang.serialization.MapCodec;

/**
 * Test-only machine (gametest source set, never shipped): 1 cobblestone + 1000 mB water
 * → 1 stone + 250 mB lava after 10 ticks. Not sided, so it checks item + fluid in and out.
 */
@EventBusSubscriber(modid = AeNpu.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class TestMixer {
    public static Block BLOCK;
    public static BlockEntityType<MixerBE> TYPE;

    private TestMixer() {
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, h -> {
            BLOCK = new MixerBlock(BlockBehaviour.Properties.of());
            h.register(AeNpu.id("test_mixer"), BLOCK);
        });
        event.register(Registries.BLOCK_ENTITY_TYPE, h -> {
            TYPE = BlockEntityType.Builder.of(MixerBE::new, BLOCK).build(null);
            h.register(AeNpu.id("test_mixer"), TYPE);
        });
    }

    @SubscribeEvent
    public static void caps(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TYPE, (be, side) -> be.items);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TYPE, (be, side) -> be.fluids);
    }

    static final class MixerBlock extends BaseEntityBlock {
        MixerBlock(Properties p) {
            super(p);
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return simpleCodec(MixerBlock::new);
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MixerBE(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide || type != TYPE ? null : (l, p, s, be) -> ((MixerBE) be).tick();
        }
    }

    public static final class MixerBE extends BlockEntity {
        /** slot 0 input, slot 1 output */
        final ItemStackHandler inv = new ItemStackHandler(2);
        final FluidTank in = new FluidTank(4000, fs -> fs.is(Fluids.WATER));
        final FluidTank out = new FluidTank(4000);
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

        final IFluidHandler fluids = new IFluidHandler() {
            public int getTanks() {
                return 2;
            }

            public FluidStack getFluidInTank(int t) {
                return t == 0 ? in.getFluid() : out.getFluid();
            }

            public int getTankCapacity(int t) {
                return 4000;
            }

            public boolean isFluidValid(int t, FluidStack s) {
                return t == 0 && s.is(Fluids.WATER);
            }

            public int fill(FluidStack s, FluidAction a) {
                return in.fill(s, a);
            }

            public FluidStack drain(FluidStack s, FluidAction a) {
                return out.drain(s, a);
            }

            public FluidStack drain(int max, FluidAction a) {
                return out.drain(max, a);
            }
        };

        MixerBE(BlockPos pos, BlockState state) {
            super(TYPE, pos, state);
        }

        void tick() {
            boolean ready = inv.getStackInSlot(0).getCount() >= 1 && in.getFluidAmount() >= 1000
                    && inv.getStackInSlot(1).getCount() < 64 && out.getSpace() >= 250;
            if (!ready) {
                progress = 0;
                return;
            }
            if (++progress < 10) {
                return;
            }
            progress = 0;
            inv.extractItem(0, 1, false);
            in.drain(1000, IFluidHandler.FluidAction.EXECUTE);
            inv.insertItem(1, new ItemStack(Items.STONE), false);
            out.fill(new FluidStack(Fluids.LAVA, 250), IFluidHandler.FluidAction.EXECUTE);
        }
    }
}
