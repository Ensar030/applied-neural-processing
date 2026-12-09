package com.ensar.aenpu.net;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.AeNpu;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: every sub-pattern of the open Neural Cortex and the Synapse Buses that serve it. */
public record CortexStatusPayload(List<Row> rows) implements CustomPacketPayload {
    public static final int MAX_ROWS = 9 * 64;
    public static final Type<CortexStatusPayload> TYPE = new Type<>(AeNpu.id("cortex_status"));

    /** One bus serving a sub-pattern; {@code busy} = it is still waiting for this pattern's output. */
    public record BusRef(BlockPos pos, Direction side, boolean busy) {
        public static final StreamCodec<RegistryFriendlyByteBuf, BusRef> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, BusRef::pos,
                Direction.STREAM_CODEC, BusRef::side,
                ByteBufCodecs.BOOL, BusRef::busy,
                BusRef::new);
    }

    /** One sub-pattern: its primary output, the recipe type and the buses assigned to it. */
    public record Row(AEKey output, long amount, String type, List<BusRef> buses) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
                AEKey.STREAM_CODEC, Row::output,
                ByteBufCodecs.VAR_LONG, Row::amount,
                ByteBufCodecs.STRING_UTF8, Row::type,
                BusRef.STREAM_CODEC.apply(ByteBufCodecs.list(64)), Row::buses,
                Row::new);

        public boolean ready() {
            return buses.stream().anyMatch(b -> !b.busy());
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, CortexStatusPayload> STREAM_CODEC = StreamCodec.composite(
            Row.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ROWS)), CortexStatusPayload::rows,
            CortexStatusPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
