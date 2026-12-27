package com.autofeed.capability;

import com.autofeed.AutoFeed;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

public class FoodSlotProvider {

    // Capability for accessing the player's food slot
    public static final EntityCapability<IItemHandlerModifiable, Void> FOOD_SLOT =
            EntityCapability.createVoid(
                    ResourceLocation.fromNamespaceAndPath(AutoFeed.MODID, "food_slot"),
                    IItemHandlerModifiable.class
            );

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerEntity(FOOD_SLOT, EntityType.PLAYER,
                (player, ctx) -> player.getData(FoodSlotAttachment.TYPE));
    }
}
