package adris.altoclef.tasks.container;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.multiversion.versionedfields.Blocks;
import adris.altoclef.multiversion.versionedfields.Items;
import adris.altoclef.tasks.ResourceTask;
import adris.altoclef.tasks.resources.CollectFuelTask;
import adris.altoclef.tasks.slot.MoveInaccessibleItemToInventoryTask;
import adris.altoclef.tasks.slot.MoveItemToSlotFromInventoryTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.MiningRequirement;
import adris.altoclef.util.SmeltTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.BlastFurnaceSlot;
import adris.altoclef.util.slots.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class SmeltInBlastFurnaceTask extends ResourceTask {
   private final SmeltTarget[] _targets;
   private final SmeltInBlastFurnaceTask.DoSmeltInBlastFurnaceTask _doTask;

   public SmeltInBlastFurnaceTask(SmeltTarget[] targets) {
      super(extractItemTargets(targets));
      this._targets = targets;
      this._doTask = new SmeltInBlastFurnaceTask.DoSmeltInBlastFurnaceTask(targets[0]);
   }

   public SmeltInBlastFurnaceTask(SmeltTarget target) {
      this(new SmeltTarget[]{target});
   }

   private static ItemTarget[] extractItemTargets(SmeltTarget[] recipeTargets) {
      List<ItemTarget> result = new ArrayList<>(recipeTargets.length);

      for (SmeltTarget target : recipeTargets) {
         result.add(target.getItem());
      }

      return result.toArray(ItemTarget[]::new);
   }

   public void ignoreMaterials() {
      this._doTask.ignoreMaterials();
   }

   @Override
   protected boolean shouldAvoidPickingUp(AltoClef mod) {
      return false;
   }

   @Override
   protected void onResourceStart(AltoClef mod) {
      mod.getBehaviour().push();
      if (this._targets.length != 1) {
         Debug.logWarning("Tried smelting multiple targets, only one target is supported at a time!");
      }
   }

   @Override
   protected Task onResourceTick(AltoClef mod) {
      Optional<BlockPos> blastFurnacePos = mod.getBlockScanner().getNearestBlock(Blocks.BLAST_FURNACE);
      blastFurnacePos.ifPresent(blockPos -> mod.getBehaviour().avoidBlockBreaking(blockPos));
      return this._doTask;
   }

   @Override
   protected void onResourceStop(AltoClef mod, Task interruptTask) {
      mod.getBehaviour().pop();
      ItemStack cursorStack = StorageHelper.getItemStackInCursorSlot();
      if (!cursorStack.isEmpty()) {
         Optional<Slot> moveTo = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursorStack, false);
         moveTo.ifPresent(slot -> mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.PICKUP));
         if (ItemHelper.canThrowAwayStack(mod, cursorStack)) {
            mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
         }

         Optional<Slot> garbage = StorageHelper.getGarbageSlot(mod);
         garbage.ifPresent(slot -> mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.PICKUP));
         mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
      } else {
         StorageHelper.closeScreen();
      }
   }

   @Override
   public boolean isFinished() {
      return super.isFinished() || this._doTask.isFinished();
   }

   @Override
   protected boolean isEqualResource(ResourceTask other) {
      return other instanceof SmeltInBlastFurnaceTask task ? task._doTask.isEqual(this._doTask) : false;
   }

   @Override
   protected String toDebugStringName() {
      return this._doTask.toDebugString();
   }

   public SmeltTarget[] getTargets() {
      return this._targets;
   }

   static class BlastFurnaceCache {
      public ItemStack materialSlot = ItemStack.EMPTY;
      public ItemStack fuelSlot = ItemStack.EMPTY;
      public ItemStack outputSlot = ItemStack.EMPTY;
      public double burningFuelCount;
      public double burnPercentage;
   }

   static class DoSmeltInBlastFurnaceTask extends DoStuffInContainerTask {
      private final SmeltTarget _target;
      private final SmeltInBlastFurnaceTask.BlastFurnaceCache _blastFurnaceCache = new SmeltInBlastFurnaceTask.BlastFurnaceCache();
      private final ItemTarget _allMaterials;
      private boolean _ignoreMaterials;

      public DoSmeltInBlastFurnaceTask(SmeltTarget target) {
         super(Blocks.BLAST_FURNACE, new ItemTarget(Items.BLAST_FURNACE));
         this._target = target;
         this._allMaterials = new ItemTarget(
            Stream.concat(Arrays.stream(this._target.getMaterial().getMatches()), Arrays.stream(this._target.getOptionalMaterials())).toArray(Item[]::new),
            this._target.getMaterial().getTargetCount()
         );
      }

      public void ignoreMaterials() {
         this._ignoreMaterials = true;
      }

      @Override
      protected boolean isSubTaskEqual(DoStuffInContainerTask other) {
         return !(other instanceof SmeltInBlastFurnaceTask.DoSmeltInBlastFurnaceTask task)
            ? false
            : task._target.equals(this._target) && task._ignoreMaterials == this._ignoreMaterials;
      }

      @Override
      protected boolean isContainerOpen(AltoClef mod) {
         return mod.getPlayer().containerMenu instanceof BlastFurnaceMenu;
      }

      @Override
      protected void onStart() {
         super.onStart();
         AltoClef mod = AltoClef.getInstance();
         mod.getBehaviour().addProtectedItems(ItemHelper.PLANKS);
         mod.getBehaviour().addProtectedItems(Items.COAL);
         mod.getBehaviour().addProtectedItems(this._allMaterials.getMatches());
         mod.getBehaviour().addProtectedItems(this._target.getMaterial().getMatches());
      }

      @Override
      protected Task onTick() {
         AltoClef mod = AltoClef.getInstance();
         this.tryUpdateOpenBlastFurnace(mod);
         ItemTarget materialTarget = this._allMaterials;
         ItemTarget outputTarget = this._target.getItem();
         int materialsNeeded = materialTarget.getTargetCount()
            - mod.getItemStorage().getItemCountInventoryOnly(outputTarget.getMatches())
            - (materialTarget.matches(this._blastFurnaceCache.materialSlot.getItem()) ? this._blastFurnaceCache.materialSlot.getCount() : 0)
            - (outputTarget.matches(this._blastFurnaceCache.outputSlot.getItem()) ? this._blastFurnaceCache.outputSlot.getCount() : 0);
         double totalFuelInBlastFurnace = ItemHelper.getFuelAmount(this._blastFurnaceCache.fuelSlot)
            + this._blastFurnaceCache.burningFuelCount
            + this._blastFurnaceCache.burnPercentage;
         double fuelNeeded = this._ignoreMaterials
            ? Math.min(
               materialTarget.matches(this._blastFurnaceCache.materialSlot.getItem()) ? this._blastFurnaceCache.materialSlot.getCount() : 0,
               materialTarget.getTargetCount()
            )
            : materialTarget.getTargetCount()
                  - mod.getItemStorage().getItemCountInventoryOnly(outputTarget.getMatches())
                  - (outputTarget.matches(this._blastFurnaceCache.outputSlot.getItem()) ? this._blastFurnaceCache.outputSlot.getCount() : 0)
               - totalFuelInBlastFurnace;
         if (mod.getItemStorage().getItemCount(materialTarget.getMatches()) < materialsNeeded) {
            this.setDebugState("Getting Materials");
            return this.getMaterialTask(this._target.getMaterial());
         } else if (this._blastFurnaceCache.burningFuelCount <= 0.0 && StorageHelper.calculateInventoryFuelCount(mod) < fuelNeeded) {
            this.setDebugState("Getting Fuel");
            return new CollectFuelTask(fuelNeeded);
         } else {
            return StorageHelper.isItemInaccessibleToContainer(mod, this._allMaterials)
               ? new MoveInaccessibleItemToInventoryTask(this._allMaterials)
               : super.onTick();
         }
      }

      protected Task getMaterialTask(ItemTarget target) {
         return TaskCatalogue.getItemTask(target);
      }

      @Override
      protected Task containerSubTask(AltoClef mod) {
         ItemStack output = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.OUTPUT_SLOT);
         ItemStack material = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.INPUT_SLOT_MATERIALS);
         ItemStack fuel = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.INPUT_SLOT_FUEL);
         double currentlyCachedWhileCooking = StorageHelper.getBlastFurnaceFuel() + StorageHelper.getBlastFurnaceCookPercent();
         double needsWhileCooking = material.getCount() - currentlyCachedWhileCooking;
         if (needsWhileCooking <= 0.0 && !fuel.isEmpty()) {
            ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
            if (!ItemHelper.canStackTogether(fuel, cursor)) {
               Optional<Slot> toFit = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false);
               if (toFit.isPresent()) {
                  mod.getSlotHandler().clickSlot(toFit.get(), 0, ContainerInput.PICKUP);
                  return null;
               }

               if (ItemHelper.canThrowAwayStack(mod, cursor)) {
                  mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
                  return null;
               }
            }

            mod.getSlotHandler().clickSlot(BlastFurnaceSlot.INPUT_SLOT_FUEL, 0, ContainerInput.PICKUP);
            return null;
         } else if (!output.isEmpty()) {
            this.setDebugState("Receiving Output");
            ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
            if (!ItemHelper.canStackTogether(output, cursor)) {
               Optional<Slot> toFit = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false);
               if (toFit.isPresent()) {
                  mod.getSlotHandler().clickSlot(toFit.get(), 0, ContainerInput.PICKUP);
                  return null;
               }

               if (ItemHelper.canThrowAwayStack(mod, cursor)) {
                  mod.getSlotHandler().clickSlot(Slot.UNDEFINED, 0, ContainerInput.PICKUP);
                  return null;
               }
            }

            mod.getSlotHandler().clickSlot(BlastFurnaceSlot.OUTPUT_SLOT, 0, ContainerInput.PICKUP);
            return null;
         } else {
            ItemTarget materialTarget = this._allMaterials;
            int neededMaterialsInSlot = materialTarget.getTargetCount()
               - mod.getItemStorage().getItemCountInventoryOnly(this._target.getItem().getMatches())
               - (this._target.getItem().matches(output.getItem()) ? output.getCount() : 0);
            if (this._allMaterials.matches(material.getItem()) && neededMaterialsInSlot <= material.getCount()) {
               if (fuel.isEmpty() || ItemHelper.isFuel(fuel.getItem())) {
                  double currentlyCached = StorageHelper.getBlastFurnaceFuel() + StorageHelper.getBlastFurnaceCookPercent();
                  double needs = material.getCount() - currentlyCached;
                  if (needs > 0.0) {
                     double closestDelta = Double.NEGATIVE_INFINITY;
                     ItemStack bestStack = null;

                     for (ItemStack stack : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
                        if (mod.getModSettings().isSupportedFuel(stack.getItem())) {
                           double fuelAmount = ItemHelper.getFuelAmount(stack.getItem()) * stack.getCount();
                           double delta = needs - fuelAmount;
                           if (bestStack == null || closestDelta > 0.0 && delta < closestDelta || closestDelta < 0.0 && delta < 0.0 && delta > closestDelta) {
                              bestStack = stack;
                              closestDelta = delta;
                           }
                        }
                     }

                     if (bestStack != null) {
                        this.setDebugState("Filling fuel");
                        return new MoveItemToSlotFromInventoryTask(new ItemTarget(bestStack.getItem(), bestStack.getCount()), BlastFurnaceSlot.INPUT_SLOT_FUEL);
                     }
                  }
               }

               this.setDebugState("Waiting...");
               return null;
            } else {
               int materialsAlreadyIn = materialTarget.matches(material.getItem()) ? material.getCount() : 0;
               this.setDebugState("Moving Materials");
               return new MoveItemToSlotFromInventoryTask(
                  new ItemTarget(materialTarget, neededMaterialsInSlot - materialsAlreadyIn), BlastFurnaceSlot.INPUT_SLOT_MATERIALS
               );
            }
         }
      }

      @Override
      protected double getCostToMakeNew(AltoClef mod) {
         if (!(this._blastFurnaceCache.burnPercentage > 0.0)
            && !(this._blastFurnaceCache.burningFuelCount > 0.0)
            && this._blastFurnaceCache.fuelSlot == null
            && this._blastFurnaceCache.materialSlot == null
            && this._blastFurnaceCache.outputSlot == null) {
            if (mod.getItemStorage().getItemCount(Items.COBBLESTONE) > 11 && mod.getItemStorage().getItemCount(Items.RAW_IRON) > 5) {
               double cost = 100.0
                  - 90.0 * (mod.getItemStorage().getItemCount(Items.COBBLESTONE) / 8.0 + mod.getItemStorage().getItemCount(Items.RAW_IRON) / 5.0);
               return Math.max(cost, 10.0);
            } else {
               return StorageHelper.miningRequirementMetInventory(MiningRequirement.WOOD) ? 50.0 : 100.0;
            }
         } else {
            return 9999999.0;
         }
      }

      @Override
      protected BlockPos overrideContainerPosition(AltoClef mod) {
         return this.getTargetContainerPosition();
      }

      private void tryUpdateOpenBlastFurnace(AltoClef mod) {
         if (this.isContainerOpen(mod)) {
            this._blastFurnaceCache.burnPercentage = StorageHelper.getBlastFurnaceCookPercent();
            this._blastFurnaceCache.burningFuelCount = StorageHelper.getBlastFurnaceFuel();
            this._blastFurnaceCache.fuelSlot = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.INPUT_SLOT_FUEL);
            this._blastFurnaceCache.materialSlot = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.INPUT_SLOT_MATERIALS);
            this._blastFurnaceCache.outputSlot = StorageHelper.getItemStackInSlot(BlastFurnaceSlot.OUTPUT_SLOT);
         }
      }
   }
}
