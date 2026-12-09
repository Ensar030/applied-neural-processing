package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.terminal.EncodeStep;
import com.ensar.aenpu.terminal.PatternEncoder;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: encode these planned steps ({@code plan} is stored in a Neural Pattern). */
public record EncodePayload(List<EncodeStep> steps, boolean skipExisting,
        java.util.Optional<com.ensar.aenpu.pattern.PlanSpec> plan) implements CustomPacketPayload {
    public static final Type<EncodePayload> TYPE = new Type<>(AeNpu.id("encode"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EncodePayload> STREAM_CODEC = StreamCodec.composite(
            EncodeStep.STREAM_CODEC.apply(ByteBufCodecs.list(PatternEncoder.MAX_STEPS)), EncodePayload::steps,
            ByteBufCodecs.BOOL, EncodePayload::skipExisting,
            ByteBufCodecs.optional(com.ensar.aenpu.pattern.PlanSpec.STREAM_CODEC), EncodePayload::plan,
            EncodePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
