package adris.altoclef.autopilot.bridge;

import adris.altoclef.autopilot.McItems;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.tasks.DepotSetupTask;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotFetchTask;
import adris.altoclef.depot.DepotGetTask;
import adris.altoclef.depot.DepotSortTask;
import adris.altoclef.depot.DepotStoreTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * AltoClef's depot ({@code @depot}): storing keeps the player's own keep-list ({@code depotKeep}) plus whatever the plan
 * still needs; taking, sorting and growing the depot are the depot's own tasks.
 */
public final class AltoClefDepot implements DepotAccess {
   @Override
   public String name() {
      return "depot";
   }

   @Override
   public boolean exists() {
      return Depot.get().exists();
   }

   @Override
   public boolean isFurnaceBank() {
      return false;
   }

   @Override
   public Map<String, Integer> counts() {
      Map<String, Integer> out = new LinkedHashMap<>();
      Depot.get().totals().forEach((k, v) -> out.merge(ItemNames.bare(k), v, Integer::sum));
      return out;
   }

   @Override
   public Task storeAllExcept(Map<String, Integer> keep) {
      if (!Depot.get().usable()) {
         return null;
      }

      // The player's keep-list decides tools, food, torches and scaffold blocks; Autopilot adds what it still needs.
      List<Item> except = new ArrayList<>();
      keep.forEach((id, n) -> {
         if (n != null && n > 0) {
            for (Item item : McItems.matches(id)) {
               if (item != Items.AIR) {
                  except.add(item);
               }
            }
         }
      });
      return DepotStoreTask.all().except(except.toArray(Item[]::new)).quiet();
   }

   @Override
   public Task take(Map<String, Integer> wanted) {
      if (!Depot.get().usable()) {
         return null;
      }

      List<ItemTarget> targets = new ArrayList<>();
      wanted.forEach((id, n) -> targets.add(McItems.target(id, n)));
      return targets.isEmpty() ? null : new DepotFetchTask(targets.toArray(ItemTarget[]::new)).quiet();
   }

   @Override
   public Task setUp(BlockPos near) {
      return new DepotSetupTask(near);
   }

   @Override
   public boolean canSort() {
      return Depot.get().exists();
   }

   @Override
   public Task sort() {
      return Depot.get().usable() ? new DepotSortTask() : null;
   }

   @Override
   public Task wrapGet(ItemTarget[] targets, Task gather) {
      return gather != null && Depot.get().usable() ? new DepotGetTask(targets, gather) : gather;
   }
}
