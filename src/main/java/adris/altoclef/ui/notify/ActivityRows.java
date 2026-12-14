package adris.altoclef.ui.notify;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.LongFunction;
import java.util.function.ToIntFunction;

/**
 * Turns history entries (newest first) into the text rows the Activity tab draws: each entry starts with a HEAD row
 * (time + first line), its other lines follow as BODY rows (wrapped to the list width), and long entries are collapsed
 * behind a MORE row that a click expands. Pure Java, shared with the mock renderer.
 */
public final class ActivityRows {
   public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

   public enum Kind {
      /** First row of an entry: time + headline. */
      HEAD,
      /** More lines of the message. */
      BODY,
      /** Stack trace lines of an expanded error. */
      DETAILS,
      /** "+3 more lines - click to show" / "Click to show less". */
      MORE
   }

   /** One drawn row. {@code time} is set on HEAD rows only. */
   public record Row(ActivityEntry entry, Kind kind, String text, String time) {
   }

   private ActivityRows() {
   }

   public static String clock(long epochMillis) {
      return TIME.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
   }

   /**
    * @param entries newest first
    * @param expanded ids of the entries the player expanded
    * @param textWidth width available for the message text
    * @param width font width of a string
    * @param timeFormat formats an entry's time for the time column
    */
   public static List<Row> build(List<ActivityEntry> entries, Set<Long> expanded, int textWidth, ToIntFunction<String> width,
                                 LongFunction<String> timeFormat) {
      List<Row> rows = new ArrayList<>();
      for (ActivityEntry e : entries) {
         List<String> lines = new ArrayList<>(e.lines());
         if (e.count() > 1) {
            lines.set(0, lines.get(0) + "  (x" + e.count() + ")");
         }

         List<String> wrapped = new ArrayList<>();
         for (String line : lines) {
            wrapped.addAll(ToastText.wrap(line, textWidth, width));
         }

         boolean open = expanded.contains(e.id());
         boolean hasDetails = e.details() != null;
         List<String> details = new ArrayList<>();
         if (open && hasDetails) {
            String[] detail = e.details().split("\n");
            int n = Math.min(detail.length, ActivityLayout.MAX_DETAIL_LINES);
            for (int i = 0; i < n; i++) {
               details.addAll(ToastText.wrap("  " + detail[i], textWidth, width));
            }

            if (detail.length > n) {
               details.add("  ... " + (detail.length - n) + " more (full text in logs/latest.log)");
            }
         }

         boolean collapsible = wrapped.size() > ActivityLayout.COLLAPSE_AFTER || hasDetails;
         String time = timeFormat.apply(e.time());
         if (!collapsible) {
            addRows(rows, e, wrapped, time);
         } else if (open) {
            addRows(rows, e, wrapped, time);
            for (String line : details) {
               rows.add(new Row(e, Kind.DETAILS, line, null));
            }

            rows.add(new Row(e, Kind.MORE, "Click to show less", null));
         } else if (wrapped.size() > ActivityLayout.COLLAPSE_AFTER) {
            int keep = ActivityLayout.COLLAPSE_AFTER - 1;
            addRows(rows, e, wrapped.subList(0, keep), time);
            int more = wrapped.size() - keep;
            rows.add(new Row(e, Kind.MORE, "+" + more + " more line" + (more == 1 ? "" : "s") + (hasDetails ? " and details" : "") + " - click to show", null));
         } else {
            addRows(rows, e, wrapped, time);
            rows.add(new Row(e, Kind.MORE, "Click for details", null));
         }
      }

      return rows;
   }

   private static void addRows(List<Row> rows, ActivityEntry e, List<String> lines, String time) {
      for (int i = 0; i < lines.size(); i++) {
         rows.add(new Row(e, i == 0 ? Kind.HEAD : Kind.BODY, lines.get(i), i == 0 ? time : null));
      }
   }
}
