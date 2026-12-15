package adris.altoclef.world;

import adris.altoclef.Debug;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/**
 * The key of the world being played, for every per-world store. Singleplayer worlds by level name, servers by the address
 * the player typed, Realms by Realm id and slot (their address changes on every join). Old keys that are the same world
 * are followed through {@link WorldRegistry}'s aliases.
 */
public final class WorldKey {
   /** The Realm being joined, noted by {@code RealmsConnectMixin}. */
   public record RealmInfo(long id, int slot, String name) {
   }

   private static volatile RealmInfo realm;

   private WorldKey() {
   }

   public static void noteRealm(long id, int slot, String name) {
      realm = new RealmInfo(id, slot, name);
   }

   public static RealmInfo lastRealm() {
      return realm;
   }

   /** The key for this world, after aliases: what every store files data under. */
   public static String current() {
      return WorldRegistry.get().resolve(raw());
   }

   /** The key built from the connection, before aliases. */
   public static String raw() {
      Minecraft mc = Minecraft.getInstance();
      try {
         if (mc.getSingleplayerServer() != null) {
            return WorldKeys.singleplayer(mc.getSingleplayerServer().getWorldData().getLevelName());
         }

         ServerData server = mc.getCurrentServer();
         if (server != null) {
            if (server.isRealm()) {
               RealmInfo r = realm;
               if (r != null && r.id > 0) {
                  return WorldKeys.realm(r.id, r.slot, r.name);
               }

               return WorldKeys.realmByName(r != null && r.name != null ? r.name : server.name);
            }

            return WorldKeys.server(server.ip);
         }
      } catch (Exception e) {
         Debug.logInternal("worldKey: " + e.getMessage());
      }

      return WorldKeys.UNKNOWN;
   }

   /** On a Realm: the address it has this time (old versions keyed the Realm by it), else null. */
   public static String realmAddress() {
      try {
         ServerData server = Minecraft.getInstance().getCurrentServer();
         return server != null && server.isRealm() ? server.ip : null;
      } catch (Exception e) {
         return null;
      }
   }

   /** On a Realm: its name, else null. */
   public static String realmName() {
      try {
         ServerData server = Minecraft.getInstance().getCurrentServer();
         if (server == null || !server.isRealm()) {
            return null;
         }

         RealmInfo r = realm;
         return r != null && r.name != null ? r.name : server.name;
      } catch (Exception e) {
         return null;
      }
   }

   /** A name a person recognises: the Realm's or server's name, or the singleplayer world's. */
   public static String label() {
      Minecraft mc = Minecraft.getInstance();
      try {
         if (mc.getSingleplayerServer() != null) {
            return mc.getSingleplayerServer().getWorldData().getLevelName();
         }

         ServerData server = mc.getCurrentServer();
         if (server != null) {
            return server.isRealm() ? "Realm " + realmName() : server.name;
         }
      } catch (Exception ignored) {
      }

      return "";
   }
}
