package adris.altoclef.tasks.movement;

import adris.altoclef.AltoClef;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.baritone.GoalFollowEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Path toward a (moving) entity with Baritone and keep re-pathing as it moves. Unlike {@link GetToEntityTask} it never
 * wanders off on its own when stuck: the caller decides when to give up (e.g. hunting skips a target after a few
 * seconds without progress). Baritone sprints while following the path.
 */
public class ChaseEntityTask extends Task {
   private static final double REPATH_MOVED_SQ = 2.0 * 2.0;
   private static final int MIN_REPATH_TICKS = 5;
   private final Entity entity;
   private final double closeEnough;
   private Vec3 pathedTo;
   private int ticksSincePath;

   public ChaseEntityTask(Entity entity, double closeEnough) {
      this.entity = entity;
      this.closeEnough = closeEnough;
   }

   @Override
   protected void onStart() {
      this.pathedTo = null;
      this.ticksSincePath = 0;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      this.ticksSincePath++;
      boolean active = mod.getClientBaritone().getCustomGoalProcess().isActive();
      boolean moved = this.pathedTo != null && this.pathedTo.distanceToSqr(this.entity.position()) > REPATH_MOVED_SQ;
      if (this.pathedTo == null || (!active || moved) && this.ticksSincePath >= MIN_REPATH_TICKS) {
         mod.getClientBaritone().getCustomGoalProcess().setGoalAndPath(new GoalFollowEntity(this.entity, this.closeEnough));
         this.pathedTo = this.entity.position();
         this.ticksSincePath = 0;
      }

      this.setDebugState("Chasing " + this.entity.getType().getDescriptionId());
      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = AltoClef.getInstance();
      mod.getClientBaritone().getCustomGoalProcess().onLostControl();
      mod.getClientBaritone().getPathingBehavior().forceCancel();
   }

   @Override
   public boolean isFinished() {
      return !this.entity.isAlive();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof ChaseEntityTask task && task.entity == this.entity && Math.abs(task.closeEnough - this.closeEnough) < 0.1;
   }

   @Override
   protected String toDebugString() {
      return "Chase " + this.entity.getType().getDescriptionId();
   }
}
