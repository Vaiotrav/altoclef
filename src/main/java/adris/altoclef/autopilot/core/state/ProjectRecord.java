package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A project as Autopilot sees it. The project itself lives in AltoClef's project list ({@code @projects},
 * {@code altoclef/projects.json}); Autopilot keeps only what the catalog knew about it (category, requirements,
 * output, author, license, link) in {@code altoclef/autopilot.json}, keyed by the project's number, and adds the
 * project's current state when it reads one. Records written before the shared list existed (no
 * {@link #sharedProjectId}) are moved into it once.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class ProjectRecord {
   /** The project's number in the shared list, as text ("3"). */
   public String id;
   public String name;
   /** planned, gathering, building, paused or done (from the shared list; not saved here). */
   @com.fasterxml.jackson.annotation.JsonIgnore
   public String status = "planned";
   /** Blocks placed, 0-100 (from the shared list; not saved here). */
   @com.fasterxml.jackson.annotation.JsonIgnore
   public int percent;
   /** Its design file is gone, so it can't be built (from the shared list; not saved here). */
   @com.fasterxml.jackson.annotation.JsonIgnore
   public boolean designMissing;
   /** farm, build, decoration, utility. */
   public String category = "build";
   /** Path of the schematic file (.litematic, .schem or .schematic), relative to the game folder or absolute. */
   public String file;
   /** Where the schematic's corner goes; null until placed. */
   public Pos origin;
   public boolean placed;
   public boolean built;
   /** Bare item id -> count still needed for the layers not built yet (from the shared list; not saved here). */
   @com.fasterxml.jackson.annotation.JsonIgnore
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
   /** Number of the project in the shared project list (-1: an old record not moved there yet). */
   public int sharedProjectId = -1;
   public long createdAt;
   public long builtAt;
}
