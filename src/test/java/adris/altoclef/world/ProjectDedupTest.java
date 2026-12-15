package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProjectDedupTest {
   record P(int id, String sig, int placed, long created) {
   }

   private static final Comparator<P> BETTER = Comparator.comparingInt((P p) -> -p.placed).thenComparingLong(P::created).thenComparingInt(P::id);

   @Test
   void sevenStatueCopiesLeaveOne() {
      List<P> list = new ArrayList<>();
      String statue = ProjectDedup.signature("gen", "gen statue steve 2", "Statue of steve", "OVERWORLD", 10, 64, 10, 0, "");
      for (int i = 1; i <= 7; i++) {
         list.add(new P(i, statue, i == 4 ? 30 : 0, 1000 + i));
      }

      list.add(new P(8, "house", 0, 5));
      list.add(new P(9, null, 0, 5));
      List<P> dups = ProjectDedup.duplicates(list, P::sig, BETTER);
      assertEquals(6, dups.size());
      assertFalse(dups.stream().anyMatch(p -> p.id == 4), "the one with progress is kept");
      assertFalse(dups.stream().anyMatch(p -> p.id >= 8));
   }

   @Test
   void oldestKeptWhenNoProgress() {
      List<P> list = List.of(new P(2, "x", 0, 20), new P(1, "x", 0, 10));
      assertEquals(List.of(new P(2, "x", 0, 20)), ProjectDedup.duplicates(list, P::sig, BETTER));
   }

   @Test
   void signatureDependsOnPlaceAndTurn() {
      String a = ProjectDedup.signature("file", "house.schem", "house", "OVERWORLD", 1, 2, 3, 1, "");
      assertEquals(a, ProjectDedup.signature("file", "house.schem", "house", "OVERWORLD", 1, 2, 3, 5, null));
      assertNotEquals(a, ProjectDedup.signature("file", "house.schem", "house", "OVERWORLD", 1, 2, 4, 1, ""));
      assertNotEquals(a, ProjectDedup.signature("file", "house.schem", "house", "OVERWORLD", 1, 2, 3, 2, ""));
      assertTrue(ProjectDedup.duplicates(List.<P>of(), P::sig, BETTER).isEmpty());
   }
}
