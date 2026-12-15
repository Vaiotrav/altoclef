package adris.altoclef.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorldKeysTest {
   @Test
   void realmByIdAndSlot() {
      assertEquals("realm:12345/2", WorldKeys.realm(12345, 2, "My Realm"));
      assertEquals("realm:12345/1", WorldKeys.realm(12345, 0, "My Realm"));
   }

   @Test
   void realmWithoutIdUsesName() {
      assertEquals("realm-name:my realm", WorldKeys.realm(0, 1, "  My Realm "));
      assertEquals("realm-name:unknown", WorldKeys.realm(-1, 1, null));
   }

   @Test
   void serverUsesTypedAddressLowerCaseWithoutDefaultPort() {
      assertEquals("mp:play.example.com", WorldKeys.server("Play.Example.com"));
      assertEquals("mp:play.example.com", WorldKeys.server("play.example.com:25565"));
      assertEquals("mp:play.example.com", WorldKeys.server(" play.example.com. "));
      assertEquals("mp:play.example.com:25566", WorldKeys.server("PLAY.example.com:25566"));
      assertEquals("mp:[::1]:25570", WorldKeys.server("[::1]:25570"));
      assertEquals("mp:[::1]", WorldKeys.server("[::1]:25565"));
   }

   @Test
   void singleplayerUnchanged() {
      assertEquals("sp:New World", WorldKeys.singleplayer("New World"));
   }

   @Test
   void normalizeOnlyTouchesServerKeys() {
      assertEquals("mp:play.example.com", WorldKeys.normalize("mp:Play.Example.com:25565"));
      assertEquals("sp:My World", WorldKeys.normalize("sp:My World"));
      assertEquals("realm:1/1", WorldKeys.normalize("realm:1/1"));
   }

   @Test
   void ipKeys() {
      assertTrue(WorldKeys.isIpKey("mp:40.75.138.141"));
      assertTrue(WorldKeys.isIpKey("mp:172.202.75.184:25565"));
      assertFalse(WorldKeys.isIpKey("mp:play.example.com"));
      assertFalse(WorldKeys.isIpKey("mp:300.1.1.1"));
      assertFalse(WorldKeys.isIpKey("sp:1.2.3.4"));
   }

   @Test
   void families() {
      assertTrue(WorldKeys.sameFamily("realm:1/1", "mp:1.2.3.4"));
      assertFalse(WorldKeys.sameFamily("sp:World", "mp:1.2.3.4"));
      assertTrue(WorldKeys.isRealm("realm-name:x"));
   }

   @Test
   void restoredText() {
      assertEquals("depot and 3 projects restored", WorldKeys.restoredText(1, 3, true));
      assertEquals("depot restored", WorldKeys.restoredText(2, 0, true));
      assertEquals("1 project restored", WorldKeys.restoredText(0, 1, true));
      assertEquals("saved data restored", WorldKeys.restoredText(0, 0, true));
      assertNull(WorldKeys.restoredText(0, 0, false));
   }
}
