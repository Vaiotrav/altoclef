package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A farm Autopilot looks after: where its output chests are and when they were last emptied. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class FarmRecord {
   public String id;
   public String name;
   /** The project it was built from, if any. */
   public String projectId;
   /** Bounding box of the farm (inclusive). */
   public Pos min;
   public Pos max;
   /** Chests, barrels and hoppers that collect the output. */
   public List<Pos> containers = new ArrayList<>();
   public boolean registered;
   public long registeredAt;
   public long lastCollectedMs;
   public int collectEveryMinutes = 60;
   /** Item -> items per hour (from the catalog), for the Farms screen. */
   public Map<String, Double> outputPerHour = new LinkedHashMap<>();
   /** Item -> total collected so far. */
   public Map<String, Long> collected = new LinkedHashMap<>();
   /** Items from the last collection. */
   public Map<String, Integer> lastHaul = new LinkedHashMap<>();

   public Pos center() {
      if (this.min == null || this.max == null) {
         return this.containers.isEmpty() ? null : this.containers.get(0);
      }

      return new Pos((this.min.x + this.max.x) / 2, (this.min.y + this.max.y) / 2, (this.min.z + this.max.z) / 2);
   }
}
