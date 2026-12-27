package com.monoprinter.printer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Selects or swaps the required block item from hotbar/inventory (or refills in Creative mode).
 */
public final class InventoryHelper {
    private InventoryHelper() {
    }

    public static boolean ensureHoldingItem(
            MinecraftClient client,
            Item requiredItem,
            boolean autoSwitch,
            boolean creativeRefill
    ) {
        ClientPlayerEntity player = client.player;
        ClientPlayerInteractionManager interaction = client.interactionManager;
        if (player == null || interaction == null || requiredItem == null || requiredItem == Items.AIR) {
            return false;
        }

        if (player.getMainHandStack().isOf(requiredItem)) {
            return true;
        }

        if (!autoSwitch) {
            return false;
        }

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isEmpty() && stack.isOf(requiredItem)) {
                selectHotbarSlot(player, slot);
                return true;
            }
        }

        int targetHotbar = findPreferredHotbarSlot(player);
        for (int invSlot = 9; invSlot < 36; invSlot++) {
            ItemStack stack = player.getInventory().getStack(invSlot);
            if (!stack.isEmpty() && stack.isOf(requiredItem)) {
                selectHotbarSlot(player, targetHotbar);
                interaction.clickSlot(
                        player.playerScreenHandler.syncId,
                        invSlot,
                        targetHotbar,
                        SlotActionType.SWAP,
                        player
                );
                return player.getMainHandStack().isOf(requiredItem);
            }
        }

        if (creativeRefill && player.getAbilities().creativeMode) {
            selectHotbarSlot(player, targetHotbar);
            ItemStack fresh = new ItemStack(requiredItem, requiredItem.getMaxCount());
            player.getInventory().setStack(targetHotbar, fresh);
            interaction.clickCreativeStack(fresh, 36 + targetHotbar);
            return true;
        }

        return false;
    }

    public static boolean hasItem(ClientPlayerEntity player, Item requiredItem, boolean creativeRefill) {
        if (player == null || requiredItem == null || requiredItem == Items.AIR) {
            return false;
        }
        if (creativeRefill && player.getAbilities().creativeMode) {
            return true;
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.isOf(requiredItem)) {
                return true;
            }
        }
        return false;
    }

    private static int findPreferredHotbarSlot(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isEmpty()) {
                return i;
            }
        }
        return player.getInventory().selectedSlot;
    }

    private static void selectHotbarSlot(ClientPlayerEntity player, int slot) {
        if (player.getInventory().selectedSlot != slot) {
            player.getInventory().selectedSlot = slot;
            if (player.networkHandler != null) {
                player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            }
        }
    }
}
