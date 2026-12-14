package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.farm.CreeperFarmDesign.AccessCell;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasks.movement.GetToXZTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.LookHelper;
import baritone.api.utils.input.Input;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Builds the access column ({@link FarmAccessPlan}) from the sea up by climbing it, then opens the hatch over it and
 * climbs into the farm.
 *
 * <p>From the water beside it, it puts down the pillar's first block (clicking the water itself, which the game
 * accepts) and the step. Then, standing on the step or a rung, it places the pillar block and the ladder at its feet
 * and head level, climbs one rung and does it again, sneaking while it places so it never slides. Anything else in a
 * cell (kelp, a stray block) is dug out first. At the top it digs out the corridor floor over the ladder if the room is
 * there (from below), puts a ladder in its place, and climbs off onto the corridor floor; on a new site, with no room
 * yet, that top ladder takes it onto the pillar, where the build carries on (the room's floor then replaces that
 * ladder, and the hatch is opened again later).</p>
 *
 * <p>What is already right is skipped, so it resumes anywhere. If it starts up in a built farm with the column
 * unfinished, it opens the hatch from above and drops down the column, but only into water or onto enough rungs to
 * catch the fall; with no room built yet, Baritone finds its own way down to the sea. Baritone may not break or place
 * blocks in the farm meanwhile. Each step says what to do if it gets stuck there.</p>
 */
public class AccessLadderTask extends Task {
   private static final long STUCK_MS = 45_000L;
   private final CreeperFarmDesign design;
   private final StuckWatch watch = new StuckWatch(STUCK_MS);
   private boolean finished;
   private String failure;
   /** What to tell the player if no progress is made in the step it is on. */
   private String ifStuck;
   private int cooldown;
   private OpenHatchTask hatchTask;

   public AccessLadderTask(CreeperFarmDesign design) {
      this.design = design;
   }

   /** Why it stopped early, or null. */
   public String failure() {
      return this.failure;
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      this.finished = false;
      this.failure = null;
      this.ifStuck = null;
      this.cooldown = 0;
      this.hatchTask = null;
      this.watch.reset();
      mod.getBehaviour().push();
      FarmTrips.protect(mod, this.design);
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = AltoClef.getInstance();
      LadderMoves.release(mod);
      mod.getBehaviour().pop();
   }

   private void fail(AltoClef mod, String message) {
      LadderMoves.release(mod);
      this.failure = message;
      this.finished = true;
   }

   private static boolean correct(AltoClef mod, AccessCell c) {
      return FarmSchematic.isCorrect(c.cell(), mod.getWorld().getBlockState(c.pos()), mod.getWorld(), c.pos());
   }

   private String again(AltoClef mod) {
      return ", then " + mod.getModSettings().getCommandPrefix() + "farm build again.";
   }

   /** Going somewhere: counts as progress while it gets closer. */
   private Task travel(AltoClef mod, Task task, BlockPos to, String ifStuck) {
      LadderMoves.release(mod);
      this.watch.travel(to, LadderMoves.distance(mod, to));
      this.ifStuck = ifStuck;
      return task;
   }

