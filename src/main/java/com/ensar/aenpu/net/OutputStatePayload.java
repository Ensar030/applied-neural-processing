package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Server → client: the pattern on top of the terminal's output stack and how many are waiting in total. */
public record OutputStatePayload(ItemStack top, int count) implements CustomPacketPayload {
    public static final Type<OutputStatePayload> TYPE = new Type<>(AeNpu.id("output_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OutputStatePayload> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, OutputStatePayload::top,
            ByteBufCodecs.VAR_INT, OutputStatePayload::count,
            OutputStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
