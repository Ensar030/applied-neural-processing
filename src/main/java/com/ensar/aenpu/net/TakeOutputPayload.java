package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: take the top pattern of the output stack, onto the cursor or (shift) into the inventory. */
public record TakeOutputPayload(boolean toInventory) implements CustomPacketPayload {
    public static final Type<TakeOutputPayload> TYPE = new Type<>(AeNpu.id("take_output"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TakeOutputPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TakeOutputPayload::toInventory,
            TakeOutputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
