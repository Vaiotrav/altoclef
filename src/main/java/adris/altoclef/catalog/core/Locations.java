package adris.altoclef.catalog.core;

import java.net.URI;
import java.util.Locale;

/**
 * Where an index's files are. Paths in an index are relative to the index itself; entries of online lists may also
 * use absolute {@code https} URLs. A list from the internet can never point at files on this computer or inside the jar.
 */
public final class Locations {
   private Locations() {
   }

   /** True for {@code https://} locations (online). */
   public static boolean isRemote(String location) {
      return location != null && location.toLowerCase(Locale.ROOT).startsWith("https://");
   }

   public static boolean isResource(String location) {
      return location != null && location.startsWith("resource:");
   }

   public static boolean isFile(String location) {
      return location != null && location.startsWith("file:");
   }

   /**
    * Resolve {@code path} from an index at {@code base}. Returns null when it is not allowed: plain {@code http},
    * other schemes, and anything but {@code https} from an online index.
    */
   public static String resolve(String base, String path) {
      if (path == null || path.isBlank()) {
         return null;
      }

      String p = path.strip();
      try {
         URI target;
         if (p.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) {
            target = URI.create(p);
         } else {
            if (base == null) {
               return null;
            }

            target = URI.create(base).resolve(new URI(null, null, p.replace('\\', '/'), null));
         }

         String scheme = target.getScheme() == null ? "" : target.getScheme().toLowerCase(Locale.ROOT);
         boolean fromRemote = isRemote(base);
         return switch (scheme) {
            case "https" -> target.toString();
            case "resource" -> !fromRemote && isResource(base) && target.getPath() != null && target.getPath().startsWith("/catalog/") ? target.toString() : null;
            case "file" -> !fromRemote && isFile(base) ? target.toString() : null;
            default -> null;
         };
      } catch (Exception e) {
         return null;
      }
   }

   /** The last path segment, decoded ("Iron Farm.litematic"). */
   public static String fileName(String location) {
      if (location == null) {
         return "";
      }

      try {
         String path = URI.create(location).getPath();
         if (path == null) {
            return "";
         }

         int slash = path.lastIndexOf('/');
         return slash >= 0 ? path.substring(slash + 1) : path;
      } catch (Exception e) {
         int slash = location.lastIndexOf('/');
         return slash >= 0 ? location.substring(slash + 1) : location;
      }
   }
}
