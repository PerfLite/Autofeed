package com.autofeed.mixin;

import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.network.FoodSlotPacket;
import com.autofeed.util.FoodFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public class ContainerScreenMixin {

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void onSlotClicked(Slot slot, int slotId, int mouseButton,
                               ClickType clickType, CallbackInfo ci) {
        if (!((Object) this instanceof InventoryScreen)) return;
        if (slot == null || clickType != ClickType.QUICK_MOVE) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (slot.container != mc.player.getInventory()) return;
        if (slotId < 0 || slotId >= mc.player.containerMenu.slots.size()) return;
        if (mc.player.containerMenu.getSlot(slotId) != slot) return;

        ItemStack stack = slot.getItem();
        if (!FoodFilter.isAllowedFood(stack, mc.player)) return;

        FoodSlotAttachment foodSlot = mc.player.getData(FoodSlotAttachment.TYPE);
        if (!foodSlot.getStackInSlot(0).isEmpty()) return;

        // Optimistically update client and send exact slot ID to server
        foodSlot.setStackInSlot(0, stack.copy());
        slot.set(ItemStack.EMPTY);
        PacketDistributor.sendToServer(new FoodSlotPacket(slotId, true, true, false));

        ci.cancel();
    }
}
