package com.autofeed.mixin;

import com.autofeed.capability.FoodSlotAttachment;
import com.autofeed.client.FoodSlotConfig;
import com.autofeed.client.FoodSlotConfig.Side;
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

    private static final int DRAWER_SIZE = 28;
    private static final int HANDLE_LENGTH = 20;
    private static final int HANDLE_THICKNESS = 7;
    private static final int SLOT_SIZE = 16;
    private static final int SNAP_THRESHOLD = 6;
    private static final int GRIP_LENGTH = 8;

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
    private static final long OPEN_DELAY_NANOS = 120_000_000L;
    private static final long CLOSE_DELAY_NANOS = 180_000_000L;

    private static float openProgress = 0.0f;
    private static long lastFrameNanos = 0L;
    private static long hoverStartNanos = 0L;
    private static long lastHoverNanos = 0L;
    private static boolean dragging = false;

    protected InventoryScreenMixin(InventoryMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    private Side getSide() {
        return FoodSlotConfig.get().side;
    }

    private int getClampedOffset(Side side) {
        int max = (side == Side.TOP || side == Side.BOTTOM)
                ? this.imageWidth - DRAWER_SIZE
                : this.imageHeight - DRAWER_SIZE;
        return Math.max(0, Math.min(max, FoodSlotConfig.get().offset));
    }

    private int snapOffset(Side side, int rawOffset) {
        int max = (side == Side.TOP || side == Side.BOTTOM)
                ? this.imageWidth - DRAWER_SIZE
                : this.imageHeight - DRAWER_SIZE;
        int clamped = Math.max(0, Math.min(max, rawOffset));
        int center = max / 2;
        if (Math.abs(clamped) <= SNAP_THRESHOLD) return 0;
        if (Math.abs(clamped - center) <= SNAP_THRESHOLD) return center;
        if (Math.abs(clamped - max) <= SNAP_THRESHOLD) return max;
        return clamped;
    }

    private void updateDragPosition(double mouseX, double mouseY) {
        int left = this.leftPos;
        int right = this.leftPos + this.imageWidth;
        int top = this.topPos;
        int bottom = this.topPos + this.imageHeight;

        double dTop = Math.abs(mouseY - top);
        double dBottom = Math.abs(mouseY - bottom);
        double dLeft = Math.abs(mouseX - left);
        double dRight = Math.abs(mouseX - right);

        Side nearest = Side.TOP;
        double best = dTop;
        if (dBottom < best) {
            best = dBottom;
            nearest = Side.BOTTOM;
        }
        if (dLeft < best) {
            best = dLeft;
            nearest = Side.LEFT;
        }
        if (dRight < best) {
            nearest = Side.RIGHT;
        }

        int rawOffset = (nearest == Side.TOP || nearest == Side.BOTTOM)
                ? (int) Math.round(mouseX - left - DRAWER_SIZE / 2.0)
                : (int) Math.round(mouseY - top - DRAWER_SIZE / 2.0);

        FoodSlotConfig cfg = FoodSlotConfig.get();
        cfg.side = nearest;
        cfg.offset = snapOffset(nearest, rawOffset);
    }

    private void updateSlideAnimation(boolean hovered) {
        long now = System.nanoTime();
        if (hovered || dragging) {
            if (hoverStartNanos == 0L) {
                hoverStartNanos = now;
            }
            lastHoverNanos = now;
        } else {
            hoverStartNanos = 0L;
        }
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }
        float dt = Math.min((now - lastFrameNanos) / 1_000_000_000.0f, 0.1f);
        lastFrameNanos = now;
        boolean hoveredLongEnough = hovered && (now - hoverStartNanos) >= OPEN_DELAY_NANOS;
        boolean shouldOpen = dragging || hoveredLongEnough || (openProgress > 0.0f && (now - lastHoverNanos) < CLOSE_DELAY_NANOS);
        float target = shouldOpen ? 1.0f : 0.0f;
        if (openProgress < target) {
            openProgress = Math.min(target, openProgress + dt * SLIDE_SPEED);
        } else if (openProgress > target) {
            openProgress = Math.max(target, openProgress - dt * SLIDE_SPEED);
        }
    }

    private float getEasedProgress() {
        float inv = 1.0f - openProgress;
        return 1.0f - inv * inv * inv;
    }

    private int getVisibleExtent() {
        return Math.round(DRAWER_SIZE * getEasedProgress());
    }

    // Returns [x, y, width, height] for the scissor/visible drawer rectangle
    private int[] getDrawerRect() {
        Side side = getSide();
        int offset = getClampedOffset(side);
        int visible = getVisibleExtent();
        return switch (side) {
            case TOP -> new int[]{this.leftPos + offset, this.topPos - visible, DRAWER_SIZE, visible};
            case BOTTOM -> new int[]{this.leftPos + offset, this.topPos + this.imageHeight, DRAWER_SIZE, visible};
            case LEFT -> new int[]{this.leftPos - visible, this.topPos + offset, visible, DRAWER_SIZE};
            case RIGHT -> new int[]{this.leftPos + this.imageWidth, this.topPos + offset, visible, DRAWER_SIZE};
        };
    }

    // Returns [x, y, width, height] for the full unclipped drawer panel while sliding
    private int[] getFullPanelRect() {
        Side side = getSide();
        int offset = getClampedOffset(side);
        int visible = getVisibleExtent();
        return switch (side) {
            case TOP -> new int[]{this.leftPos + offset, this.topPos - visible, DRAWER_SIZE, DRAWER_SIZE};
            case BOTTOM -> new int[]{this.leftPos + offset, this.topPos + this.imageHeight - (DRAWER_SIZE - visible), DRAWER_SIZE, DRAWER_SIZE};
            case LEFT -> new int[]{this.leftPos - visible, this.topPos + offset, DRAWER_SIZE, DRAWER_SIZE};
            case RIGHT -> new int[]{this.leftPos + this.imageWidth - (DRAWER_SIZE - visible), this.topPos + offset, DRAWER_SIZE, DRAWER_SIZE};
        };
    }

    // Returns [x, y, width, height] for the slim tab handle
    private int[] getHandleRect() {
        Side side = getSide();
        int offset = getClampedOffset(side);
        int visible = getVisibleExtent();
        int centerShift = (DRAWER_SIZE - HANDLE_LENGTH) / 2;
        return switch (side) {
            case TOP -> new int[]{this.leftPos + offset + centerShift, this.topPos - visible - HANDLE_THICKNESS, HANDLE_LENGTH, HANDLE_THICKNESS};
            case BOTTOM -> new int[]{this.leftPos + offset + centerShift, this.topPos + this.imageHeight + visible, HANDLE_LENGTH, HANDLE_THICKNESS};
            case LEFT -> new int[]{this.leftPos - visible - HANDLE_THICKNESS, this.topPos + offset + centerShift, HANDLE_THICKNESS, HANDLE_LENGTH};
            case RIGHT -> new int[]{this.leftPos + this.imageWidth + visible, this.topPos + offset + centerShift, HANDLE_THICKNESS, HANDLE_LENGTH};
        };
    }

    private int[] getFoodSlotPos() {
        int[] panel = getFullPanelRect();
        int pad = (DRAWER_SIZE - SLOT_SIZE) / 2;
        return new int[]{panel[0] + pad, panel[1] + pad};
    }

    private boolean isInRect(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    private boolean isOverHandle(double mouseX, double mouseY) {
        return isInRect(mouseX, mouseY, getHandleRect());
    }

    private boolean isOverDragArea(double mouseX, double mouseY) {
        if (isOverHandle(mouseX, mouseY)) return true;
        if (getVisibleExtent() <= 0) return false;
        return isInRect(mouseX, mouseY, getDrawerRect()) && !isOverFoodSlot(mouseX, mouseY);
    }

    private boolean isOverHoverZone(double mouseX, double mouseY) {
        if (isOverHandle(mouseX, mouseY)) return true;
        int visible = getVisibleExtent();
        if (visible <= 0) return false;
        Side side = getSide();
        int[] d = getDrawerRect();
        return switch (side) {
            case TOP -> mouseX >= d[0] - 1 && mouseX < d[0] + d[2] + 1
                    && mouseY >= d[1] - HANDLE_THICKNESS && mouseY <= this.topPos + 2;
            case BOTTOM -> mouseX >= d[0] - 1 && mouseX < d[0] + d[2] + 1
                    && mouseY >= this.topPos + this.imageHeight - 2 && mouseY <= d[1] + d[3] + HANDLE_THICKNESS;
            case LEFT -> mouseX >= d[0] - HANDLE_THICKNESS && mouseX <= this.leftPos + 2
                    && mouseY >= d[1] - 1 && mouseY < d[1] + d[3] + 1;
            case RIGHT -> mouseX >= this.leftPos + this.imageWidth - 2 && mouseX <= d[0] + d[2] + HANDLE_THICKNESS
                    && mouseY >= d[1] - 1 && mouseY < d[1] + d[3] + 1;
        };
    }

    private boolean isOverFoodSlot(double mouseX, double mouseY) {
        if (openProgress < 0.7f || dragging) return false;
        int[] pos = getFoodSlotPos();
        return mouseX >= pos[0] && mouseX < pos[0] + SLOT_SIZE
                && mouseY >= pos[1] && mouseY < pos[1] + SLOT_SIZE;
    }

    private boolean isShiftDown() {
        Minecraft mc = Minecraft.getInstance();
        long win = mc.getWindow().getWindow();
        return GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    // Draws a vanilla 3D beveled panel attached seamlessly along `attachedSide`
    private void drawAttachedPanel(GuiGraphics graphics, int x, int y, int w, int h, Side attachedSide,
                                   boolean flushStart, boolean flushEnd) {
        // Solid fill background
        graphics.fill(x, y, x + w, y + h, PANEL_BG);

        // Top border
        if (attachedSide != Side.BOTTOM) {
            graphics.fill(x, y, x + w, y + 1, PANEL_OUTLINE);
            graphics.fill(x + 1, y + 1, x + w - 1, y + 2, PANEL_LIGHT);
        }
        // Bottom border
        if (attachedSide != Side.TOP) {
            graphics.fill(x, y + h - 1, x + w, y + h, PANEL_OUTLINE);
            graphics.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, PANEL_DARK);
        }
        // Left border
        if (attachedSide != Side.RIGHT) {
            graphics.fill(x, y, x + 1, y + h, PANEL_OUTLINE);
            graphics.fill(x + 1, y + 1, x + 2, y + h - 1, PANEL_LIGHT);
        }
        // Right border
        if (attachedSide != Side.LEFT) {
            graphics.fill(x + w - 1, y, x + w, y + h, PANEL_OUTLINE);
            graphics.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, PANEL_DARK);
        }

        // Seamless seam bridging with the inventory frame (prevents double black lines & matches corner bevels)
        switch (attachedSide) {
            case TOP -> {
                graphics.fill(x + 2, y + h - 2, x + w - 2, y + h + 1, PANEL_BG);
                graphics.fill(x + 1, y + h - 1, x + 2, y + h + 1, PANEL_LIGHT);
                graphics.fill(x + w - 2, y + h - 1, x + w - 1, y + h + 1, PANEL_DARK);
                if (flushStart) graphics.fill(x, y + h - 1, x + 1, y + h + 1, PANEL_OUTLINE);
                if (flushEnd) graphics.fill(x + w - 1, y + h - 1, x + w, y + h + 1, PANEL_OUTLINE);
            }
            case BOTTOM -> {
                graphics.fill(x + 2, y - 1, x + w - 2, y + 2, PANEL_BG);
                graphics.fill(x + 1, y - 1, x + 2, y + 1, PANEL_LIGHT);
                graphics.fill(x + w - 2, y - 1, x + w - 1, y + 1, PANEL_DARK);
                if (flushStart) graphics.fill(x, y - 1, x + 1, y + 1, PANEL_OUTLINE);
                if (flushEnd) graphics.fill(x + w - 1, y - 1, x + w, y + 1, PANEL_OUTLINE);
            }
            case LEFT -> {
                graphics.fill(x + w - 2, y + 2, x + w + 1, y + h - 2, PANEL_BG);
                graphics.fill(x + w - 1, y + 1, x + w + 1, y + 2, PANEL_LIGHT);
                graphics.fill(x + w - 1, y + h - 2, x + w + 1, y + h - 1, PANEL_DARK);
                if (flushStart) graphics.fill(x + w - 1, y, x + w + 1, y + 1, PANEL_OUTLINE);
                if (flushEnd) graphics.fill(x + w - 1, y + h - 1, x + w + 1, y + h, PANEL_OUTLINE);
            }
            case RIGHT -> {
                graphics.fill(x - 1, y + 2, x + 2, y + h - 2, PANEL_BG);
                graphics.fill(x - 1, y + 1, x + 1, y + 2, PANEL_LIGHT);
                graphics.fill(x - 1, y + h - 2, x + 1, y + h - 1, PANEL_DARK);
                if (flushStart) graphics.fill(x - 1, y, x + 1, y + 1, PANEL_OUTLINE);
                if (flushEnd) graphics.fill(x - 1, y + h - 1, x + 1, y + h, PANEL_OUTLINE);
            }
        }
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

        if (dragging) {
            updateDragPosition(mouseX, mouseY);
        }

        Side side = getSide();
        int offset = getClampedOffset(side);
        int maxOffset = (side == Side.TOP || side == Side.BOTTOM)
                ? this.imageWidth - DRAWER_SIZE
                : this.imageHeight - DRAWER_SIZE;
        boolean flushStart = offset == 0;
        boolean flushEnd = offset == maxOffset;

        updateSlideAnimation(isOverHoverZone(mouseX, mouseY));

        int[] drawer = getDrawerRect();
        int[] panel = getFullPanelRect();
        int visible = getVisibleExtent();

        FoodSlotAttachment foodSlot = mc.player.getData(FoodSlotAttachment.TYPE);
        ItemStack foodStack = foodSlot.getStackInSlot(0);

        // Slide-out drawer body
        if (visible > 0) {
            graphics.enableScissor(drawer[0], drawer[1], drawer[0] + drawer[2], drawer[1] + drawer[3]);
            drawAttachedPanel(graphics, panel[0], panel[1], panel[2], panel[3], side, flushStart, flushEnd);

            int[] slotPos = getFoodSlotPos();
            drawVanillaSlot(graphics, slotPos[0], slotPos[1]);

            if (!foodStack.isEmpty()) {
                graphics.renderItem(foodStack, slotPos[0], slotPos[1]);
                graphics.renderItemDecorations(mc.font, foodStack, slotPos[0], slotPos[1]);
            }

            if (isOverFoodSlot(mouseX, mouseY)) {
                graphics.fill(slotPos[0], slotPos[1], slotPos[0] + SLOT_SIZE, slotPos[1] + SLOT_SIZE, SLOT_HOVER);
            }
            graphics.disableScissor();
        }

        // Compact grip tab handle with food-state indicator
        int[] handle = getHandleRect();
        drawAttachedPanel(graphics, handle[0], handle[1], handle[2], handle[3], side, false, false);
        if (dragging || isOverHandle(mouseX, mouseY)) {
            graphics.fill(handle[0] + 1, handle[1] + 1,
                    handle[0] + handle[2] - 1, handle[1] + handle[3] - 1, 0x30FFFFFF);
        }

        int indicatorColor;
        if (foodStack.isEmpty()) {
            indicatorColor = INDICATOR_EMPTY_COLOR;
        } else if (foodStack.getCount() <= LOW_FOOD_THRESHOLD) {
            indicatorColor = INDICATOR_LOW_COLOR;
        } else {
            indicatorColor = INDICATOR_FULL_COLOR;
        }

        if (side == Side.TOP || side == Side.BOTTOM) {
            int gx = handle[0] + (handle[2] - GRIP_LENGTH) / 2;
            int gy = handle[1] + handle[3] / 2;
            graphics.fill(gx, gy, gx + GRIP_LENGTH, gy + 1, indicatorColor);
        } else {
            int gx = handle[0] + handle[2] / 2;
            int gy = handle[1] + (handle[3] - GRIP_LENGTH) / 2;
            graphics.fill(gx, gy, gx + 1, gy + GRIP_LENGTH, indicatorColor);
        }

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

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void onHasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop,
                                     int mouseButton, CallbackInfoReturnable<Boolean> cir) {
        if (dragging || isOverHoverZone(mouseX, mouseY)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(double mouseX, double mouseY, int button,
                                CallbackInfoReturnable<Boolean> cir) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isOverDragArea(mouseX, mouseY)) {
            dragging = true;
            cir.setReturnValue(true);
            return;
        }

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

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void onMouseReleased(double mouseX, double mouseY, int button,
                                 CallbackInfoReturnable<Boolean> cir) {
        if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
            FoodSlotConfig.get().save();
            cir.setReturnValue(true);
        }
    }
}
