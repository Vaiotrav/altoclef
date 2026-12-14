package adris.altoclef.autopilot.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;

/**
 * Notices when the running step is not getting anywhere and says what to try.
 *
 * <p>The game adapter feeds it an {@link Observation} about once a second. The rules:</p>
 * <ul>
 *   <li><b>Stuck</b>: the player has not moved 2 blocks and the inventory has not changed for {@code stuckSeconds}.</li>
 *   <li><b>No progress</b>: the inventory (and the step's own progress number) has not changed for
 *   {@code noProgressSeconds}; steps that wait on purpose (farms, idling, sleeping, smelting) are not judged.</li>
 *   <li><b>Path loop</b>: within {@code loopWindowSeconds} the player walked more than 80 blocks but never left a
 *   circle of 8 blocks, and nothing was gained.</li>
 *   <li><b>Inventory full</b>: no free slot for 15 s while the step collects items.</li>
 *   <li><b>Missing tool</b>: the step needs a tool the player does not have (one broke, or none was made).</li>
 * </ul>
 * <p>Each problem gets a fix; the fixes get stronger ({@link #fixFor}). When {@code maxFixAttempts} fixes did not
 * help, the step is skipped with a plain reason.</p>
 */
public final class Watchdog {
   /** What the adapter sees, about once a second. */
   public static final class Observation {
      public long now;
      public double x;
      public double y;
      public double z;
      /** Changes whenever the inventory contents change (e.g. a hash of item -> count). */
      public long inventorySignature;
      /** A step-specific progress number (blocks placed, items smelted, ...); changes count as progress. */
      public long progressSignature;
      public int emptySlots = 36;
      /** A tool kind the step needs and the player lacks ("pickaxe", "axe", ...), or null. */
      public String missingTool;
      /** The player is dead, in a menu, sleeping or otherwise not expected to move. */
      public boolean frozen;

      public Observation() {
      }

      public Observation(long now, double x, double y, double z, long inventorySignature) {
         this.now = now;
         this.x = x;
         this.y = y;
         this.z = z;
         this.inventorySignature = inventorySignature;
      }
   }

   public enum Problem {
      STUCK("I'm stuck in one place"),
      NO_PROGRESS("nothing has changed for a long time"),
      PATH_LOOP("I keep walking in circles"),
      INVENTORY_FULL("the inventory is full"),
      MISSING_TOOL("a tool is missing"),
      TASK_ERROR("the task ran into an error"),
      TASK_GAVE_UP("the task stopped without finishing");

      /** Plain words, used in history lines: "Problem: I'm stuck in one place." */
      public final String words;

      Problem(String words) {
         this.words = words;
      }
   }

   public enum Fix {
      /** Start the step's task again from scratch. */
      RESTART("starting the step again"),
      /** Walk somewhere else for a few seconds, then start again (gets out of holes and bad paths). */
      WANDER_THEN_RESTART("walking a bit, then trying again"),
      /** Put items in the depot, then continue. */
      STORE_THEN_RETRY("storing items in the depot first"),
      /** Throw away junk (cobblestone, dirt, ...), then continue. */
      FREE_SLOTS_THEN_RETRY("throwing away junk to make room"),
      /** Make the missing tool, then continue. */
      GET_TOOL_THEN_RETRY("making the missing tool first"),
      /** Give up on this step. */
      SKIP("skipping this step");

      public final String words;

      Fix(String words) {
         this.words = words;
      }
   }

   /** A problem that was just noticed. */
   public record Detection(Problem problem, String detail) {
      public String sentence() {
         String s = Character.toUpperCase(this.problem.words.charAt(0)) + this.problem.words.substring(1);
         return this.detail == null || this.detail.isBlank() ? s + "." : s + " (" + this.detail + ").";
      }
   }

   /** Limits, in seconds. */
   public static final class Limits {
      public int stuckSeconds = 45;
      public int noProgressSeconds = 300;
      public int loopWindowSeconds = 120;
      public int fullInventorySeconds = 15;
      public double stuckMoveBlocks = 2.0;
      public double loopRadiusBlocks = 8.0;
      public double loopWalkBlocks = 80.0;
      public int maxFixAttempts = 3;
   }

