package adris.altoclef.catalog.core;

/** Was an entry made for this Minecraft version? */
public final class VersionCheck {
   public enum Fit {
      SAME,
      UNKNOWN,
      OTHER
   }

   private VersionCheck() {
   }

   public static Fit fit(String entryVersion, String gameVersion) {
      String e = entryVersion == null ? "" : entryVersion.strip();
      String g = gameVersion == null ? "" : gameVersion.strip();
      if (e.isEmpty() || g.isEmpty()) {
         return Fit.UNKNOWN;
      }

      String eb = e.endsWith("+") ? e.substring(0, e.length() - 1) : e;
      if (g.equals(eb) || g.startsWith(eb + ".")) {
         return Fit.SAME;
      }

      return Fit.OTHER;
   }

   /** A short warning for a farm (mechanics change between versions), or "" when there is nothing to say. */
   public static String warning(String entryVersion, String gameVersion) {
      return warning(entryVersion, gameVersion, true);
   }

   /**
    * A short warning for the Catalog, or "" when there is nothing to say. Farms get the strong one: game mechanics change
    * between versions. Builds only risk a renamed or missing block.
    */
   public static String warning(String entryVersion, String gameVersion, boolean farm) {
      return switch (fit(entryVersion, gameVersion)) {
         case SAME -> "";
         case UNKNOWN -> farm ? "Made for an unknown Minecraft version: farms can work differently between versions." : "";
         case OTHER -> farm
            ? "Made for Minecraft " + entryVersion.strip() + " (you play " + gameVersion.strip() + "): the farm may not work the same. Try it in a test world first."
            : "Made for Minecraft " + entryVersion.strip() + " (you play " + gameVersion.strip() + "): a few blocks may have changed.";
      };
   }
}
