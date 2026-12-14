package adris.altoclef.control;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.CursorSlot;
import adris.altoclef.util.slots.PlayerSlot;
import adris.altoclef.util.slots.Slot;
import adris.altoclef.util.time.TimerGame;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EmptyMapItem;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FoodOnAStickItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SpawnEggItem;

public class SlotHandler {
   private final AltoClef mod;
   private final TimerGame slotActionTimer = new TimerGame(0.0);
   private boolean overrideTimerOnce = false;

   public SlotHandler(AltoClef mod) {
      this.mod = mod;
   }

   public void forceAllowNextSlotAction() {
      this.overrideTimerOnce = true;
   }

   public boolean canDoSlotAction() {
      if (this.overrideTimerOnce) {
         this.overrideTimerOnce = false;
         return true;
      } else {
         this.slotActionTimer.setInterval(this.mod.getModSettings().getContainerItemMoveDelay());
         return this.slotActionTimer.elapsed();
      }
   }

   public void registerSlotAction() {
      this.mod.getItemStorage().registerSlotAction();
      this.slotActionTimer.reset();
   }

   public void clickSlot(Slot slot, int mouseButton, ContainerInput type) {
      if (this.canDoSlotAction()) {
         if (slot.getWindowSlot() == -1) {
            this.clickSlot(PlayerSlot.UNDEFINED, 0, ContainerInput.PICKUP);
         } else {
            this.clickWindowSlot(slot.getWindowSlot(), mouseButton, type);
         }
      }
   }

   private void clickSlotForce(Slot slot, int mouseButton, ContainerInput type) {
      this.forceAllowNextSlotAction();
      this.clickSlot(slot, mouseButton, type);
   }

   private void clickWindowSlot(int windowSlot, int mouseButton, ContainerInput type) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.registerSlotAction();
         int syncId = player.containerMenu.containerId;

