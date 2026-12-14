package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.plan.WallPlanner;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.WorldHelper;
import baritone.api.utils.input.Input;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * {@code @depot expand [n]}: crafts n double chests and places them in a straight wall next to the depot (2-block
 * aisle in between, chests facing the aisle). Later expansions continue the same wall. Each chest is placed from the
 * aisle by clicking the floor, so it faces the aisle and the second half joins the first into a double chest.
 */
public class DepotExpandTask extends Task {
   private static final long CELL_TIMEOUT_MS = 45_000L;
   private final int pairs;
   private WallPlanner.Plan plan;
   private int index;
   private long cellStartMs;
   private boolean finished;
   private String failure;
   private int placed;
   /** The job journal line of an {@code @depot expand} command (kept up to date so a resume places only what is left). */
   private String journalLine;

   public DepotExpandTask(int pairs) {
      this.pairs = Math.max(1, Math.min(16, pairs));
   }

   public DepotExpandTask journal(String line) {
      this.journalLine = line;
      return this;
   }

   public String failure() {
      return this.failure;
   }

   private static WallPlanner.World world(AltoClef mod) {
      return new WallPlanner.World() {
         @Override
         public boolean free(int x, int y, int z) {
            BlockPos p = new BlockPos(x, y, z);
            BlockState s = mod.getWorld().getBlockState(p);
            return (s.isAir() || s.canBeReplaced()) && s.getFluidState().isEmpty() && !Depot.get().isProtected(p);
         }

         @Override
         public boolean solid(int x, int y, int z) {
            BlockPos p = new BlockPos(x, y, z);
            return WorldHelper.isSolidBlock(p);
         }
      };
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      this.finished = false;
      this.failure = null;
      this.placed = 0;
      Depot.DepotData d = Depot.get().data().orElse(null);
      if (d == null || d.containers.isEmpty()) {
         this.fail(Depot.missingMessage());
         return;
      }

      int minX = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE;
      int minZ = Integer.MAX_VALUE;
      int maxZ = Integer.MIN_VALUE;
      int floorY = Integer.MAX_VALUE;
      for (Depot.Box b : d.containers) {
         for (BlockPos p : new BlockPos[]{b.blockPos(), b.otherPos()}) {
            if (p != null) {
               minX = Math.min(minX, p.getX());
               maxX = Math.max(maxX, p.getX());
               minZ = Math.min(minZ, p.getZ());
               maxZ = Math.max(maxZ, p.getZ());
               floorY = Math.min(floorY, p.getY());
            }
         }
      }

      // The existing wall counts as part of the depot's footprint only for continuing it.
      this.plan = WallPlanner.plan(world(mod), minX, maxX, minZ, maxZ, floorY, this.pairs, d.wallPlan(), d.wallCells);
      if (this.plan == null) {
         this.fail("No room for a chest wall next to the depot: it needs a free strip (2 blocks high) 3 blocks from the chests, "
            + "with a 2-block aisle. Clear some space, or " + mod.getModSettings().getCommandPrefix() + "depot set where there is room.");
         return;
      }

      if (this.plan.pairs() < this.pairs) {
         Debug.logMessage("Room for only " + this.plan.pairs() + " of " + this.pairs + " double chests in the depot wall.");
      }

      this.index = this.plan.firstIndex();
      this.cellStartMs = System.currentTimeMillis();
      Depot.get().setWall(this.plan.wall(), this.index);
   }

   private void fail(String message) {
      this.failure = message;
      this.finished = true;
   }

   private int lastIndex() {
      return this.plan.firstIndex() + this.plan.pairs() * 2;
   }

   private static BlockPos pos(WallPlanner.Cell c) {
      return new BlockPos(c.x(), c.y(), c.z());
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished || this.plan == null) {
         return null;
      }

      if (this.index >= this.lastIndex()) {
         this.finished = true;
         Depot.get().redetect(mod);
         Debug.logMessage("Added " + this.placed / 2 + " double chest" + (this.placed / 2 == 1 ? "" : "s") + " to the depot ("
            + Depot.get().boxes().size() + " containers, " + Depot.get().freeSlots() + " free slots).");
         return null;
      }

      WallPlanner.Wall wall = this.plan.wall();
      BlockPos cell = pos(wall.cell(this.index));
      BlockState state = mod.getWorld().getBlockState(cell);
      if (state.getBlock() instanceof ChestBlock) {
         this.index++;
         this.placed++;
         this.cellStartMs = System.currentTimeMillis();
         Depot.get().setWall(wall, this.index);
         Depot.get().addDetected(mod, cell);
         int left = (this.lastIndex() - this.index) / 2;
         if (this.journalLine != null && (this.index - this.plan.firstIndex()) % 2 == 0 && left > 0) {
            String next = "depot expand " + left;
            adris.altoclef.journal.JobJournal.get().updateCommand(this.journalLine, next);
            this.journalLine = next;
         }

         return null;
      }

      if (System.currentTimeMillis() - this.cellStartMs > CELL_TIMEOUT_MS) {
         // Keep the wall tidy: stop here rather than leaving a gap.
         this.finished = true;
         Depot.get().redetect(mod);
         this.failure = "Could not place a depot chest at " + cell.toShortString() + " (blocked?). Placed " + this.placed + " chests.";
         return null;
      }

      int chestsNeeded = this.lastIndex() - this.index;
      if (mod.getItemStorage().getItemCount(Items.CHEST) < 1) {
         this.setDebugState("Getting chests for the depot");
         return TaskCatalogue.getItemTask("chest", chestsNeeded);
      }

      BlockPos ground = cell.below();
      if (!WorldHelper.isSolidBlock(ground)) {
         this.setDebugState("Filling the floor under a depot chest");
         return new PlaceBlockTask(ground, new Block[]{Blocks.COBBLESTONE, Blocks.DIRT, Blocks.STONE}, true, true);
      }

      BlockPos stand = pos(wall.stand(this.index));
      Vec3 p = mod.getPlayer().position();
      boolean atStand = Math.abs(p.x - (stand.getX() + 0.5)) < 0.8 && Math.abs(p.z - (stand.getZ() + 0.5)) < 0.8 && Math.abs(p.y - stand.getY()) < 1.2;
      if (!atStand) {
         this.setDebugState("Going to the depot wall");
         return new GetToBlockTask(stand);
      }

      this.setDebugState("Placing depot chest " + (this.index - this.plan.firstIndex() + 1) + "/" + this.plan.pairs() * 2);
      boolean sneak = WorldHelper.isInteractableBlock(ground);
      return new InteractWithBlockTask(new ItemTarget(Items.CHEST, 1), Direction.UP, ground, Input.CLICK_RIGHT, false, sneak);
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getInputControls().release(Input.SNEAK);
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotExpandTask t && t.pairs == this.pairs;
   }

   @Override
   protected String toDebugString() {
      return "Expanding the depot by " + this.pairs + " double chests";
   }
}
