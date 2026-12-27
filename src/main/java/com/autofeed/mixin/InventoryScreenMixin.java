package com.autofeed.mixin;

import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.network.FoodSlotPacket;
import com.autofeed.util.FoodFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends EffectRenderingInventoryScreen<InventoryMenu> {

    private static final int DRAWER_RIGHT_MARGIN = 8;
    private static final int DRAWER_WIDTH = 28;
    private static final int DRAWER_HEIGHT = 28;
    private static final int HANDLE_WIDTH = 20;
    private static final int HANDLE_HEIGHT = 7;
    private static final int SLOT_SIZE = 16;

    // Vanilla GUI panel & recessed slot palette
    private static final int PANEL_BG = 0xFFC6C6C6;
    private static final int PANEL_LIGHT = 0xFFFFFFFF;
    private static final int PANEL_DARK = 0xFF555555;
    private static final int PANEL_OUTLINE = 0xFF000000;
    private static final int SLOT_BG = 0xFF8B8B8B;
    private static final int SLOT_DARK = 0xFF373737;
    private static final int SLOT_LIGHT = 0xFFFFFFFF;
    private static final int SLOT_HOVER = 0x80FFFFFF;
    private static final int INDICATOR_EMPTY_COLOR = 0xFFB84A4A;
    private static final int INDICATOR_LOW_COLOR = 0xFFD99B26;
    private static final int INDICATOR_FULL_COLOR = 0xFF47A447;
    private static final int LOW_FOOD_THRESHOLD = 4;
    private static final float SLIDE_SPEED = 8.0f;
    private static final long CLOSE_DELAY_NANOS = 150_000_000L;

    private static float openProgress = 0.0f;
    private static long lastFrameNanos = 0L;
    private static long lastHoverNanos = 0L;

    protected InventoryScreenMixin(InventoryMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    private void updateSlideAnimation(boolean hovered) {
        long now = System.nanoTime();
        if (hovered) {
            lastHoverNanos = now;
        }
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }
        float dt = Math.min((now - lastFrameNanos) / 1_000_000_000.0f, 0.1f);
        lastFrameNanos = now;
        boolean shouldStayOpen = hovered || (now - lastHoverNanos) < CLOSE_DELAY_NANOS;
        float target = shouldStayOpen ? 1.0f : 0.0f;
        if (openProgress < target) {
            openProgress = Math.min(target, openProgress + dt * SLIDE_SPEED);
        } else if (openProgress > target) {
            openProgress = Math.max(target, openProgress - dt * SLIDE_SPEED);
        }
    }

    private float getEasedProgress() {
        // Smooth cubic ease-out
        float inv = 1.0f - openProgress;
        return 1.0f - inv * inv * inv;
    }

    private int getDrawerLeftX() {
        return this.leftPos + this.imageWidth - DRAWER_WIDTH - DRAWER_RIGHT_MARGIN;
    }

    private int getDrawerBaseY() {
        return this.topPos;
    }

    private int getVisibleDrawerHeight() {
        return Math.round(DRAWER_HEIGHT * getEasedProgress());
    }

    private int getHandleX() {
        return getDrawerLeftX() + (DRAWER_WIDTH - HANDLE_WIDTH) / 2;
    }

    private int getHandleY() {
        return getDrawerBaseY() - getVisibleDrawerHeight() - HANDLE_HEIGHT;
    }

    private int getFoodSlotX() {
        return getDrawerLeftX() + (DRAWER_WIDTH - SLOT_SIZE) / 2;
    }

    private int getFoodSlotY() {
        return getDrawerBaseY() - getVisibleDrawerHeight() + (DRAWER_HEIGHT - SLOT_SIZE) / 2;
    }

    private boolean isOverHandle(double mouseX, double mouseY) {
        int hx = getHandleX();
        int hy = getHandleY();
        return mouseX >= hx && mouseX < hx + HANDLE_WIDTH
                && mouseY >= hy && mouseY < hy + HANDLE_HEIGHT;
    }

    private boolean isOverHoverZone(double mouseX, double mouseY) {
        if (isOverHandle(mouseX, mouseY)) return true;
        int leftX = getDrawerLeftX();
        int baseY = getDrawerBaseY();
        int visibleH = getVisibleDrawerHeight();
        return visibleH > 0
                && mouseX >= leftX - 1 && mouseX < leftX + DRAWER_WIDTH + 1
                && mouseY >= baseY - visibleH - HANDLE_HEIGHT && mouseY <= baseY + 2;
    }

    private boolean isOverFoodSlot(double mouseX, double mouseY) {
        if (openProgress < 0.7f) return false;
        int slotX = getFoodSlotX();
        int slotY = getFoodSlotY();
        return mouseX >= slotX && mouseX < slotX + SLOT_SIZE
                && mouseY >= slotY && mouseY < slotY + SLOT_SIZE;
    }

    private boolean isShiftDown() {
        Minecraft mc = Minecraft.getInstance();
        long win = mc.getWindow().getWindow();
        return GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    private void drawVanillaPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, PANEL_OUTLINE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height, PANEL_LIGHT);
        graphics.fill(x + 2, y + 2, x + width - 1, y + height, PANEL_DARK);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height, PANEL_BG);
    }

    private void drawVanillaSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE + 1, y + SLOT_SIZE + 1, SLOT_LIGHT);
        graphics.fill(x - 1, y - 1, x + SLOT_SIZE, y + SLOT_SIZE, SLOT_DARK);
        graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, SLOT_BG);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void renderFoodSlot(GuiGraphics graphics, int mouseX, int mouseY,
                                float delta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        updateSlideAnimation(isOverHoverZone(mouseX, mouseY));

        int leftX = getDrawerLeftX();
        int baseY = getDrawerBaseY();
        int visibleH = getVisibleDrawerHeight();

        FoodSlotAttachment foodSlot = mc.player.getData(FoodSlotAttachment.TYPE);
        ItemStack foodStack = foodSlot.getStackInSlot(0);

        // Slide-out drawer body (extends upward from top edge of inventory)
        if (visibleH > 0) {
            graphics.enableScissor(leftX, baseY - visibleH, leftX + DRAWER_WIDTH, baseY);
            drawVanillaPanel(graphics, leftX, baseY - visibleH, DRAWER_WIDTH, DRAWER_HEIGHT);

            int slotX = getFoodSlotX();
            int slotY = getFoodSlotY();
            drawVanillaSlot(graphics, slotX, slotY);

            if (!foodStack.isEmpty()) {
                graphics.renderItem(foodStack, slotX, slotY);
                graphics.renderItemDecorations(mc.font, foodStack, slotX, slotY);
            }

            if (isOverFoodSlot(mouseX, mouseY)) {
                graphics.fill(slotX, slotY, slotX + SLOT_SIZE, slotY + SLOT_SIZE, SLOT_HOVER);
            }
            graphics.disableScissor();
        }

        // Compact grip tab handle with food-state indicator
        int hx = getHandleX();
        int hy = getHandleY();
        drawVanillaPanel(graphics, hx, hy, HANDLE_WIDTH, HANDLE_HEIGHT);
        int gripW = 8;
        int gripX = hx + (HANDLE_WIDTH - gripW) / 2;
        int gripY = hy + HANDLE_HEIGHT / 2;
        int indicatorColor;
        if (foodStack.isEmpty()) {
            indicatorColor = INDICATOR_EMPTY_COLOR;
        } else if (foodStack.getCount() <= LOW_FOOD_THRESHOLD) {
            indicatorColor = INDICATOR_LOW_COLOR;
        } else {
            indicatorColor = INDICATOR_FULL_COLOR;
        }
        graphics.fill(gripX, gripY, gripX + gripW, gripY + 1, indicatorColor);

        // Tooltips (drawn outside scissor)
        if (isOverFoodSlot(mouseX, mouseY)) {
            if (!foodStack.isEmpty()) {
                graphics.renderTooltip(mc.font, foodStack, mouseX, mouseY);
            } else {
                graphics.renderTooltip(mc.font,
                        List.of(
                                Component.translatable("slot.autofeed.food"),
                                Component.translatable("tooltip.autofeed.food_slot").withStyle(ChatFormatting.GRAY)
                        ),
                        Optional.empty(),
                        mouseX, mouseY);
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(double mouseX, double mouseY, int button,
                                CallbackInfoReturnable<Boolean> cir) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (!isOverFoodSlot(mouseX, mouseY)) return;

        FoodSlotAttachment foodSlot = mc.player.getData(FoodSlotAttachment.TYPE);
        ItemStack inSlot = foodSlot.getStackInSlot(0);
        ItemStack carried = this.menu.getCarried();
        boolean rightClick = (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT);

        if (isShiftDown() && !rightClick) {
            if (inSlot.isEmpty()) {
                for (int i = 0; i < this.menu.slots.size(); i++) {
                    Slot slot = this.menu.slots.get(i);
                    if (slot.container != mc.player.getInventory()) continue;
                    ItemStack stack = slot.getItem();
                    if (FoodFilter.isAllowedFood(stack, mc.player)) {
                        foodSlot.setStackInSlot(0, stack.copy());
                        slot.set(ItemStack.EMPTY);
                        PacketDistributor.sendToServer(new FoodSlotPacket(i, true, true, false));
                        cir.setReturnValue(true);
                        return;
                    }
                }
            } else {
                ItemStack remaining = inSlot.copy();
                mc.player.getInventory().add(remaining);
                foodSlot.setStackInSlot(0, remaining);
                PacketDistributor.sendToServer(new FoodSlotPacket(-1, false, true, false));
                cir.setReturnValue(true);
            }
            return;
        }

        if (FoodFilter.isAllowedFood(carried, mc.player)) {
            if (rightClick) {
                if (inSlot.isEmpty()) {
                    foodSlot.setStackInSlot(0, carried.split(1));
                    this.menu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                    PacketDistributor.sendToServer(new FoodSlotPacket(-1, true, false, true));
                    cir.setReturnValue(true);
                } else if (ItemStack.isSameItemSameComponents(inSlot, carried)
                        && inSlot.getCount() < inSlot.getMaxStackSize()) {
                    carried.shrink(1);
                    ItemStack updated = inSlot.copy();
                    updated.grow(1);
                    foodSlot.setStackInSlot(0, updated);
                    this.menu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                    PacketDistributor.sendToServer(new FoodSlotPacket(-1, true, false, true));
                    cir.setReturnValue(true);
                }
            } else {
                if (inSlot.isEmpty()) {
                    foodSlot.setStackInSlot(0, carried.copy());
                    this.menu.setCarried(ItemStack.EMPTY);
                    PacketDistributor.sendToServer(new FoodSlotPacket(-1, true, false, false));
                    cir.setReturnValue(true);
                } else if (ItemStack.isSameItemSameComponents(inSlot, carried)) {
                    int space = inSlot.getMaxStackSize() - inSlot.getCount();
                    if (space > 0) {
                        int moved = Math.min(space, carried.getCount());
                        ItemStack updated = inSlot.copy();
                        updated.grow(moved);
                        carried.shrink(moved);
                        foodSlot.setStackInSlot(0, updated);
                        this.menu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
                        PacketDistributor.sendToServer(new FoodSlotPacket(-1, true, false, false));
                        cir.setReturnValue(true);
                    }
                } else {
                    foodSlot.setStackInSlot(0, carried.copy());
                    this.menu.setCarried(inSlot.copy());
                    PacketDistributor.sendToServer(new FoodSlotPacket(-1, true, false, false));
                    cir.setReturnValue(true);
                }
            }
        } else if (!inSlot.isEmpty() && carried.isEmpty()) {
            if (rightClick) {
                int take = (inSlot.getCount() + 1) / 2;
                ItemStack updated = inSlot.copy();
                ItemStack taken = updated.split(take);
                foodSlot.setStackInSlot(0, updated.isEmpty() ? ItemStack.EMPTY : updated);
                this.menu.setCarried(taken);
                PacketDistributor.sendToServer(new FoodSlotPacket(-1, false, false, true));
                cir.setReturnValue(true);
            } else {
                this.menu.setCarried(inSlot.copy());
                foodSlot.setStackInSlot(0, ItemStack.EMPTY);
                PacketDistributor.sendToServer(new FoodSlotPacket(-1, false, false, false));
                cir.setReturnValue(true);
            }
        }
    }
}
