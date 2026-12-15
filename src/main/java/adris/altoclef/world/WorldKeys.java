package adris.altoclef.world;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds and reads world keys, the names AltoClef files per-world data under (depot, projects, job journal, furnace bank,
 * creeper farm). Pure: no Minecraft classes, so it is unit-tested.
 *
 * <ul>
 *    <li>{@code sp:<level name>}: a singleplayer world (unchanged from before).</li>
 *    <li>{@code mp:<host>[:port]}: a server, by the address the player typed, lower case, without the default port.</li>
 *    <li>{@code realm:<id>/<slot>}: a Realm world, by the Realm's id and its world slot. A Realm's address changes on every
 *    join, so the address is no good as a key.</li>
 *    <li>{@code realm-name:<name>}: a Realm whose id could not be read (the name, lower case).</li>
 * </ul>
 */
public final class WorldKeys {
   public static final String UNKNOWN = "unknown";
   public static final int DEFAULT_PORT = 25565;
   private static final Pattern IPV4 = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

   private WorldKeys() {
   }

   public static String singleplayer(String levelName) {
      return "sp:" + (levelName == null ? "" : levelName);
   }

   /** A Realm world: by id and slot when the id is known (> 0), else by its name. */
   public static String realm(long id, int slot, String name) {
      if (id > 0) {
         return "realm:" + id + "/" + Math.max(1, slot);
      }

      return realmByName(name);
   }

   public static String realmByName(String name) {
      String n = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
      return "realm-name:" + (n.isEmpty() ? "unknown" : n);
   }

   /** A server by the address the player typed ("Play.Example.com:25565" and "play.example.com" give the same key). */
   public static String server(String typedAddress) {
      return "mp:" + normalizeAddress(typedAddress);
   }

   /** Lower case, trimmed, without a trailing dot on the host and without the default port. */
   public static String normalizeAddress(String address) {
      String a = address == null ? "" : address.strip().toLowerCase(Locale.ROOT);
      String host = a;
      String port = "";
      if (a.startsWith("[")) {
         // [ipv6]:port
         int close = a.indexOf(']');
         if (close > 0) {
            host = a.substring(0, close + 1);
            String rest = a.substring(close + 1);
            port = rest.startsWith(":") ? rest.substring(1) : "";
         }
      } else {
         int colon = a.lastIndexOf(':');
         if (colon > 0 && a.indexOf(':') == colon) {
            host = a.substring(0, colon);
            port = a.substring(colon + 1);
         }
      }

      while (host.endsWith(".")) {
         host = host.substring(0, host.length() - 1);
      }

      if (port.isEmpty() || port.equals(String.valueOf(DEFAULT_PORT))) {
         return host;
      }

      return host + ":" + port;
   }

   /** The same key in today's form: old {@code mp:} keys were the typed address as it was (any case, with the port). */
   public static String normalize(String key) {
      if (key != null && key.startsWith("mp:")) {
         return server(key.substring(3));
      }

      return key;
   }

   /** {@code mp:} followed by a bare IPv4 address (with or without a port): how old versions saved a Realm. */
   public static boolean isIpKey(String key) {
      if (key == null || !key.startsWith("mp:")) {
         return false;
      }

      String a = key.substring(3);
      int colon = a.indexOf(':');
      if (colon >= 0) {
         a = a.substring(0, colon);
      }

      var m = IPV4.matcher(a);
      if (!m.matches()) {
         return false;
      }

      for (int i = 1; i <= 4; i++) {
         if (Integer.parseInt(m.group(i)) > 255) {
            return false;
         }
      }

      return true;
   }

   public static boolean isRealm(String key) {
      return key != null && (key.startsWith("realm:") || key.startsWith("realm-name:"));
   }

   public static boolean isSingleplayer(String key) {
      return key != null && key.startsWith("sp:");
   }

   /** Online worlds (servers, Realms, old address keys) and singleplayer worlds never match each other automatically. */
   public static boolean sameFamily(String a, String b) {
      return isSingleplayer(a) == isSingleplayer(b);
   }

   /** Short text for lists: "Realm 123 (world 1)", "server play.example.com", "singleplayer New World". */
   public static String describe(String key) {
      if (key == null) {
         return "?";
      }

      if (key.startsWith("realm:")) {
         String rest = key.substring(6);
         int slash = rest.indexOf('/');
         return slash < 0 ? "Realm " + rest : "Realm " + rest.substring(0, slash) + " (world " + rest.substring(slash + 1) + ")";
      }

      if (key.startsWith("realm-name:")) {
         return "Realm \"" + key.substring(11) + "\"";
      }

      if (isIpKey(key)) {
         return "old address " + key.substring(3);
      }

      if (key.startsWith("mp:")) {
         return "server " + key.substring(3);
      }

      if (key.startsWith("sp:")) {
         return "singleplayer " + key.substring(3);
      }

      return key;
   }

   /** Toast text after a link: "depot and 3 projects restored", "2 projects restored", "saved data restored"; null if nothing moved. */
   public static String restoredText(int depots, int projects, boolean anything) {
      java.util.List<String> parts = new java.util.ArrayList<>();
      if (depots > 0) {
         parts.add("depot");
      }

      if (projects > 0) {
         parts.add(projects + (projects == 1 ? " project" : " projects"));
      }

      if (parts.isEmpty()) {
         return anything ? "saved data restored" : null;
      }

      return String.join(" and ", parts) + " restored";
   }
}
