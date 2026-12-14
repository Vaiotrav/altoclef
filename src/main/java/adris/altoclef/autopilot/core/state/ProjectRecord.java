package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A schematic to build, as Autopilot keeps it. Used by the built-in project store until the shared project list
 * ({@code @projects}) is available; then it mirrors one of those projects.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class ProjectRecord {
   public String id;
   public String name;
   /** farm, build, decoration, utility. */
   public String category = "build";
   /** Path of the schematic file (.litematic, .schem or .schematic), relative to the game folder or absolute. */
   public String file;
   /** Where the schematic's corner goes; null until placed. */
   public Pos origin;
   public boolean placed;
   public boolean built;
   /** Bare item id -> count (from the catalog entry, or counted from the schematic). */
   public Map<String, Integer> materials = new LinkedHashMap<>();
   /** Things the player must do (e.g. "2 villagers"). */
   public List<String> requirements = new ArrayList<>();
   public int[] size = new int[]{0, 0, 0};
   /** Farms: item -> items per hour. */
   public Map<String, Double> outputPerHour = new LinkedHashMap<>();
   /** Where it came from: catalog entry id, author, license and the page to credit. */
   public String catalogEntryId;
   public String author;
   public String license;
   public String sourceUrl;
   /** Id of the same project in the shared project list, once that list exists (-1: none). */
   public int sharedProjectId = -1;
   public long createdAt;
   public long builtAt;
}
