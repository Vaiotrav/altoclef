package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class ToastTextTest {
   /** 6 px per character, like the game font's average. */
   private static final ToIntFunction<String> MONO = s -> s.length() * 6;

   @Test
   void ellipsizeKeepsWhatFits() {
      assertEquals("short", ToastText.ellipsize("short", 60, MONO));
      assertEquals("", ToastText.ellipsize(null, 60, MONO));
      String cut = ToastText.ellipsize("The depot is full (12 items left to store)", 60, MONO);
      assertEquals("The dep...", cut);
      assertTrue(MONO.applyAsInt(cut) <= 60);
      assertEquals("ab...", ToastText.ellipsize("ab cdefgh", 36, MONO), "trailing space before the dots is dropped");
      assertEquals("", ToastText.ellipsize("anything long", 12, MONO), "no room even for the dots");
   }

   @Test
   void wrapBreaksAtSpaces() {
      List<String> lines = ToastText.wrap("one two three four five", 60, MONO);
      assertEquals(List.of("one two", "three four", "five"), lines);
      for (String line : lines) {
         assertTrue(MONO.applyAsInt(line) <= 60);
      }
   }

   @Test
   void wrapKeepsIndentAndBreaksLongWords() {
      // The long word starts right after "at" instead of leaving "at" alone on its line.
      assertEquals(List.of("  at a.b.C.", "  d(E.java:", "  1)"), ToastText.wrap("  at a.b.C.d(E.java:1)", 66, MONO));
      // Not when little room is left: the word starts on a new line.
      assertEquals(List.of("  abcdefgh", "  ijklmnopq", "  rstuvwxyz"), ToastText.wrap("  abcdefgh ijklmnopqrstuvwxyz", 66, MONO));
      // A stack frame stays with its "at" and breaks after a '.' near the end of the line.
      assertEquals(List.of("   at adris.altoclef.tasksystem.TaskRunner.tick(TaskRunner.", "   java:44)"),
         ToastText.wrap("   at adris.altoclef.tasksystem.TaskRunner.tick(TaskRunner.java:44)", 360, MONO));
      // Plain words are never broken just to fill a line.
      assertEquals(List.of("at", "abcdefghijklmnopqrst"), ToastText.wrap("at abcdefghijklmnopqrst", 120, MONO));
      List<String> words = ToastText.wrap("abcdefghijklmnop", 30, MONO);
      assertEquals(List.of("abcde", "fghij", "klmno", "p"), words);
      assertEquals(List.of(""), ToastText.wrap("", 30, MONO), "never empty");
      assertEquals(List.of("x"), ToastText.wrap("x", 0, MONO), "no width: unchanged");
      assertFalse(ToastText.wrap("a b", 1, MONO).isEmpty(), "too narrow still makes progress");
   }

   @Test
   void splitIntoTitleAndDetail() {
      int w = 24 * 6;
      assertArrayEquals(new String[]{"Bot stopped", ""}, ToastText.split("§aBot stopped", w, MONO));
      assertArrayEquals(new String[]{"Type a goto target first", "x y z, x z, y, or a dimension"},
         ToastText.split("Type a goto target first: x y z, x z, y, or a dimension", w, MONO));
      assertArrayEquals(new String[]{"The depot is full.", "Run @depot expand 2 to add two double chests."},
         ToastText.split("The depot is full. Run @depot expand 2 to add two double chests.", w, MONO));
      assertArrayEquals(new String[]{"first line", "second"}, ToastText.split("first line\nsecond\nthird", w, MONO));
      String[] wrapped = ToastText.split("Won't hunt the villager because it is protected by your settings", w, MONO);
      assertEquals("Won't hunt the villager", wrapped[0]);
      assertEquals("because it is protected by your settings", wrapped[1]);
   }

   @Test
   void durations() {
      assertEquals("less than 1 s", ToastText.duration(999));
      assertEquals("20 s", ToastText.duration(20_419));
      assertEquals("3 min", ToastText.duration(180_000));
      assertEquals("3 min 5 s", ToastText.duration(185_000));
      assertEquals("2 h", ToastText.duration(7_200_000));
      assertEquals("2 h 4 min", ToastText.duration(7_440_000));
   }

   @Test
   void firstLine() {
      assertEquals("a", ToastText.firstLine("a\nb"));
      assertEquals("", ToastText.firstLine(null));
   }

   @Test
   void baritoneLines() {
      assertEquals("Baritone: Pathing complete", BaritoneText.clean("[Baritone] Pathing complete"));
      assertEquals("Baritone: Arrived", BaritoneText.clean("§d[§5B§d]§7 Arrived"));
      assertEquals("Baritone: no tag", BaritoneText.clean("no tag"));
      assertEquals("", BaritoneText.clean("[Baritone]   "));
   }
}
