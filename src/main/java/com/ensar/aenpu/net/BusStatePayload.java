package com.ensar.aenpu.net;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.AeNpu;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → client: everything the Synapse Bus screen shows. {@code entries} lists every sub-pattern on the grid's
 * Neural Cortexes; the client refers to them by index in {@link BusActionPayload}.
 */
public record BusStatePayload(Component machine, BlockPos machinePos, boolean blocking, int insertFace,
        int extractFace, List<Amount> waiting, List<String> subscribed, List<Entry> entries, int cortexes)
        implements CustomPacketPayload {
    /** more than one Neural Cortex on the network: the bus is stopped */
    public boolean cortexConflict() {
        return cortexes > 1;
    }

    public static final int MAX_ENTRIES = 4096, MAX_WAITING = 16;
    public static final Type<BusStatePayload> TYPE = new Type<>(AeNpu.id("bus_state"));

    public record Amount(AEKey key, long amount) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Amount> STREAM_CODEC = StreamCodec.composite(
                AEKey.STREAM_CODEC, Amount::key, ByteBufCodecs.VAR_LONG, Amount::amount, Amount::new);
    }

    /** One sub-pattern of a cortex: primary output, recipe type, and whether this bus takes it. */
    public record Entry(BlockPos cortex, AEKey output, long amount, String type, boolean selected) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Entry::cortex,
                AEKey.STREAM_CODEC, Entry::output,
                ByteBufCodecs.VAR_LONG, Entry::amount,
                ByteBufCodecs.STRING_UTF8, Entry::type,
                ByteBufCodecs.BOOL, Entry::selected,
                Entry::new);
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Amount>> WAITING =
            Amount.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_WAITING));
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> TYPES =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256));
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Entry>> ENTRIES =
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES));

    public static final StreamCodec<RegistryFriendlyByteBuf, BusStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ComponentSerialization.STREAM_CODEC.encode(buf, p.machine);
                BlockPos.STREAM_CODEC.encode(buf, p.machinePos);
                buf.writeBoolean(p.blocking);
                buf.writeByte(p.insertFace);
                buf.writeByte(p.extractFace);
                WAITING.encode(buf, p.waiting);
                TYPES.encode(buf, p.subscribed);
                ENTRIES.encode(buf, p.entries);
                buf.writeVarInt(p.cortexes);
            },
            buf -> new BusStatePayload(ComponentSerialization.STREAM_CODEC.decode(buf), BlockPos.STREAM_CODEC.decode(buf),
                    buf.readBoolean(), buf.readByte(), buf.readByte(), WAITING.decode(buf), TYPES.decode(buf),
                    ENTRIES.decode(buf), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
