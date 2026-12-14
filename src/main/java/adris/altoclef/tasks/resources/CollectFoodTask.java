package adris.altoclef.tasks.resources;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.multiversion.item.ItemVer;
import adris.altoclef.tasks.CraftInInventoryTask;
import adris.altoclef.tasks.DoToClosestBlockTask;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.container.CraftInTableTask;
import adris.altoclef.tasks.container.SmeltInSmokerTask;
import adris.altoclef.tasks.movement.PickupDroppedItemTask;
import adris.altoclef.tasks.movement.TimeoutWanderTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.CraftingRecipe;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.RecipeTarget;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.slots.Slot;
import adris.altoclef.util.slots.SmokerSlot;
import adris.altoclef.util.time.TimerGame;
import java.util.HashSet;
import java.util.Set;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarrotBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.PotatoBlock;
import net.minecraft.world.level.block.state.BlockState;

public class CollectFoodTask extends Task {
   public static final CollectFoodTask.CookableFoodTarget[] COOKABLE_FOODS = new CollectFoodTask.CookableFoodTarget[]{
      new CollectFoodTask.CookableFoodTarget("beef", Cow.class),
      new CollectFoodTask.CookableFoodTarget("porkchop", Pig.class),
      new CollectFoodTask.CookableFoodTarget("chicken", Chicken.class),
      new CollectFoodTask.CookableFoodTarget("mutton", Sheep.class),
      new CollectFoodTask.CookableFoodTarget("rabbit", Rabbit.class)
   };
   public static final Item[] ITEMS_TO_PICK_UP = new Item[]{
      Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE, Items.GOLDEN_CARROT, Items.BREAD, Items.BAKED_POTATO
   };
   public static final CollectFoodTask.CropTarget[] CROPS = new CollectFoodTask.CropTarget[]{
      new CollectFoodTask.CropTarget(Items.WHEAT, Blocks.WHEAT), new CollectFoodTask.CropTarget(Items.CARROT, Blocks.CARROTS)
   };
   private final double unitsNeeded;
   /**
    * Nearby mode (the food chain when starving): only food within this many blocks, never from farms (crops, hay bales and
    * berry bushes are someone's on a shared server), never a named or leashed animal, and no wandering off. 0 = the old
    * behaviour: anywhere.
    */
   private double range;
   private boolean nothingNearby;
   private static final Set<Integer> jockeysTold = new HashSet<>();
   private final TimerGame checkNewOptionsTimer = new TimerGame(10.0);
   private final SmeltInSmokerTask smeltTask = null;
   private Task currentResourceTask = null;

   /** Food within {@code range} blocks only, nothing from farms, no wandering: see {@link #nothingNearby()}. */
   public static CollectFoodTask nearby(double unitsNeeded, double range) {
      CollectFoodTask task = new CollectFoodTask(unitsNeeded);
      task.range = Math.max(1.0, range);
      return task;
   }

   /** Nearby mode found nothing to eat within range (it doesn't wander to look further). */
   public boolean nothingNearby() {
      return this.nothingNearby;
   }

   private boolean nearbyOnly() {
      return this.range > 0.0;
   }

   private double limit(double maxRange) {
      return this.nearbyOnly() ? Math.min(maxRange, this.range) : maxRange;
   }

   /** Someone's animal: named or on a lead. */
   private static boolean owned(Entity entity) {
      return entity.hasCustomName() || entity instanceof Leashable leashable && leashable.isLeashed();
   }

   public CollectFoodTask(double unitsNeeded) {
      this.unitsNeeded = unitsNeeded;
   }

   private static double getFoodPotential(ItemStack food) {
      if (food == null) {
         return 0.0;
      }

      int count = food.getCount();
      if (count <= 0) {
         return 0.0;
      }

      for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
         if (food.getItem() == cookable.getRaw()) {
            assert ItemVer.getFoodComponent(cookable.getCooked()) != null;
            return count * ItemVer.getFoodComponent(cookable.getCooked()).getHunger();
         }
      }

