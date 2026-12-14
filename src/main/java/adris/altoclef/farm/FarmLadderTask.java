package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasksystem.Task;
import baritone.api.utils.input.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Up the farm's ladder to the collection room's level (off onto the corridor floor) or to the AFK platform's level (off
 * onto its walkway), climbing it the way a player does. From the sea: to the foot of the access ladder, out of the
 * water onto its step, up through the hatch. From inside the farm: into the ladder column at the corridor, or down to
 * the exit when it is below. Starting below the farm needs the access ladder and its hatch. Gives up with a message
 * saying what to do when it stops getting anywhere.
 */
public class FarmLadderTask extends Task {
   public enum Exit {
      ROOM,
      PLATFORM
   }

   private static final long STUCK_MS = 60_000L;
   private final CreeperFarmDesign design;
   private final Exit exit;
   private final StuckWatch watch = new StuckWatch(STUCK_MS);
   private boolean finished;
   private String failure;
   private String ifStuck;

   public FarmLadderTask(CreeperFarmDesign design, Exit exit) {
      this.design = design;
      this.exit = exit;
   }

   public Exit exit() {
      return this.exit;
   }

   /** Why it stopped early, or null. */
   public String failure() {
      return this.failure;
   }

   /** Feet height on the exit's level: on the corridor (and room) floor, or on the walkway (and platform). */
   public static int level(CreeperFarmDesign d, Exit exit) {
      return exit == Exit.ROOM ? d.hatch().getY() + 1 : d.worldAtDy(0, d.platformDy() + 1, 0).getY();
   }

   /** On the exit's level inside the farm, off the ladder. */
   public static boolean arrived(AltoClef mod, CreeperFarmDesign d, Exit exit) {
      LocalPlayer p = mod.getPlayer();
      BlockPos hatch = d.hatch();
      return FarmTrips.inFarm(mod, d) && p.onGround() && Math.abs(p.getY() - level(d, exit)) < 0.6 && !LadderMoves.inColumn(p, hatch.getX(), hatch.getZ());
   }

   @Override
   protected void onStart() {
      this.finished = false;
      this.failure = null;
      this.ifStuck = null;
      this.watch.reset();
   }

   @Override
   protected void onStop(Task interruptTask) {
      LadderMoves.release(AltoClef.getInstance());
   }

   private Task travel(AltoClef mod, BlockPos to, String ifStuck) {
      this.watch.travel(to, LadderMoves.distance(mod, to));
      this.ifStuck = ifStuck;
      return new GetToBlockTask(to, false);
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      LocalPlayer p = mod.getPlayer();
      BlockPos hatch = this.design.hatch();
      BlockPos foot = this.design.accessFoot();
      int ladderX = hatch.getX();
      int z = hatch.getZ();
      int level = level(this.design, this.exit);
      if (arrived(mod, this.design, this.exit)) {
         LadderMoves.release(mod);
         this.finished = true;
         return null;
      }

      this.watch.work(0, p.getY());
      if (this.watch.stuck()) {
         LadderMoves.release(mod);
         this.failure = this.ifStuck != null ? this.ifStuck : "couldn't get up the farm's ladder. Go up yourself and try again.";
         this.finished = true;
         return null;
      }

      // Near the exit, the arc of climbing off (in the air over the column) counts as on the ladder too.
      boolean onLadder = LadderMoves.inColumn(p, ladderX, z) && p.getY() > foot.getY() + 0.5 && p.getY() < level + 1.5
         && (p.onClimbable() || p.onGround() || p.getY() > level - 1.5);
      if (onLadder) {
         this.setDebugState("Climbing the farm's ladder");
         this.ifStuck = "couldn't climb the farm's ladder near " + new BlockPos(ladderX, (int)Math.floor(p.getY()), z).toShortString()
            + " (a rung missing, or something in the way?). " + mod.getModSettings().getCommandPrefix()
            + "farm build puts missing rungs back; or go up yourself and try again.";
         if (LadderMoves.climbOff(mod, ladderX, z, level, Direction.WEST)) {
            this.finished = true;
         }

         return null;
      }

      LadderMoves.release(mod);
      if (FarmTrips.inFarm(mod, this.design) && p.getY() > hatch.getY() + 0.5) {
         if (p.getY() > level + 0.5) {
            // The exit is below (e.g. from the platform down to the room): Baritone takes the ladder down.
            this.setDebugState("Going down the farm's ladder");
            BlockPos to = new BlockPos(ladderX - 1, level, z);
            return this.travel(mod, to, "couldn't get down the farm's ladder to " + to.toShortString() + " (something in the way?). Go there yourself and try again.");
         }

         this.setDebugState("Going to the farm's ladder");
         BlockPos to = new BlockPos(ladderX, hatch.getY() + 1, z);
         return this.travel(mod, to, "couldn't get to the farm's ladder at " + to.toShortString() + " (something in the way?). Clear the way, or go up yourself, and try again.");
      }

      Vec3 at = p.position();
      double dx = at.x - (foot.getX() + 0.5);
      double dz = at.z - (foot.getZ() + 0.5);
      if (dx * dx + dz * dz > 2.6 || Math.abs(at.y - foot.getY()) > 2.5) {
         this.setDebugState("Going to the foot of the farm's access ladder");
         return this.travel(mod, foot, "couldn't get to the foot of the farm's access ladder at " + foot.toShortString()
            + " (the sea beside its pillar). Bring the bot near it, or go up yourself, and try again.");
      }

      // Forward against the step: the game lifts us out of the water onto it.
      this.setDebugState("Climbing out of the sea onto the access ladder");
      this.ifStuck = "couldn't climb out of the sea onto the access ladder's step at " + foot.east(2).toShortString()
         + " (is it there, with room above it?). Fix it, or go up yourself, and try again.";
      LadderMoves.face(mod, ladderX, z, Direction.EAST);
      mod.getInputControls().hold(Input.MOVE_FORWARD);
      mod.getInputControls().hold(Input.JUMP);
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
      return this.exit == Exit.ROOM ? "Climbing up to the farm's collection room" : "Climbing up to the farm's AFK platform";
   }
}
