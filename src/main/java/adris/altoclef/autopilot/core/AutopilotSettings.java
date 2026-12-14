package adris.altoclef.autopilot.core;

import adris.altoclef.autopilot.core.goals.GoalContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * {@code altoclef/autopilot_settings.json}. Every field has a safe default; unknown fields are ignored and values out
 * of range are pulled back in range ({@link #clamp()}), so a typo never breaks Autopilot.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class AutopilotSettings {
   /** After a disconnect, continue by itself once back in the same world. */
   public boolean autoResume = true;
   /** Seconds to wait after joining before continuing (time to press Pause). */
   public int autoResumeDelaySeconds = 10;
   /** Sleep in the known bed at night (skips the night, keeps phantoms away). */
   public boolean sleepAtNight = true;
   /** Only walk to the bed to sleep when it is this close (blocks). */
   public int maxBedDistance = 64;
   /** At or below this health (half hearts) with monsters close: run away. */
   public int retreatHealth = 6;
   /** Wait and heal until this health before going back to work. */
   public int healTo = 14;
   public int stuckSeconds = 45;
   public int noProgressSeconds = 300;
   public int loopWindowSeconds = 120;
   /** Fixes per step before it is skipped. */
   public int maxFixAttempts = 3;
   /** Allow Autopilot to switch Meteor modules (e.g. flight while building the creeper farm). Off: never touches Meteor. */
   public boolean allowMeteorToggles = false;
   /** Empty farm chests this often (minutes). */
   public int farmCollectMinutes = 60;
   /** Longest wait next to a farm before checking for other work (minutes). */
   public int farmAfkMinutes = 10;
   /** Radius around home that gets torches. */
   public int lightRadius = 16;
   /** Furnaces in the furnace bank built by the Base goal. */
   public int baseFurnaces = 8;
   /** Food points to carry. */
   public int foodUnits = 20;
   /** Look for catalog updates online (built-in library and the lists in catalog-sources.json). */
   public boolean checkCatalogUpdates = true;
   /** Show the current step above the hotbar. */
   public boolean showActionBar = true;
   /** The tutorial was shown. */
   public boolean firstRunDone = false;

   public AutopilotSettings clamp() {
      this.autoResumeDelaySeconds = clamp(this.autoResumeDelaySeconds, 0, 300);
      this.maxBedDistance = clamp(this.maxBedDistance, 8, 256);
      this.retreatHealth = clamp(this.retreatHealth, 1, 19);
      this.healTo = clamp(this.healTo, this.retreatHealth + 1, 20);
      this.stuckSeconds = clamp(this.stuckSeconds, 10, 600);
      this.noProgressSeconds = clamp(this.noProgressSeconds, 60, 3600);
      this.loopWindowSeconds = clamp(this.loopWindowSeconds, 30, 900);
      this.maxFixAttempts = clamp(this.maxFixAttempts, 1, 10);
      this.farmCollectMinutes = clamp(this.farmCollectMinutes, 5, 24 * 60);
      this.farmAfkMinutes = clamp(this.farmAfkMinutes, 2, 120);
      this.lightRadius = clamp(this.lightRadius, 4, 48);
      this.baseFurnaces = clamp(this.baseFurnaces, 1, 32);
      this.foodUnits = clamp(this.foodUnits, 4, 200);
      return this;
   }

   @JsonIgnore
   public Watchdog.Limits limits() {
      Watchdog.Limits l = new Watchdog.Limits();
      l.stuckSeconds = this.stuckSeconds;
      l.noProgressSeconds = this.noProgressSeconds;
      l.loopWindowSeconds = this.loopWindowSeconds;
      l.maxFixAttempts = this.maxFixAttempts;
      return l;
   }

   @JsonIgnore
   public GoalContext goalContext() {
      GoalContext c = GoalContext.defaults();
      c.baseFurnaces = this.baseFurnaces;
      c.lightRadius = this.lightRadius;
      c.foodUnits = this.foodUnits;
      c.farmAfkMinutes = this.farmAfkMinutes;
      return c;
   }

   private static int clamp(int v, int lo, int hi) {
      return Math.max(lo, Math.min(hi, v));
   }
}
