package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ActivityLogTest {
   private final AtomicLong clock = new AtomicLong(1_000);

   private ActivityLog log(int capacity) {
      return new ActivityLog(capacity, () -> this.clock.getAndAdd(10));
   }

   private static List<String> texts(List<ActivityEntry> entries) {
      return entries.stream().map(ActivityEntry::text).toList();
   }

   @Test
   void defaultCapacityIs200() {
      ActivityLog log = new ActivityLog();
      for (int i = 0; i < 250; i++) {
         log.add(Level.INFO, "message " + i);
      }

      assertEquals(200, log.capacity());
      assertEquals(200, log.size());
      assertEquals("message 249", log.newestFirst().get(0).text());
      assertEquals("message 50", log.newestFirst().get(199).text());
   }

   @Test
   void capDropsTheOldest() {
      ActivityLog log = this.log(3);
      for (int i = 1; i <= 5; i++) {
         log.add(Level.INFO, "m" + i);
      }

      assertEquals(3, log.size());
      assertEquals(List.of("m5", "m4", "m3"), texts(log.newestFirst()));
   }

   @Test
   void newestFirstWithTimes() {
      ActivityLog log = this.log(10);
      ActivityEntry a = log.add(Level.INFO, "first");
      ActivityEntry b = log.add(Level.WARNING, "second");
      ActivityEntry c = log.add(Level.DETAIL, "third");
      assertEquals(List.of(c, b, a), log.newestFirst());
      assertTrue(a.time() < b.time() && b.time() < c.time());
      assertTrue(a.id() < b.id() && b.id() < c.id());
      assertSame(c, log.newest());
   }

   @Test
   void levelFilter() {
      ActivityLog log = this.log(20);
      for (Level level : Level.values()) {
         log.add(level, level.label);
      }

      assertEquals(6, log.newestFirst(Level.DETAIL).size());
      assertEquals(List.of("Error", "Needs you", "Warning", "Done", "Info"), texts(log.newestFirst(Level.INFO)));
      assertEquals(List.of("Error", "Needs you", "Warning"), texts(log.newestFirst(Level.WARNING)));
      assertEquals(List.of("Error"), texts(log.newestFirst(Level.ERROR)));
      assertEquals(1, log.count(Level.DETAIL));
      assertEquals(1, log.count(Level.ERROR));
   }

   @Test
   void levelsAreOrdered() {
      assertTrue(Level.ERROR.atLeast(Level.WARNING));
      assertTrue(Level.ATTENTION.atLeast(Level.WARNING));
      assertTrue(Level.WARNING.atLeast(Level.WARNING));
      assertTrue(!Level.INFO.atLeast(Level.WARNING));
      assertEquals(Level.ERROR, Level.max(Level.INFO, Level.ERROR));
      assertEquals(Level.INFO, Level.max(null, Level.INFO));
      assertEquals(Level.INFO, Level.max(Level.INFO, null));
   }

   @Test
   void stripsColourCodes() {
      assertEquals("[Alto Clef] Hello world", ActivityLog.stripColors("§2§l§o[Alto Clef] §rHello §cworld§r"));
      assertEquals("plain", ActivityLog.stripColors("plain"));
      assertEquals("trailing", ActivityLog.stripColors("trailing§"));
      assertEquals("", ActivityLog.stripColors(null));
      ActivityLog log = this.log(5);
      assertEquals("Stored 12 items", log.add(Level.INFO, "§aStored §l12§r items").text());
   }

   @Test
   void cleansWhitespace() {
      assertEquals(" a\n  b\n c", ActivityLog.clean("\n\n a\r\n  b  \r c\t\n\n"), "indentation stays, trailing space and blank edge lines go");
      assertEquals("x y", ActivityLog.clean("x\ty"));
      assertEquals("", ActivityLog.clean("  \n \n"));
      ActivityLog log = this.log(5);
      assertEquals("(empty message)", log.add(Level.INFO, "§c  ").text());
      ActivityEntry titled = log.add(Level.INFO, "@stop", "", null);
      assertEquals("", titled.text());
      assertEquals(List.of("@stop"), titled.lines());
   }

   @Test
   void repeatsOfTheNewestAreCounted() {
      ActivityLog log = this.log(5);
      ActivityEntry first = log.add(Level.WARNING, "Can't reach the chest");
      long firstSeen = first.lastTime();
      ActivityEntry again = log.add(Level.WARNING, "§cCan't reach the chest");
      assertSame(first, again);
      assertEquals(2, first.count());
      assertTrue(first.lastTime() > firstSeen);
      assertEquals(firstSeen, first.time());
      assertEquals(1, log.size());

      log.add(Level.INFO, "Can't reach the chest");
      assertEquals(2, log.size(), "another level is another entry");
      log.add(Level.WARNING, "Can't reach the chest");
      assertEquals(3, log.size(), "only the newest entry absorbs repeats");
   }

   @Test
   void titleTextAndDetails() {
      ActivityLog log = this.log(5);
      ActivityEntry e = log.add(Level.ERROR, "Oops", "line one\nline two", "java.lang.IllegalStateException\n\tat a.b(C.java:1)");
      assertEquals(List.of("Oops", "line one", "line two"), e.lines());
      assertEquals("Oops", e.headline());
      assertEquals("Oops: line one line two", e.flat());
      assertEquals("java.lang.IllegalStateException\n at a.b(C.java:1)", e.details());
      ActivityEntry plain = log.add(Level.INFO, "solo");
      assertNull(plain.title());
      assertNull(plain.details());
      assertEquals("solo", plain.flat());
   }

   @Test
   void search() {
      ActivityLog log = this.log(10);
      log.add(Level.INFO, "@depot status", "Depot at 10 64 -3", null);
      log.add(Level.ERROR, null, "Crash in FarmBuildTask", "java.lang.NullPointerException");
      log.add(Level.WARNING, "Path blocked");
      assertEquals(1, log.newestFirst(Level.DETAIL, "DEPOT").size());
      assertEquals(1, log.newestFirst(Level.DETAIL, "nullpointer").size(), "details are searched");
      assertEquals(1, log.newestFirst(Level.DETAIL, "warning").size(), "the level name is searched");
      assertEquals(3, log.newestFirst(Level.DETAIL, "  ").size());
      assertEquals(0, log.newestFirst(Level.ERROR, "path").size());
   }

   @Test
   void unseenCountsAndClear() {
      ActivityLog log = this.log(10);
      ActivityEntry seen = log.add(Level.INFO, "a");
      log.add(Level.WARNING, "b");
      log.add(Level.INFO, "c");
      log.add(Level.ERROR, "d");
      assertEquals(2, log.countNewerThan(seen.id(), Level.WARNING));
      assertEquals(3, log.countNewerThan(seen.id(), Level.DETAIL));
      int version = log.version();
      log.clear();
      assertEquals(0, log.size());
      assertTrue(log.version() > version);
      assertNull(log.newest());
      ActivityEntry next = log.add(Level.INFO, "after clear");
      assertTrue(next.id() > seen.id(), "ids keep growing after a clear");
   }

   @Test
   void toastedMark() {
      ActivityLog log = this.log(3);
      ActivityEntry e = log.add(Level.SUCCESS, "Done: @get dirt 10", "Finished in 12 s", null);
      assertTrue(!e.toasted());
      int version = log.version();
      log.markToasted(e);
      assertTrue(e.toasted());
      assertTrue(log.version() > version);
   }

   @Test
   void concurrentWritersKeepTheCap() throws InterruptedException {
      ActivityLog log = new ActivityLog(50, System::currentTimeMillis);
      Thread[] threads = new Thread[4];
      for (int t = 0; t < threads.length; t++) {
         int id = t;
         threads[t] = new Thread(() -> {
            for (int i = 0; i < 500; i++) {
               log.add(Level.INFO, "t" + id + " " + i);
            }
         });
         threads[t].start();
      }

      for (Thread thread : threads) {
         thread.join();
      }

      assertEquals(50, log.size());
   }

   @Test
   void rejectsZeroCapacity() {
      assertThrows(IllegalArgumentException.class, () -> new ActivityLog(0, () -> 0));
   }
}
