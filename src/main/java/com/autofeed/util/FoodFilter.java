package com.autofeed.util;

import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class FoodFilter {

    private static final Set<Item> BLACKLIST = Set.of(
            Items.ROTTEN_FLESH,
            Items.SPIDER_EYE,
            Items.PUFFERFISH,
            Items.POISONOUS_POTATO,
            Items.CHICKEN,
            Items.SUSPICIOUS_STEW,
            Items.CHORUS_FRUIT
    );

    private FoodFilter() {
    }

    public static boolean isAllowedFood(ItemStack stack, @Nullable LivingEntity entity) {
        if (stack.isEmpty()) return false;
        if (BLACKLIST.contains(stack.getItem())) return false;

        FoodProperties props = stack.getFoodProperties(entity);
        if (props == null) return false;

        for (FoodProperties.PossibleEffect possibleEffect : props.effects()) {
            if (possibleEffect.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                return false;
            }
        }
        return true;
    }
}
