package adris.altoclef.ui.notify;

/**
 * Text of a Baritone message for the activity history: Baritone puts "[Baritone] " (or "[B] ") in front of every line
 * it logs; the history shows "Baritone: ..." instead. Pure Java.
 */
public final class BaritoneText {
   private BaritoneText() {
   }

   public static String clean(String raw) {
      String s = ActivityLog.clean(raw);
      for (String tag : new String[]{"[Baritone]", "[B]"}) {
         if (s.startsWith(tag)) {
            s = s.substring(tag.length()).strip();
            break;
         }
      }

      return s.isEmpty() ? "" : "Baritone: " + s;
   }
}