   private static boolean falling(LocalPlayer p) {
      return !p.onGround() && !p.onClimbable() && !p.isInWater() && p.getDeltaMovement().y < -0.1;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      List<AccessCell> cells = this.design.accessCells();
      BlockPos foot = this.design.accessFoot();
      if (cells.isEmpty()) {
         this.finished = true;
         return null;
      }

      String toFoot = "couldn't get to the foot of the access ladder at " + foot.toShortString() + " (the sea beside its pillar). Bring the bot near it"
         + this.again(mod);
      if (!mod.getChunkTracker().isChunkLoaded(foot)) {
         this.watch.work(-1, mod.getPlayer().getY());
         if (this.watch.stuck()) {
            this.fail(mod, toFoot);
            return null;
         }

         this.setDebugState("Going to the farm's access ladder");
         return this.travel(mod, new GetToXZTask(foot.getX(), foot.getZ()), foot, toFoot);
      }

      AccessCell next = null;
      int done = 0;
      for (AccessCell c : cells) {
         if (!correct(mod, c)) {
            next = c;
            break;
         }

         done++;
      }

      BlockPos hatch = this.design.hatch();
      BlockState h = mod.getWorld().getBlockState(hatch);
      LocalPlayer player = mod.getPlayer();
      // Progress: blocks done, the hatch dug out, its ladder in, height gained, or getting closer when going somewhere.
      int steps = done + (LadderMoves.isOpen(h) || LadderMoves.isLadder(h) ? 1 : 0) + (LadderMoves.isLadder(h) ? 1 : 0);
      this.watch.work(steps, player.getY());
      if (this.watch.stuck()) {
         this.fail(mod, this.ifStuck != null ? this.ifStuck : "stuck building the access ladder. Check it" + this.again(mod));
         return null;
      }

      int seaY = foot.getY();
      int ladderX = hatch.getX();
      int z = hatch.getZ();
      if (falling(player) && LadderMoves.inColumn(player, ladderX, z) && player.getY() < hatch.getY() - 0.5) {
         // Dropping down the column: the next rung or the sea catches us. (Not at the top, where it is the arc of climbing off.)
         LadderMoves.release(mod);
         this.setDebugState("Dropping down the access ladder");
         return null;
      }

      boolean upInFarm = FarmTrips.inFarm(mod, this.design) && player.getY() > hatch.getY() + 0.5;
      if (next == null) {
         return this.intoTheFarm(mod, player, hatch, h, upInFarm, foot, toFoot);
      }

      this.setDebugState("Access ladder " + done + "/" + cells.size());
      boolean onColumn = LadderMoves.inColumn(player, ladderX, z) && player.getY() > seaY + 0.5 && (player.onClimbable() || player.onGround());
      if (upInFarm) {
         // Up in the farm: the hatch open and the way down safe first; then in the column, the slide below takes us down.
         Task down = this.downFromTheFarm(mod, player, hatch, h, foot, onColumn);
         if (down != null || this.finished || !onColumn) {
            return down;
         }
      }

      String p = mod.getModSettings().getCommandPrefix();
      String building = "stuck building the access ladder at " + next.pos().toShortString() + " (something in the way?). Clear it or place that block by hand, then "
         + p + "farm build again (or " + p + "farm options access none).";
      int feet = (int)Math.floor(player.getY() + 0.05);
      int want = Math.max(seaY + 1, next.pos().getY() - 1);
      if (onColumn && feet > want + 1) {
         // In the column above the work (or above an unbuilt bottom, coming down from the farm): down to it first.
         return this.downTo(mod, player, next, ladderX, z, building);
      }

      if (next.pos().getY() == seaY) {
         return this.fromTheWater(mod, player, next, foot, toFoot);
      }

      if (!onColumn) {
         return this.toColumn(mod, player, foot, toFoot);
      }

      this.ifStuck = building;
      boolean pillar = next.pos().getX() != ladderX;
      if (feet < want) {
         this.setDebugState("Climbing the access ladder (" + done + "/" + cells.size() + ")");
         LookHelper.lookAt(mod, Vec3.atCenterOf(pillar ? next.pos() : next.pos().east()));
         this.climb(mod);
         return null;
      }

      this.hold(mod);
      if (!LadderMoves.isOpen(mod.getWorld().getBlockState(next.pos()))) {
         // Something else is there (a stray block, kelp): dig it out first.
         this.setDebugState("Clearing " + next.pos().toShortString() + " for the access ladder");
         mod.getInputControls().release(Input.MOVE_BACK);
         LadderMoves.dig(mod, next.pos());
         return null;
      }

      mod.getInputControls().release(Input.CLICK_LEFT);
      LookHelper.lookAt(mod, Vec3.atCenterOf(pillar ? next.pos() : next.pos().east()));
      // What goes in must not touch us: on the step, shuffle back west until clear of it (sneaking keeps us on the step).
      double clearX = pillar ? next.pos().getX() : ladderX + 0.8;
      if (player.onGround() && player.getBoundingBox().maxX > clearX - 0.01) {
         mod.getInputControls().hold(Input.MOVE_BACK);
         return null;
      }

      mod.getInputControls().release(Input.MOVE_BACK);
      if (this.cooldown > 0) {
         this.cooldown--;
         return null;
      }

      this.cooldown = 4;
      if (pillar) {
         // The pillar block on top of the one below it.
         this.place(mod, Items.COBBLESTONE, next.pos().below(), Direction.UP);
      } else {
         // The ladder on the pillar's west face.
         this.place(mod, Items.LADDER, next.pos().east(), Direction.WEST);
      }

      return null;
   }

