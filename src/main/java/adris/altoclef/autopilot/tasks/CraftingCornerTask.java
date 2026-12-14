package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.tasks.construction.PlaceBlockNearbyTask;
import adris.altoclef.tasks.movement.GetWithinRangeOfBlockTask;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** A crafting table next to home. */
public final class CraftingCornerTask extends Task {
   private final BlockPos home;

   public CraftingCornerTask(BlockPos home) {
      this.home = home;
   }

   /** The crafting table within {@code range} blocks of {@code center}, or null. */
   public static BlockPos find(Level level, BlockPos center, int range) {
      if (level == null || center == null) {
         return null;
      }

      for (BlockPos p : BlockPos.betweenClosed(center.offset(-range, -3, -range), center.offset(range, 3, range))) {
         if (level.isLoaded(p) && level.getBlockState(p).getBlock() == Blocks.CRAFTING_TABLE) {
            return p.immutable();
         }
      }

      return null;
   }

   @Override
   protected void onStart() {
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (find(mod.getWorld(), this.home, 6) != null) {
         return null;
      }

      if (!mod.getItemStorage().hasItem(Items.CRAFTING_TABLE)) {
         this.setDebugState("Making a crafting table");
         return TaskCatalogue.getItemTask("crafting_table", 1);
      }

      if (Math.sqrt(mod.getPlayer().blockPosition().distSqr(this.home)) > 3) {
         this.setDebugState("Going home");
         return new GetWithinRangeOfBlockTask(this.home, 2);
      }

      this.setDebugState("Placing the crafting table");
      return new PlaceBlockNearbyTask(Blocks.CRAFTING_TABLE);
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return find(AltoClef.getInstance().getWorld(), this.home, 6) != null;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Crafting corner";
   }
}
