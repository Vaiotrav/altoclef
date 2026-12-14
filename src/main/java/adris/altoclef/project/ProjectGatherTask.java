package adris.altoclef.project;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotStoreTask;
import adris.altoclef.depot.StorageSources;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasksystem.Task;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * {@code @project <id> gather}: collects what the project still needs and doesn't have yet (in the inventory, depot or
 * bank chests), one material at a time in inventory-sized batches, storing each batch in the depot (or bank chest).
 * Smelted materials (stone, glass, bricks, ...) are smelted at the furnace bank when there is one in this dimension.
 * Materials AltoClef can't get are listed at the end with what to do about them.
 */
public class ProjectGatherTask extends Task {
   private final int projectId;
   private Projects.Project project;
   private Map<String, Integer> needs;
   private final List<String> cantGather = new ArrayList<>();
   private final Map<String, Integer> gathered = new LinkedHashMap<>();
   private final Map<String, Integer> emptyBatches = new LinkedHashMap<>();
   private String current;
   private int startCount;
   private Task sub;
   private Task store;
   private boolean finished;
   private int overlayTicks;

   public ProjectGatherTask(int projectId) {
      this.projectId = projectId;
   }

   public int projectId() {
      return this.projectId;
   }

   private AltoClef mod() {
      return AltoClef.getInstance();
   }

   private String prefix() {
      return this.mod().getModSettings().getCommandPrefix();
   }

   /** What a project still needs in all (items by id, plus buckets for water/lava). Null if its design is missing. */
   public static Map<String, Integer> remainingNeeds(Projects.Project p) {
      adris.altoclef.design.BlockGrid g = Projects.get().grid(p);
      if (g == null) {
         return null;
      }

      ProjectPlan plan = new ProjectPlan(g, p.subs, !p.keepTerrain);
      Map<String, Integer> needs = plan.layerNeeds(p.layer, g.height() - 1);
      int water = needs.getOrDefault("water", 0);
      int lava = needs.getOrDefault("lava", 0);
      needs.remove("water");
      needs.remove("lava");
      int buckets = Math.min(8, water) + Math.min(4, lava);
      if (buckets > 0) {
         needs.merge("minecraft:bucket", buckets, Math::max);
      }

      return needs;
   }

