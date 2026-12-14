package adris.altoclef.tasks.container;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.smartget.SharedFurnaces;
import adris.altoclef.tasks.DoToClosestBlockTask;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockNearbyTask;
import adris.altoclef.tasks.slot.EnsureFreeInventorySlotTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.BaritoneHelper;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.slots.Slot;
import adris.altoclef.util.time.TimerGame;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

public abstract class DoStuffInContainerTask extends Task {
   private final ItemTarget containerTarget;
   private final Block[] containerBlocks;
   private final PlaceBlockNearbyTask placeTask;
   private final TimerGame placeForceTimer = new TimerGame(1.0);
   private final TimerGame justPlacedTimer = new TimerGame(3.0);
   private BlockPos cachedContainerPosition = null;
   private Task openTableTask;

   public DoStuffInContainerTask(Block[] containerBlocks, ItemTarget containerTarget) {
      this.containerBlocks = containerBlocks;
      this.containerTarget = containerTarget;
      this.placeTask = new PlaceBlockNearbyTask(this.containerBlocks);
   }

   public DoStuffInContainerTask(Block containerBlock, ItemTarget containerTarget) {
      this(new Block[]{containerBlock}, containerTarget);
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      if (this.openTableTask == null) {
         this.openTableTask = new DoToClosestBlockTask(InteractWithBlockTask::new, this.containerBlocks);
      }

      mod.getBehaviour().addProtectedItems(ItemHelper.blocksToItems(this.containerBlocks));
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (mod.getItemStorage().hasItem(ItemHelper.blocksToItems(this.containerBlocks)) && this.placeTask.isActive() && !this.placeTask.isFinished()) {
         this.setDebugState("Placing container");
         return this.placeTask;
      }

      if (this.isContainerOpen(mod)) {
         // Shared server: never work in a furnace holding someone else's things.
         if (!SharedFurnaces.mayUseOpen(mod)) {
            return null;
         }

         return this.containerSubTask(mod);
      }

      double costToWalk = Double.POSITIVE_INFINITY;
      Vec3 currentPos = mod.getPlayer().position();
      BlockPos override = this.overrideContainerPosition(mod);
      Optional<BlockPos> nearest;
      if (override != null && mod.getBlockScanner().isBlockAtPosition(override, this.containerBlocks)) {
         nearest = Optional.of(override);
      } else {
         nearest = mod.getBlockScanner().getNearestBlock(currentPos, blockPos -> WorldHelper.canReach(blockPos), this.containerBlocks);
      }

      if (nearest.isEmpty()) {
         nearest = Optional.ofNullable(this.placeTask.getPlaced());
         if (nearest.isPresent() && !mod.getBlockScanner().isBlockAtPosition(nearest.get(), this.containerBlocks)) {
            nearest = Optional.empty();
         }
      }

      if (nearest.isPresent()) {
         costToWalk = BaritoneHelper.calculateGenericHeuristic(currentPos, WorldHelper.toVec3d(nearest.get()));
      }

      if (costToWalk > this.getCostToMakeNew(mod)) {
         this.placeForceTimer.reset();
      }

      if (nearest.isEmpty() || !this.placeForceTimer.elapsed() && this.justPlacedTimer.elapsed()) {
         this.cachedContainerPosition = null;
         if (!mod.getItemStorage().hasItem(this.containerTarget)) {
            this.setDebugState("Getting container item");
            return TaskCatalogue.getItemTask(this.containerTarget);
         } else {
            this.setDebugState("Placing container...");
            this.justPlacedTimer.reset();
            return this.placeTask;
         }
      } else {
         this.cachedContainerPosition = nearest.get();
         if (mod.getFoodChain().needsToEat()) {
            this.setDebugState("Waiting for eating...");
            return null;
         }

         this.setDebugState("Walking to container... " + nearest.get().toShortString());
         if (!StorageHelper.getItemStackInCursorSlot().isEmpty()) {
            Optional<Slot> toMoveTo = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(StorageHelper.getItemStackInCursorSlot(), false);
            if (toMoveTo.isEmpty()) {
               return new EnsureFreeInventorySlotTask();
            } else if (ItemHelper.canThrowAwayStack(mod, StorageHelper.getItemStackInCursorSlot())) {
               mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
               return null;
            } else {
               mod.getSlotHandler().clickSlot(toMoveTo.get(), 0, ContainerInput.PICKUP);
               return null;
            }
         } else {
            return this.openTableTask;
         }
      }
   }

   public ItemTarget getContainerTarget() {
      return this.containerTarget;
   }

   protected BlockPos overrideContainerPosition(AltoClef mod) {
      return null;
   }

   protected BlockPos getTargetContainerPosition() {
      return this.cachedContainerPosition;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   protected boolean isEqual(Task other) {
      if (other instanceof DoStuffInContainerTask task) {
         if (!Arrays.equals(task.containerBlocks, this.containerBlocks)) {
            return false;
         } else {
            return !task.containerTarget.equals(this.containerTarget) ? false : this.isSubTaskEqual(task);
         }
      } else {
         return false;
      }
   }

   @Override
   protected String toDebugString() {
      return "Doing stuff in " + this.containerTarget + " container";
   }

   protected abstract boolean isSubTaskEqual(DoStuffInContainerTask var1);

   protected abstract boolean isContainerOpen(AltoClef var1);

   protected abstract Task containerSubTask(AltoClef var1);

   protected abstract double getCostToMakeNew(AltoClef var1);
}
