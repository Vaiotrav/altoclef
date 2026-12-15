package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorldAliasesTest {
   @Test
   void resolveFollowsChains() {
      WorldAliases a = new WorldAliases(new HashMap<>());
      assertTrue(a.link("mp:1.1.1.1", "mp:2.2.2.2"));
      assertTrue(a.link("mp:2.2.2.2", "realm:9/1"));
      assertEquals("realm:9/1", a.resolve("mp:1.1.1.1"));
      assertEquals("realm:9/1", a.resolve("mp:2.2.2.2"));
      assertEquals("realm:9/1", a.resolve("realm:9/1"));
      assertEquals("sp:x", a.resolve("sp:x"));
      // Chains are flattened.
      assertEquals("realm:9/1", a.map().get("mp:1.1.1.1"));
   }

   @Test
   void noLoops() {
      WorldAliases a = new WorldAliases(new HashMap<>());
      assertTrue(a.link("a", "b"));
      assertFalse(a.link("b", "a"));
      assertFalse(a.link("a", "a"));
      assertEquals("b", a.resolve("a"));
      assertEquals("b", a.resolve("b"));
   }

   @Test
   void resolveSurvivesABrokenFileWithALoop() {
      Map<String, String> m = new HashMap<>(Map.of("a", "b", "b", "a"));
      WorldAliases a = new WorldAliases(m);
      String r = a.resolve("a");
      assertTrue(r.equals("a") || r.equals("b"));
   }

   @Test
   void unlinkAndForget() {
      WorldAliases a = new WorldAliases(new HashMap<>());
      a.link("x", "t");
      a.link("y", "t");
      a.link("z", "other");
      assertEquals(List.of("x", "y"), a.aliasesOf("t").stream().sorted().toList());
      assertTrue(a.unlink("x"));
      assertEquals("x", a.resolve("x"));
      assertEquals(List.of("y"), a.unlinkAllTo("t"));
      assertEquals("other", a.resolve("z"));
   }
}
