package adris.altoclef.tasks.entity;

import adris.altoclef.AltoClef;
import adris.altoclef.chains.FoodChain;
import adris.altoclef.tasks.movement.ChaseEntityTask;
import adris.altoclef.tasks.movement.GetToXZTask;
import adris.altoclef.tasks.movement.RunAwayFromCreepersTask;
import adris.altoclef.tasks.movement.TimeoutWanderTask;
import adris.altoclef.tasksystem.ITaskEatsOnlyWhenHungry;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.trackers.PlayerHitTracker;
import adris.altoclef.util.helpers.HuntTargets;
import adris.altoclef.util.helpers.LookHelper;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Kill mobs that match a predicate around a point: an exact number, or every one in the radius.
 *
 * <p><b>Counting.</b> A kill counts when a matching mob dies after the player damaged it: AltoClef's own swings, the
 * player's hits and Meteor KillAura all go through {@code MultiPlayerGameMode.attack}, which {@link PlayerHitTracker}
 * records, and the client-side last damage source is checked as well. So kills of other matching mobs (not just the
 * current target) count, and the count never stalls on a target that died out of sight. Creeper self-explosions,
 * despawns and deaths the player had no part in do not count.</p>
 *
 * <p><b>Always ends.</b></p>
 * <ul>
 *   <li>Count mode: after {@code count} kills.</li>
 *   <li>All mode ({@link #ALL}): the targets are the matching mobs inside the radius when the hunt starts (plus any
 *       first seen during the first {@link #SEARCH_TIMEOUT_MS} ms); it ends when none of them is left.</li>
 *   <li>No valid target for {@link #SEARCH_TIMEOUT_MS} ms: "No more X nearby".</li>
 *   <li>A target that gets neither closer nor hurt for {@link #UNREACHABLE_MS} ms is skipped for the rest of the hunt.</li>
 *   <li>No kill at all for {@link #NO_KILL_GIVE_UP_MS} ms: gives up.</li>
 * </ul>
 *
 * <p><b>Behaviour.</b> Re-picks the closest valid target every half second, attacks as soon as a target is in reach
 * (any valid target in reach, not only the chosen one), chases with Baritone (sprinting) and never wanders while it
 * has a target. Backs off from fusing creepers. Mob defense keeps running (this is a normal user task). As an
 * {@link ITaskEatsOnlyWhenHungry} it keeps {@link FoodChain} from snacking: the bot eats only when hunger is low. After each kill it picks up the drops within
 * {@link #DROP_RADIUS} blocks (optional).</p>
 *
 * <p>Never targets anything {@link HuntTargets#isProtected(Entity)} rejects, whatever the predicate says. Reusable:
 * build {@link Options} with any predicate and centre (e.g. "creepers inside this farm").</p>
 */
public class HuntEntitiesTask extends Task implements ITaskEatsOnlyWhenHungry {
   public static final int ALL = -1;
   public static final double DEFAULT_RADIUS = 48.0;
   public static final double CREEPER_DANGER_RADIUS = 7.0;
   public static final double CREEPER_SAFE_DISTANCE = 8.0;
   public static final long SEARCH_TIMEOUT_MS = 20_000L;
   public static final long UNREACHABLE_MS = 5_000L;
   public static final long NO_KILL_GIVE_UP_MS = 120_000L;
   public static final double DROP_RADIUS = 8.0;
   private static final long ALL_DONE_CONFIRM_MS = 2_000L;
   private static final long DROP_WINDOW_MS = 6_000L;
   private static final long DROP_STUCK_MS = 3_000L;
   private static final int REPICK_TICKS = 10;
   private static final double SWITCH_MARGIN = 3.0;
   private static final double KILL_SCAN_RANGE = 64.0;
   private final Options options;
   private final String countText;
   // State
   private Vec3 anchor;
   private long startMs;
   private long lastTickMs;
   private long lastTargetSeenMs;
   private long lastKillMs;
   private int ticks;
   private int killed;
   private int skipped;
   private final Map<Integer, LivingEntity> engaged = new HashMap<>();
   private final Set<Integer> counted = new HashSet<>();
   private final Set<Integer> blacklist = new HashSet<>();
   private final Set<Integer> allTargets = new HashSet<>();
   private int remaining;
   private LivingEntity current;
   private double targetBestDist;
   private long targetProgressMs;
   private float targetLastHealth;
   private final Deque<DropSpot> dropSpots = new ArrayDeque<>();
   private final Set<Integer> dropBlacklist = new HashSet<>();
   private ItemEntity currentDrop;
   private long currentDropSinceMs;
   private Task searchTask;
   private String phase = "";
   private String result;
   private boolean done;
   private boolean gaveUp;

   public HuntEntitiesTask(Options options) {
      this.options = options;
      this.countText = options.count == ALL ? "all" : Integer.toString(options.count);
   }

   /** Hunt {@code count} mobs of one type (or {@link #ALL}) within {@link #DEFAULT_RADIUS} of the player. */
   public HuntEntitiesTask(EntityType<?> type, int count) {
      this(Options.ofType(type).count(count));
   }

   // ---- Public state -------------------------------------------------------------------------------------------

   public int getKilled() {
      return this.killed;
   }

   public int getTargetCount() {
      return this.options.count;
   }

   public Options getOptions() {
      return this.options;
   }

   /** Set once the hunt has ended on its own (done or gave up): a one-line summary for chat / a toast. */
   public String getResultMessage() {
      return this.result;
   }

   /** True if the hunt ended without reaching its count (nothing left nearby, timeouts). */
   public boolean gaveUp() {
      return this.gaveUp;
   }

   /** "Hunting creeper 2/5 · radius 48", as shown on the action bar and in the command screen. */
   public String statusLine() {
      StringBuilder sb = new StringBuilder("Hunting ").append(this.options.label).append(' ').append(this.killed).append('/').append(this.countText);
      if (this.options.count == ALL && this.anchor != null) {
         sb.append(" (").append(this.remaining).append(" left)");
      }

      sb.append(" · radius ").append((int)Math.round(this.options.radius));
      if (!this.phase.isEmpty()) {
         sb.append(" · ").append(this.phase);
      }

      return sb.toString();
   }

   // ---- Task -----------------------------------------------------------------------------------------------------

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      long now = System.currentTimeMillis();
      if (this.anchor == null) {
         // First start (not a resume after an interruption).
         this.anchor = this.options.center != null ? this.options.center : mod.getPlayer().position();
         this.startMs = now;
         this.lastTargetSeenMs = now;
         this.lastKillMs = now;
         this.lastTickMs = now;
      }

      // On a resume, lastTickMs is left alone so compensatePause() can extend the timeouts by the time spent away.
      this.current = null;
      this.currentDrop = null;
      this.searchTask = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      LocalPlayer player = mod.getPlayer();
      long now = System.currentTimeMillis();
      this.compensatePause(now);
      this.ticks++;
      this.phase = "";
      if (this.done) {
         return null;
      }

      this.scanKills(mod, now);
      this.countRemaining(mod, now);
      if (this.ticks % 10 == 1) {
         this.showActionBar(player);
      }

      if (this.options.count != ALL && this.killed >= this.options.count && !this.hasDropsToCollect(mod, now)) {
         this.finish(false, "Hunt done: killed " + this.killed + " " + this.options.label + ".");
         return null;
      }

      if (now - this.lastKillMs > NO_KILL_GIVE_UP_MS) {
         this.finish(true, "Gave up hunting " + this.options.label + ": no kill in " + NO_KILL_GIVE_UP_MS / 1000L + " s (killed " + this.killed + "/" + this.countText + ").");
         return null;
      }

      // Respect the creeper blast radius, whether or not the creeper is our target.
      Creeper fusing = this.closestFusingCreeper(mod);
      if (fusing != null) {
         this.phase = "backing off from creeper";
         this.setDebugState("Backing off from fusing creeper");
         this.targetProgressMs = now;
         return new RunAwayFromCreepersTask(CREEPER_SAFE_DISTANCE);
      }

      // Re-pick: often, and immediately if the target is gone. Anything valid already in reach wins.
      boolean goalReached = this.options.count != ALL && this.killed >= this.options.count;
      if (this.current != null && (goalReached || !this.isValidTarget(mod, this.current))) {
         this.current = null;
      }

      if (!goalReached && (this.current == null || this.ticks % REPICK_TICKS == 0 || !this.canHit(mod, this.current))) {
         LivingEntity inReach = this.findHittable(mod);
         LivingEntity pick = inReach != null ? inReach : this.findClosest(mod);
         if (pick != null && pick != this.current
            && (this.current == null || inReach != null || this.score(player, pick) < this.score(player, this.current) - SWITCH_MARGIN)) {
            this.select(player, pick, now);
         }
      }

      if (this.current != null) {
         this.lastTargetSeenMs = now;
         if (this.checkStalled(mod, player, now)) {
            return null;
         }

         if (this.canHit(mod, this.current)) {
            this.phase = "attacking";
            this.setDebugState("Attacking " + this.options.label);
            this.attack(mod, player, this.current);
            return null;
         }
      }

      // Drops from the last kills come before running to the next target.
      if (this.options.collectDrops) {
         Task pickup = this.collectDrops(mod, player, now);
         if (pickup != null) {
            return pickup;
         }
      }

      if (this.current != null) {
         this.phase = "";
         this.setDebugState("Chasing " + this.options.label + " (" + (int)player.distanceTo(this.current) + " m)");
         mod.getMobDefenseChain().setTargetEntity(this.current);
         AbstractKillEntityTask.equipWeapon(mod);
         double reach = mod.getModSettings().getEntityReachRange();
         return new ChaseEntityTask(this.current, Math.max(1.0, reach - 1.0));
      }

      mod.getMobDefenseChain().resetTargetEntity();
      if (this.options.count == ALL && this.killed > 0 && this.remaining == 0 && now - this.lastTargetSeenMs > ALL_DONE_CONFIRM_MS) {
         this.finish(false, "Hunt done: killed all " + this.killed + " " + this.options.label + " within " + (int)this.options.radius + " blocks.");
         return null;
      }

      if (this.options.count != ALL && this.killed >= this.options.count) {
         this.finish(false, "Hunt done: killed " + this.killed + " " + this.options.label + ".");
         return null;
      }

      long searching = now - this.lastTargetSeenMs;
      if (searching > SEARCH_TIMEOUT_MS) {
         this.finish(true, "No more " + this.options.label + " nearby (killed " + this.killed + "/" + this.countText + ")."
            + (this.skipped > 0 ? " Skipped " + this.skipped + " unreachable." : ""));
         return null;
      }

      this.phase = "searching " + Math.max(0L, (SEARCH_TIMEOUT_MS - searching) / 1000L) + "s";
      this.setDebugState("Searching for " + this.options.label);
      return this.searchTask(player);
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = AltoClef.getInstance();
      if (mod != null && mod.getMobDefenseChain() != null) {
         mod.getMobDefenseChain().resetTargetEntity();
      }
   }

   @Override
   public boolean isFinished() {
      return this.done;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return this.statusLine();
   }

   // ---- Kill counting --------------------------------------------------------------------------------------------

   private boolean matches(Entity entity) {
      return entity instanceof LivingEntity && entity != Minecraft.getInstance().player && !HuntTargets.isProtected(entity) && this.options.matcher.test(entity);
   }

   private void scanKills(AltoClef mod, long now) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return;
      }

      LocalPlayer player = mod.getPlayer();
      double rangeSq = KILL_SCAN_RANGE * KILL_SCAN_RANGE;
      boolean inGrace = now - this.startMs <= SEARCH_TIMEOUT_MS;
      double radiusSq = this.options.radius * this.options.radius;

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (!this.matches(entity)) {
            continue;
         }

         LivingEntity living = (LivingEntity)entity;
         int id = living.getId();
         if (this.options.count == ALL && inGrace && !living.isDeadOrDying() && living.position().distanceToSqr(this.anchor) <= radiusSq) {
            this.allTargets.add(id);
         }

         if (!this.counted.contains(id) && !this.engaged.containsKey(id) && living.distanceToSqr(player) <= rangeSq && PlayerHitTracker.wasDamagedByPlayer(living)) {
            this.engaged.put(id, living);
         }
      }

      Iterator<Map.Entry<Integer, LivingEntity>> it = this.engaged.entrySet().iterator();

      while (it.hasNext()) {
         Map.Entry<Integer, LivingEntity> e = it.next();
         LivingEntity living = e.getValue();
         if (living.isDeadOrDying() || living.isRemoved() && living.getRemovalReason() == Entity.RemovalReason.KILLED) {
            it.remove();
            if (this.counted.add(e.getKey())) {
               this.onKill(mod, living, now);
            }
         } else if (living.isRemoved()) {
            it.remove();
         }
      }
   }

   private void onKill(AltoClef mod, LivingEntity victim, long now) {
      this.killed++;
      this.lastKillMs = now;
      this.allTargets.remove(victim.getId());
      if (victim == this.current) {
         this.current = null;
      }

      if (this.options.collectDrops) {
         this.dropSpots.addLast(new DropSpot(victim.position(), now));
      }

      mod.log("Hunt: killed " + HuntTargets.typeName(victim.getType()) + " (" + this.killed + "/" + this.countText + ")");
      this.showActionBar(mod.getPlayer());
   }

   private void countRemaining(AltoClef mod, long now) {
      if (this.options.count != ALL) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      int left = 0;
      if (mc.level != null) {
         for (Entity entity : mc.level.entitiesForRendering()) {
            if (this.allTargets.contains(entity.getId()) && entity instanceof LivingEntity living && this.isValidTarget(mod, living)) {
               left++;
            }
         }
      }

      this.remaining = left;
   }

   // ---- Targeting ------------------------------------------------------------------------------------------------

   private boolean isValidTarget(AltoClef mod, LivingEntity entity) {
      return entity.isAlive()
         && !entity.isDeadOrDying()
         && !entity.isRemoved()
         && this.matches(entity)
         && !this.blacklist.contains(entity.getId())
         && (this.options.count != ALL || this.allTargets.contains(entity.getId()))
         && entity.position().distanceToSqr(this.anchor) <= this.options.radius * this.options.radius
         && mod.getEntityTracker().isEntityReachable(entity);
   }

   /** Straight-line distance with a penalty for height difference (climbing / digging is slow). */
   private double score(LocalPlayer player, LivingEntity entity) {
      return player.distanceTo(entity) + Math.abs(entity.getY() - player.getY()) * 0.75;
   }

   private LivingEntity findClosest(AltoClef mod) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return null;
      }

      LocalPlayer player = mod.getPlayer();
      LivingEntity best = null;
      double bestScore = Double.POSITIVE_INFINITY;

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof LivingEntity living && this.isValidTarget(mod, living)) {
            double s = this.score(player, living);
            if (s < bestScore) {
               bestScore = s;
               best = living;
            }
         }
      }

      return best;
   }

   /** A valid target the bot can hit right now, the current one first. */
   private LivingEntity findHittable(AltoClef mod) {
      if (this.current != null && this.canHit(mod, this.current)) {
         return this.current;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return null;
      }

      double reach = mod.getModSettings().getEntityReachRange();
      LivingEntity best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof LivingEntity living) {
            double d = living.distanceToSqr(mod.getPlayer());
            if (d <= (reach + 1.0) * (reach + 1.0) && d < bestDist && this.isValidTarget(mod, living) && this.canHit(mod, living)) {
               bestDist = d;
               best = living;
            }
         }
      }

      return best;
   }

   private void select(LocalPlayer player, LivingEntity target, long now) {
      this.current = target;
      this.targetBestDist = player.distanceTo(target);
      this.targetProgressMs = now;
      this.targetLastHealth = target.getHealth();
   }

   /** Skip the current target if it got neither closer nor hurt for {@link #UNREACHABLE_MS}. Returns true if skipped. */
   private boolean checkStalled(AltoClef mod, LocalPlayer player, long now) {
      double d = player.distanceTo(this.current);
      float health = this.current.getHealth();
      if (d < this.targetBestDist - 1.0) {
         this.targetBestDist = d;
         this.targetProgressMs = now;
      }

      if (health < this.targetLastHealth || PlayerHitTracker.msSinceHit(this.current) < 1000L) {
         this.targetProgressMs = now;
      }

      this.targetLastHealth = health;
      if (now - this.targetProgressMs > UNREACHABLE_MS) {
         this.blacklist.add(this.current.getId());
         this.skipped++;
         mod.log("Hunt: can't reach " + HuntTargets.typeName(this.current.getType()) + " at " + this.current.blockPosition().toShortString() + ", skipping it.");
         this.current = null;
         return true;
      }

      return false;
   }

   private boolean canHit(AltoClef mod, LivingEntity entity) {
      if (entity == null || !mod.getControllerExtras().inRange(entity)) {
         return false;
      }

      EntityHitResult hit = LookHelper.raycast(mod.getPlayer(), entity, mod.getModSettings().getEntityReachRange());
      return hit != null && hit.getType() == HitResult.Type.ENTITY;
   }

   private void attack(AltoClef mod, LocalPlayer player, LivingEntity target) {
      mod.getMobDefenseChain().setTargetEntity(target);
      if (mod.getFoodChain().isTryingToEat() || !mod.getMLGBucketChain().doneMLG() || mod.getMLGBucketChain().isFalling(mod)) {
         return;
      }

      if (AbstractKillEntityTask.equipWeapon(mod)) {
         return;
      }

      LookHelper.lookAt(mod, target.getEyePosition());
      if (player.getAttackStrengthScale(0.5F) >= 0.95F) {
         mod.getControllerExtras().attack(target);
         this.targetProgressMs = System.currentTimeMillis();
      }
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

   // ---- Drops & searching ----------------------------------------------------------------------------------------

   private boolean hasDropsToCollect(AltoClef mod, long now) {
      return this.options.collectDrops && this.findDrop(mod, now) != null;
   }

   private ItemEntity findDrop(AltoClef mod, long now) {
      while (!this.dropSpots.isEmpty() && now - this.dropSpots.peekFirst().timeMs > DROP_WINDOW_MS) {
         this.dropSpots.pollFirst();
      }

      Minecraft mc = Minecraft.getInstance();
      if (this.dropSpots.isEmpty() || mc.level == null) {
         return null;
      }

      LocalPlayer player = mod.getPlayer();
      ItemEntity best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (!(entity instanceof ItemEntity item) || !item.isAlive() || item.isRemoved() || this.dropBlacklist.contains(item.getId())) {
            continue;
         }

         boolean nearKill = false;

         for (DropSpot spot : this.dropSpots) {
            // Spawned around the kill (the client starts counting an item's ticks when it first sees it).
            long ticksSinceKill = (now - spot.timeMs) / 50L;
            if (item.position().distanceToSqr(spot.pos) <= DROP_RADIUS * DROP_RADIUS && item.tickCount <= ticksSinceKill + 40L) {
               nearKill = true;
               break;
            }
         }

         if (nearKill && mod.getItemStorage().getSlotThatCanFitInPlayerInventory(item.getItem(), false).isPresent()) {
            double d = item.distanceToSqr(player);
            if (d < bestDist) {
               bestDist = d;
               best = item;
            }
         }
      }

      return best;
   }

   private Task collectDrops(AltoClef mod, LocalPlayer player, long now) {
      ItemEntity drop = this.findDrop(mod, now);
      if (drop == null) {
         this.currentDrop = null;
         return null;
      }

      if (drop != this.currentDrop) {
         this.currentDrop = drop;
         this.currentDropSinceMs = now;
      } else if (now - this.currentDropSinceMs > DROP_STUCK_MS) {
         this.dropBlacklist.add(drop.getId());
         this.currentDrop = null;
         return null;
      }

      this.phase = "picking up drops";
      this.setDebugState("Picking up drops");
      return new ChaseEntityTask(drop, 0.5);
   }

   private Task searchTask(LocalPlayer player) {
      double dx = player.getX() - this.anchor.x;
      double dz = player.getZ() - this.anchor.z;
      boolean far = dx * dx + dz * dz > this.options.radius * 0.6 * this.options.radius * 0.6;
      if (far) {
         if (!(this.searchTask instanceof GetToXZTask) || this.searchTask.isFinished()) {
            this.searchTask = new GetToXZTask((int)Math.floor(this.anchor.x), (int)Math.floor(this.anchor.z));
         }
      } else if (!(this.searchTask instanceof TimeoutWanderTask) || this.searchTask.isFinished()) {
         this.searchTask = new TimeoutWanderTask((float)Math.max(8.0, Math.min(24.0, this.options.radius / 2.0)));
      }

      return this.searchTask;
   }

   // ---- Helpers ------------------------------------------------------------------------------------------------

   /** Time spent while another chain (mob defense, eating, MLG) had control does not count against the timeouts. */
   private void compensatePause(long now) {
      long gap = now - this.lastTickMs;
      if (gap > 500L) {
         this.lastTargetSeenMs += gap;
         this.lastKillMs += gap;
         this.targetProgressMs += gap;
         this.currentDropSinceMs += gap;
         for (DropSpot spot : this.dropSpots) {
            spot.timeMs += gap;
         }
      }

      this.lastTickMs = now;
   }

   private void showActionBar(LocalPlayer player) {
      if (this.options.actionBar && player != null) {
         player.sendOverlayMessage(Component.literal(this.statusLine()));
      }
   }

   private void finish(boolean gaveUp, String message) {
      this.done = true;
      this.gaveUp = gaveUp;
      this.result = message;
      this.phase = gaveUp ? "gave up" : "done";
      this.setDebugState(message);
      LocalPlayer player = Minecraft.getInstance().player;
      if (this.options.actionBar && player != null) {
         player.sendOverlayMessage(Component.literal(message));
      }
   }

   private static final class DropSpot {
      final Vec3 pos;
      long timeMs;

      DropSpot(Vec3 pos, long timeMs) {
         this.pos = pos;
         this.timeMs = timeMs;
      }
   }

   /** What to hunt and how. Builder style: {@code Options.ofType(EntityTypes.CREEPER).count(5).radius(32)}. */
   public static final class Options {
      private final Predicate<Entity> matcher;
      private final String label;
      private int count = ALL;
      private double radius = DEFAULT_RADIUS;
      private boolean collectDrops = true;
      private boolean actionBar = true;
      private Vec3 center;

      public Options(Predicate<Entity> matcher, String label) {
         this.matcher = matcher;
         this.label = label;
      }

      public static Options ofType(EntityType<?> type) {
         return new Options(e -> e.getType() == type, HuntTargets.typeName(type));
      }

      /** Any hostile mob, see {@link HuntTargets#isHuntableHostile(Entity)}. */
      public static Options hostile() {
         return new Options(HuntTargets::isHuntableHostile, "hostile mobs");
      }

      /** Number of kills, or {@link HuntEntitiesTask#ALL}. */
      public Options count(int count) {
         this.count = count == ALL ? ALL : Math.max(1, count);
         return this;
      }

      public Options radius(double radius) {
         this.radius = Math.max(4.0, radius);
         return this;
      }

      public Options collectDrops(boolean collectDrops) {
         this.collectDrops = collectDrops;
         return this;
      }

      /** Show "Hunting X 2/5 · radius 48" on the action bar (default on). */
      public Options actionBar(boolean actionBar) {
         this.actionBar = actionBar;
         return this;
      }

      /** Centre of the hunting area; default is where the player stands when the hunt starts. */
      public Options center(Vec3 center) {
         this.center = center;
         return this;
      }

      public int count() {
         return this.count;
      }

      public double radius() {
         return this.radius;
      }

      public boolean collectDrops() {
         return this.collectDrops;
      }

      public String label() {
         return this.label;
      }
   }
}
