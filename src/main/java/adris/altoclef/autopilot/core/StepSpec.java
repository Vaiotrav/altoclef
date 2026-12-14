package adris.altoclef.autopilot.core;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.Map;

/** One step a goal asks for: what, why, and when it counts as done. Plain data, saved with the plan. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class StepSpec {
   /** Stable id within the plan (e.g. {@code progress.iron_tools}); used to keep status across re-plans. */
   public String id;
   public StepKind kind;
   /** Short plain title, e.g. "Get iron tools". */
   public String title;
   /** Why this step is in the plan, in one plain sentence. */
   public String why;
   /** Item name (id or AltoClef group name) -> count. */
   public Map<String, Integer> items = new LinkedHashMap<>();
   /** Kind-specific settings (tier, units, project, farm, radius, flag, ...). */
   public Map<String, String> args = new LinkedHashMap<>();
   /** Item id for the step's icon. */
   public String icon;
   public boolean optional;

   public StepSpec() {
   }

   public StepSpec(String id, StepKind kind, String title, String why) {
      this.id = id;
      this.kind = kind;
      this.title = title;
      this.why = why;
   }

   public StepSpec item(String name, int count) {
      this.items.merge(ItemNames.bare(name), count, Integer::sum);
      return this;
   }

   public StepSpec arg(String key, Object value) {
      this.args.put(key, String.valueOf(value));
      return this;
   }

   public StepSpec icon(String itemId) {
      this.icon = ItemNames.bare(itemId);
      return this;
   }

   public StepSpec optional() {
      this.optional = true;
      return this;
   }

   public String arg(String key) {
      return this.args.get(key);
   }

   public int intArg(String key, int fallback) {
      try {
         String v = this.args.get(key);
         return v == null ? fallback : Integer.parseInt(v.strip());
      } catch (NumberFormatException e) {
         return fallback;
      }
   }

   @Override
   public String toString() {
      return this.id + " (" + this.kind + ")";
   }
}
