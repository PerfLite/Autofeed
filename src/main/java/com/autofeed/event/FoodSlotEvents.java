package com.autofeed.event;

import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.network.FoodSlotSyncPacket;
import com.autofeed.util.FoodFilter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class FoodSlotEvents {

    private static final int FEED_INTERVAL_TICKS = 40;

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % FEED_INTERVAL_TICKS != 0) return;

        if (!player.getFoodData().needsFood()) return;

        FoodSlotAttachment foodSlot = player.getData(FoodSlotAttachment.TYPE);
        ItemStack foodStack = foodSlot.getStackInSlot(0);

        if (!FoodFilter.isAllowedFood(foodStack, player)) return;

        FoodProperties props = foodStack.getFoodProperties(player);
        if (props == null) return;

        // Play eating sound using the item's own eating sound
        float pitch = 0.9F + player.getRandom().nextFloat() * 0.2F;
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                foodStack.getEatingSound(), SoundSource.PLAYERS, 0.5F, pitch);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, 0.9F + player.getRandom().nextFloat() * 0.1F);

        // Consume food
        player.getFoodData().eat(props.nutrition(), props.saturation());
        props.effects().forEach(possibleEffect -> {
            if (player.getRandom().nextFloat() < possibleEffect.probability()) {
                player.addEffect(possibleEffect.effect());
            }
        });

        // Consume 1 item on the server
        foodStack.shrink(1);
        ItemStack newStack = foodStack.isEmpty() ? ItemStack.EMPTY : foodStack;
        foodSlot.setStackInSlot(0, newStack);

        syncFoodSlot(player);
    }

    @SubscribeEvent
    public void onPlayerDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;

        FoodSlotAttachment foodSlot = player.getData(FoodSlotAttachment.TYPE);
        ItemStack foodStack = foodSlot.getStackInSlot(0);
        if (foodStack.isEmpty()) return;

        ItemEntity drop = new ItemEntity(player.level(),
                player.getX(), player.getY() + 0.5, player.getZ(), foodStack.copy());
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
        foodSlot.setStackInSlot(0, ItemStack.EMPTY);
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && !event.getEntity().level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        FoodSlotAttachment oldSlot = event.getOriginal().getData(FoodSlotAttachment.TYPE);
        FoodSlotAttachment newSlot = event.getEntity().getData(FoodSlotAttachment.TYPE);
        newSlot.setStackInSlot(0, oldSlot.getStackInSlot(0).copy());
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        syncFoodSlot(player);
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        syncFoodSlot(player);
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        syncFoodSlot(player);
    }

    public static void syncFoodSlot(ServerPlayer player) {
        FoodSlotAttachment foodSlot = player.getData(FoodSlotAttachment.TYPE);
        PacketDistributor.sendToPlayer(player,
                new FoodSlotSyncPacket(foodSlot.getStackInSlot(0).copy()));
    }
}
