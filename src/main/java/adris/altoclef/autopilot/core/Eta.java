package adris.altoclef.autopilot.core;

import java.util.Map;

/**
 * Rough time left for the running step: from how fast its progress bar moved so far, or a typical duration for the
 * kind of step while there is nothing to measure yet. Shown as "about 4 min".
 */
public final class Eta {
   private String stepId;
   private long startedAt;
   private double startFraction;
   private long lastAt;
   private double lastFraction;
   private long typicalMs;

   public void begin(StepSpec spec, long now, double fraction) {
      this.stepId = spec == null ? null : spec.id;
      this.startedAt = now;
      this.startFraction = clamp01(fraction);
      this.lastAt = now;
      this.lastFraction = this.startFraction;
      this.typicalMs = typicalMs(spec);
   }

   public String stepId() {
      return this.stepId;
   }

   public void sample(long now, double fraction) {
      this.lastAt = now;
      this.lastFraction = clamp01(fraction);
   }

   public double fraction() {
      return this.lastFraction;
   }

   /** Milliseconds left, or -1 when there is no sensible guess. */
   public long remainingMs(long now) {
      if (this.stepId == null) {
         return -1L;
      }

      long elapsed = Math.max(0L, now - this.startedAt);
      double gained = this.lastFraction - this.startFraction;
      if (this.lastFraction >= 1.0) {
         return 0L;
      }

      if (gained > 0.02 && elapsed >= 20_000L) {
         double rate = gained / Math.max(1L, this.lastAt - this.startedAt);
         return (long)((1.0 - this.lastFraction) / rate);
      }

      if (this.typicalMs <= 0) {
         return -1L;
      }

      // Not enough to measure: typical time, never below a minute once it ran over.
      return Math.max(60_000L, this.typicalMs - elapsed);
   }

   /** "less than a minute", "about 4 min", "about 1 h 20 min", or "" when unknown. */
   public static String text(long ms) {
      if (ms < 0) {
         return "";
      } else if (ms < 60_000L) {
         return "less than a minute";
      }

      long min = (ms + 59_999L) / 60_000L;
      if (min < 60) {
         return "about " + min + " min";
      }

      long h = min / 60;
      long m = min % 60;
      return m == 0 ? "about " + h + " h" : "about " + h + " h " + m + " min";
   }

   /** A rough typical duration for a step, from playing with AltoClef; only used before there is progress to measure. */
   public static long typicalMs(StepSpec spec) {
      if (spec == null || spec.kind == null) {
         return -1L;
      }

      long min = 60_000L;
      return switch (spec.kind) {
         case GET -> {
            long total = 0;
            for (Map.Entry<String, Integer> e : spec.items.entrySet()) {
               int tool = Math.max(Tiers.toolTier(e.getKey()), Tiers.armorTier(e.getKey()));
               long each = switch (tool) {
                  case Tiers.WOOD, Tiers.STONE -> min;
                  case Tiers.IRON -> 3 * min;
                  case Tiers.DIAMOND -> 6 * min;
                  case Tiers.NETHERITE -> 30 * min;
                  default -> 2 * min;
               };
               total += each * Math.max(1, Math.min(e.getValue(), 8));
            }

            yield Math.max(min, total);
         }
         case GATHER -> {
            long stacks = 0;
            for (int n : spec.items.values()) {
               stacks += Math.max(1, (n + 63) / 64);
            }

            yield Math.max(min, stacks * 3 * min);
         }
         case EQUIP_ARMOR -> Tiers.tierByName(spec.arg("tier")) >= Tiers.DIAMOND ? 25 * min : 12 * min;
         case FOOD -> 4 * min;
         case PLACE_BED -> 5 * min;
         case SLEEP -> min;
         case SET_HOME, CRAFTING_CORNER, DEPOT_STORE, COLLECT_FARM, REGISTER_FARM -> min;
         case DEPOT_SETUP, LIGHT_AREA, DEPOT_SORT -> 3 * min;
         case FURNACE_BANK -> 6 * min;
         case DEPOT_TAKE -> min;
         case SMELT -> Math.max(min, spec.intArg("target", 64) * 10_000L / Math.max(1, spec.intArg("furnaces", 8)));
         case BUILD_PROJECT -> Math.max(2 * min, spec.intArg("blocks", 300) * 1_000L);
         case RUN_FARM -> spec.intArg("minutes", 10) * min;
         case IDLE -> spec.intArg("seconds", 60) * 1000L;
         case NEEDS_USER -> -1L;
      };
   }

   private static double clamp01(double v) {
      return Double.isNaN(v) ? 0.0 : Math.max(0.0, Math.min(1.0, v));
   }
}
