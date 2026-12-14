package adris.altoclef.farm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.farm.FarmAccessPlan.Kind;
import org.junit.jupiter.api.Test;

/** The access ladder's layout and counts, and the AFK auto-collect schedule. */
class FarmAccessTest {
   private static final int BASE_Y = 200;

   @Test
   void columnRunsFromTheSeaToTheRoom() {
      int bottom = FarmAccessPlan.bottomDy(BASE_Y);
      assertEquals(FarmAccessPlan.SEA_Y, BASE_Y + bottom, "starts at the sea surface");
      // Step and pillar foot at the sea surface, the ladder from one above it.
      assertEquals(Kind.PILLAR, FarmAccessPlan.kindAt(21, bottom, 11, BASE_Y));
      assertEquals(Kind.STEP, FarmAccessPlan.kindAt(20, bottom, 11, BASE_Y));
      assertEquals(Kind.LADDER, FarmAccessPlan.kindAt(20, bottom + 1, 11, BASE_Y));
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(20, bottom - 1, 11, BASE_Y), "nothing under the sea surface");
      // Every level up to the room: pillar and ladder, side by side.
      for (int dy = bottom + 1; dy <= -30; dy++) {
         assertEquals(Kind.PILLAR, FarmAccessPlan.kindAt(21, dy, 11, BASE_Y), "pillar at " + dy);
         assertEquals(Kind.LADDER, FarmAccessPlan.kindAt(20, dy, 11, BASE_Y), "ladder at " + dy);
      }

      // The pillar reaches the room floor (the hatch's support); the corridor floor over the ladder is the hatch, not part of the column.
      assertEquals(Kind.PILLAR, FarmAccessPlan.kindAt(21, -29, 11, BASE_Y));
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(20, -29, 11, BASE_Y));
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(21, -28, 11, BASE_Y), "above the room the farm's own pillar carries on");
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(19, -60, 11, BASE_Y));
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(20, -60, 10, BASE_Y));
   }

   @Test
   void countsMatchTheColumn() {
      int bottom = FarmAccessPlan.bottomDy(BASE_Y);
      int pillar = 0;
      int steps = 0;
      int ladders = 0;
      for (int dy = bottom - 3; dy <= 0; dy++) {
         for (int x = 18; x <= 22; x++) {
            switch (FarmAccessPlan.kindAt(x, dy, 11, BASE_Y)) {
               case PILLAR -> pillar++;
               case STEP -> steps++;
               case LADDER -> ladders++;
               default -> {
               }
            }
         }
      }

      assertEquals(1, steps);
      // The pillar block at the room floor (dy -29) is already the farm's own, so it isn't new cobblestone.
      assertEquals(pillar - 1 + steps, FarmAccessPlan.cobblestone(BASE_Y));
      // Ladders: the column's, the hatch, and the one that gets the builder onto the pillar before the room exists.
      assertEquals(ladders + 2, FarmAccessPlan.ladders(BASE_Y));
      assertEquals(110, FarmAccessPlan.cobblestone(BASE_Y));
      assertEquals(110, FarmAccessPlan.ladders(BASE_Y));
      assertEquals(109, FarmAccessPlan.height(BASE_Y));
   }

   @Test
   void noColumnWhenTheRoomIsAtTheSea() {
      assertTrue(FarmAccessPlan.possible(200));
      assertFalse(FarmAccessPlan.possible(90));
      assertEquals(0, FarmAccessPlan.cobblestone(90));
      assertEquals(0, FarmAccessPlan.ladders(90));
      assertEquals(Kind.NONE, FarmAccessPlan.kindAt(21, -30, 11, 90));
   }

   /** A column from the sea (y 0) up, bottom first: '~' water, '#' a block, 'H' a rung, ' ' air. */
   private static boolean drop(String column) {
      return FarmAccessPlan.safeDrop(y -> switch (column.charAt(y)) {
         case '~' -> FarmAccessPlan.Space.WATER;
         case '#' -> FarmAccessPlan.Space.BLOCK;
         case 'H' -> FarmAccessPlan.Space.RUNG;
         default -> FarmAccessPlan.Space.AIR;
      }, column.length() - 1, 0);
   }

   @Test
   void safeDropRules() {
      assertTrue(drop("~" + " ".repeat(100)), "nothing built yet: straight into the sea");
      assertTrue(drop("#" + "H".repeat(100)), "a finished column: rungs all the way to the step");
      assertTrue(drop("#" + "H".repeat(10) + " ".repeat(90)), "a long fall onto ten rungs: they catch it");
      assertTrue(drop("#HHHH" + " ".repeat(90)), "four rungs in a row are enough");
      assertFalse(drop("#HH" + " ".repeat(90)), "a long fall can pass two rungs and hit the step");
      assertFalse(drop("#" + " ".repeat(90)), "a long fall onto the step");
      assertTrue(drop("#   "), "three blocks of air onto the step: no damage");
      assertFalse(drop("#    "), "four blocks: damage");
      assertTrue(drop("#HHHH" + " ".repeat(40) + "HH  "), "a short gap, then rungs, then a long gap onto four rungs");
      assertFalse(drop("#H" + "HH" + " ".repeat(40) + "H".repeat(20)), "rungs at the top don't help a gap further down");
      assertFalse(drop(" ".repeat(50)), "no sea under it at all");
   }

   @Test
   void autoCollectMinutes() {
      assertEquals(30, AfkSchedule.parseMinutes("30"));
      assertEquals(45, AfkSchedule.parseMinutes("45min"));
      assertEquals(20, AfkSchedule.parseMinutes("20m"));
      assertEquals(5, AfkSchedule.parseMinutes("1"), "kept to at least 5 minutes");
      assertEquals(600, AfkSchedule.parseMinutes("9999"));
      assertEquals(0, AfkSchedule.parseMinutes("off"));
      assertEquals(0, AfkSchedule.parseMinutes("0"));
      assertNull(AfkSchedule.parseMinutes("soon"));
      assertNull(AfkSchedule.parseMinutes("-5"));
      assertNull(AfkSchedule.parseMinutes(null));
   }

   @Test
   void autoCollectSchedule() {
      // The H screen's button: off -> 15 -> 30 -> 60 -> 120 -> off; odd values go to the next step up.
      assertEquals(15, AfkSchedule.nextStep(0));
      assertEquals(30, AfkSchedule.nextStep(15));
      assertEquals(60, AfkSchedule.nextStep(30));
      assertEquals(120, AfkSchedule.nextStep(60));
      assertEquals(0, AfkSchedule.nextStep(120));
      assertEquals(60, AfkSchedule.nextStep(45));
      assertEquals(0, AfkSchedule.nextStep(600));
      long now = 1_000_000L;
      assertEquals(Long.MAX_VALUE, AfkSchedule.nextDue(now, 0), "off: never due");
      assertEquals(now + 30 * 60_000L, AfkSchedule.nextDue(now, 30));
      assertEquals(30, AfkSchedule.minutesLeft(AfkSchedule.nextDue(now, 30), now));
      assertEquals(1, AfkSchedule.minutesLeft(now + 1, now), "rounded up");
      assertEquals(0, AfkSchedule.minutesLeft(now - 5, now), "overdue: 0");
   }
}
