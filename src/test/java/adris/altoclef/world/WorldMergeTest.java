package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorldMergeTest {
   record Depot(String where, long setAt) {
   }

   private static Map<String, Depot> dims(Object... pairs) {
      Map<String, Depot> m = new LinkedHashMap<>();
      for (int i = 0; i < pairs.length; i += 2) {
         m.put((String)pairs[i], (Depot)pairs[i + 1]);
      }

      return m;
   }

   @Test
   void singleMovesWhenTargetEmpty() {
      Map<String, Depot> w = new LinkedHashMap<>();
      w.put("old", new Depot("a", 5));
      assertEquals(WorldMerge.Outcome.MOVED, WorldMerge.mergeSingle(w, "old", "new", d -> false, Depot::setAt));
      assertEquals("a", w.get("new").where());
      assertFalse(w.containsKey("old"));
   }

   @Test
   void singleKeepsNewerAndOlderStaysUnderOldKey() {
      Map<String, Depot> w = new LinkedHashMap<>();
      w.put("old", new Depot("a", 5));
      w.put("new", new Depot("b", 9));
      assertEquals(WorldMerge.Outcome.KEPT_TARGET, WorldMerge.mergeSingle(w, "old", "new", d -> false, Depot::setAt));
      assertEquals("b", w.get("new").where());
      assertEquals("a", w.get("old").where());
      w.put("old", new Depot("c", 20));
      assertEquals(WorldMerge.Outcome.SWAPPED, WorldMerge.mergeSingle(w, "old", "new", d -> false, Depot::setAt));
      assertEquals("c", w.get("new").where());
      assertEquals("b", w.get("old").where());
   }

   @Test
   void singleEmptyCountsAsNothing() {
      Map<String, Depot> w = new LinkedHashMap<>();
      w.put("old", new Depot("", 5));
      assertEquals(WorldMerge.Outcome.NOTHING, WorldMerge.mergeSingle(w, "old", "new", d -> d.where().isEmpty(), Depot::setAt));
      w.put("old", new Depot("a", 5));
      w.put("new", new Depot("", 50));
      assertEquals(WorldMerge.Outcome.MOVED, WorldMerge.mergeSingle(w, "old", "new", d -> d.where().isEmpty(), Depot::setAt));
   }

   @Test
   void perDimension() {
      Map<String, Map<String, Depot>> w = new LinkedHashMap<>();
      w.put("old", dims("OVERWORLD", new Depot("o-old", 1), "NETHER", new Depot("n-old", 1)));
      w.put("new", dims("OVERWORLD", new Depot("o-new", 2)));
      WorldMerge.DimResult r = WorldMerge.mergePerDimension(w, "old", "new", Depot::setAt);
      assertEquals(1, r.moved());
      assertEquals(1, r.keptTarget());
      assertEquals("o-new", w.get("new").get("OVERWORLD").where());
      assertEquals("n-old", w.get("new").get("NETHER").where());
      // The older overworld depot is kept under the old key.
      assertEquals("o-old", w.get("old").get("OVERWORLD").where());
      assertNull(w.get("old").get("NETHER"));
   }

   @Test
   void perDimensionRemovesEmptiedOldKey() {
      Map<String, Map<String, Depot>> w = new LinkedHashMap<>();
      w.put("old", dims("OVERWORLD", new Depot("o", 1)));
      WorldMerge.mergePerDimension(w, "old", "new", Depot::setAt);
      assertFalse(w.containsKey("old"));
      assertTrue(w.containsKey("new"));
   }

   /** The reported case: four Realm addresses from one day; the newest depot (172.202.75.184) wins. */
   @Test
   void fourRealmAddressesMergeIntoNewestDepot() {
      Map<String, Map<String, Depot>> w = new LinkedHashMap<>();
      w.put("mp:40.75.138.141", dims("OVERWORLD", new Depot("100 70 100", 1000)));
      w.put("mp:132.196.66.160", dims("OVERWORLD", new Depot("245 118 -3879", 2000)));
      w.put("mp:172.173.99.245", dims("OVERWORLD", new Depot("245 118 -3879", 3000)));
      w.put("mp:172.202.75.184", dims("OVERWORLD", new Depot("245 118 -3879", 4000)));
      Map<String, Long> depotTime = Map.of("mp:40.75.138.141", 1000L, "mp:132.196.66.160", 2000L, "mp:172.173.99.245", 3000L, "mp:172.202.75.184", 4000L);
      LegacyMigration.Plan plan = LegacyMigration.plan(w.keySet(), depotTime, depotTime);
      assertEquals("mp:172.202.75.184", plan.legacyGroup());
      WorldAliases aliases = new WorldAliases(new LinkedHashMap<>());
      for (LegacyMigration.Link l : plan.links()) {
         WorldMerge.mergePerDimension(w, aliases.resolve(l.from()), aliases.resolve(l.to()), Depot::setAt);
         aliases.link(l.from(), l.to());
      }

      assertEquals("245 118 -3879", w.get("mp:172.202.75.184").get("OVERWORLD").where());
      assertEquals(4000, w.get("mp:172.202.75.184").get("OVERWORLD").setAt());
      // Older depots stay under their old keys.
      assertEquals("100 70 100", w.get("mp:40.75.138.141").get("OVERWORLD").where());
      // Every old address now leads to the merged world, and later to the Realm.
      aliases.link("mp:172.202.75.184", "realm:777/1");
      for (String k : depotTime.keySet()) {
         assertEquals("realm:777/1", aliases.resolve(k));
      }
   }
}
