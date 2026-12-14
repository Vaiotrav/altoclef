package adris.altoclef.chains;

import adris.altoclef.AltoClef;
import adris.altoclef.Settings;
import adris.altoclef.multiversion.FoodComponentWrapper;
import adris.altoclef.multiversion.item.ItemVer;
import adris.altoclef.tasks.resources.CollectFoodTask;
import adris.altoclef.tasks.speedrun.DragonBreathTracker;
import adris.altoclef.tasksystem.ITaskEatsOnlyWhenHungry;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.tasksystem.TaskRunner;
import adris.altoclef.util.helpers.ConfigHelper;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.LookHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import adris.altoclef.util.slots.PlayerSlot;
import baritone.api.utils.input.Input;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import adris.altoclef.util.Tuple;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class FoodChain extends SingleTaskChain {
   private static FoodChain.FoodChainConfig config;
   private static boolean hasFood;
   private final DragonBreathTracker dragonBreathTracker = new DragonBreathTracker();
   private boolean isTryingToEat = false;
   private boolean requestFillup = false;
   private boolean needsFood = false;
   private Optional<Item> cachedPerfectFood = Optional.empty();
   private boolean shouldStop = false;
   /** Hunger level at or below which the bot eats while an {@link ITaskEatsOnlyWhenHungry} task (e.g. a hunt) runs. */
   public static final int LOW_HUNGER_ONLY_EAT_AT = 12;

   public FoodChain(TaskRunner runner) {
      super(runner);
   }

   @Override
   protected void onTaskFinish(AltoClef mod) {
   }

   /**
    * True while the user task (or one of its subtasks) is an {@link ITaskEatsOnlyWhenHungry}, even while another chain
    * has briefly taken over: then eat only when hunger is low, eat just enough (no fill-up to 20) and never leave the
    * task to go collect food.
    */
   public static boolean isLowHungerOnly() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || mod.getUserTaskChain() == null) {
         return false;
      }

      Task task = mod.getUserTaskChain().getCurrentTask();
      return task != null && !task.isFinished() && !task.stopped() && task.thisOrChildSatisfies(t -> t instanceof ITaskEatsOnlyWhenHungry);
   }

   private void startEat(AltoClef mod, Item food) {
      if (mod.getPlayer().isBlocking()) {
         mod.log("want to eat, trying to stop shielding...");
         mod.getInputControls().release(Input.CLICK_RIGHT);
      } else {
         this.isTryingToEat = true;
         this.requestFillup = !isLowHungerOnly();
         mod.getSlotHandler().forceEquipItem(new Item[]{food}, true);
         mod.getInputControls().hold(Input.CLICK_RIGHT);
         mod.getExtraBaritoneSettings().setInteractionPaused(true);
      }
   }

   private void stopEat() {
      if (this.isTryingToEat) {
         AltoClef altoClef = AltoClef.getInstance();
         if (!altoClef.getItemStorage().hasItem(Items.SHIELD) && !altoClef.getItemStorage().hasItemInOffhand(Items.SHIELD)) {
            this.isTryingToEat = false;
            this.requestFillup = false;
         } else if (StorageHelper.getItemStackInSlot(PlayerSlot.OFFHAND_SLOT).getItem() != Items.SHIELD) {
            altoClef.getSlotHandler().forceEquipItemToOffhand(Items.SHIELD);
         } else {
            this.isTryingToEat = false;
            this.requestFillup = false;
         }

         altoClef.getInputControls().release(Input.CLICK_RIGHT);
         altoClef.getExtraBaritoneSettings().setInteractionPaused(false);
      }
   }

   public boolean isTryingToEat() {
      return this.isTryingToEat;
   }

   @Override
   public float getPriority() {
      AltoClef mod = AltoClef.getInstance();
      if (WorldHelper.isInNetherPortal()) {
         this.stopEat();
         return Float.NEGATIVE_INFINITY;
      }

      if (!mod.getMobDefenseChain().isPuttingOutFire()
         && !mod.getMobDefenseChain().isShielding()
         && !mod.getPlayer().isBlocking()
         && !mod.getMobDefenseChain().isDoingAcrobatics()) {
         this.dragonBreathTracker.updateBreath(mod);

         for (BlockPos playerIn : WorldHelper.getBlocksTouchingPlayer()) {
            if (this.dragonBreathTracker.isTouchingDragonBreath(playerIn)) {
               this.stopEat();
               return Float.NEGATIVE_INFINITY;
            }
         }

         if (!mod.getModSettings().isAutoEat()) {
            this.stopEat();
            return Float.NEGATIVE_INFINITY;
         }

         if (mod.getPlayer().isInLava()) {
            this.stopEat();
            return Float.NEGATIVE_INFINITY;
         }

         if (mod.getMLGBucketChain().doneMLG() && !mod.getMLGBucketChain().isFalling(mod) && !mod.getPlayer().isBlocking() && !this.shouldStop) {
            Tuple<Integer, Optional<Item>> calculation = this.calculateFood(mod);
            int cachedFoodScore = (Integer)calculation.getA();
            this.cachedPerfectFood = (Optional<Item>)calculation.getB();
            hasFood = cachedFoodScore > 0;
            if (this.requestFillup && (isLowHungerOnly() || mod.getPlayer().getFoodData().getFoodLevel() >= 20)) {
               this.requestFillup = false;
            }

            if (!hasFood) {
               this.requestFillup = false;
            }

            if (hasFood
               && (this.needsToEat() || this.requestFillup)
               && this.cachedPerfectFood.isPresent()
               && !mod.getMLGBucketChain().isChorusFruiting()
               && !mod.getPlayer().isBlocking()) {
               Item toUse = this.cachedPerfectFood.get();
               if (!LookHelper.tryAvoidingInteractable(mod)) {
                  return Float.NEGATIVE_INFINITY;
               }

               this.startEat(mod, toUse);
            } else {
               this.stopEat();
            }

            Settings settings = mod.getModSettings();
            if (!isLowHungerOnly() && (this.needsFood || cachedFoodScore < settings.getMinimumFoodAllowed())) {
               this.needsFood = cachedFoodScore < settings.getFoodUnitsToCollect();
               if (cachedFoodScore < settings.getFoodUnitsToCollect()) {
                  this.setTask(new CollectFoodTask(settings.getFoodUnitsToCollect()));
                  return 55.0F;
               }
            }

            return Float.NEGATIVE_INFINITY;
         } else {
            this.stopEat();
            return Float.NEGATIVE_INFINITY;
         }
      } else {
         this.stopEat();
         return Float.NEGATIVE_INFINITY;
      }
   }

   private boolean areEnemiesNearby(AltoClef mod) {
      for (Entity entity : mod.getEntityTracker().getCloseEntities()) {
         if (entity instanceof Monster hostile && hostile.distanceTo(mod.getPlayer()) < (this.isTryingToEat ? 14 : 7)) {
            return true;
         }
      }

      return false;
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   public String getName() {
      return "Food";
   }

   @Override
   protected void onStop() {
      super.onStop();
      this.stopEat();
   }

   public boolean needsToEat() {
      if (this.hasFood() && !this.shouldStop) {
         LocalPlayer player = Minecraft.getInstance().player;
         assert player != null;
         int foodLevel = player.getFoodData().getFoodLevel();
         float health = player.getHealth();
         if (foodLevel >= 20) {
            return false;
         } else if (isLowHungerOnly()) {
            // Hunting: a bite when hunger is low, or when nearly dead and hungry enough that health won't regenerate.
            return foodLevel <= LOW_HUNGER_ONLY_EAT_AT || health <= 6.0F && foodLevel < 18;
         } else if (health <= 10.0F) {
            return true;
         } else if (player.isOnFire() || player.hasEffect(MobEffects.WITHER) || health < config.alwaysEatWhenWitherOrFireAndHealthBelow) {
            return true;
         } else if (foodLevel <= config.alwaysEatWhenBelowHunger) {
            return true;
         } else if (health < config.alwaysEatWhenBelowHealth) {
            return true;
         } else if (foodLevel < config.alwaysEatWhenBelowHungerAndPerfectFit && this.cachedPerfectFood.isPresent()) {
            int need = 20 - foodLevel;
            Item best = this.cachedPerfectFood.get();
            int fills = ItemVer.getFoodComponent(best) != null ? ItemVer.getFoodComponent(best).getHunger() : -1;
            return fills == need;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private Tuple<Integer, Optional<Item>> calculateFood(AltoClef mod) {
      Item bestFood = null;
      double bestFoodScore = Double.NEGATIVE_INFINITY;
      int foodTotal = 0;
      LocalPlayer player = mod.getPlayer();
      float health = player != null ? player.getHealth() : 20.0F;
      float hunger = player != null ? player.getFoodData().getFoodLevel() : 20.0F;
      float saturation = player != null ? player.getFoodData().getSaturationLevel() : 20.0F;

      for (ItemStack stack : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
         if (ItemVer.isFood(stack) && ItemHelper.canThrowAwayStack(mod, stack) && stack.getItem() != Items.SPIDER_EYE) {
            FoodComponentWrapper food = ItemVer.getFoodComponent(stack.getItem());
            assert food != null;
            float hungerIfEaten = Math.min(hunger + food.getHunger(), 20.0F);
            float saturationIfEaten = Math.min(hungerIfEaten, saturation + food.getSaturationModifier());
            float gainedSaturation = saturationIfEaten - saturation;
            float gainedHunger = hungerIfEaten - hunger;
            float hungerNotFilled = 20.0F - hungerIfEaten;
            float saturationWasted = food.getSaturationModifier() - gainedSaturation;
            float hungerWasted = food.getHunger() - gainedHunger;
            boolean prioritizeSaturation = health < config.prioritizeSaturationWhenBelowHealth;
            float saturationGoodScore = prioritizeSaturation ? gainedSaturation * config.foodPickPrioritizeSaturationSaturationMultiplier : gainedSaturation;
            float saturationLossPenalty = prioritizeSaturation ? 0.0F : saturationWasted * config.foodPickSaturationWastePenaltyMultiplier;
            float hungerLossPenalty = hungerWasted * config.foodPickHungerWastePenaltyMultiplier;
            float hungerNotFilledPenalty = hungerNotFilled * config.foodPickHungerNotFilledPenaltyMultiplier;
            float score = saturationGoodScore - saturationLossPenalty - hungerLossPenalty - hungerNotFilledPenalty;
            if (stack.getItem() == Items.ROTTEN_FLESH) {
               score -= config.foodPickRottenFleshPenalty;
            }

            if (score > bestFoodScore) {
               bestFoodScore = score;
               bestFood = stack.getItem();
            }

            foodTotal += Objects.requireNonNull(ItemVer.getFoodComponent(stack.getItem())).getHunger() * stack.getCount();
         }
      }

      return new Tuple(foodTotal, Optional.ofNullable(bestFood));
   }

   public boolean needsToEatCritical() {
      return false;
   }

   public boolean hasFood() {
      return hasFood;
   }

   public void shouldStop(boolean shouldStopInput) {
      this.shouldStop = shouldStopInput;
   }

   public boolean isShouldStop() {
      return this.shouldStop;
   }

   static {
      ConfigHelper.loadConfig(
         "configs/food_chain_settings.json", FoodChain.FoodChainConfig::new, FoodChain.FoodChainConfig.class, newConfig -> config = newConfig
      );
   }

   static class FoodChainConfig {
      public int alwaysEatWhenWitherOrFireAndHealthBelow = 6;
      public int alwaysEatWhenBelowHunger = 10;
      public int alwaysEatWhenBelowHealth = 14;
      public int alwaysEatWhenBelowHungerAndPerfectFit = 15;
      public int prioritizeSaturationWhenBelowHealth = 8;
      public float foodPickPrioritizeSaturationSaturationMultiplier = 8.0F;
      public float foodPickSaturationWastePenaltyMultiplier = 1.0F;
      public float foodPickHungerWastePenaltyMultiplier = 2.0F;
      public float foodPickHungerNotFilledPenaltyMultiplier = 1.0F;
      public float foodPickRottenFleshPenalty = 100.0F;
      public float runDontEatMaxHealth = 3.0F;
      public int runDontEatMaxHunger = 3;
      public int canTankHitsAndEatArmor = 15;
      public int canTankHitsAndEatMaxHunger = 3;
   }
}