   private final Limits limits;
   private StepKind kind;
   private String stepId;
   private final Deque<Observation> window = new ArrayDeque<>();
   private long lastMoveAt;
   private double anchorX;
   private double anchorY;
   private double anchorZ;
   private long lastInventory;
   private long lastProgress;
   private long lastChangeAt;
   private long fullSince = -1;
   private boolean started;
   /** After a detection the rules wait this long before judging again (the fix needs time to work). */
   private long quietUntil;

   public Watchdog(Limits limits) {
      this.limits = Objects.requireNonNull(limits);
   }

   public Limits limits() {
      return this.limits;
   }

   /** Start watching a (new or restarted) step. */
   public void begin(String stepId, StepKind kind, long now) {
      this.stepId = stepId;
      this.kind = kind;
      this.window.clear();
      this.started = false;
      this.fullSince = -1;
      this.quietUntil = now;
      this.lastMoveAt = now;
      this.lastChangeAt = now;
   }

   public String stepId() {
      return this.stepId;
   }

   /** Feed one observation. Returns a problem if one was just noticed. */
   public Optional<Detection> observe(Observation o) {
      if (this.kind == null) {
         return Optional.empty();
      }

      if (!this.started) {
         this.started = true;
         this.anchor(o);
         this.lastInventory = o.inventorySignature;
         this.lastProgress = o.progressSignature;
         this.lastChangeAt = o.now;
         this.lastMoveAt = o.now;
      }

      if (o.frozen) {
         // Menus, death screen, sleeping: time does not count.
         this.lastMoveAt = o.now;
         this.lastChangeAt = o.now;
         this.window.clear();
         this.fullSince = -1;
         return Optional.empty();
      }

      boolean changed = o.inventorySignature != this.lastInventory || o.progressSignature != this.lastProgress;
      if (changed) {
         this.lastInventory = o.inventorySignature;
         this.lastProgress = o.progressSignature;
         this.lastChangeAt = o.now;
         // Getting things done is not a loop.
         this.window.clear();
      }

      if (dist(o.x, o.y, o.z, this.anchorX, this.anchorY, this.anchorZ) >= this.limits.stuckMoveBlocks) {
         this.anchor(o);
         this.lastMoveAt = o.now;
      }

      this.window.addLast(o);
      long windowMs = this.limits.loopWindowSeconds * 1000L;
      while (!this.window.isEmpty() && o.now - this.window.peekFirst().now > windowMs) {
         this.window.removeFirst();
      }

      if (o.emptySlots <= 0 && collects(this.kind)) {
         if (this.fullSince < 0) {
            this.fullSince = o.now;
         }
      } else {
         this.fullSince = -1;
      }

      if (o.now < this.quietUntil) {
         return Optional.empty();
      }

      Optional<Detection> found = this.judge(o);
      found.ifPresent(d -> this.afterDetection(o.now));
      return found;
   }

   private Optional<Detection> judge(Observation o) {
      if (o.missingTool != null && !o.missingTool.isBlank()) {
         return Optional.of(new Detection(Problem.MISSING_TOOL, "no " + o.missingTool));
      }

      if (this.fullSince >= 0 && o.now - this.fullSince >= this.limits.fullInventorySeconds * 1000L) {
         return Optional.of(new Detection(Problem.INVENTORY_FULL, null));
      }

      if (waitsOnPurpose(this.kind)) {
         return Optional.empty();
      }

      long sinceMove = o.now - this.lastMoveAt;
      long sinceChange = o.now - this.lastChangeAt;
      if (sinceMove >= this.limits.stuckSeconds * 1000L && sinceChange >= this.limits.stuckSeconds * 1000L) {
         return Optional.of(new Detection(Problem.STUCK, "for " + seconds(Math.min(sinceMove, sinceChange))));
      }

      if (this.isLoop(o)) {
         return Optional.of(new Detection(Problem.PATH_LOOP, null));
      }

      long noProgressMs = this.limits.noProgressSeconds * 1000L * (slowOnPurpose(this.kind) ? 3 : 1);
      if (sinceChange >= noProgressMs) {
         return Optional.of(new Detection(Problem.NO_PROGRESS, "for " + seconds(sinceChange)));
      }

      return Optional.empty();
   }

