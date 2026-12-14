package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.Map;

/** The root of {@code altoclef/autopilot.json}: one {@link WorldState} per world key ("sp:My World", "mp:host"). */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class AutopilotFile {
   public int format = 1;
   public Map<String, WorldState> worlds = new LinkedHashMap<>();

   public WorldState world(String key) {
      return this.worlds.computeIfAbsent(key, k -> new WorldState());
   }
}
