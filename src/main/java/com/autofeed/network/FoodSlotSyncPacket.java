package com.autofeed.network;

import com.autofeed.AutoFeed;
import com.autofeed.capability.FoodSlotAttachment;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record FoodSlotSyncPacket(ItemStack stack) implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(AutoFeed.MODID, "food_slot_sync");
    public static final Type<FoodSlotSyncPacket> TYPE = new Type<>(ID);

    // OPTIONAL_STREAM_CODEC allows empty ItemStack payloads
    public static final StreamCodec<RegistryFriendlyByteBuf, FoodSlotSyncPacket> CODEC =
            StreamCodec.composite(
                    ItemStack.OPTIONAL_STREAM_CODEC, FoodSlotSyncPacket::stack,
                    FoodSlotSyncPacket::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FoodSlotSyncPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Player player = ctx.player();
            if (player == null) return;
            FoodSlotAttachment foodSlot = player.getData(FoodSlotAttachment.TYPE);
            foodSlot.setStackInSlot(0, packet.stack().copy());
        });
    }
}