   private void climb(AltoClef mod) {
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().release(Input.MOVE_BACK);
      mod.getInputControls().release(Input.MOVE_FORWARD);
      mod.getInputControls().release(Input.CLICK_LEFT);
      mod.getInputControls().hold(Input.JUMP);
   }

   /** Hang still on the ladder (or stand on the step) to work. */
   private void hold(AltoClef mod) {
      mod.getInputControls().release(Input.JUMP);
      mod.getInputControls().release(Input.MOVE_FORWARD);
      mod.getInputControls().hold(Input.SNEAK);
   }

   /**
    * Something below us is missing: down to it, letting the ladder slow the way down. Standing on the edge of the
    * corridor floor beside the column (just stepped in from above), first to the column's middle, so we drop.
    */
   private Task downTo(AltoClef mod, LocalPlayer player, AccessCell next, int ladderX, int z, String ifStuck) {
      this.setDebugState("Climbing down to " + next.pos().toShortString());
      LadderMoves.release(mod);
      if (!LadderMoves.safeDrop(mod, ladderX, (int)Math.floor(player.getY() + 0.05), z, this.design.accessFoot().getY())) {
         this.fail(mod, "can't get down the access ladder safely: rungs are missing below " + new BlockPos(ladderX, (int)Math.floor(player.getY()), z).toShortString()
            + " (a long gap with too few rungs under it). Go down to the sea yourself" + this.again(mod));
         return null;
      }

      this.watch.travel(next.pos(), LadderMoves.distance(mod, next.pos()));
      this.ifStuck = ifStuck;
      double cx = ladderX + 0.5 - player.getX();
      double cz = z + 0.5 - player.getZ();
      if (player.onGround() && cx * cx + cz * cz > 0.01) {
         LookHelper.lookAt(mod, new Vec3(ladderX + 0.5, player.getEyeY(), z + 0.5));
         mod.getInputControls().hold(Input.MOVE_FORWARD);
      }

      return null;
   }

   /** The pillar's first block and the step, both at the sea surface, put down from the water beside them. */
   private Task fromTheWater(AltoClef mod, LocalPlayer player, AccessCell next, BlockPos foot, String toFoot) {
      boolean inFoot = (int)Math.floor(player.getX()) == foot.getX() && (int)Math.floor(player.getZ()) == foot.getZ();
      if (!inFoot || Math.abs(player.getY() - foot.getY()) > 2.5 || player.getBoundingBox().intersects(new AABB(next.pos()))) {
         this.setDebugState("Swimming to the foot of the access ladder");
         return this.travel(mod, new GetToBlockTask(foot, false), foot, toFoot);
      }

      this.ifStuck = "couldn't start the access ladder at " + next.pos().toShortString() + " in the sea (something in the way?). Put a cobblestone there by hand"
         + this.again(mod);
      // Stay up at the surface while working.
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().hold(Input.JUMP);
      if (!LadderMoves.isOpen(mod.getWorld().getBlockState(next.pos()))) {
         // Kelp or the like: dig it out first (water itself is fine, the block takes its place).
         this.setDebugState("Clearing " + next.pos().toShortString() + " for the access ladder");
         LadderMoves.dig(mod, next.pos());
         return null;
      }

      mod.getInputControls().release(Input.CLICK_LEFT);
      LookHelper.lookAt(mod, Vec3.atCenterOf(next.pos()));
      if (this.cooldown > 0) {
         this.cooldown--;
         return null;
      }

      this.cooldown = 4;
      this.setDebugState("Starting the access ladder at the sea");
      if (next.pos().getX() != foot.getX() + 2) {
         // Nothing to build against out here: click the water cell itself, the block takes its place.
         this.place(mod, Items.COBBLESTONE, next.pos(), Direction.UP);
      } else {
         this.place(mod, Items.COBBLESTONE, next.pos().east(), Direction.WEST);
      }

      return null;
   }

