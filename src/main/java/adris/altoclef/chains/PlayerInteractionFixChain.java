package adris.altoclef.chains;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.tasksystem.TaskChain;
import adris.altoclef.tasksystem.TaskRunner;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.LookHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.PlayerSlot;
import adris.altoclef.util.slots.Slot;
import adris.altoclef.util.time.TimerGame;
import baritone.api.utils.Rotation;
import baritone.api.utils.input.Input;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public class PlayerInteractionFixChain extends TaskChain {
   private final TimerGame stackHeldTimeout = new TimerGame(1.0);
   private final TimerGame generalDuctTapeSwapTimeout = new TimerGame(30.0);
   private final TimerGame shiftDepressTimeout = new TimerGame(10.0);
   private final TimerGame betterToolTimer = new TimerGame(0.0);
   private final TimerGame mouseMovingButScreenOpenTimeout = new TimerGame(1.0);
   private ItemStack lastHandStack = null;
   private Screen lastScreen;
   private Rotation lastLookRotation;

   public PlayerInteractionFixChain(TaskRunner runner) {
      super(runner);
   }

   @Override
   protected void onStop() {
   }

   @Override
   public void onInterrupt(TaskChain other) {
   }

   @Override
   protected void onTick() {
   }

   @Override
   public float getPriority() {
      if (!AltoClef.inGame()) {
         return Float.NEGATIVE_INFINITY;
      }

      AltoClef mod = AltoClef.getInstance();
      if (mod.getUserTaskChain().isActive() && this.betterToolTimer.elapsed()) {
         this.betterToolTimer.reset();
         if (mod.getControllerExtras().isBreakingBlock()) {
            BlockState state = mod.getWorld().getBlockState(mod.getControllerExtras().getBreakingBlockPos());
            Optional<Slot> bestToolSlot = StorageHelper.getBestToolSlot(mod, state);
            Slot currentEquipped = PlayerSlot.getEquipSlot();
            if (bestToolSlot.isPresent()
               && !bestToolSlot.get().equals(currentEquipped)
               && StorageHelper.getItemStackInSlot(currentEquipped).getItem() != StorageHelper.getItemStackInSlot(bestToolSlot.get()).getItem()) {
               boolean isAllowedToManage = (!mod.getClientBaritone().getPathingBehavior().isPathing() || bestToolSlot.get().getInventorySlot() >= 9)
                  && !mod.getFoodChain().isTryingToEat();
               if (isAllowedToManage) {
                  Debug.logDetail("Found better tool in inventory, equipping."); // quiet-ui: routine
                  ItemStack bestToolItemStack = StorageHelper.getItemStackInSlot(bestToolSlot.get());
                  Item bestToolItem = bestToolItemStack.getItem();
                  mod.getSlotHandler().forceEquipItem(bestToolItem);
               }
            }
         }
      }

      if (mod.getInputControls().isHeldDown(Input.SNEAK)) {
         if (this.shiftDepressTimeout.elapsed()) {
            mod.getInputControls().release(Input.SNEAK);
         }
      } else {
         this.shiftDepressTimeout.reset();
      }

      if (this.generalDuctTapeSwapTimeout.elapsed() && !mod.getControllerExtras().isBreakingBlock()) {
         Debug.logDetail("Refreshed inventory..."); // quiet-ui: routine
         mod.getSlotHandler().refreshInventory();
         this.generalDuctTapeSwapTimeout.reset();
         return Float.NEGATIVE_INFINITY;
      }

      ItemStack currentStack = StorageHelper.getItemStackInCursorSlot();
      if (currentStack == null || currentStack.isEmpty()) {
         this.stackHeldTimeout.reset();
         this.lastHandStack = null;
      } else if (this.lastHandStack == null || !ItemStack.matches(currentStack, this.lastHandStack)) {
         this.stackHeldTimeout.reset();
         this.lastHandStack = currentStack.copy();
      }

      if (this.lastHandStack != null && this.stackHeldTimeout.elapsed()) {
         Optional<Slot> moveTo = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(this.lastHandStack, false);
         if (moveTo.isPresent()) {
            mod.getSlotHandler().clickSlot(moveTo.get(), 0, ContainerInput.PICKUP);
            return Float.NEGATIVE_INFINITY;
         } else if (ItemHelper.canThrowAwayStack(mod, StorageHelper.getItemStackInCursorSlot())) {
            mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
            return Float.NEGATIVE_INFINITY;
         } else {
            Optional<Slot> garbage = StorageHelper.getGarbageSlot(mod);
            if (garbage.isPresent()) {
               mod.getSlotHandler().clickSlot(garbage.get(), 0, ContainerInput.PICKUP);
               return Float.NEGATIVE_INFINITY;
            } else {
               mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
               return Float.NEGATIVE_INFINITY;
            }
         }
      } else if (this.shouldCloseOpenScreen()) {
         ItemStack cursorStack = StorageHelper.getItemStackInCursorSlot();
         if (!cursorStack.isEmpty()) {
            Optional<Slot> moveTo = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursorStack, false);
            if (moveTo.isPresent()) {
               mod.getSlotHandler().clickSlot(moveTo.get(), 0, ContainerInput.PICKUP);
               return Float.NEGATIVE_INFINITY;
            }

            if (ItemHelper.canThrowAwayStack(mod, cursorStack)) {
               mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
               return Float.NEGATIVE_INFINITY;
            }

            Optional<Slot> garbage = StorageHelper.getGarbageSlot(mod);
            if (garbage.isPresent()) {
               mod.getSlotHandler().clickSlot(garbage.get(), 0, ContainerInput.PICKUP);
               return Float.NEGATIVE_INFINITY;
            }

            mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
         } else {
            StorageHelper.closeScreen();
         }

         return Float.NEGATIVE_INFINITY;
      } else {
         return Float.NEGATIVE_INFINITY;
      }
   }

   private boolean shouldCloseOpenScreen() {
      if (!AltoClef.getInstance().getModSettings().shouldCloseScreenWhenLookingOrMining()) {
         return false;
      }

      Screen openScreen = Minecraft.getInstance().gui.screen();
      if (openScreen != this.lastScreen) {
         this.mouseMovingButScreenOpenTimeout.reset();
      }

      if (openScreen != null && !(openScreen instanceof ChatScreen) && !(openScreen instanceof PauseScreen) && !(openScreen instanceof DeathScreen)) {
         Rotation look = LookHelper.getLookRotation();
         if (this.lastLookRotation != null && this.mouseMovingButScreenOpenTimeout.elapsed()) {
            Rotation delta = look.subtract(this.lastLookRotation);
            if (Math.abs(delta.getYaw()) > 0.1F || Math.abs(delta.getPitch()) > 0.1F) {
               this.lastLookRotation = look;
               return true;
            }
         } else {
            this.lastLookRotation = look;
         }

         this.lastScreen = openScreen;
         return false;
      } else {
         this.mouseMovingButScreenOpenTimeout.reset();
         return false;
      }
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   public String getName() {
      return "Hand Stack Fix Chain";
   }
}