         try {
            this.mod.getController().handleContainerInput(syncId, windowSlot, mouseButton, type, player);
         } catch (Exception e) {
            Debug.logWarning("Slot Click Error (ignored)");
            e.printStackTrace();
         }
      }
   }

   public void forceEquipItemToOffhand(Item toEquip) {
      if (StorageHelper.getItemStackInSlot(PlayerSlot.OFFHAND_SLOT).getItem() != toEquip) {
         for (Slot CurrentItemSlot : this.mod.getItemStorage().getSlotsWithItemPlayerInventory(false, toEquip)) {
            if (!Slot.isCursor(CurrentItemSlot)) {
               this.mod.getSlotHandler().clickSlot(CurrentItemSlot, 0, ContainerInput.PICKUP);
            } else {
               this.mod.getSlotHandler().clickSlot(PlayerSlot.OFFHAND_SLOT, 0, ContainerInput.PICKUP);
            }
         }
      }
   }

   public boolean forceEquipItem(Item toEquip) {
      if (StorageHelper.getItemStackInSlot(PlayerSlot.getEquipSlot()).getItem() == toEquip) {
         return true;
      }

      this.mod.getPlayer().getInventory().setSelectedSlot(1);
      boolean inCursor = StorageHelper.getItemStackInSlot(CursorSlot.SLOT).getItem() == toEquip;
      List<Slot> itemSlots = this.mod.getItemStorage().getSlotsWithItemScreen(toEquip);
      if (!itemSlots.isEmpty()) {
         for (Slot ItemSlots : itemSlots) {
            int hotbar = 1;
            this.clickSlotForce(Objects.requireNonNull(ItemSlots), inCursor ? 0 : hotbar, inCursor ? ContainerInput.PICKUP : ContainerInput.SWAP);
         }

         return true;
      } else {
         return false;
      }
   }

   public boolean forceDeequipHitTool() {
      return this.forceDeequip(stack -> adris.altoclef.multiversion.item.ItemHelper.isMiningTool(stack.getItem()));
   }

   public void forceDeequipRightClickableItem() {
      this.forceDeequip(
         stack -> {
            Item item = stack.getItem();
            return item instanceof BucketItem
               || item instanceof EnderEyeItem
               || item == Items.BOW
               || item == Items.CROSSBOW
               || item == Items.FLINT_AND_STEEL
               || item == Items.FIRE_CHARGE
               || item == Items.ENDER_PEARL
               || item instanceof FireworkRocketItem
               || item instanceof SpawnEggItem
               || item == Items.END_CRYSTAL
               || item == Items.EXPERIENCE_BOTTLE
               || item instanceof PotionItem
               || item == Items.TRIDENT
               || item == Items.WRITABLE_BOOK
               || item == Items.WRITTEN_BOOK
               || item instanceof FishingRodItem
               || item instanceof FoodOnAStickItem
               || item == Items.COMPASS
               || item instanceof EmptyMapItem
               || adris.altoclef.multiversion.item.ItemHelper.equipmentOf(item).isPresent()
               || item == Items.LEAD
               || item == Items.SHIELD;
         }
      );
   }

   public boolean forceDeequip(Predicate<ItemStack> isBad) {
      ItemStack equip = StorageHelper.getItemStackInSlot(PlayerSlot.getEquipSlot());
      ItemStack cursor = StorageHelper.getItemStackInSlot(CursorSlot.SLOT);
      if (isBad.test(cursor)) {
         Optional<Slot> fittableSlots = this.mod.getItemStorage().getSlotThatCanFitInPlayerInventory(equip, false);
         if (fittableSlots.isEmpty()) {
            for (Slot slot : Slot.getCurrentScreenSlots()) {
               if (!isBad.test(StorageHelper.getItemStackInSlot(slot))) {
                  this.clickSlotForce(slot, 0, ContainerInput.PICKUP);
                  return false;
               }
            }

            if (ItemHelper.canThrowAwayStack(this.mod, cursor)) {
               this.clickSlotForce(PlayerSlot.UNDEFINED, 0, ContainerInput.PICKUP);
               return true;
            } else {
               return false;
            }
         } else {
            this.clickSlotForce(fittableSlots.get(), 0, ContainerInput.PICKUP);
            return true;
         }
      } else if (isBad.test(equip)) {
         this.clickSlotForce(PlayerSlot.getEquipSlot(), 0, ContainerInput.PICKUP);
         return false;
      } else if (equip.isEmpty() && !cursor.isEmpty()) {
         this.clickSlotForce(PlayerSlot.getEquipSlot(), 0, ContainerInput.PICKUP);
         return true;
      } else {
         return true;
      }
   }

   public void forceEquipSlot(Slot slot) {
      Slot target = PlayerSlot.getEquipSlot();
      this.clickSlotForce(slot, target.getInventorySlot(), ContainerInput.SWAP);
   }

   public boolean forceEquipItem(Item[] matches, boolean unInterruptable) {
      return this.forceEquipItem(new ItemTarget(matches, 1), unInterruptable);
   }

   public boolean forceEquipItem(ItemTarget toEquip, boolean unInterruptable) {
      if (toEquip == null) {
         return false;
      }

      if (this.mod.getFoodChain().needsToEat() && !unInterruptable) {
         return false;
      }

      Slot target = PlayerSlot.getEquipSlot();
      if (toEquip.matches(StorageHelper.getItemStackInSlot(target).getItem())) {
         return true;
      }

      for (Item item : toEquip.getMatches()) {
         if (this.mod.getItemStorage().hasItem(item) && this.forceEquipItem(item)) {
            return true;
         }
      }

      return false;
   }

   public boolean forceEquipItem(Item... toEquip) {
      return this.forceEquipItem(toEquip, false);
   }

   public void refreshInventory() {
      if (Minecraft.getInstance().player != null) {
         for (int i = 0; i < Minecraft.getInstance().player.getInventory().getNonEquipmentItems().size(); i++) {
            Slot slot = Slot.getFromCurrentScreenInventory(i);
            this.clickSlotForce(slot, 0, ContainerInput.PICKUP);
            this.clickSlotForce(slot, 0, ContainerInput.PICKUP);
         }
      }
   }
}
