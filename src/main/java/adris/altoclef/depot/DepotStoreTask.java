package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.depot.plan.ItemCategory;
import adris.altoclef.depot.plan.KeepPlanner;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.slots.Slot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Puts inventory items into the depot. Each stack goes, in this order of preference, to a container that already holds
 * that item, a container labelled with its category ({@code @depot sort}), a spare (unlabelled) container, or any
 * container with room. When every container is full it adds a double chest ({@code depotAutoExpand}) or stops with a
 * message.
 *
 * <ul>
 *   <li>{@link #all()}: everything except the keep-list ({@code depotKeep} setting)</li>
 *   <li>{@link #items(Item...)}: every stack of these items</li>
 *   <li>{@link #keeping(Map)}: these items, leaving at least the given count of each</li>
 * </ul>
 */
public class DepotStoreTask extends DepotVisitTask {
   private enum Mode {
      ALL_BUT_KEEP,
      ITEMS,
      KEEP_COUNTS
   }

   private final Mode mode;
   private final Map<Item, Integer> keepCounts;
   private final Map<Integer, Integer> stuckSlots = new HashMap<>();
   private int lastClickedSlot = -1;
   private int lastClickedCount;
   private int startCount;
   private int expansions;
   private DepotExpandTask expand;
   private boolean quiet;
   private boolean strict;
   private int retries;
   private Item[] except = new Item[0];

   private DepotStoreTask(Mode mode, Map<Item, Integer> keepCounts) {
      this.mode = mode;
      this.keepCounts = keepCounts;
   }

   public static DepotStoreTask all() {
      return new DepotStoreTask(Mode.ALL_BUT_KEEP, Map.of());
   }

   public static DepotStoreTask items(Item... items) {
      Map<Item, Integer> m = new LinkedHashMap<>();
      for (Item item : items) {
         m.put(item, 0);
      }

      return new DepotStoreTask(Mode.ITEMS, m);
   }

   public static DepotStoreTask keeping(Map<Item, Integer> keep) {
      return new DepotStoreTask(Mode.KEEP_COUNTS, new LinkedHashMap<>(keep));
   }

   /** No chat summary at the end (for jobs that store as a side step). */
   public DepotStoreTask quiet() {
      this.quiet = true;
      return this;
   }

   /** Never store these (e.g. what a gather job is collecting). */
   public DepotStoreTask except(Item... items) {
      this.except = items;
      return this;
   }

   /** Sorting: never put an item into a container labelled for another category (leave it in the inventory instead). */
   public DepotStoreTask strict() {
      this.strict = true;
      return this;
   }

   // ---------------------------------------------------------------- what to store

   /** Inventory indices to store now, from the current inventory. */
   private List<Integer> pending(AltoClef mod) {
      List<Integer> out = new ArrayList<>();
      if (this.mode == Mode.ALL_BUT_KEEP) {
         List<KeepPlanner.Stack> stacks = InventoryFacts.stacks(mod);
         Set<Integer> keep = KeepPlanner.keepSlots(stacks, KeepPlanner.parse(mod.getModSettings().getDepotKeep()));
         for (KeepPlanner.Stack s : stacks) {
            if (!keep.contains(s.slot())) {
               out.add(s.slot());
            }
         }
      } else {
         for (Map.Entry<Item, Integer> e : this.keepCounts.entrySet()) {
            Item item = e.getKey();
            int have = mod.getItemStorage().getItemCountInventoryOnly(item);
            // Smallest stacks first, while what stays is still at least the keep count.
            List<int[]> slots = new ArrayList<>();
            for (int i = 0; i < 36; i++) {
               ItemStack stack = mod.getPlayer().getInventory().getItem(i);
               if (!stack.isEmpty() && stack.getItem() == item) {
                  slots.add(new int[]{i, stack.getCount()});
               }
            }

            slots.sort(Comparator.comparingInt(a -> a[1]));
            for (int[] s : slots) {
               if (have - s[1] >= e.getValue()) {
                  out.add(s[0]);
                  have -= s[1];
               }
            }
         }
      }

      out.removeIf(i -> this.stuckSlots.getOrDefault(i, 0) >= 3);
      if (this.except.length > 0) {
         out.removeIf(i -> java.util.Arrays.asList(this.except).contains(stackAt(mod, i).getItem()));
      }

      return out;
   }

   private static ItemStack stackAt(AltoClef mod, int index) {
      return mod.getPlayer().getInventory().getItem(index);
   }

   /** Stacks {@code all().except(except)} would store now (not the keep-list, not these items). */
   public static int storableStacks(AltoClef mod, Item... except) {
      List<KeepPlanner.Stack> stacks = InventoryFacts.stacks(mod);
      Set<Integer> keep = KeepPlanner.keepSlots(stacks, KeepPlanner.parse(mod.getModSettings().getDepotKeep()));
      List<Item> skip = java.util.Arrays.asList(except);
      int n = 0;
      for (KeepPlanner.Stack s : stacks) {
         if (!keep.contains(s.slot()) && !skip.contains(stackAt(mod, s.slot()).getItem())) {
            n++;
         }
      }

      return n;
   }

   /**
    * How good a container is for an item: 0 = labelled for its category and already holds it, 1 = labelled for its
    * category, 2 = spare (unlabelled) and holds it, 3 = spare, 4 = labelled for something else (overflow, never when
    * {@code strict}), 9 = no room.
    */
   static int level(Depot.Box box, Item item, ItemCategory category, boolean strict) {
      ItemCategory label = box.label();
      int room = box.freeOrGuess();
      boolean holds = box.count(item) > 0;
      boolean roomInStack = holds && box.count(item) % Math.max(1, item.getDefaultMaxStackSize()) != 0;
      if (label != null && label != category) {
         return strict || room <= 0 ? 9 : 4;
      }

      if (holds && (room > 0 || roomInStack)) {
         return label == category ? 0 : 2;
      }

      if (room <= 0) {
         return 9;
      }

      return label == category ? 1 : 3;
   }

   private int level(Depot.Box box, Item item, ItemCategory category) {
      return level(box, item, category, this.strict);
   }

   private int bestLevel(Item item, ItemCategory category) {
      int best = 9;
      for (Depot.Box b : Depot.get().boxes()) {
         if (!this.done.contains(b)) {
            best = Math.min(best, this.level(b, item, category));
         }
      }

      return best;
   }

   private Depot.Box candidate(AltoClef mod) {
      List<Integer> pending = this.pending(mod);
      if (pending.isEmpty()) {
         return null;
      }

      Map<Depot.Box, Integer> score = new HashMap<>();
      for (int index : pending) {
         Item item = stackAt(mod, index).getItem();
         ItemCategory c = Depot.category(item);
         int best = this.bestLevel(item, c);
         if (best >= 9) {
            continue;
         }

         for (Depot.Box b : Depot.get().boxes()) {
            if (!this.done.contains(b) && this.level(b, item, c) == best) {
               score.merge(b, 1, Integer::sum);
            }
         }
      }

      return score.entrySet().stream()
         .max(Comparator.<Map.Entry<Depot.Box, Integer>>comparingInt(Map.Entry::getValue).thenComparingDouble(e -> -dist(e.getKey())))
         .map(Map.Entry::getKey)
         .orElse(null);
   }

   // ---------------------------------------------------------------- visiting

   @Override
   protected void onJobStart(AltoClef mod) {
      this.stuckSlots.clear();
      this.retries = 0;
      this.expansions = 0;
      this.expand = null;
      this.startCount = this.pendingCount(mod);
   }

   private int pendingCount(AltoClef mod) {
      int n = 0;
      for (int i : this.pending(mod)) {
         n += stackAt(mod, i).getCount();
      }

      return n;
   }

   @Override
   protected Task beforeVisit(AltoClef mod) {
      if (this.expand != null) {
         if (!this.expand.isFinished()) {
            return this.expand;
         }

         if (this.expand.failure() != null) {
            this.fail(this.expand.failure());
            return null;
         }

         this.expand = null;
         this.done.clear();
      }

      if (this.current != null || this.pending(mod).isEmpty() || this.candidate(mod) != null) {
         return null;
      }

      // Items left and no container with room.
      if (this.strict) {
         // Sorting: what has no room in its own section stays in the inventory; the sort reports it.
         this.finish();
         return null;
      }

      if (this.done.isEmpty() || this.allFull()) {
         String p = mod.getModSettings().getCommandPrefix();
         if (mod.getModSettings().isDepotAutoExpand() && this.expansions < 4) {
            this.expansions++;
            // quiet-ui: worth a toast, it changes the world.
            adris.altoclef.ui.notify.Notifier.toast(adris.altoclef.ui.notify.Level.INFO, "Depot full", "Adding a double chest (depotAutoExpand)");
            this.expand = new DepotExpandTask(1);
            return this.expand;
         }

         // quiet-ui: the player has to act, so a "needs you" toast; the warning below goes to the Activity tab.
         adris.altoclef.ui.notify.Notifier.needsYou("Depot full (" + this.pendingCount(mod) + " items left)", "Run " + p + "depot expand 2");
         this.fail("The depot is full (" + this.pendingCount(mod) + " items left to store). " + p + "depot expand 2 adds two double chests.");
         return null;
      }

      // Every container was visited once; give the ones the cache thinks have room another try.
      if (++this.retries > 5) {
         this.fail("Could not store everything in the depot (" + this.pendingCount(mod) + " items left).");
         return null;
      }

      this.done.clear();
      return null;
   }

   private boolean allFull() {
      for (Depot.Box b : Depot.get().boxes()) {
         if (b.freeOrGuess() > 0) {
            return false;
         }
      }

      return true;
   }

   @Override
   protected Depot.Box nextBox() {
      return this.candidate(AltoClef.getInstance());
   }

   @Override
   protected boolean workOpen(AltoClef mod, Depot.Box box) {
      // Was the last click stuck (nothing moved)?
      if (this.lastClickedSlot >= 0) {
         ItemStack after = stackAt(mod, this.lastClickedSlot);
         if (!after.isEmpty() && after.getCount() == this.lastClickedCount) {
            this.stuckSlots.merge(this.lastClickedSlot, 1, Integer::sum);
         }

         this.lastClickedSlot = -1;
      }

      for (int index : this.pending(mod)) {
         ItemStack stack = stackAt(mod, index);
         Item item = stack.getItem();
         ItemCategory c = Depot.category(item);
         if (this.level(box, item, c) > this.bestLevel(item, c)) {
            continue;
         }

         if (mod.getItemStorage().getSlotThatCanFitInOpenContainer(stack, true).isEmpty()) {
            continue;
         }

         Slot slot = Slot.getFromCurrentScreenInventory(index);
         if (slot == null) {
            continue;
         }

         this.lastClickedSlot = index;
         this.lastClickedCount = stack.getCount();
         this.click(slot, 0, ContainerInput.QUICK_MOVE);
         return false;
      }

      return true;
   }

   @Override
   protected void onJobStop(AltoClef mod) {
      if (this.isFinished() && this.failure == null && !this.quiet) {
         int left = this.pendingCount(mod);
         int stored = Math.max(0, this.startCount - left);
         Debug.logMessage("Stored " + stored + " items in the depot (" + Depot.get().freeSlots() + " free slots left)"
            + (left > 0 ? "; " + left + " could not be stored" : "") + ".");
      } else if (this.failure != null) {
         Debug.logWarning(this.failure);
      }
   }

   @Override
   protected String visitLabel() {
      return "Storing in";
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotStoreTask t && t.mode == this.mode && t.keepCounts.equals(this.keepCounts) && t.strict == this.strict
         && java.util.Arrays.equals(t.except, this.except);
   }

   @Override
   protected String toDebugString() {
      return "Storing in the depot";
   }
}
