package adris.altoclef.autopilot.bridge;

import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * Where Autopilot keeps things: AltoClef's depot ({@code @depot}, {@link AltoClefDepot}). Autopilot only talks to this
 * interface, so its planning code does not depend on how the depot works.
 */
public interface DepotAccess {
   /** Shown in step titles: "depot". */
   String name();

   /** A depot is set in this world and dimension. */
   boolean exists();

   /** True when it is just the furnace bank's chests (no separate "set up the depot" step then). */
   boolean isFurnaceBank();

   /** Bare item id -> count, best known (from the last time each container was opened). */
   Map<String, Integer> counts();

   /** Put away everything except {@code keep} (bare id -> how many to keep; 0 = store all of it). Null if no depot. */
   Task storeAllExcept(Map<String, Integer> keep);

   /** Fill the inventory up to these counts (bare id -> wanted inventory count). Null if there is no depot. */
   Task take(Map<String, Integer> wanted);

   /** Set up a depot near {@code near} (use the chests there, or place a first one), or null if it can't be done. */
   Task setUp(BlockPos near);

   boolean canSort();

   /** Sort the depot, or null when sorting is not supported. */
   Task sort();

   /** Getting items: take what the depot has first and store junk there while gathering. */
   default Task wrapGet(ItemTarget[] targets, Task gather) {
      return gather;
   }
}
