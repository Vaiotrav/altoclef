package adris.altoclef.ui.notify;

/**
 * How important an AltoClef message is. Ordered from least to most important, so "at least WARNING" filters work.
 *
 * <p>Pure Java (no Minecraft classes): shared by the notifier, the Activity tab, the toast and the unit tests.</p>
 */
public enum Level {
   /** Routine chatter: "Refreshed inventory...", "User Task Set: ...", pathing details. History only, grey. */
   DETAIL("Detail", 0xFF707070, 0xFF9A9A9A, 4000),
   /** Normal messages and command replies. History only, unless it answers a command you ran. */
   INFO("Info", 0xFF4FA3FF, 0xFFE6E6E6, 4000),
   /** A task finished. */
   SUCCESS("Done", 0xFF4CD04C, 0xFF7CEB7C, 5000),
   /** Something went wrong but the bot carries on (or stopped on its own). History only unless it ends a task. */
   WARNING("Warning", 0xFFFF9A3C, 0xFFFFB866, 6000),
   /** The bot needs something from you: a goto target, materials, a resume decision, a full depot. */
   ATTENTION("Needs you", 0xFFFFD23F, 0xFFFFE066, 8000),
   /** A bug or an exception. Short toast; the full text and stack trace go to the Activity tab and the game log. */
   ERROR("Error", 0xFFFF4545, 0xFFFF7070, 8000);

   /** Shown in the Activity tab's legend and tooltips. */
   public final String label;
   /** Accent colour (ARGB): the bar on the left of a toast and of an Activity entry. */
   public final int accent;
   /** Text colour (ARGB) of the message in the Activity tab and of a toast's title. */
   public final int text;
   /** How long a toast of this level stays (before Minecraft's notification-time multiplier). */
   public final long toastMillis;

   Level(String label, int accent, int text, long toastMillis) {
      this.label = label;
      this.accent = accent;
      this.text = text;
      this.toastMillis = toastMillis;
   }

   public boolean atLeast(Level other) {
      return this.ordinal() >= other.ordinal();
   }

   public static Level max(Level a, Level b) {
      if (a == null) {
         return b;
      }

      if (b == null) {
         return a;
      }

      return a.ordinal() >= b.ordinal() ? a : b;
   }
}