   private boolean isLoop(Observation o) {
      if (this.window.size() < 3) {
         return false;
      }

      Observation first = this.window.peekFirst();
      if (o.now - first.now < this.limits.loopWindowSeconds * 1000L * 3 / 4) {
         return false;
      }

      double walked = 0.0;
      double cx = 0.0;
      double cz = 0.0;
      Observation prev = null;
      for (Observation w : this.window) {
         if (prev != null) {
            walked += dist(w.x, w.y, w.z, prev.x, prev.y, prev.z);
         }

         cx += w.x;
         cz += w.z;
         prev = w;
      }

      if (walked < this.limits.loopWalkBlocks) {
         return false;
      }

      cx /= this.window.size();
      cz /= this.window.size();
      Iterator<Observation> it = this.window.iterator();
      while (it.hasNext()) {
         Observation w = it.next();
         if (Math.hypot(w.x - cx, w.z - cz) > this.limits.loopRadiusBlocks) {
            return false;
         }
      }

      return true;
   }

   private void afterDetection(long now) {
      // Give the fix time to work before judging again, and start the clocks over.
      this.quietUntil = now + 15_000L;
      this.lastMoveAt = now;
      this.lastChangeAt = now;
      this.fullSince = -1;
      this.window.clear();
   }

   /**
    * The fix for the {@code attempt}-th problem on this step (1 = first). Past {@code maxFixAttempts} the answer is
    * {@link Fix#SKIP}.
    */
   public static Fix fixFor(Problem problem, int attempt, boolean depotExists, int maxFixAttempts) {
      if (attempt > maxFixAttempts) {
         return Fix.SKIP;
      }

      return switch (problem) {
         case INVENTORY_FULL -> depotExists && attempt <= 2 ? Fix.STORE_THEN_RETRY : Fix.FREE_SLOTS_THEN_RETRY;
         case MISSING_TOOL -> Fix.GET_TOOL_THEN_RETRY;
         case STUCK, PATH_LOOP -> attempt == 1 ? Fix.WANDER_THEN_RESTART : attempt == 2 ? Fix.RESTART : Fix.WANDER_THEN_RESTART;
         case NO_PROGRESS, TASK_ERROR, TASK_GAVE_UP -> attempt == 2 ? Fix.WANDER_THEN_RESTART : Fix.RESTART;
      };
   }

   /** The sentence for the history when a step is skipped after too many problems. */
   public static String skipReason(Problem last, int attempts) {
      return "Skipped after " + attempts + " tries: " + last.words + ".";
   }

   /** Steps that collect items, where a full inventory stops the work. */
   public static boolean collects(StepKind kind) {
      return switch (kind) {
         case GET, GATHER, FOOD, COLLECT_FARM, DEPOT_TAKE, SMELT -> true;
         default -> false;
      };
   }

   /** Steps that stand still on purpose; only tool and inventory problems are judged. */
   public static boolean waitsOnPurpose(StepKind kind) {
      return switch (kind) {
         case RUN_FARM, IDLE, SLEEP, NEEDS_USER -> true;
         default -> false;
      };
   }

   /** Steps that may go a long time without inventory changes (waiting for furnaces, long builds). */
   private static boolean slowOnPurpose(StepKind kind) {
      return kind == StepKind.SMELT || kind == StepKind.BUILD_PROJECT;
   }

   private void anchor(Observation o) {
      this.anchorX = o.x;
      this.anchorY = o.y;
      this.anchorZ = o.z;
   }

   private static double dist(double x1, double y1, double z1, double x2, double y2, double z2) {
      double dx = x1 - x2;
      double dy = y1 - y2;
      double dz = z1 - z2;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   private static String seconds(long ms) {
      long s = ms / 1000L;
      return s >= 120 ? s / 60 + " min" : s + " s";
   }
}
