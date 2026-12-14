package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepSpec;
import java.util.List;
import java.util.Map;

/**
 * A goal the player can pick. It turns the current world ({@link Snapshot}) into ordered steps; the planner keeps
 * statuses across re-plans by step id. Add a goal by implementing this and registering it in {@link Goals}.
 */
public interface GoalDefinition {
   /** Stable id, used in commands and the save file ("progress", "base", ...). */
   String id();

   /** Card title, e.g. "Progress". */
   String title();

   /** One plain line for the goal card. */
   String tagline();

   /** Item id for the goal's icon. */
   String icon();

   /** The steps for this world state, in order. */
   List<StepSpec> steps(Snapshot snapshot, Map<String, String> args, GoalContext context);

   /** Continuous goals never finish: when every step is done the planner asks for new steps. */
   default boolean continuous() {
      return false;
   }
}
