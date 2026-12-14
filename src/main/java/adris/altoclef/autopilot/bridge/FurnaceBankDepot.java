package adris.altoclef.autopilot.bridge;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.bank.BankStorageTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.tasksystem.Task;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Stand-in depot: the furnace bank's chests, via {@link BankStorageTask}. */
public final class FurnaceBankDepot implements DepotAccess {
   @Override
   public String name() {
      return "furnace bank chests";
   }

   @Override
   public boolean exists() {
      return FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension();
   }

   @Override
   public boolean isFurnaceBank() {
      return true;
   }

   /** Counting walks every chest's cache: done at most once a second. */
   private Map<String, Integer> cached = Map.of();
   private long cachedAt;

   @Override
   public Map<String, Integer> counts() {
      long now = System.currentTimeMillis();
      if (now - this.cachedAt < 1_000L) {
         return new LinkedHashMap<>(this.cached);
      }

      Map<String, Integer> out = this.count();
      this.cached = out;
      this.cachedAt = now;
      return new LinkedHashMap<>(out);
   }

   private Map<String, Integer> count() {
      Map<String, Integer> out = new LinkedHashMap<>();
      FurnaceBank.get().data().ifPresent(d -> {
         for (Map<String, Integer> chest : d.chestItems.values()) {
            for (Map.Entry<String, Integer> e : chest.entrySet()) {
               out.merge(ItemNames.bare(e.getKey()), e.getValue(), Integer::sum);
            }
         }
      });
      // Live counts for chests AltoClef has open caches for.
      AltoClef mod = AltoClef.getInstance();
      if (mod != null && mod.getItemStorage() != null) {
         for (String id : out.keySet().toArray(String[]::new)) {
            Item item = McItems.item(id);
            if (item != Items.AIR) {
               out.put(id, FurnaceBank.get().chestCount(mod, item));
            }
         }
      }

      return out;
   }

   @Override
   public Task storeAllExcept(Map<String, Integer> keep) {
      if (!this.exists()) {
         return null;
      }

      AltoClef mod = AltoClef.getInstance();
      Map<Item, Integer> items = new LinkedHashMap<>();
      for (Map.Entry<String, Integer> e : McItems.inventory(mod.getPlayer()).entrySet()) {
         int k = keep.getOrDefault(e.getKey(), 0);
         if (e.getValue() > k) {
            Item item = McItems.item(e.getKey());
            if (item != Items.AIR) {
               items.put(item, k);
            }
         }
      }

      return items.isEmpty() ? null : new BankStorageTask(BankStorageTask.Mode.STORE, items);
   }

   @Override
   public Task take(Map<String, Integer> wanted) {
      if (!this.exists()) {
         return null;
      }

      Map<Item, Integer> items = new LinkedHashMap<>();
      for (Map.Entry<String, Integer> e : wanted.entrySet()) {
         for (Item item : McItems.matches(e.getKey())) {
            items.put(item, e.getValue());
            break;
         }
      }

      return items.isEmpty() ? null : new BankStorageTask(BankStorageTask.Mode.TAKE, items);
   }

   @Override
   public Task setUp() {
      return null;
   }

   @Override
   public boolean canSort() {
      return false;
   }

   @Override
   public Task sort() {
      return null;
   }
}