      assert ItemVer.getFoodComponent(Items.BREAD) != null;
      if (food.getItem().equals(Items.HAY_BLOCK)) {
         return 3 * ItemVer.getFoodComponent(Items.BREAD).getHunger() * count;
      } else if (food.getItem().equals(Items.WHEAT)) {
         return ItemVer.getFoodComponent(Items.BREAD).getHunger() * count / 3.0;
      } else if (ItemVer.isFood(food.getItem())) {
         assert ItemVer.getFoodComponent(food.getItem()) != null;
         return count * ItemVer.getFoodComponent(food.getItem()).getHunger();
      } else {
         return 0.0;
      }
   }

   public static double calculateFoodPotential(AltoClef mod) {
      double potentialFood = 0.0;

      for (ItemStack food : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
         potentialFood += getFoodPotential(food);
      }

      int potentialBread = mod.getItemStorage().getItemCount(Items.WHEAT) / 3 + mod.getItemStorage().getItemCount(Items.HAY_BLOCK) * 3;
      potentialFood += Objects.requireNonNull(ItemVer.getFoodComponent(Items.BREAD)).getHunger() * potentialBread;
      AbstractContainerMenu screen = mod.getPlayer().containerMenu;
      if (screen instanceof SmokerMenu) {
         potentialFood += getFoodPotential(StorageHelper.getItemStackInSlot(SmokerSlot.INPUT_SLOT_MATERIALS));
         potentialFood += getFoodPotential(StorageHelper.getItemStackInSlot(SmokerSlot.OUTPUT_SLOT));
      }

      return potentialFood;
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(ITEMS_TO_PICK_UP);
      mod.getBehaviour().addProtectedItems(Items.HAY_BLOCK, Items.SWEET_BERRIES);
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      blackListChickenJockeys(mod);

      for (BlockPos HaysPos : mod.getBlockScanner().getKnownLocations(Blocks.HAY_BLOCK)) {
         BlockPos haysUpPos = HaysPos.above();
         if (mod.getWorld().getBlockState(haysUpPos).getBlock() == Blocks.CARVED_PUMPKIN) {
            Debug.logMessage("Blacklisting pillage hay bales.");
            mod.getBlockScanner().requestBlockUnreachable(HaysPos, 0);
         }
      }

      if (this.smeltTask != null && this.smeltTask.isActive() && !this.smeltTask.isFinished()) {
         this.setDebugState("Cooking...");
         return this.smeltTask;
      }

      if (this.checkNewOptionsTimer.elapsed()) {
         this.checkNewOptionsTimer.reset();
         this.currentResourceTask = null;
      }

      if (this.currentResourceTask != null
         && this.currentResourceTask.isActive()
         && !this.currentResourceTask.isFinished()
         && !this.currentResourceTask.thisOrChildAreTimedOut()) {
         return this.currentResourceTask;
      }

      double potentialFood = calculateFoodPotential(mod);
      if (potentialFood >= this.unitsNeeded) {
         if (mod.getItemStorage().getItemCount(Items.WHEAT) >= 3) {
            this.setDebugState("Crafting Bread");
            Item[] w = new Item[]{Items.WHEAT};
            Item[] o = null;
            this.currentResourceTask = new CraftInTableTask(
               new RecipeTarget(Items.BREAD, 99999999, CraftingRecipe.newShapedRecipe("bread", new Item[][]{w, w, w, o, o, o, o, o, o}, 1)), false, false
            );
            return this.currentResourceTask;
         }

         if (mod.getItemStorage().getItemCount(Items.HAY_BLOCK) >= 1) {
            this.setDebugState("Crafting Wheat");
            Item[] o = null;
            this.currentResourceTask = new CraftInInventoryTask(
               new RecipeTarget(Items.WHEAT, 99999999, CraftingRecipe.newShapedRecipe("wheat", new Item[][]{{Items.HAY_BLOCK}, o, o, o}, 9)), false, false
            );
            return this.currentResourceTask;
         }
      } else {
         for (Item item : ITEMS_TO_PICK_UP) {
            Task t = this.pickupTaskOrNull(mod, item, this.limit(Double.POSITIVE_INFINITY));
            if (t != null) {
               this.setDebugState("Picking up Food: " + item.getDescriptionId());
               this.currentResourceTask = t;
               return this.currentResourceTask;
            }
         }

         for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
            Task t = this.pickupTaskOrNull(mod, cookable.getRaw(), this.limit(20.0));
            if (t == null) {
               t = this.pickupTaskOrNull(mod, cookable.getCooked(), this.limit(40.0));
            }

            if (t != null) {
               this.setDebugState("Picking up Cookable food");
               this.currentResourceTask = t;
               return this.currentResourceTask;
            }
         }

         Task hayTaskBlock = this.nearbyOnly() ? null : this.pickupBlockTaskOrNull(mod, Blocks.HAY_BLOCK, Items.HAY_BLOCK, 300.0);
         if (hayTaskBlock != null) {
            this.setDebugState("Collecting Hay");
            this.currentResourceTask = hayTaskBlock;
            return this.currentResourceTask;
         }

         for (CollectFoodTask.CropTarget target : this.nearbyOnly() ? new CollectFoodTask.CropTarget[0] : CROPS) {
            Task t = this.pickupBlockTaskOrNull(mod, target.cropBlock, target.cropItem, blockPos -> {
               BlockState s = mod.getWorld().getBlockState(blockPos);
               Block b = s.getBlock();
               if (b instanceof CropBlock) {
                  boolean isWheat = !(b instanceof PotatoBlock) && !(b instanceof CarrotBlock) && !(b instanceof BeetrootBlock);
                  if (isWheat) {
                     if (!mod.getChunkTracker().isChunkLoaded(blockPos)) {
                        return false;
                     }

                     CropBlock crop = (CropBlock)b;
                     return crop.isMaxAge(s);
                  }
               }

               return WorldHelper.canBreak(blockPos);
            }, 96.0);
            if (t != null) {
               this.setDebugState("Harvesting " + target.cropItem.getDescriptionId());
               this.currentResourceTask = t;
               return this.currentResourceTask;
            }
         }

         double bestScore = 0.0;
         Entity bestEntity = null;
         Item bestRawFood = null;
         Predicate<Entity> grownUp = entity -> entity instanceof LivingEntity livingEntity && !livingEntity.isBaby();
         Predicate<Entity> notBaby = !this.nearbyOnly()
            ? grownUp
            : grownUp.and(entity -> !owned(entity) && entity.distanceTo(mod.getPlayer()) <= this.range);

         for (CollectFoodTask.CookableFoodTarget cookable : COOKABLE_FOODS) {
            if (mod.getEntityTracker().entityFound(cookable.mobToKill)) {
               Optional<Entity> nearest = mod.getEntityTracker().getClosestEntity(mod.getPlayer().position(), notBaby, cookable.mobToKill);
               if (!nearest.isEmpty()) {
                  int hungerPerformance = cookable.getCookedUnits();
                  double sqDistance = nearest.get().distanceToSqr(mod.getPlayer());
                  double score = 100.0 * hungerPerformance / sqDistance;
                  if (cookable.isFish()) {
                     score = 0.0;
                  }

                  if (score > bestScore) {
                     bestScore = score;
                     bestEntity = nearest.get();
                     bestRawFood = cookable.getRaw();
                  }
               }
            }
         }

         if (bestEntity != null) {
            this.setDebugState("Killing " + bestEntity.getType().getDescriptionId());
            this.currentResourceTask = this.killTaskOrNull(bestEntity, notBaby, bestRawFood);
            return this.currentResourceTask;
         }

         Task berryPickup = this.nearbyOnly() ? null : this.pickupBlockTaskOrNull(mod, Blocks.SWEET_BERRY_BUSH, Items.SWEET_BERRIES, 96.0);
         if (berryPickup != null) {
            this.setDebugState("Getting sweet berries (no better foods are present)");
            this.currentResourceTask = berryPickup;
            return this.currentResourceTask;
         }
      }

      if (this.nearbyOnly()) {
         // Nothing within range: don't wander off looking (the food chain says so and tries again later).
         this.nothingNearby = true;
         this.setDebugState("No food within " + (int)this.range + " blocks");
         return null;
      }

      this.setDebugState("Searching...");
      return new TimeoutWanderTask();
   }

   static void blackListChickenJockeys(AltoClef mod) {
      if (mod.getEntityTracker().entityFound(Chicken.class)) {
         Optional<Entity> chickens = mod.getEntityTracker().getClosestEntity(Chicken.class);
         if (chickens.isPresent()) {
            for (Entity entity : mod.getWorld().entitiesForRendering()) {
               if ((entity instanceof Monster || entity instanceof Slime)
                  && chickens.get().hasPassenger(entity)
                  && mod.getEntityTracker().isEntityReachable(chickens.get())) {
                  // Said once per chicken (it used to say it every tick while the jockey was around).
                  if (jockeysTold.size() > 256) {
                     jockeysTold.clear();
                  }

                  if (jockeysTold.add(chickens.get().getId())) {
                     Debug.logMessage("Blacklisting chicken jockey.");
                  }

                  mod.getEntityTracker().requestEntityUnreachable(chickens.get());
               }
            }
         }
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   public boolean isFinished() {
      return StorageHelper.calculateInventoryFoodScore() >= this.unitsNeeded;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof CollectFoodTask task ? task.unitsNeeded == this.unitsNeeded : false;
   }

   @Override
   protected String toDebugString() {
      return "Collect " + this.unitsNeeded + " units of food.";
   }

   private Task pickupBlockTaskOrNull(AltoClef mod, Block blockToCheck, Item itemToGrab, Predicate<BlockPos> accept, double maxRange) {
      Predicate<BlockPos> acceptPlus = blockPos -> !WorldHelper.canBreak(blockPos) ? false : accept.test(blockPos);
      Optional<BlockPos> nearestBlock = mod.getBlockScanner().getNearestBlock(mod.getPlayer().position(), acceptPlus, blockToCheck);
      if (nearestBlock.isPresent() && !nearestBlock.get().closerToCenterThan(mod.getPlayer().position(), maxRange)) {
         nearestBlock = Optional.empty();
      }

      Optional<ItemEntity> nearestDrop = Optional.empty();
      if (mod.getEntityTracker().itemDropped(itemToGrab)) {
         nearestDrop = mod.getEntityTracker().getClosestItemDrop(mod.getPlayer().position(), itemToGrab);
      }

      if (nearestDrop.isPresent()) {
         return this.pickupTaskOrNull(mod, itemToGrab);
      } else {
         return nearestBlock.isPresent() ? new DoToClosestBlockTask(DestroyBlockTask::new, acceptPlus, blockToCheck) : null;
      }
   }

   private Task pickupBlockTaskOrNull(AltoClef mod, Block blockToCheck, Item itemToGrab, double maxRange) {
      return this.pickupBlockTaskOrNull(mod, blockToCheck, itemToGrab, toAccept -> true, maxRange);
   }

   private Task killTaskOrNull(Entity entity, Predicate<Entity> entityPredicate, Item itemToGrab) {
      return new KillAndLootTask(entity.getClass(), entityPredicate, new ItemTarget(itemToGrab, 1));
   }

   private Task pickupTaskOrNull(AltoClef mod, Item itemToGrab, double maxRange) {
      Optional<ItemEntity> nearestDrop = Optional.empty();
      if (mod.getEntityTracker().itemDropped(itemToGrab)) {
         nearestDrop = mod.getEntityTracker().getClosestItemDrop(mod.getPlayer().position(), itemToGrab);
      }

      if (nearestDrop.isPresent() && nearestDrop.get().closerThan(mod.getPlayer(), maxRange)) {
         if (mod.getItemStorage().getSlotsThatCanFitInPlayerInventory(nearestDrop.get().getItem(), false).isEmpty()) {
            Optional<Slot> slot = StorageHelper.getGarbageSlot(mod);
            if (slot.isPresent()) {
               ItemStack stack = StorageHelper.getItemStackInSlot(slot.get());
               if (ItemVer.isFood(stack.getItem())) {
                  int inventoryCost = ItemVer.getFoodComponent(stack.getItem()).getHunger() * stack.getCount();
                  double hunger = 0.0;
                  if (ItemVer.isFood(itemToGrab)) {
                     hunger = ItemVer.getFoodComponent(itemToGrab).getHunger();
                  } else if (itemToGrab.equals(Items.WHEAT)) {
                     hunger += ItemVer.getFoodComponent(Items.BREAD).getHunger() / 3.0;
                  } else {
                     mod.log("unknown food item: " + itemToGrab);
                  }

                  int groundCost = (int)(hunger * nearestDrop.get().getItem().getCount());
                  if (inventoryCost > groundCost) {
                     return null;
                  }
               }
            }
         }

         return new PickupDroppedItemTask(new ItemTarget(itemToGrab), true);
      } else {
         return null;
      }
   }

   private Task pickupTaskOrNull(AltoClef mod, Item itemToGrab) {
      return this.pickupTaskOrNull(mod, itemToGrab, Double.POSITIVE_INFINITY);
   }

   public static class CookableFoodTarget {
      public String rawFood;
      public String cookedFood;
      public Class mobToKill;

      public CookableFoodTarget(String rawFood, String cookedFood, Class mobToKill) {
         this.rawFood = rawFood;
         this.cookedFood = cookedFood;
         this.mobToKill = mobToKill;
      }

      public CookableFoodTarget(String rawFood, Class mobToKill) {
         this(rawFood, "cooked_" + rawFood, mobToKill);
      }

      public Item getRaw() {
         return ((Item[])Objects.requireNonNull(TaskCatalogue.getItemMatches(this.rawFood)))[0];
      }

      public Item getCooked() {
         return ((Item[])Objects.requireNonNull(TaskCatalogue.getItemMatches(this.cookedFood)))[0];
      }

      public int getCookedUnits() {
         assert ItemVer.getFoodComponent(this.getCooked()) != null;
         return ItemVer.getFoodComponent(this.getCooked()).getHunger();
      }

      public boolean isFish() {
         return false;
      }
   }

   private static class CookableFoodTargetFish extends CollectFoodTask.CookableFoodTarget {
      public CookableFoodTargetFish(String rawFood, Class mobToKill) {
         super(rawFood, mobToKill);
      }

      @Override
      public boolean isFish() {
         return true;
      }
   }

   public static class CropTarget {
      public Item cropItem;
      public Block cropBlock;

      public CropTarget(Item cropItem, Block cropBlock) {
         this.cropItem = cropItem;
         this.cropBlock = cropBlock;
      }
   }
}
