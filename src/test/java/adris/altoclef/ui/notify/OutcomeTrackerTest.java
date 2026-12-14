package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OutcomeTrackerTest {
   @Test
   void noRecentMessageSaysHowLongItTook() {
      OutcomeTracker t = new OutcomeTracker();
      t.message(Level.INFO, "Crafting planks", 1_000);
      OutcomeTracker.TaskEnd end = t.end("@get furnace 1", 20_419, 30_000);
      assertEquals(Level.SUCCESS, end.level());
      assertEquals("Done: @get furnace 1", end.title());
      assertEquals("Finished in 20 s", end.detail());
      assertTrue(end.toast());
   }

   @Test
   void lastMessageJustBeforeTheEndIsTheOutcome() {
      OutcomeTracker t = new OutcomeTracker();
      t.message(Level.INFO, "§aStored 120 items in the depot (3 chests).\nsecond line", 10_000);
      OutcomeTracker.TaskEnd end = t.end("@depot store", 5_000, 10_400);
      assertEquals("Done: @depot store", end.title());
      assertEquals("Stored 120 items in the depot (3 chests).", end.detail());
   }

   @Test
   void warningMeansStoppedAndAttentionMeansNeedsYou() {
      OutcomeTracker t = new OutcomeTracker();
      t.message(Level.WARNING, "Farm build: out of trapdoors. Run @farm gather", 10_000);
      OutcomeTracker.TaskEnd end = t.end("@farm build", 60_000, 10_050);
      assertEquals(Level.WARNING, end.level());
      assertEquals("Stopped: @farm build", end.title());
      assertEquals("Farm build: out of trapdoors. Run @farm gather", end.detail());

      t.message(Level.ATTENTION, "Depot full", 20_000);
      end = t.end("@depot store", 1_000, 20_100);
      assertEquals(Level.ATTENTION, end.level());
      assertEquals("Needs you: @depot store", end.title());
   }

   @Test
   void messagesWhileEndingCountEvenWhenSlow() {
      OutcomeTracker t = new OutcomeTracker();
      t.beginEnding();
      assertTrue(t.isEnding());
      t.message(Level.INFO, "Hunted 3 cows", 10_000);
      OutcomeTracker.TaskEnd end = t.end("@hunt cow 3", 9_000, 10_000 + OutcomeTracker.WINDOW_MS);
      assertEquals("Hunted 3 cows", end.detail());
      assertFalse(t.isEnding(), "end() resets");
   }

   @Test
   void detailAndErrorsAreNotOutcomes() {
      OutcomeTracker t = new OutcomeTracker();
      t.message(Level.DETAIL, "Refreshed inventory...", 10_000);
      t.message(Level.ERROR, "NullPointerException", 10_000);
      t.message(Level.INFO, "   ", 10_000);
      assertEquals("Finished in 3 s", t.end("@x", 3_000, 10_010).detail());
   }

   @Test
   void anotherToastJustBeforeTheEndReplacesTheDoneToast() {
      OutcomeTracker t = new OutcomeTracker();
      t.toastShown(10_000);
      assertFalse(t.end("@depot store", 2_000, 10_500).toast());
      t.toastShown(10_000);
      assertTrue(t.end("@depot store", 2_000, 10_000 + OutcomeTracker.WINDOW_MS + 1).toast());
   }

   @Test
   void resetForgetsTheLastTask() {
      OutcomeTracker t = new OutcomeTracker();
      t.message(Level.WARNING, "old", 10_000);
      t.reset();
      OutcomeTracker.TaskEnd end = t.end(null, 500, 10_001);
      assertEquals("Done: task", end.title());
      assertEquals("Finished in less than 1 s", end.detail());
   }
}
