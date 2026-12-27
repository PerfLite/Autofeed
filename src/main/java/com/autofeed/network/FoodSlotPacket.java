package com.autofeed.network;

import com.autofeed.AutoFeed;
import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.event.FoodSlotEvents;
import com.autofeed.util.FoodFilter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// insert=true  shift=false rightClick=false -> LMB: put/merge/swap carried food with food slot
// insert=true  shift=false rightClick=true  -> RMB: place 1 item from carried food into food slot
// insert=true  shift=true  rightClick=false -> Shift+Click: move slotId from player inventory into empty food slot
// insert=false shift=false rightClick=false -> LMB: take full food slot stack into empty carried cursor
// insert=false shift=false rightClick=true  -> RMB: take half of food slot stack into empty carried cursor
// insert=false shift=true  rightClick=false -> Shift+Click: return food slot stack to player inventory
public record FoodSlotPacket(int slotId, boolean insert, boolean shift, boolean rightClick)
        implements CustomPacketPayload {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(AutoFeed.MODID, "food_slot");
    public static final Type<FoodSlotPacket> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, FoodSlotPacket> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, FoodSlotPacket::slotId,
                    ByteBufCodecs.BOOL, FoodSlotPacket::insert,
                    ByteBufCodecs.BOOL, FoodSlotPacket::shift,
                    ByteBufCodecs.BOOL, FoodSlotPacket::rightClick,
                    FoodSlotPacket::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FoodSlotPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            FoodSlotAttachment foodSlot = player.getData(FoodSlotAttachment.TYPE);
            ItemStack inSlot = foodSlot.getStackInSlot(0);

            if (packet.insert()) {
                if (packet.shift()) {
                    if (inSlot.isEmpty()) {
                        int slotId = packet.slotId();
                        if (slotId >= 0 && slotId < player.containerMenu.slots.size()) {
                            Slot sourceSlot = player.containerMenu.getSlot(slotId);
                            if (sourceSlot.container == player.getInventory()) {
                                ItemStack stack = sourceSlot.getItem();
                                if (FoodFilter.isAllowedFood(stack, player)) {
                                    foodSlot.setStackInSlot(0, stack.copy());
                                    sourceSlot.set(ItemStack.EMPTY);
                                }
                            }
                        }
                    }
                } else {
                    ItemStack carried = player.containerMenu.getCarried();
                    if (FoodFilter.isAllowedFood(carried, player)) {
                        if (packet.rightClick()) {
                            if (inSlot.isEmpty()) {
                                foodSlot.setStackInSlot(0, carried.split(1));
                                player.containerMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                            } else if (ItemStack.isSameItemSameComponents(inSlot, carried)
                                    && inSlot.getCount() < inSlot.getMaxStackSize()) {
                                carried.shrink(1);
                                ItemStack updated = inSlot.copy();
                                updated.grow(1);
                                foodSlot.setStackInSlot(0, updated);
                                player.containerMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                            }
                        } else {
                            if (inSlot.isEmpty()) {
                                foodSlot.setStackInSlot(0, carried.copy());
                                player.containerMenu.setCarried(ItemStack.EMPTY);
                            } else if (ItemStack.isSameItemSameComponents(inSlot, carried)) {
                                int space = inSlot.getMaxStackSize() - inSlot.getCount();
                                if (space > 0) {
                                    int moved = Math.min(space, carried.getCount());
                                    ItemStack updated = inSlot.copy();
                                    updated.grow(moved);
                                    carried.shrink(moved);
                                    foodSlot.setStackInSlot(0, updated);
                                    player.containerMenu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                                }
                            } else {
                                foodSlot.setStackInSlot(0, carried.copy());
                                player.containerMenu.setCarried(inSlot.copy());
                            }
                        }
                    }
                }
            } else if (!inSlot.isEmpty()) {
                if (packet.shift()) {
                    ItemStack remaining = inSlot.copy();
                    player.getInventory().add(remaining);
                    foodSlot.setStackInSlot(0, remaining);
                } else if (player.containerMenu.getCarried().isEmpty()) {
                    if (packet.rightClick()) {
                        int take = (inSlot.getCount() + 1) / 2;
                        ItemStack updated = inSlot.copy();
                        ItemStack taken = updated.split(take);
                        foodSlot.setStackInSlot(0, updated.isEmpty() ? ItemStack.EMPTY : updated);
                        player.containerMenu.setCarried(taken);
                    } else {
                        player.containerMenu.setCarried(inSlot.copy());
                        foodSlot.setStackInSlot(0, ItemStack.EMPTY);
                    }
                }
            }

            player.containerMenu.broadcastChanges();
            FoodSlotEvents.syncFoodSlot(player);
        });
    }
}
