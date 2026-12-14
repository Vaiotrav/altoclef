package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.bank.BankStorageTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;

/**
 * Where builders and gatherers get stored materials: the depot (when {@link Depot#usable()}) first, then the furnace
 * bank's chests (when the bank is in this dimension within range).
 */
public final class StorageSources {
   private StorageSources() {
   }

   public static boolean depotUsable() {
      return Depot.get().usable();
   }

   public static boolean bankUsable(AltoClef mod) {
      return FurnaceBank.get().exists() && FurnaceBank.get().usableFromHere(mod);
   }

   public static boolean any(AltoClef mod) {
      return depotUsable() || bankUsable(mod);
   }

   public static int depotCount(Item... items) {
      return depotUsable() ? Depot.get().count(items) : 0;
   }

   public static int bankCount(AltoClef mod, Item... items) {
      return bankUsable(mod) ? FurnaceBank.get().chestCount(mod, items) : 0;
   }

   /** Stored count of these items, depot and bank together. */
   public static int count(AltoClef mod, Item... items) {
      return depotCount(items) + bankCount(mod, items);
   }

   /** Where items go when a job stores what it made or collected: "the depot" / "the bank chest" / null. */
   public static String storeName(AltoClef mod) {
      return Depot.get().exists() && depotUsable() ? "the depot" : FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension() ? "the bank chest" : null;
   }

   /** A task that stores every stack of these items in the depot, or else the bank chest; null if neither exists here. */
   public static Task storeTask(AltoClef mod, Item... items) {
      if (Depot.get().exists() && depotUsable()) {
         return DepotStoreTask.items(items);
      }

      if (FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension()) {
         Map<Item, Integer> keep = new LinkedHashMap<>();
         for (Item item : items) {
            keep.put(item, 0);
         }

         return new BankStorageTask(BankStorageTask.Mode.STORE, keep);
      }

      return null;
   }

   /**
    * A task that brings the inventory up to these counts (item -> wanted inventory count) from the depot first, then the
    * bank chests. Finishes when done or when neither has more.
    */
   public static Task takeTask(Map<Item, Integer> wantInventory) {
      return new TakeTask(new LinkedHashMap<>(wantInventory));
   }

   private static final class TakeTask extends Task {
      private final Map<Item, Integer> want;
      private Task sub;
      private int step;
      private boolean finished;

      TakeTask(Map<Item, Integer> want) {
         this.want = want;
      }

      private Map<Item, Integer> stillShort(AltoClef mod) {
         Map<Item, Integer> out = new LinkedHashMap<>();
         this.want.forEach((item, n) -> {
            if (mod.getItemStorage().getItemCountInventoryOnly(item) < n) {
               out.put(item, n);
            }
         });
         return out;
      }

      @Override
      protected void onStart() {
         this.sub = null;
         this.step = 0;
         this.finished = false;
      }

      @Override
      protected Task onTick() {
         AltoClef mod = AltoClef.getInstance();
         if (this.finished) {
            return null;
         }

         if (this.sub != null) {
            if (!this.sub.isFinished()) {
               return this.sub;
            }

            this.sub = null;
            this.step++;
            return null;
         }

         Map<Item, Integer> shortNow = this.stillShort(mod);
         if (shortNow.isEmpty() || this.step >= 2) {
            this.finished = true;
            return null;
         }

         if (this.step == 0) {
            List<ItemTarget> targets = new ArrayList<>();
            shortNow.forEach((item, n) -> {
               if (depotCount(item) > 0) {
                  targets.add(new ItemTarget(item, n));
               }
            });
            if (targets.isEmpty()) {
               this.step++;
               return null;
            }

            this.setDebugState("Fetching materials from the depot");
            this.sub = new DepotFetchTask(targets.toArray(ItemTarget[]::new)).quiet();
            return null;
         }

         Map<Item, Integer> fromBank = new LinkedHashMap<>();
         shortNow.forEach((item, n) -> {
            if (bankCount(mod, item) > 0) {
               fromBank.put(item, n);
            }
         });
         if (fromBank.isEmpty()) {
            this.finished = true;
            return null;
         }

         this.setDebugState("Fetching materials from the bank chests");
         this.sub = new BankStorageTask(BankStorageTask.Mode.TAKE, fromBank);
         return null;
      }

      @Override
      protected void onStop(Task interruptTask) {
      }

      @Override
      public boolean isFinished() {
         return this.finished;
      }

      @Override
      protected boolean isEqual(Task other) {
         // Each trip is its own task, so a finished one is never kept in place of the next.
         return other == this;
      }

      @Override
      protected String toDebugString() {
         return "Fetching stored materials";
      }
   }
}
