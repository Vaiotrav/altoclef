package adris.altoclef.tasks.entity;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.RunAwayFromCreepersTask;
import adris.altoclef.tasks.movement.TimeoutWanderTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.HuntTargets;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;

/**
 * Kill {@code count} mobs that match a predicate, closest first.
 *
 * <ul>
 *   <li>Never targets anything {@link HuntTargets#isProtected(Entity)} rejects (players, villagers,
 *       golems, tamed pets, name-tagged mobs), whatever the predicate says.</li>
 *   <li>Mob defense keeps running: this is a normal user task, so MobDefenseChain can still interrupt it.</li>
 *   <li>Creepers: as soon as any creeper within {@link #CREEPER_DANGER_RADIUS} starts to fuse, the bot backs off
 *       to {@link #CREEPER_SAFE_DISTANCE} (outside the blast radius) and only re-engages once it has calmed down.</li>
 *   <li>A kill only counts when the target is seen dying close to the bot; despawns, unloads and creeper
 *       self-explosions do not count.</li>
 * </ul>
 *
 * Reusable: give it any predicate (e.g. "creepers inside this farm region") and optionally disable wandering.
 */
public class HuntEntitiesTask extends Task {
   public static final double CREEPER_DANGER_RADIUS = 7.0;
   public static final double CREEPER_SAFE_DISTANCE = 8.0;
   private static final double KILL_CREDIT_RANGE = 12.0;

   private final Predicate<Entity> matcher;
   private final String label;
   private final int targetCount;
   private final double searchRange;
   private final boolean wanderWhenNoneFound;
   private int killed = 0;
   private Entity current;
   private TimeoutWanderTask wanderTask;

   public HuntEntitiesTask(Predicate<Entity> matcher, String label, int targetCount, double searchRange, boolean wanderWhenNoneFound) {
      this.matcher = matcher;
      this.label = label;
      this.targetCount = Math.max(1, targetCount);
      this.searchRange = searchRange;
      this.wanderWhenNoneFound = wanderWhenNoneFound;
   }

   public HuntEntitiesTask(net.minecraft.world.entity.EntityType<?> type, int targetCount) {
      this(e -> e.getType() == type, HuntTargets.typeName(type), targetCount, 128.0, true);
   }

   public int getKilled() {
      return this.killed;
   }

   public int getTargetCount() {
      return this.targetCount;
   }

   @Override
   protected void onStart() {
      this.current = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      this.updateKillCount(mod);
      if (this.isFinished()) {
         this.setDebugState("Done");
         return null;
      }

      // Respect creeper blast radius, whether or not the creeper is our target.
      Creeper fusing = this.closestFusingCreeper(mod);
      if (fusing != null) {
         this.setDebugState("Backing off from fusing creeper");
         return new RunAwayFromCreepersTask(CREEPER_SAFE_DISTANCE);
      }

      if (this.current == null || !this.isValidTarget(mod, this.current)) {
         this.current = this.findClosest(mod);
      }

      if (this.current == null) {
         if (!this.wanderWhenNoneFound) {
            this.setDebugState("No " + this.label + " nearby, waiting");
            return null;
         }

         this.setDebugState("Searching for " + this.label);
         if (this.wanderTask == null) {
            this.wanderTask = new TimeoutWanderTask(true);
         }

         return this.wanderTask;
      }

      this.setDebugState("Killing " + this.label + " (" + this.killed + "/" + this.targetCount + ")");
      return new KillEntityTask(this.current);
   }

   private void updateKillCount(AltoClef mod) {
      if (this.current == null) {
         return;
      }

      if (this.current instanceof LivingEntity living && living.isDeadOrDying()) {
         if (living.distanceTo(mod.getPlayer()) <= KILL_CREDIT_RANGE) {
            this.killed++;
            mod.log("Hunt: killed " + this.label + " (" + this.killed + "/" + this.targetCount + ")");
         }

         this.current = null;
      } else if (!this.current.isAlive()) {
         // Despawned, unloaded or exploded: not a kill.
         this.current = null;
      }
   }

   private boolean isValidTarget(AltoClef mod, Entity entity) {
      return entity.isAlive()
         && !HuntTargets.isProtected(entity)
         && this.matcher.test(entity)
         && mod.getEntityTracker().isEntityReachable(entity)
         && entity.distanceTo(mod.getPlayer()) <= this.searchRange;
   }

   private Entity findClosest(AltoClef mod) {
      if (Minecraft.getInstance().level == null) {
         return null;
      }

      Entity best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (Entity entity : Minecraft.getInstance().level.entitiesForRendering()) {
         if (entity != mod.getPlayer() && this.isValidTarget(mod, entity)) {
            double d = entity.distanceToSqr(mod.getPlayer());
            if (d < bestDist) {
               bestDist = d;
               best = entity;
            }
         }
      }

      return best;
   }

   private Creeper closestFusingCreeper(AltoClef mod) {
      Creeper result = null;
      double bestDist = CREEPER_DANGER_RADIUS * CREEPER_DANGER_RADIUS;

      for (Creeper creeper : mod.getEntityTracker().getTrackedEntities(Creeper.class)) {
         if (creeper != null && creeper.isAlive() && creeper.getSwelling(1.0F) > 0.001F) {
            double d = creeper.distanceToSqr(mod.getPlayer());
            if (d < bestDist) {
               bestDist = d;
               result = creeper;
            }
         }
      }

      return result;
   }

   @Override
   public boolean isFinished() {
      return this.killed >= this.targetCount;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof HuntEntitiesTask task
         && Objects.equals(task.label, this.label)
         && task.targetCount == this.targetCount
         && task.matcher == this.matcher;
   }

   @Override
   protected String toDebugString() {
      return "Hunting " + this.targetCount + " " + this.label + " (" + this.killed + " killed)";
   }
}
