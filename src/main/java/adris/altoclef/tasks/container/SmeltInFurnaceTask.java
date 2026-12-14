package adris.altoclef.tasks.container;

import adris.altoclef.AltoClef;
import adris.altoclef.BotBehaviour;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.bank.BankSmeltTask;
import adris.altoclef.bank.FurnaceBank;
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
import adris.altoclef.util.slots.FurnaceSlot;
import adris.altoclef.util.slots.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class SmeltInFurnaceTask extends ResourceTask {
   private final SmeltTarget[] _targets;
   private final SmeltInFurnaceTask.DoSmeltInFurnaceTask _doTask;
   private BankSmeltTask _bankTask;

   public SmeltInFurnaceTask(SmeltTarget[] targets) {
      super(extractItemTargets(targets));
      this._targets = targets;
      this._doTask = new SmeltInFurnaceTask.DoSmeltInFurnaceTask(targets[0]);
   }

   public SmeltInFurnaceTask(SmeltTarget target) {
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
      // A furnace bank in this dimension within ~300 blocks replaces the single-furnace path.
      if (FurnaceBank.get().usableFromHere(mod)) {
         if (this._bankTask == null) {
            SmeltTarget t = this._targets[0];
            Item[] materials = Stream.concat(Arrays.stream(t.getMaterial().getMatches()), Arrays.stream(t.getOptionalMaterials())).toArray(Item[]::new);
            String materialName = t.getMaterial().isCatalogueItem() ? t.getMaterial().getCatalogueName() : "";
            this._bankTask = new BankSmeltTask(t.getItem().getMatches(), materialName, materials, t.getItem().getTargetCount());
         }

         this.setDebugState("Using the furnace bank");
         return this._bankTask;
      }

      Optional<BlockPos> furnacePos = mod.getBlockScanner().getNearestBlock(Blocks.FURNACE);
      furnacePos.ifPresent(blockPos -> mod.getBehaviour().avoidBlockBreaking(blockPos));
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
      return other instanceof SmeltInFurnaceTask task ? task._doTask.isEqual(this._doTask) : false;
   }

   @Override
   protected String toDebugStringName() {
      return this._doTask.toDebugString();
   }

   public SmeltTarget[] getTargets() {
      return this._targets;
   }

   static class DoSmeltInFurnaceTask extends DoStuffInContainerTask {
      private final SmeltTarget target;
      private final SmeltInFurnaceTask.FurnaceCache furnaceCache = new SmeltInFurnaceTask.FurnaceCache();
      private final ItemTarget allMaterials;
      private boolean ignoreMaterials;

      public DoSmeltInFurnaceTask(SmeltTarget target) {
         super(Blocks.FURNACE, new ItemTarget(Items.FURNACE));
         this.target = target;
         this.allMaterials = new ItemTarget(
            Stream.concat(Arrays.stream(this.target.getMaterial().getMatches()), Arrays.stream(this.target.getOptionalMaterials())).toArray(Item[]::new),
            this.target.getMaterial().getTargetCount()
         );
      }

      public void ignoreMaterials() {
         this.ignoreMaterials = true;
      }

      @Override
      protected boolean isSubTaskEqual(DoStuffInContainerTask other) {
         return !(other instanceof SmeltInFurnaceTask.DoSmeltInFurnaceTask task)
            ? false
            : task.target.equals(this.target) && task.ignoreMaterials == this.ignoreMaterials;
      }

      @Override
      protected boolean isContainerOpen(AltoClef mod) {
         return mod.getPlayer().containerMenu instanceof FurnaceMenu;
      }

      @Override
      protected void onStart() {
         super.onStart();
         BotBehaviour botBehaviour = AltoClef.getInstance().getBehaviour();
         botBehaviour.addProtectedItems(ItemHelper.PLANKS);
         botBehaviour.addProtectedItems(Items.COAL);
         botBehaviour.addProtectedItems(this.allMaterials.getMatches());
         botBehaviour.addProtectedItems(this.target.getMaterial().getMatches());
      }

      @Override
      protected Task onTick() {
         AltoClef mod = AltoClef.getInstance();
         this.tryUpdateOpenFurnace(mod);
         ItemTarget materialTarget = this.allMaterials;
         ItemTarget outputTarget = this.target.getItem();
         int materialsNeeded = materialTarget.getTargetCount()
            - mod.getItemStorage().getItemCountInventoryOnly(outputTarget.getMatches())
            - (materialTarget.matches(this.furnaceCache.materialSlot.getItem()) ? this.furnaceCache.materialSlot.getCount() : 0)
            - (outputTarget.matches(this.furnaceCache.outputSlot.getItem()) ? this.furnaceCache.outputSlot.getCount() : 0);
         double totalFuelInFurnace = ItemHelper.getFuelAmount(this.furnaceCache.fuelSlot)
            + this.furnaceCache.burningFuelCount
            + this.furnaceCache.burnPercentage;
         double fuelNeeded = this.ignoreMaterials
            ? Math.min(
               materialTarget.matches(this.furnaceCache.materialSlot.getItem()) ? this.furnaceCache.materialSlot.getCount() : 0,
               materialTarget.getTargetCount()
            )
            : materialTarget.getTargetCount()
                  - mod.getItemStorage().getItemCountInventoryOnly(outputTarget.getMatches())
                  - (outputTarget.matches(this.furnaceCache.outputSlot.getItem()) ? this.furnaceCache.outputSlot.getCount() : 0)
               - totalFuelInFurnace;
         if (mod.getItemStorage().getItemCount(materialTarget.getMatches()) < materialsNeeded) {
            this.setDebugState("Getting Materials");
            return this.getMaterialTask(this.target.getMaterial());
         } else if (this.furnaceCache.burningFuelCount <= 0.0 && StorageHelper.calculateInventoryFuelCount(mod) < fuelNeeded) {
            this.setDebugState("Getting Fuel");
            return new CollectFuelTask(fuelNeeded + 1.0);
         } else {
            return StorageHelper.isItemInaccessibleToContainer(mod, this.allMaterials)
               ? new MoveInaccessibleItemToInventoryTask(this.allMaterials)
               : super.onTick();
         }
      }

      protected Task getMaterialTask(ItemTarget target) {
         return TaskCatalogue.getItemTask(target);
      }

      @Override
      protected Task containerSubTask(AltoClef mod) {
         ItemStack output = StorageHelper.getItemStackInSlot(FurnaceSlot.OUTPUT_SLOT);
         ItemStack material = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_MATERIALS);
         ItemStack fuel = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_FUEL);
         double currentlyCachedWhileCooking = StorageHelper.getFurnaceFuel() + StorageHelper.getFurnaceCookPercent();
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

            mod.getSlotHandler().clickSlot(FurnaceSlot.INPUT_SLOT_FUEL, 0, ContainerInput.PICKUP);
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

            mod.getSlotHandler().clickSlot(FurnaceSlot.OUTPUT_SLOT, 0, ContainerInput.PICKUP);
            return null;
         } else {
            ItemTarget materialTarget = this.allMaterials;
            int neededMaterialsInSlot = materialTarget.getTargetCount()
               - mod.getItemStorage().getItemCountInventoryOnly(this.target.getItem().getMatches())
               - (this.target.getItem().matches(output.getItem()) ? output.getCount() : 0);
            if (this.allMaterials.matches(material.getItem()) && neededMaterialsInSlot <= material.getCount()) {
               if (fuel.isEmpty() || ItemHelper.isFuel(fuel.getItem())) {
                  double currentlyCached = StorageHelper.getFurnaceFuel() + StorageHelper.getFurnaceCookPercent();
                  double needs = material.getCount() - currentlyCached;
                  if (needs > 0.0) {
                     double closestDelta = Double.NEGATIVE_INFINITY;
                     ItemStack bestStack = null;

                     for (ItemStack stack : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
                        if (mod.getModSettings().isSupportedFuel(stack.getItem())) {
                           double fuelAmount = ItemHelper.getFuelAmount(stack.getItem()) * stack.getCount();
                           double delta = needs - fuelAmount;
                           if (bestStack == null || closestDelta > 0.0 && delta < closestDelta || delta < 0.0 && delta > closestDelta) {
                              bestStack = stack;
                              closestDelta = delta;
                           }
                        }
                     }

                     if (bestStack != null) {
                        this.setDebugState("Filling fuel");
                        return new MoveItemToSlotFromInventoryTask(new ItemTarget(bestStack.getItem(), bestStack.getCount()), FurnaceSlot.INPUT_SLOT_FUEL);
                     }
                  }
               }

               this.setDebugState("Waiting...");
               return null;
            } else {
               int materialsAlreadyIn = materialTarget.matches(material.getItem()) ? material.getCount() : 0;
               this.setDebugState("Moving Materials");
               return new MoveItemToSlotFromInventoryTask(
                  new ItemTarget(materialTarget, neededMaterialsInSlot - materialsAlreadyIn), FurnaceSlot.INPUT_SLOT_MATERIALS
               );
            }
         }
      }

      @Override
      protected double getCostToMakeNew(AltoClef mod) {
         if (!(this.furnaceCache.burnPercentage > 0.0)
            && !(this.furnaceCache.burningFuelCount > 0.0)
            && this.furnaceCache.fuelSlot.isEmpty()
            && this.furnaceCache.materialSlot.isEmpty()
            && this.furnaceCache.outputSlot.isEmpty()) {
            if (mod.getItemStorage().getItemCount(Items.COBBLESTONE) > 8) {
               double cost = 100.0 - 90.0 * mod.getItemStorage().getItemCount(Items.COBBLESTONE) / 8.0;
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

      private void tryUpdateOpenFurnace(AltoClef mod) {
         if (this.isContainerOpen(mod)) {
            this.furnaceCache.burnPercentage = StorageHelper.getFurnaceCookPercent();
            this.furnaceCache.burningFuelCount = StorageHelper.getFurnaceFuel();
            this.furnaceCache.fuelSlot = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_FUEL);
            this.furnaceCache.materialSlot = StorageHelper.getItemStackInSlot(FurnaceSlot.INPUT_SLOT_MATERIALS);
            this.furnaceCache.outputSlot = StorageHelper.getItemStackInSlot(FurnaceSlot.OUTPUT_SLOT);
         }
      }
   }

   static class FurnaceCache {
      public ItemStack materialSlot = ItemStack.EMPTY;
      public ItemStack fuelSlot = ItemStack.EMPTY;
      public ItemStack outputSlot = ItemStack.EMPTY;
      public double burningFuelCount = 0.0;
      public double burnPercentage = 0.0;
   }
}
