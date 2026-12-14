package adris.altoclef.autopilot.core.state;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Keeps the most recent history lines (oldest first), dropping the oldest past {@link #MAX}. */
public final class History {
   public static final int MAX = 300;

   private History() {
   }

   public static HistoryEntry add(List<HistoryEntry> list, long now, HistoryEntry.Kind kind, String text) {
      HistoryEntry last = list.isEmpty() ? null : list.get(list.size() - 1);
      // The same line twice in a row within a minute is noise (e.g. a repeating warning).
      if (last != null && last.kind == kind && last.text.equals(text) && now - last.time < 60_000L) {
         last.time = now;
         return last;
      }

      HistoryEntry e = new HistoryEntry(now, kind, text);
      list.add(e);
      while (list.size() > MAX) {
         list.remove(0);
      }

      return e;
   }

   /** Newest first, at most {@code limit}. */
   public static List<HistoryEntry> newest(List<HistoryEntry> list, int limit) {
      List<HistoryEntry> copy = new ArrayList<>(list);
      Collections.reverse(copy);
      return copy.size() > limit ? copy.subList(0, limit) : copy;
   }

   /** "5 s ago", "3 min ago", "2 h ago", "4 days ago". */
   public static String ago(long then, long now) {
      long s = Math.max(0L, (now - then) / 1000L);
      if (s < 60) {
         return s + " s ago";
      } else if (s < 3600) {
         return s / 60 + " min ago";
      } else if (s < 86400) {
         return s / 3600 + " h ago";
      } else {
         long d = s / 86400;
         return d + (d == 1 ? " day ago" : " days ago");
      }
   }
}
