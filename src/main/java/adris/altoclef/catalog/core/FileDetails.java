package adris.altoclef.catalog.core;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.Map;

/** What a downloaded schematic file holds, as read by AltoClef's schematic reader (kept in altoclef/catalog-cache/details.json). */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class FileDetails {
   /** Which reader counted it; files counted by an older one are read again. */
   public static final int CURRENT_READER = 2;
   public int reader;
   /** Where the file came from. */
   public String location = "";
   public String sha256 = "";
   public long bytes;
   /** The copy on this computer (under schematics/altoclef-catalog/). */
   public String file = "";
   /** x, y, z in blocks. */
   public int[] size;
   /** Bare item id -> count, as AltoClef's project builder counts them (buckets stand for water and lava). */
   public Map<String, Integer> materials = new LinkedHashMap<>();
   public int blocks;
   public long readAt;
   /** Why it could not be read, or null. */
   public String error;

   @JsonIgnore
   public boolean ok() {
      return this.error == null && this.size != null && this.size.length == 3;
   }

   @JsonIgnore
   public boolean current() {
      return this.reader >= CURRENT_READER;
   }
}
