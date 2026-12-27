package com.autofeed.capability;

import com.autofeed.AutoFeed;
import com.autofeed.util.FoodFilter;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public class FoodSlotAttachment extends ItemStackHandler {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, AutoFeed.MODID);

    public static final Supplier<AttachmentType<FoodSlotAttachment>> TYPE =
            ATTACHMENT_TYPES.register("food_slot", () ->
                    AttachmentType.serializable(FoodSlotAttachment::new)
                            .build());

    public FoodSlotAttachment() {
        super(1);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return FoodFilter.isAllowedFood(stack, null);
    }
}
