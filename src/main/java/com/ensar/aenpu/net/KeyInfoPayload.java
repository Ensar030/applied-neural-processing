package com.ensar.aenpu.net;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.terminal.NeuralPlanningMenu;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: stock and "has pattern" per key, blank patterns in the network, network online. */
public record KeyInfoPayload(List<Entry> entries, long blanks, boolean online) implements CustomPacketPayload {
    public static final Type<KeyInfoPayload> TYPE = new Type<>(AeNpu.id("key_info"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KeyInfoPayload> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(NeuralPlanningMenu.MAX_QUERY)), KeyInfoPayload::entries,
            ByteBufCodecs.VAR_LONG, KeyInfoPayload::blanks,
            ByteBufCodecs.BOOL, KeyInfoPayload::online,
            KeyInfoPayload::new);

    public record Entry(AEKey key, long stock, boolean craftable) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                AEKey.STREAM_CODEC, Entry::key,
                ByteBufCodecs.VAR_LONG, Entry::stock,
                ByteBufCodecs.BOOL, Entry::craftable,
                Entry::new);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
