package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LegacyMigrationTest {
   @Test
   void groupsRealmAddressesIntoNewestDepot() {
      List<String> keys = List.of("mp:40.75.138.141", "mp:132.196.66.160", "mp:172.173.99.245", "mp:172.202.75.184", "sp:Test");
      Map<String, Long> depot = Map.of("mp:40.75.138.141", 10L, "mp:172.202.75.184", 40L, "mp:132.196.66.160", 20L);
      Map<String, Long> any = Map.of("mp:172.173.99.245", 99L);
      LegacyMigration.Plan p = LegacyMigration.plan(keys, depot, any);
      assertEquals("mp:172.202.75.184", p.legacyGroup());
      assertEquals(3, p.links().size());
      assertTrue(p.links().stream().allMatch(l -> l.to().equals("mp:172.202.75.184")));
   }

   @Test
   void withoutDepotsNewestDataWins() {
      LegacyMigration.Plan p = LegacyMigration.plan(List.of("mp:1.1.1.1", "mp:2.2.2.2"), Map.of(), Map.of("mp:1.1.1.1", 5L, "mp:2.2.2.2", 3L));
      assertEquals("mp:1.1.1.1", p.legacyGroup());
      assertEquals(List.of(new LegacyMigration.Link("mp:2.2.2.2", "mp:1.1.1.1")), p.links());
   }

   @Test
   void oneAddressIsNotAGroup() {
      LegacyMigration.Plan p = LegacyMigration.plan(List.of("mp:1.1.1.1", "mp:play.example.com"), Map.of(), Map.of());
      assertNull(p.legacyGroup());
      assertTrue(p.links().isEmpty());
   }

   @Test
   void typedAddressesAreNormalized() {
      LegacyMigration.Plan p = LegacyMigration.plan(List.of("mp:Play.Example.com:25565", "sp:A"), Map.of(), Map.of());
      assertEquals(List.of(new LegacyMigration.Link("mp:Play.Example.com:25565", "mp:play.example.com")), p.links());
   }

   @Test
   void addressWithPortJoinsTheGroupAfterNormalizing() {
      LegacyMigration.Plan p = LegacyMigration.plan(List.of("mp:1.1.1.1:25565", "mp:2.2.2.2"), Map.of("mp:1.1.1.1:25565", 9L), Map.of());
      assertEquals("mp:1.1.1.1", p.legacyGroup());
      assertTrue(p.links().contains(new LegacyMigration.Link("mp:1.1.1.1:25565", "mp:1.1.1.1")));
      assertTrue(p.links().contains(new LegacyMigration.Link("mp:2.2.2.2", "mp:1.1.1.1")));
   }
}
