package adris.altoclef.autopilot.bridge;

import adris.altoclef.tasksystem.Task;
import java.util.Map;

/**
 * Where Autopilot keeps things. The furnace bank's chests stand in for it ({@link FurnaceBankDepot}) until the shared
 * depot ({@code @depot}) is part of AltoClef; then an adapter for that takes over without other changes.
 */
public interface DepotAccess {
   /** Shown in step titles: "depot", "furnace bank chests". */
   String name();

   boolean exists();

   /** True when it is just the furnace bank's chests (no separate "set up the depot" step then). */
   boolean isFurnaceBank();

   /** Bare item id -> count, best known (from the last time each chest was opened). */
   Map<String, Integer> counts();

   /** Put away everything except {@code keep} (bare id -> how many to keep). Null if there is no depot. */
   Task storeAllExcept(Map<String, Integer> keep);

   /** Fill the inventory up to these counts (bare id -> wanted inventory count). Null if there is no depot. */
   Task take(Map<String, Integer> wanted);

   /** Set up a new depot near the player, or null if this depot can't be built by a task. */
   Task setUp();

   boolean canSort();

   /** Sort the depot, or null when sorting is not supported. */
   Task sort();
}
