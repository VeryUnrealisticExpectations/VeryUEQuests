package dev.veryue.vuequests.gametest.mixin;

import dev.veryue.vuequests.gametest.InventoryTestCounters;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public class InventoryScanCounterMixin {
    @Inject(method = "getItem", at = @At("HEAD"))
    private void countInventorySlot(int slot, CallbackInfoReturnable<ItemStack> callback) {
        if (InventoryTestCounters.active() && (InventoryTestCounters.selectedInventory == null
                || InventoryTestCounters.selectedInventory == (Object) this)) {
            InventoryTestCounters.slots++;
        }
    }
}
