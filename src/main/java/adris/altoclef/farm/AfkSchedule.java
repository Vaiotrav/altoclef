package adris.altoclef.farm;

import java.util.Locale;

/** When {@code @farm afk} empties the farm chests: every N minutes (5 to 600), or never. Pure, unit-tested. */
public final class AfkSchedule {
   public static final int MIN_MINUTES = 5;
   public static final int MAX_MINUTES = 600;
   /** What the H screen's Auto button steps through (after the last: off). */
   public static final int[] STEPS = {15, 30, 60, 120};

   private AfkSchedule() {
   }

   /** "30", "30m", "30min" -> 30 (kept within 5 to 600); "off", "no", "0" -> 0; null if it isn't either. */
   public static Integer parseMinutes(String word) {
      if (word == null) {
         return null;
      }

      String w = word.trim().toLowerCase(Locale.ROOT);
      if (w.equals("off") || w.equals("no") || w.equals("never") || w.equals("0")) {
         return 0;
      }

      if (w.endsWith("min")) {
         w = w.substring(0, w.length() - 3);
      } else if (w.endsWith("m")) {
         w = w.substring(0, w.length() - 1);
      }

      try {
         int n = Integer.parseInt(w);
         return n < 1 ? null : Math.max(MIN_MINUTES, Math.min(MAX_MINUTES, n));
      } catch (NumberFormatException e) {
         return null;
      }
   }

   /** The next setting after {@code minutes} on the H screen's button: 0 -> 15 -> 30 -> 60 -> 120 -> 0. */
   public static int nextStep(int minutes) {
      for (int step : STEPS) {
         if (step > minutes) {
            return step;
         }
      }

      return 0;
   }

   /** When the next collect is due after {@code fromMs}, or never (Long.MAX_VALUE) when off. */
   public static long nextDue(long fromMs, int minutes) {
      return minutes > 0 ? fromMs + minutes * 60_000L : Long.MAX_VALUE;
   }

   /** Whole minutes until {@code dueMs}, rounded up, never below 0. */
   public static long minutesLeft(long dueMs, long nowMs) {
      return dueMs == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0, (dueMs - nowMs + 59_999L) / 60_000L);
   }
}
