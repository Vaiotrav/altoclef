package adris.altoclef.catalog.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One thing in the catalog: a farm, build, decoration or utility, as read from an {@code index.json} (format 1) or made
 * from a file in an open-licensed GitHub repository. File and preview locations are already resolved: {@code https://...},
 * {@code resource:/...} (inside the AltoClef jar) or {@code file:/...} (a list on this computer).
 */
public final class CatalogEntry {
   public String id;
   public String name;
   /** farm, build, decoration or utility (anything else is shown as "other"). */
   public String category = "build";
   public List<String> tags = new ArrayList<>();
   public String description = "";
   /** Kind ("litematic", "schem", "schematic") -> resolved location. */
   public Map<String, String> files = new LinkedHashMap<>();
   /** x, y, z in blocks, or null when unknown (until the file is downloaded). */
   public int[] size;
   /** Bare item id -> count, or empty when unknown. */
   public Map<String, Integer> materials = new LinkedHashMap<>();
   public List<String> requirements = new ArrayList<>();
   /** Farms: bare item id -> items per hour. */
   public Map<String, Double> outputPerHour = new LinkedHashMap<>();
   /** gametest or estimate. */
   public String outputSource = "";
   /** easy, medium, hard, or "" when unknown. */
   public String difficulty = "";
   /** gametest, design-only or untested. */
   public String verified = "untested";
   /** front, top, iso -> resolved location. */
   public Map<String, String> previews = new LinkedHashMap<>();
   public String author = "";
   public String license = "";
   /** Minecraft version the entry was made for, "" when unknown. */
   public String minecraft = "";
   /** The page that gets the credit (shown as a link). */
   public String sourceUrl = "";

   /** What the downloaded file holds, once it was read; null before. */
   public FileDetails details;

   /** Which source this came from (set by the catalog). */
   public String sourceId = "";
   public String sourceName = "";

   /** Unique across sources: "sourceId:id". */
   public String key() {
      return this.sourceId + ":" + this.id;
   }

   /** The file to build from: Litematica first, then Sponge (.schem), then MCEdit (.schematic). */
   public String primaryFile() {
      for (String kind : List.of("litematic", "schem", "schematic")) {
         String f = this.files.get(kind);
         if (f != null && !f.isBlank()) {
            return f;
         }
      }

      return null;
   }

   /** File extension of {@link #primaryFile()}, or null. */
   public String primaryKind() {
      for (String kind : List.of("litematic", "schem", "schematic")) {
         String f = this.files.get(kind);
         if (f != null && !f.isBlank()) {
            return kind;
         }
      }

      return null;
   }

   /**
    * Use what the file itself holds: its real size, and its blocks as the materials. Items only the index lists (water or
    * lava buckets, spawn eggs: things that are not blocks in the file) are kept. Calling it again with the same details
    * changes nothing.
    */
   public void applyDetails(FileDetails d) {
      this.details = d;
      if (d == null || !d.ok()) {
         return;
      }

      this.size = d.size.clone();
      Map<String, Integer> m = new LinkedHashMap<>(d.materials);
      for (Map.Entry<String, Integer> e : this.materials.entrySet()) {
         m.putIfAbsent(e.getKey(), e.getValue());
      }

      this.materials = m;
   }

   /** True when the materials are known (listed by the index, or counted from the file). */
   public boolean materialsKnown() {
      return !this.materials.isEmpty() || this.details != null && this.details.ok();
   }

   public boolean buildable() {
      return this.primaryFile() != null;
   }

   public boolean isFarm() {
      return "farm".equals(this.category);
   }

   /** Category for filters: one of farm, build, decoration, utility, other. */
   public String categoryGroup() {
      String c = this.category == null ? "" : this.category.toLowerCase(Locale.ROOT);
      return switch (c) {
         case "farm", "build", "decoration", "utility" -> c;
         default -> "other";
      };
   }

   public SizeClass sizeClass() {
      return SizeClass.of(this.size);
   }

   /** "12 x 8 x 20" or "" when unknown. */
   public String sizeText() {
      return this.size == null ? "" : this.size[0] + " x " + this.size[1] + " x " + this.size[2];
   }

   public int totalMaterials() {
      int n = 0;
      for (int v : this.materials.values()) {
         n += Math.max(0, v);
      }

      return n;
   }

   @Override
   public String toString() {
      return this.key() + " (" + this.name + ")";
   }
}
