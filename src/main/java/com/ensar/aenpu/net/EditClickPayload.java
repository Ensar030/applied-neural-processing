package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → server: click on the edit slot. A Neural Pattern on the cursor goes in (swap); otherwise the pattern
 * comes out onto the cursor, or into the inventory with {@code toInventory} (shift-click).
 */
public record EditClickPayload(boolean toInventory) implements CustomPacketPayload {
    public static final Type<EditClickPayload> TYPE = new Type<>(AeNpu.id("edit_click"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EditClickPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, EditClickPayload::toInventory, EditClickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
