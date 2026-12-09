package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → server: a click in the Synapse Bus screen. {@code index} points into the last
 * {@link BusStatePayload#entries()} the client got; {@code value} is the new state or the cycle direction.
 */
public record BusActionPayload(Action action, int index, int value) implements CustomPacketPayload {
    public enum Action {
        /** select / deselect one sub-pattern */
        SELECT,
        /** select / deselect every sub-pattern of the entry's cortex and recipe type */
        SELECT_GROUP,
        /** subscribe to the entry's recipe type: new patterns of that type are taken automatically */
        SUBSCRIBE,
        BLOCKING,
        /** value = +1 / -1 */
        INSERT_FACE,
        EXTRACT_FACE,
        CLEAR_PENDING
    }

    public static final Type<BusActionPayload> TYPE = new Type<>(AeNpu.id("bus_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BusActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.floorMod(i, Action.values().length)], Action::ordinal),
            BusActionPayload::action,
            ByteBufCodecs.VAR_INT, BusActionPayload::index,
            ByteBufCodecs.VAR_INT, BusActionPayload::value,
            BusActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
