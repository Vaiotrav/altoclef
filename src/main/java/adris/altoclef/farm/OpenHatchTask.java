package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.LookHelper;
import baritone.api.utils.input.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Opens the hatch from above: the corridor floor block over the access ladder is dug out from the corridor beside it
 * (or from the top of the pillar while the room isn't built), then a ladder goes on the pillar's side in its place,
 * unless only the hole is wanted (to drop down the access column). Baritone may not break or place blocks in the farm
 * on the way to it.
 */
public class OpenHatchTask extends Task {
   private static final long STUCK_MS = 45_000L;
   private final CreeperFarmDesign design;
   private final boolean ladder;
   private final StuckWatch watch = new StuckWatch(STUCK_MS);
   private boolean finished;
   private String failure;
   private int cooldown;

   public OpenHatchTask(CreeperFarmDesign design, boolean ladder) {
      this.design = design;
      this.ladder = ladder;
   }

   /** Why it stopped early, or null. */
   public String failure() {
      return this.failure;
   }

   /** Whether it puts a ladder in (else it only digs the hole). */
   public boolean ladder() {
      return this.ladder;
   }

   /** Where to stand for it: on the corridor floor beside the hatch, or on top of the pillar if there is no corridor floor yet. */
   static BlockPos standSpot(AltoClef mod, CreeperFarmDesign d) {
      BlockPos hatch = d.hatch();
      BlockState floor = mod.getWorld().getBlockState(hatch.west());
      return !floor.isAir() && floor.isSolidRender() ? hatch.west().above() : hatch.east().above();
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      this.finished = false;
      this.failure = null;
      this.cooldown = 0;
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

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      BlockPos hatch = this.design.hatch();
      BlockState h = mod.getWorld().getBlockState(hatch);
      if (LadderMoves.isLadder(h) || !this.ladder && LadderMoves.isOpen(h)) {
         LadderMoves.release(mod);
         this.finished = true;
         return null;
      }

      BlockPos spot = standSpot(mod, this.design);
      LocalPlayer p = mod.getPlayer();
      String p0 = mod.getModSettings().getCommandPrefix();
      // Progress: dug out, or getting closer to where to stand for it.
      this.watch.work(LadderMoves.isOpen(h) ? 1 : 0, p.getY());
      if (this.watch.stuck()) {
         String fix = this.watch.wasTravelling()
            ? "couldn't get to " + spot.toShortString() + " beside the hatch over the access ladder (something in the way?). Clear the way"
            : LadderMoves.isOpen(h)
               ? "couldn't put a ladder in the hatch at " + hatch.toShortString() + ". Put one there by hand (on the pillar's side)"
               : "couldn't dig out the corridor floor over the access ladder at " + hatch.toShortString() + ". Break it by hand";
         this.fail(mod, fix + ", then " + p0 + "farm build again.");
         return null;
      }

      if (!LadderMoves.standingOn(p, spot.getX(), spot.getY(), spot.getZ())) {
         LadderMoves.release(mod);
         this.watch.travel(spot, LadderMoves.distance(mod, spot));
         this.setDebugState("Going to the hatch over the access ladder");
         return new GetToBlockTask(spot, false);
      }

      // The hole opens right beside us: sneak so we don't step into it.
      mod.getInputControls().hold(Input.SNEAK);
      if (!LadderMoves.isOpen(h)) {
         this.setDebugState("Digging out the corridor floor over the access ladder");
         LadderMoves.dig(mod, hatch);
         return null;
      }

      mod.getInputControls().release(Input.CLICK_LEFT);
      if (this.cooldown > 0) {
         this.cooldown--;
         return null;
      }

      this.cooldown = 4;
      this.setDebugState("Putting a ladder in the hatch");
      LookHelper.lookAt(mod, Vec3.atCenterOf(hatch));
      if (!LadderMoves.place(mod, Items.LADDER, hatch.east(), Direction.WEST)) {
         this.fail(mod, "out of ladders for the hatch over the access ladder. Run " + p0 + "farm gather (or put one in the depot), then " + p0 + "farm build again.");
      }

      return null;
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
      return this.ladder ? "Opening the hatch over the access ladder" : "Opening the way down the access ladder";
   }
}
