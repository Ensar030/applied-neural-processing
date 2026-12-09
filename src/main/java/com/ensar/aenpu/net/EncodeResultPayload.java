package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: how many patterns were encoded, skipped, and what went wrong. */
public record EncodeResultPayload(int encoded, int skipped, List<Component> messages) implements CustomPacketPayload {
    public static final Type<EncodeResultPayload> TYPE = new Type<>(AeNpu.id("encode_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EncodeResultPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EncodeResultPayload::encoded,
            ByteBufCodecs.VAR_INT, EncodeResultPayload::skipped,
            ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(64)), EncodeResultPayload::messages,
            EncodeResultPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
