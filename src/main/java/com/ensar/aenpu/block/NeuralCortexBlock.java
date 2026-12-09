package com.ensar.aenpu.block;

import com.ensar.aenpu.blockentity.NeuralCortexBlockEntity;
import com.mojang.serialization.MapCodec;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.ensar.aenpu.registry.NpuRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class NeuralCortexBlock extends BaseEntityBlock {
    public static final MapCodec<NeuralCortexBlock> CODEC = simpleCodec(NeuralCortexBlock::new);

    public NeuralCortexBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof NeuralCortexBlockEntity be) {
            if (!level.isClientSide) {
                MenuOpener.open(NpuRegistries.CORTEX_MENU.get(), player, MenuLocators.forBlockEntity(be));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /** the Neural Patterns drop when the block is broken */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof NeuralCortexBlockEntity be) {
            for (int i = 0; i < NeuralCortexBlockEntity.SLOTS; i++) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.getPattern(i));
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NeuralCortexBlockEntity(pos, state);
    }
}
