package adris.altoclef.autopilot.core.state;

import adris.altoclef.autopilot.core.Plan;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Everything Autopilot remembers about one world (saved in {@code altoclef/autopilot.json}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class WorldState {
   public enum Mode {
      /** No goal. */
      OFF,
      /** Working on the goal. */
      RUNNING,
      /** Has a goal but waits: the player pressed Stop/Pause, or something needs the player. */
      PAUSED
   }

   public Mode mode = Mode.OFF;
   /** Why it is paused, in plain words. */
   public String pauseReason;
   public Plan plan;
   public List<HistoryEntry> history = new ArrayList<>();
   /** Flags the player confirmed ("build:picked", "requirements:<project>", ...). */
   public Set<String> flags = new LinkedHashSet<>();
   /** Home: where the base is (crafting corner, depot, light area are around it). */
   public Pos home;
   public Pos craftingTable;
   /** Bed that holds the spawn point, as far as Autopilot knows. */
   public Pos bed;
   public long lastDepotSortMs;
   /** The built-in project list (until the shared project list exists). */
   public Map<String, ProjectRecord> projects = new LinkedHashMap<>();
   public Map<String, FarmRecord> farms = new LinkedHashMap<>();
   /** Autopilot switched the creeper farm's flight assist off and must switch it back. */
   public boolean restoreFlightAssist;
   /** Steps done and skipped over the life of this world (for the Home screen). */
   public int stepsDone;
   public int stepsSkipped;
   public long updatedAt;
}