   @Override
   protected void onStart() {
      this.project = Projects.get().project(this.projectId);
      if (this.project == null) {
         this.stop("there is no project #" + this.projectId + " in this world.");
         return;
      }

      this.needs = remainingNeeds(this.project);
      if (this.needs == null) {
         this.stop("the design of " + this.project.label() + " is missing; remove the project and place it again.");
         return;
      }

      this.project.status = "gathering";
      Projects.get().update(this.project);
      JobJournal.get().setProjectId(this.projectId);
      this.mod().getBehaviour().push();
      for (String id : this.needs.keySet()) {
         Item item = McStates.item(id);
         if (item != null) {
            this.mod().getBehaviour().addProtectedItems(item);
         }
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      if (this.needs != null) {
         this.mod().getBehaviour().pop();
      }

      if (this.project != null && this.project.status.equals("gathering")) {
         this.project.status = this.project.layer > 0 ? "paused" : "planned";
         Projects.get().update(this.project);
      }
   }

   private void stop(String message) {
      Debug.logMessage("Gather" + (this.project != null ? " for project " + this.project.label() : "") + ": " + message);
      this.finished = true;
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   private int inv(Item item) {
      return this.mod().getItemStorage().getItemCountInventoryOnly(item);
   }

   private int missing(String id) {
      Item item = McStates.item(id);
      if (item == null) {
         return 0;
      }

      int have = this.inv(item) + StorageSources.count(this.mod(), item);
      if (item == Items.BUCKET) {
         have += this.inv(Items.WATER_BUCKET) + this.inv(Items.LAVA_BUCKET) + StorageSources.count(this.mod(), Items.WATER_BUCKET, Items.LAVA_BUCKET);
      }

      return Math.max(0, this.needs.get(id) - have);
   }

   private int freeSlots() {
      int free = 0;
      for (ItemStack stack : this.mod().getItemStorage().getItemStacksPlayerInventory(false)) {
         if (stack.isEmpty()) {
            free++;
         }
      }

      return free;
   }

   /** How many more of an item fit, keeping 4 slots free for what mining picks up. */
   private int room(Item item) {
      int stack = Math.max(1, item.getDefaultMaxStackSize());
      int partial = 0;
      for (ItemStack s : this.mod().getItemStorage().getItemStacksPlayerInventory(false)) {
         if (!s.isEmpty() && s.getItem() == item) {
            partial += stack - s.getCount();
         }
      }

      return partial + Math.max(0, this.freeSlots() - 4) * stack;
   }

   @Override
   protected Task onTick() {
      if (this.finished) {
         return null;
      }

      AltoClef mod = this.mod();
      this.showProgress();
      if (this.store != null) {
         if (!this.store.isFinished()) {
            return this.store;
         }

         this.store = null;
      }

      if (this.sub != null) {
         if (!this.sub.isFinished()) {
            return this.sub;
         }

         // A batch is in: count it and store it.
         Item item = McStates.item(this.current);
         int got = Math.max(0, this.inv(item) - this.startCount);
         this.gathered.merge(this.current, got, Integer::sum);
         this.sub = null;
         if (got == 0 && this.emptyBatches.merge(this.current, 1, Integer::sum) >= 2) {
            // Twice nothing: AltoClef can't get it here.
            this.cantGather.add(this.current);
         }
         Task storeIt = item == null ? null : StorageSources.storeTask(mod, item);
         if (storeIt != null) {
            this.store = storeIt;
            return this.store;
         }
      }

      for (String id : this.needs.keySet()) {
         if (this.cantGather.contains(id)) {
            continue;
         }

         int missing = this.missing(id);
         if (missing <= 0) {
            continue;
         }

         Item item = McStates.item(id);
         if (item == null || !TaskCatalogue.taskExists(item)) {
            this.cantGather.add(id);
            continue;
         }

         int room = this.room(item);
         if (room <= 0) {
            // Full: store what's carried (everything but the keep-list), or give up without storage.
            if (Depot.get().usable() && DepotStoreTask.storableStacks(mod) > 0) {
               this.setDebugState("Inventory full: storing in the depot");
               this.store = DepotStoreTask.all().quiet();
               return this.store;
            }

            this.stop("the inventory is full and there's nowhere to put things. Set a depot (" + this.prefix() + "depot set among your chests), then "
               + this.prefix() + "project " + this.projectId + " gather again.");
            return null;
         }

         this.current = id;
         this.startCount = this.inv(item);
         int batch = Math.min(missing, room);
         this.setDebugState("Gathering " + batch + " " + McStates.niceName(id) + " (" + missing + " still needed)");
         JobJournal.get().progress("gathering " + McStates.niceName(id), missing + " still needed");
         this.sub = TaskCatalogue.getItemTask(item, this.startCount + batch);
         return this.sub;
      }

      this.report();
      this.finished = true;
      return null;
   }

   private void report() {
      List<String> got = new ArrayList<>();
      this.gathered.forEach((id, n) -> {
         if (n > 0) {
            got.add(McStates.niceName(id) + " " + n);
         }
      });
      String where = StorageSources.storeName(this.mod());
      Debug.logMessage("Gather for project " + this.project.label() + " done" + (got.isEmpty() ? "" : ": " + String.join(", ", got))
         + (where == null ? "." : " (stored in " + where + ")."));
      if (!this.cantGather.isEmpty()) {
         List<String> cant = new ArrayList<>();
         for (String id : this.cantGather) {
            cant.add(McStates.niceName(id) + " x" + this.missing(id));
         }

         Debug.logMessage("Couldn't gather (AltoClef has no recipe or way to find them): " + String.join(", ", cant) + ". Put them in the depot, or swap a block: "
            + this.prefix() + "schem substitute <block> <other block>.");
      } else {
         Debug.logMessage("Everything is there. Next: " + this.prefix() + "project " + this.projectId + " build.");
      }
   }

   private void showProgress() {
      if (++this.overlayTicks % 20 != 0 || this.current == null) {
         return;
      }

      int left = 0;
      for (String id : this.needs.keySet()) {
         if (!this.cantGather.contains(id)) {
            left += this.missing(id) > 0 ? 1 : 0;
         }
      }

      try {
         this.mod().getPlayer().sendOverlayMessage(net.minecraft.network.chat.Component.literal(
            "Gathering for " + this.project.label() + ": " + McStates.niceName(this.current) + " (" + left + " materials to go)"));
      } catch (Exception e) {
         Debug.logInternal("overlay: " + e.getMessage());
      }
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof ProjectGatherTask t && t.projectId == this.projectId;
   }

   @Override
   protected String toDebugString() {
      return "Gathering for project #" + this.projectId;
   }
}
