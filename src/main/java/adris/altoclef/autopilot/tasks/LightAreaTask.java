package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.core.TorchPlanner;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasks.movement.GetWithinRangeOfBlockTask;
import adris.altoclef.tasksystem.Task;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Puts torches around home until no surface spot within the radius is dark enough for monsters to spawn. */
public final class LightAreaTask extends Task {
   private final BlockPos center;
   private final int radius;
   private List<BlockPos> torches;
   private BlockPos target;
   private long planAt;
   private int placed;

   public LightAreaTask(BlockPos center, int radius) {
      this.center = center;
      this.radius = radius;
   }

   private void replan() {
      AltoClef mod = AltoClef.getInstance();
      List<int[]> dark = DarkSpots.find(mod.getWorld(), this.center, this.radius);
      this.torches = new ArrayList<>();
      for (int[] p : TorchPlanner.plan(dark, this.center.getX(), this.center.getY(), this.center.getZ(), TorchPlanner.DEFAULT_COVER)) {
         this.torches.add(new BlockPos(p[0], p[1], p[2]));
      }

      this.planAt = System.currentTimeMillis();
   }

   @Override
   protected void onStart() {
      this.torches = null;
      this.target = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.torches == null || System.currentTimeMillis() - this.planAt > 20_000L) {
         if (Math.sqrt(mod.getPlayer().blockPosition().distSqr(this.center)) > this.radius + 16) {
            this.setDebugState("Going home");
            return new GetWithinRangeOfBlockTask(this.center, 4);
         }

         this.replan();
      }

      if (this.target != null && mod.getWorld().getBlockState(this.target).getBlock() == Blocks.TORCH) {
         this.torches.remove(this.target);
         this.target = null;
         this.placed++;
      }

      if (this.torches.isEmpty()) {
         return null;
      }

      int have = mod.getItemStorage().getItemCount(Items.TORCH);
      if (have <= 0) {
         this.setDebugState("Making torches");
         return TaskCatalogue.getItemTask("torch", Math.min(64, this.torches.size() + 4));
      }

      if (this.target == null || !mod.getWorld().getBlockState(this.target).isAir()) {
         this.target = this.torches.get(0);
         if (!mod.getWorld().getBlockState(this.target).isAir()) {
            this.torches.remove(0);
            this.target = null;
            return null;
         }
      }

      this.setDebugState("Placing torches (" + this.torches.size() + " left)");
      return new PlaceBlockTask(this.target, Blocks.TORCH);
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.torches != null && this.torches.isEmpty();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Lighting up home";
   }
}