   /** Onto the column: to the foot of it in the sea, then forward against the step, and the game lifts us out of the water onto it. */
   private Task toColumn(AltoClef mod, LocalPlayer player, BlockPos foot, String toFoot) {
      Vec3 at = player.position();
      double dx = at.x - (foot.getX() + 0.5);
      double dz = at.z - (foot.getZ() + 0.5);
      if (dx * dx + dz * dz > 2.6 || Math.abs(at.y - foot.getY()) > 2.5) {
         this.setDebugState("Going to the foot of the access ladder");
         return this.travel(mod, new GetToBlockTask(foot, false), foot, toFoot);
      }

      this.setDebugState("Climbing out of the sea onto the access ladder");
      this.ifStuck = "couldn't climb out of the sea onto the access ladder's step at " + foot.east(2).toShortString()
         + " (is it there, with room above it?). Fix it" + this.again(mod);
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().release(Input.CLICK_LEFT);
      LadderMoves.face(mod, foot.getX() + 2, foot.getZ(), Direction.EAST);
      mod.getInputControls().hold(Input.MOVE_FORWARD);
      mod.getInputControls().hold(Input.JUMP);
      return null;
   }

   /**
    * Up in the farm with the column below unfinished. With the corridor floor there (the farm is built): open the hatch
    * from above (just the hole) and make sure the way down is safe; then, out of the column, step east into it from the
    * corridor, and in it (on the farm's own ladder, or just stepped in) return null so {@link #downTo} drops us to the
    * work. With no corridor floor yet, Baritone finds its own way down to the sea.
    */
   private Task downFromTheFarm(AltoClef mod, LocalPlayer player, BlockPos hatch, BlockState h, BlockPos foot, boolean onColumn) {
      BlockState floor = mod.getWorld().getBlockState(hatch.west());
      if (floor.isAir() || !floor.isSolidRender()) {
         this.setDebugState("Going down to the foot of the access ladder");
         return this.travel(mod, new GetToBlockTask(foot, false), foot,
            "couldn't get down from the farm to the foot of the access ladder at " + foot.toShortString() + ". Go down to the sea yourself" + this.again(mod));
      }

      if (!LadderMoves.isOpen(h) && !LadderMoves.isLadder(h)) {
         return this.hatchFromAbove(mod, false);
      }

      if (!LadderMoves.safeDrop(mod, hatch.getX(), hatch.getY(), hatch.getZ(), foot.getY())) {
         this.fail(mod, "can't get down to the sea safely: the access column under the room is only partly built (too few rungs to catch a fall). "
            + "Go down to the sea yourself" + this.again(mod));
         return null;
      }

      if (onColumn) {
         return null;
      }

      BlockPos spot = hatch.west().above();
      if (!LadderMoves.standingOn(player, spot.getX(), spot.getY(), spot.getZ())) {
         this.setDebugState("Going to the top of the access ladder");
         return this.travel(mod, new GetToBlockTask(spot, false), spot,
            "couldn't get to the top of the access ladder at " + spot.toShortString() + " (the corridor floor beside the hatch). Go down to the sea yourself"
               + this.again(mod));
      }

      // Step over the edge into the column; there downTo takes over before we push against the ladder (which would climb it).
      this.setDebugState("Going down the access ladder");
      this.ifStuck = "couldn't step into the access ladder's column at " + hatch.above().toShortString() + ". Go down to the sea yourself" + this.again(mod);
      mod.getInputControls().release(Input.SNEAK);
      mod.getInputControls().release(Input.JUMP);
      mod.getInputControls().release(Input.CLICK_LEFT);
      LadderMoves.face(mod, spot.getX(), spot.getZ(), Direction.EAST);
      mod.getInputControls().hold(Input.MOVE_FORWARD);
      return null;
   }

