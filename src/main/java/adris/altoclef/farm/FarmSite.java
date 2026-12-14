package adris.altoclef.farm;

import adris.altoclef.Debug;
import adris.altoclef.bank.FurnaceBank;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Saved creeper-farm site per world: {@code altoclef/creeper_farm.json}. */
public final class FarmSite {
   public static final String FILE = "creeper_farm.json";
   private static Root root;

   private FarmSite() {
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      public Map<String, Site> worlds = new LinkedHashMap<>();
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Site {
      public boolean hasSite;
      public int x;
      public int z;
      public int floors = 4;
      public int baseY = 200;
      /** Index into CreeperFarmDesign#stages() of the first unfinished stage. */
      public int stage;
      public boolean flightAssist = true;
      /** "ladder": a ladder from the sea up to the collection room (built by @farm build); "none". */
      public String access = "ladder";
      /** The access column is built (the hatch into the corridor is opened separately). */
      public boolean accessBuilt;
      /** The corridor floor over the access ladder is a ladder. */
      public boolean hatchOpen;
      /** @farm afk empties the farm chests into the depot every this many minutes (0: never). */
      public int collectMinutes;

      public boolean wantsAccess() {
         return !"none".equals(this.access);
      }

      public CreeperFarmDesign design() {
         return new CreeperFarmDesign(this.x, this.z, this.floors, this.baseY, this.wantsAccess());
      }
   }

   private static File file() {
      return Paths.get("altoclef", FILE).toFile();
   }

   private static synchronized Root root() {
      if (root == null) {
         root = new Root();
         File f = file();
         if (f.exists()) {
            try {
               root = new ObjectMapper().readValue(f, Root.class);
               if (root.worlds == null) {
                  root.worlds = new LinkedHashMap<>();
               }
            } catch (Exception e) {
               Debug.logWarning("Could not read altoclef/" + FILE + ": " + e.getMessage());
               root = new Root();
            }
         }
      }

      return root;
   }

   /** The site entry for this world (created on demand; check {@link Site#hasSite}). */
   public static synchronized Site get() {
      return root().worlds.computeIfAbsent(FurnaceBank.worldKey(), k -> new Site());
   }

   public static synchronized Optional<Site> site() {
      Site s = root().worlds.get(FurnaceBank.worldKey());
      return s != null && s.hasSite ? Optional.of(s) : Optional.empty();
   }

   public static synchronized void save() {
      try {
         File f = file();
         f.getParentFile().mkdirs();
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(f, root());
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }
}
