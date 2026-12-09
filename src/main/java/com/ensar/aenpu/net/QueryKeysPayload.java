package com.ensar.aenpu.net;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.terminal.NeuralPlanningMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: tell me stock and pattern state of these keys. */
public record QueryKeysPayload(List<AEKey> keys) implements CustomPacketPayload {
    public static final Type<QueryKeysPayload> TYPE = new Type<>(AeNpu.id("query_keys"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QueryKeysPayload> STREAM_CODEC = StreamCodec.composite(
            AEKey.STREAM_CODEC.apply(ByteBufCodecs.list(NeuralPlanningMenu.MAX_QUERY)), QueryKeysPayload::keys,
            QueryKeysPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