   /** The column is done: open the hatch over it and climb off into the farm. */
   private Task intoTheFarm(AltoClef mod, LocalPlayer player, BlockPos hatch, BlockState h, boolean upInFarm, BlockPos foot, String toFoot) {
      int ladderX = hatch.getX();
      int z = hatch.getZ();
      boolean inColumn = LadderMoves.inColumn(player, ladderX, z);
      if (upInFarm && !inColumn) {
         // In the farm, off the ladder (not just climbing off it): done once the hatch is a ladder.
         if (LadderMoves.isLadder(h)) {
            LadderMoves.release(mod);
            this.finished = true;
            return null;
         }

         return this.hatchFromAbove(mod, true);
      }

      // At the top, the arc of climbing off (in the air over the column) counts as on it too.
      boolean onColumn = inColumn && player.getY() > foot.getY() + 0.5 && (player.onClimbable() || player.onGround() || player.getY() > hatch.getY() - 0.5);
      if (!onColumn) {
         return this.toColumn(mod, player, foot, toFoot);
      }

      if (upInFarm && !LadderMoves.isLadder(h)) {
         // On the farm's own ladder (or the closed hatch) above the access ladder: open the hatch from the corridor.
         return this.hatchFromAbove(mod, true);
      }

      if (LadderMoves.isLadder(h)) {
         int top = hatch.getY() + 1;
         if (player.getY() > top + 0.5) {
            // Above the room on the farm's own ladder: slide down to the room's level, then off as from below.
            this.setDebugState("Climbing down to the collection room's level");
            LadderMoves.release(mod);
            this.watch.travel(hatch.above(), LadderMoves.distance(mod, hatch.above()));
            this.ifStuck = "couldn't climb down the farm's ladder to the collection room's level at " + hatch.above().toShortString() + ". Go there yourself"
               + this.again(mod);
            return null;
         }

         // Off the top: onto the corridor floor if the room is built, else onto the pillar beside the ladder.
         BlockState floor = mod.getWorld().getBlockState(hatch.west());
         Direction dir = !floor.isAir() && floor.isSolidRender() ? Direction.WEST : Direction.EAST;
         this.setDebugState("Climbing into the farm");
         this.ifStuck = "couldn't climb from the access ladder into the farm at " + hatch.toShortString() + ". Check that nothing blocks the top" + this.again(mod);
         if (LadderMoves.climbOff(mod, ladderX, z, top, dir)) {
            this.finished = true;
         }

         return null;
      }

      // Work on the hatch from two rungs under it (just room to stand under a block there).
      int feet = (int)Math.floor(player.getY() + 0.05);
      int want = hatch.getY() - 2;
      if (feet < want) {
         this.setDebugState("Climbing to the top of the access ladder");
         this.ifStuck = "stuck climbing the access ladder near " + new BlockPos(ladderX, feet, z).toShortString() + " (a rung missing?). Fix it" + this.again(mod);
         LookHelper.lookAt(mod, Vec3.atCenterOf(hatch));
         this.climb(mod);
         return null;
      }

      this.hold(mod);
      if (!LadderMoves.isOpen(h)) {
         this.setDebugState("Digging out the corridor floor over the access ladder");
         this.ifStuck = "couldn't dig out the corridor floor over the access ladder at " + hatch.toShortString() + ". Break it by hand" + this.again(mod);
         LadderMoves.dig(mod, hatch);
         return null;
      }

      mod.getInputControls().release(Input.CLICK_LEFT);
      LookHelper.lookAt(mod, Vec3.atCenterOf(hatch.east()));
      this.ifStuck = "couldn't put a ladder in the hatch at " + hatch.toShortString() + ". Put one there by hand (on the pillar's side)" + this.again(mod);
      if (this.cooldown > 0) {
         this.cooldown--;
         return null;
      }

      this.cooldown = 4;
      this.setDebugState("Putting a ladder in the hatch");
      this.place(mod, Items.LADDER, hatch.east(), Direction.WEST);
      return null;
   }

   private Task hatchFromAbove(AltoClef mod, boolean ladder) {
      if (this.hatchTask == null || this.hatchTask.ladder() != ladder || this.hatchTask.isFinished() && this.hatchTask.failure() == null) {
         this.hatchTask = new OpenHatchTask(this.design, ladder);
      }

      if (this.hatchTask.isFinished()) {
         this.fail(mod, this.hatchTask.failure());
         return null;
      }

      // It watches its own progress.
      this.watch.excuse();
      return this.hatchTask;
   }

   private void place(AltoClef mod, Item item, BlockPos against, Direction face) {
      boolean placed = LadderMoves.place(mod, item, against, face);
      if (!placed && item == Items.COBBLESTONE) {
         placed = LadderMoves.place(mod, Items.COBBLED_DEEPSLATE, against, face) || LadderMoves.place(mod, Items.STONE, against, face);
      }

      if (!placed) {
         String p = mod.getModSettings().getCommandPrefix();
         this.fail(mod, "out of " + (item == Items.LADDER ? "ladders" : "cobblestone") + " for the access ladder. Run " + p + "farm gather (or put some in the depot), then "
            + p + "farm build again.");
      }
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      // Always held by its parent: a new one means a fresh start, not the old one carrying on.
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Building the farm's access ladder";
   }
}
