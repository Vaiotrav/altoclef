package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DepotMatchTest {
   private static List<DepotMatch.Expected> depot(int n) {
      List<DepotMatch.Expected> out = new ArrayList<>();
      for (int i = 0; i < n; i++) {
         out.add(new DepotMatch.Expected(245 + i, 118, -3879, i % 3 == 0 ? "barrel" : "chest"));
      }

      return out;
   }

   private static String key(DepotMatch.Expected e) {
      return e.x() + "," + e.y() + "," + e.z();
   }

   @Test
   void allPresentMatches() {
      List<DepotMatch.Expected> d = depot(10);
      DepotMatch.Result r = DepotMatch.evaluate(d, e -> "minecraft:" + e.kind());
      assertEquals(DepotMatch.Verdict.MATCH, r.verdict());
      assertEquals(10, r.matched());
   }

   @Test
   void waitsUntilEnoughIsLoaded() {
      List<DepotMatch.Expected> d = depot(10);
      Map<String, String> loaded = new HashMap<>();
      loaded.put(key(d.get(0)), d.get(0).kind());
      loaded.put(key(d.get(1)), d.get(1).kind());
      assertEquals(DepotMatch.Verdict.WAIT, DepotMatch.evaluate(d, e -> loaded.get(key(e))).verdict());
      loaded.put(key(d.get(2)), d.get(2).kind());
      assertEquals(DepotMatch.Verdict.MATCH, DepotMatch.evaluate(d, e -> loaded.get(key(e))).verdict());
   }

   @Test
   void otherBlocksDoNotMatch() {
      List<DepotMatch.Expected> d = depot(10);
      assertEquals(DepotMatch.Verdict.NO_MATCH, DepotMatch.evaluate(d, e -> "air").verdict());
      // Barrels where chests were: not the same depot.
      assertEquals(DepotMatch.Verdict.NO_MATCH, DepotMatch.evaluate(d, e -> e.kind().equals("chest") ? "barrel" : "chest").verdict());
   }

   @Test
   void aFewBrokenContainersStillMatch() {
      List<DepotMatch.Expected> d = depot(10);
      // 9 of 10 still there (one was broken since).
      DepotMatch.Result r = DepotMatch.evaluate(d, e -> e.x() == 245 ? "air" : e.kind());
      assertEquals(DepotMatch.Verdict.MATCH, r.verdict());
   }

   @Test
   void halfThereIsUndecidedUntilAllLoadedThenNo() {
      List<DepotMatch.Expected> d = depot(10);
      Map<String, String> loaded = new HashMap<>();
      for (int i = 0; i < 6; i++) {
         loaded.put(key(d.get(i)), i % 2 == 0 ? d.get(i).kind() : "stone");
      }

      assertEquals(DepotMatch.Verdict.WAIT, DepotMatch.evaluate(d, e -> loaded.get(key(e))).verdict());
      DepotMatch.Result all = DepotMatch.evaluate(d, e -> e.x() % 2 == 1 ? e.kind() : "stone");
      assertEquals(DepotMatch.Verdict.NO_MATCH, all.verdict());
   }

   @Test
   void smallDepots() {
      List<DepotMatch.Expected> one = depot(1);
      assertEquals(DepotMatch.Verdict.WAIT, DepotMatch.evaluate(one, e -> null).verdict());
      assertEquals(DepotMatch.Verdict.MATCH, DepotMatch.evaluate(one, e -> e.kind()).verdict());
      assertEquals(DepotMatch.Verdict.NO_MATCH, DepotMatch.evaluate(one, e -> "air").verdict());
      assertEquals(DepotMatch.Verdict.NO_MATCH, DepotMatch.evaluate(List.of(), e -> "chest").verdict());
      assertTrue(DepotMatch.sameBlock("minecraft:trapped_chest", "trapped_chest"));
   }
}
