package adris.altoclef.bank;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@code @furnaces build [n]}: a row of n furnaces starting two blocks in front of the player along their facing,
 * then one chest at the end of the row, all at foot level. Gaps in the ground are filled with a throwaway block first.
 * Gathers furnaces/chest (and so cobblestone/planks) when missing. Saves the bank when done.
 */
public class BuildFurnaceBankTask extends Task {
   private static final Block[] FLOOR = new Block[]{Blocks.COBBLESTONE, Blocks.DIRT, Blocks.STONE, Blocks.COBBLED_DEEPSLATE, Blocks.NETHERRACK};
   private final int count;
   private final List<BlockPos> furnaces = new ArrayList<>();
   private BlockPos chest;
   private Direction facing;
   private boolean saved;

   public BuildFurnaceBankTask(int count) {
      this.count = Math.max(1, Math.min(64, count));
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      if (this.facing == null) {
         this.facing = mod.getPlayer().getDirection();
         BlockPos origin = mod.getPlayer().blockPosition().relative(this.facing, 2);
         for (int i = 0; i < this.count; i++) {
            this.furnaces.add(origin.relative(this.facing, i));
         }

         this.chest = origin.relative(this.facing, this.count);
         Debug.logMessage("Furnace bank: " + this.count + " furnaces from " + origin.toShortString() + " towards " + this.facing.getName()
            + ", chest at " + this.chest.toShortString());
      }

      mod.getBehaviour().push();
      mod.getBehaviour().avoidBlockBreaking(pos -> this.furnaces.contains(pos) || pos.equals(this.chest));
      mod.getBehaviour().addProtectedItems(Items.FURNACE, Items.CHEST);
   }

   private static boolean placeable(BlockState state) {
      return state.isAir() || state.canBeReplaced();
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      int furnacesMissing = 0;
      for (BlockPos p : this.furnaces) {
         if (mod.getWorld().getBlockState(p).getBlock() != Blocks.FURNACE) {
            furnacesMissing++;
         }
      }

      boolean chestMissing = mod.getWorld().getBlockState(this.chest).getBlock() != Blocks.CHEST;
      if (furnacesMissing > 0 && mod.getItemStorage().getItemCount(Items.FURNACE) < furnacesMissing) {
         this.setDebugState("Getting " + furnacesMissing + " furnaces");
         return TaskCatalogue.getItemTask("furnace", furnacesMissing);
      }

      if (chestMissing && !mod.getItemStorage().hasItem(Items.CHEST)) {
         this.setDebugState("Getting a chest");
         return TaskCatalogue.getItemTask("chest", 1);
      }

      List<BlockPos> all = new ArrayList<>(this.furnaces);
      all.add(this.chest);
      for (BlockPos p : all) {
         Block want = p.equals(this.chest) ? Blocks.CHEST : Blocks.FURNACE;
         BlockState state = mod.getWorld().getBlockState(p);
         if (state.getBlock() == want) {
            continue;
         }

         if (!WorldHelper.isSolidBlock(p.below())) {
            this.setDebugState("Levelling ground under " + p.toShortString());
            return new PlaceBlockTask(p.below(), FLOOR, true, true);
         }

         if (!placeable(state)) {
            this.setDebugState("Clearing " + p.toShortString());
            return new DestroyBlockTask(p);
         }

         if (want == Blocks.CHEST && WorldHelper.isSolidBlock(p.above())) {
            this.setDebugState("Clearing above chest");
            return new DestroyBlockTask(p.above());
         }

         this.setDebugState("Placing " + (want == Blocks.CHEST ? "chest" : "furnace") + " at " + p.toShortString());
         return new PlaceBlockTask(p, want);
      }

      if (!this.saved) {
         this.saved = true;
         FurnaceBank.get().set(WorldHelper.getCurrentDimension(), this.furnaces, List.of(this.chest), this.facing.getStepX(), this.facing.getStepZ());
         Debug.logMessage("Furnace bank saved: " + this.furnaces.size() + " furnaces + 1 chest (altoclef/" + FurnaceBank.FILE + ").");
      }

      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   public boolean isFinished() {
      return this.saved;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof BuildFurnaceBankTask t && t.count == this.count;
   }

   @Override
   protected String toDebugString() {
      return "Building furnace bank (" + this.count + " furnaces)";
   }
}
