package com.ensar.aenpu.net;

import com.ensar.aenpu.AeNpu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Server → client: the Neural Pattern in the Encoding Terminal's edit slot (empty if none). */
public record EditSlotPayload(ItemStack stack) implements CustomPacketPayload {
    public static final Type<EditSlotPayload> TYPE = new Type<>(AeNpu.id("edit_slot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EditSlotPayload> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, EditSlotPayload::stack, EditSlotPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
