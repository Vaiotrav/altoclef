package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class ActivityRowsTest {
   private static final ToIntFunction<String> MONO = s -> s.length() * 6;

   private static List<ActivityRows.Row> rows(ActivityLog log, Set<Long> open, int width) {
      return ActivityRows.build(log.newestFirst(), open, width, MONO, t -> "12:00:00");
   }

   @Test
   void oneRowPerShortEntryNewestFirst() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      log.add(Level.INFO, "older");
      log.add(Level.WARNING, "newer");
      List<ActivityRows.Row> rows = rows(log, Set.of(), 300);
      assertEquals(2, rows.size());
      assertEquals("newer", rows.get(0).text());
      assertEquals(ActivityRows.Kind.HEAD, rows.get(0).kind());
      assertEquals("12:00:00", rows.get(0).time());
      assertEquals("older", rows.get(1).text());
   }

   @Test
   void repeatsShowACount() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      log.add(Level.WARNING, "No path");
      log.add(Level.WARNING, "No path");
      log.add(Level.WARNING, "No path");
      assertEquals("No path  (x3)", rows(log, Set.of(), 300).get(0).text());
   }

   @Test
   void titledEntryAndWrapping() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      log.add(Level.INFO, "@depot status", "Depot: 4 double chests at 10 64 -3", null);
      List<ActivityRows.Row> rows = rows(log, Set.of(), 120);
      assertEquals("@depot status", rows.get(0).text());
      assertEquals(ActivityRows.Kind.BODY, rows.get(1).kind());
      assertNull(rows.get(1).time());
      for (ActivityRows.Row row : rows) {
         assertTrue(MONO.applyAsInt(row.text()) <= 120, row.text());
      }
   }

   @Test
   void longEntriesCollapseAndExpand() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      ActivityEntry e = log.add(Level.INFO, "@help", "l1\nl2\nl3\nl4\nl5\nl6", null);
      List<ActivityRows.Row> closed = rows(log, Set.of(), 300);
      assertEquals(ActivityLayout.COLLAPSE_AFTER, closed.size());
      ActivityRows.Row more = closed.get(closed.size() - 1);
      assertEquals(ActivityRows.Kind.MORE, more.kind());
      assertEquals("+4 more lines - click to show", more.text());
      List<ActivityRows.Row> open = rows(log, Set.of(e.id()), 300);
      assertEquals(8, open.size());
      assertEquals("Click to show less", open.get(7).text());
   }

   @Test
   void errorsShowTheirStackWhenOpened() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      ActivityEntry e = log.add(Level.ERROR, null, "Crash in FarmBuildTask", "java.lang.NullPointerException\n\tat a.B.c(B.java:10)");
      List<ActivityRows.Row> closed = rows(log, Set.of(), 300);
      assertEquals(2, closed.size());
      assertEquals("Click for details", closed.get(1).text());
      List<ActivityRows.Row> open = rows(log, Set.of(e.id()), 300);
      assertEquals("  java.lang.NullPointerException", open.get(1).text());
      assertEquals("   at a.B.c(B.java:10)", open.get(2).text());
      assertEquals("Click to show less", open.get(3).text());
   }

   @Test
   void veryLongStacksAreCut() {
      StringBuilder stack = new StringBuilder("java.lang.StackOverflowError");
      for (int i = 0; i < 100; i++) {
         stack.append("\n\tat x.Y.z(Y.java:").append(i).append(')');
      }

      ActivityLog log = new ActivityLog(10, () -> 0);
      ActivityEntry e = log.add(Level.ERROR, null, "Boom", stack.toString());
      List<ActivityRows.Row> open = rows(log, Set.of(e.id()), 600);
      assertEquals("  ... 61 more (full text in logs/latest.log)", open.get(open.size() - 2).text());
   }

   @Test
   void footerShortensWhenNarrow() {
      assertEquals("1 entry, newest first. Click to open, right-click to copy.", ActivityRows.footer(1, 1, 1000, MONO));
      assertEquals("9 of 14 entries, newest first. Click to open, right-click to copy.", ActivityRows.footer(9, 14, 1000, MONO));
      assertEquals("9 of 14 entries, newest first.", ActivityRows.footer(9, 14, 200, MONO));
   }

   @Test
   void rowColours() {
      ActivityLog log = new ActivityLog(10, () -> 0);
      log.add(Level.SUCCESS, "Done: @get dirt", "Finished in 3 s", null);
      log.add(Level.DETAIL, "Refreshed inventory...\nsecond line");
      List<ActivityRows.Row> rows = rows(log, Set.of(), 300);
      assertEquals(Level.DETAIL.text, ActivityRows.color(rows.get(0), false));
      assertEquals(Level.DETAIL.text, ActivityRows.color(rows.get(1), false), "untitled details stay grey");
      assertEquals(Level.SUCCESS.text, ActivityRows.color(rows.get(2), false));
      assertEquals(ActivityLayout.BODY_COLOR, ActivityRows.color(rows.get(3), false), "a titled entry's text is lighter");
      ActivityEntry e = log.add(Level.ERROR, null, "Boom", "java.lang.RuntimeException\n\tat a.B.c(B.java:1)");
      List<ActivityRows.Row> open = rows(log, Set.of(e.id()), 300);
      assertEquals(ActivityRows.Kind.DETAILS, open.get(1).kind());
      assertEquals(ActivityLayout.MUTED, ActivityRows.color(open.get(1), false));
      assertEquals(ActivityLayout.MORE_COLOR, ActivityRows.color(open.get(3), false));
      assertEquals(ActivityLayout.MORE_HOVER_COLOR, ActivityRows.color(open.get(3), true));
   }

   @Test
   void tooltipLines() {
      long[] now = {1_000};
      ActivityLog log = new ActivityLog(10, () -> now[0]);
      log.add(Level.WARNING, "No path");
      now[0] = 5_000;
      ActivityEntry repeated = log.add(Level.WARNING, "No path");
      List<ActivityRows.Tip> tip = ActivityRows.tooltip(repeated, false, false, t -> "t" + t);
      assertEquals("Warning - t1000, 2 times, last at t5000", tip.get(0).text());
      assertEquals(Level.WARNING.accent, tip.get(0).color());
      assertEquals("No path", tip.get(1).text());
      assertEquals("Right-click to copy.", tip.get(2).text());

      StringBuilder text = new StringBuilder("line 0");
      StringBuilder stack = new StringBuilder("java.lang.RuntimeException");
      for (int i = 1; i < 20; i++) {
         text.append("\nline ").append(i);
         stack.append("\n\tat a.B.c").append(i).append("(B.java:").append(i).append(')');
      }

      ActivityEntry big = log.add(Level.ERROR, null, text.toString(), stack.toString());
      log.markToasted(big);
      tip = ActivityRows.tooltip(big, true, false, t -> "t");
      assertEquals(1 + ActivityRows.TIP_MAX_LINES + 1 + ActivityRows.TIP_MAX_STACK + 1, tip.size());
      assertEquals("...", tip.get(1 + ActivityRows.TIP_MAX_LINES).text());
      assertEquals("java.lang.RuntimeException", tip.get(2 + ActivityRows.TIP_MAX_LINES).text());
      assertEquals(ActivityRows.TIP_STACK, tip.get(2 + ActivityRows.TIP_MAX_LINES).color());
      assertEquals("Click to show all. Right-click to copy. Was shown as a toast.", tip.get(tip.size() - 1).text());
      assertEquals("Click to show less. Right-click to copy. Was shown as a toast.",
         ActivityRows.tooltip(big, true, true, t -> "t").get(tip.size() - 1).text());
   }
}
