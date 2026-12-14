package adris.altoclef.project;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotStoreTask;
import adris.altoclef.depot.StorageSources;
import adris.altoclef.depot.plan.RefillPlanner;
import adris.altoclef.farm.MeteorFlight;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.movement.GetToXZTask;
import adris.altoclef.tasks.resources.CollectBucketLiquidTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.LookHelper;
import adris.altoclef.util.helpers.WorldHelper;
import baritone.api.Settings;
import baritone.api.process.IBuilderProcess;
import baritone.api.utils.input.Input;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/**
 * {@code @project <id> build}: builds a placed design layer by layer from the bottom with Baritone's builder.
 *
 * <p>Per layer: make sure the inventory holds the layer's materials (taking from the depot or bank chests for this
 * layer and as many following ones as fit; stopping with a clear message if neither has an item), get near, let
 * Baritone place the layer's blocks (and clear air unless terrain is kept), then finish the details by hand:
 * second slabs, extra candles/pickles/eggs/snow layers/petals, waterlogging and water/lava sources from buckets.
 * Blocks that can't be placed after several tries are skipped and reported. Progress (the layer) is saved in
 * {@code altoclef/projects.json}, and the job journal resumes the build after a disconnect.</p>
 */
public class ProjectBuildTask extends Task {
   private static final long STALL_MS = 90_000L;
   private static final int MAX_RESTARTS = 3;
   private static final int LOOKAHEAD_LAYERS = 24;
   private final int projectId;
   private Projects.Project project;
   private ProjectPlan plan;
   private boolean finished;
   private final Map<String, Object> savedSettings = new LinkedHashMap<>();
   private final Set<Long> skipped = new HashSet<>();
   // scanning
   private int scanTicks;
   private Scan scan;
   // builder
   private int builderLayer = -1;
   private int lastLeft = Integer.MAX_VALUE;
   private long lastProgressMs;
   private int restarts;
   // materials
   private Task loadTask;
   private long lastLoadMs;
   /** Items a running load is fetching, and how many of them were on hand before (to see if it got any). */
   private Item[] loadItems;
   private int loadBefore;
   private int loadsWithoutGain;
   private long storageBlockedUntilMs;
   private Task sideTask;
   private int bandEnd = -1;
   // details
   private BlockPos detail;
   private long detailSinceMs;
   private final Map<BlockPos, Integer> detailTries = new HashMap<>();
   // flight
   private long ascendStartMs;
   private boolean flightFailed;
   // status
   private int overlayTicks;
   private long lastSaveMs;
   private int placedBelow = -1;

   public ProjectBuildTask(int projectId) {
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

   /** Result of looking at one layer in the world. */
   private record Scan(int y, int baritoneLeft, int detailLeft, int done, Map<String, Integer> needs, List<BlockPos> details, BlockPos firstLeft,
      String firstLeftBlock, boolean loaded) {
   }

   // ------------------------------------------------------------ lifecycle

   @Override
   protected void onStart() {
      AltoClef mod = this.mod();
      this.project = Projects.get().project(this.projectId);
      if (this.project == null) {
         this.stopWith("there is no project #" + this.projectId + " in this world (" + this.prefix() + "projects lists them).");
         return;
      }

      BlockGridHolder holder = BlockGridHolder.of(this.project);
      if (holder.plan == null) {
         this.stopWith("the design of " + this.project.label() + " is missing (altoclef/projects/...). Remove it and place it again.");
         return;
      }

      this.plan = holder.plan;
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(this.plan.allItems());
      mod.getBehaviour().addProtectedItems(Items.BUCKET, Items.WATER_BUCKET, Items.LAVA_BUCKET);
      this.applyBaritoneSettings();
      this.project.status = "building";
      Projects.get().update(this.project);
      JobJournal.get().setProjectId(this.projectId);
      ProjectPreview.setBuilding(this.projectId);
      this.lastProgressMs = System.currentTimeMillis();
      this.restarts = 0;
      this.builderLayer = -1;
      this.loadTask = null;
      this.sideTask = null;
      this.scan = null;
      this.placedBelow = -1;
   }

   /** Plan built from the project's design (separate so a missing design gives a clean message). */
   private record BlockGridHolder(ProjectPlan plan) {
      static BlockGridHolder of(Projects.Project p) {
         adris.altoclef.design.BlockGrid g = Projects.get().grid(p);
         return new BlockGridHolder(g == null ? null : new ProjectPlan(g, p.subs, !p.keepTerrain));
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = this.mod();
      ProjectPreview.clearBuilding(this.projectId);
      this.stopBuilder();
      mod.getInputControls().release(Input.JUMP);
      mod.getInputControls().release(Input.MOVE_FORWARD);
      MeteorFlight.releaseIfOurs();
      this.restoreBaritoneSettings();
      if (this.plan != null) {
         mod.getBehaviour().pop();
      }

      if (this.project != null) {
         if (!this.project.status.equals("done")) {
            this.project.status = "paused";
         }

         this.updatePlaced();
         Projects.get().update(this.project);
      }
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private void applyBaritoneSettings() {
      Settings s = this.mod().getClientBaritoneSettings();
      this.remember("buildInLayers", s.buildInLayers);
      this.remember("buildIgnoreProperties", s.buildIgnoreProperties);
      this.remember("buildIgnoreExisting", s.buildIgnoreExisting);
      this.remember("allowPlace", s.allowPlace);
      this.remember("okIfWater", s.okIfWater);
      s.buildInLayers.value = false;
      s.buildIgnoreProperties.value = new ArrayList<>(ProjectPlan.IGNORED_PROPS);
      s.buildIgnoreExisting.value = false;
      s.allowPlace.value = true;
      s.okIfWater.value = true;
   }

   private void remember(String key, Settings.Setting<?> setting) {
      if (!this.savedSettings.containsKey(key)) {
         Object v = setting.value;
         this.savedSettings.put(key, v instanceof List<?> list ? new ArrayList<>(list) : v);
      }
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private void restoreBaritoneSettings() {
      if (this.savedSettings.isEmpty()) {
         return;
      }

      Settings s = this.mod().getClientBaritoneSettings();
      ((Settings.Setting)s.buildInLayers).value = this.savedSettings.get("buildInLayers");
      ((Settings.Setting)s.buildIgnoreProperties).value = this.savedSettings.get("buildIgnoreProperties");
      ((Settings.Setting)s.buildIgnoreExisting).value = this.savedSettings.get("buildIgnoreExisting");
      ((Settings.Setting)s.allowPlace).value = this.savedSettings.get("allowPlace");
      ((Settings.Setting)s.okIfWater).value = this.savedSettings.get("okIfWater");
      this.savedSettings.clear();
   }

   private void stopWith(String message) {
      Debug.logMessage((this.project != null ? "Project " + this.project.label() : "Project build") + ": " + message);
      this.finished = true;
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   // ------------------------------------------------------------ main loop

   @Override
   protected Task onTick() {
      if (this.finished || this.plan == null) {
         return null;
      }

      AltoClef mod = this.mod();
      Projects.Project live = Projects.get().project(this.projectId);
      if (live == null) {
         this.stopWith("it was removed.");
         return null;
      }

      this.project = live;
      if (WorldHelper.getCurrentDimension() != this.project.dimension()) {
         this.stopWith("it is in the " + adris.altoclef.depot.Depot.dimName(this.project.dimension()) + "; go there first.");
         return null;
      }

      int height = this.plan.grid.height();
      if (this.project.layer >= height) {
         this.finish();
         return null;
      }

      int y = this.project.layer;
      boolean near = this.near(y);
      if (near && (this.scan == null || this.scan.y != y || ++this.scanTicks % 20 == 0)) {
         this.scan = this.scanLayer(y);
      }

      this.showProgress();
      // A side job (fetching scaffold blocks, a bucket, storing junk) runs to its end.
      if (this.sideTask != null) {
         if (!this.sideTask.isFinished()) {
            this.stopBuilder();
            return this.sideTask;
         }

         this.sideTask = null;
      }

      // 1) Materials for this layer (and the next ones, as many as fit).
      Task load = this.materialsTask(y, near);
      if (load != null || this.finished) {
         this.stopBuilder();
         return load;
      }

      // 2) Get there.
      if (!near || this.scan == null || !this.scan.loaded) {
         this.stopBuilder();
         return this.travelTask(y);
      }

      // 3) Layer done?
      if (this.scan.baritoneLeft == 0 && this.scan.detailLeft == 0) {
         this.advance(y);
         return null;
      }

      // 4) Reach high layers with flight, if allowed.
      Task fly = this.flightTask(y);
      if (fly != null || this.ascendStartMs > 0) {
         this.stopBuilder();
         return fly;
      }

      // 5) Baritone places the blocks; then the details.
      if (this.scan.baritoneLeft > 0) {
         return this.buildTick(y);
      }

      this.stopBuilder();
      return this.detailTick(y);
   }

   private void advance(int y) {
      this.stopBuilder();
      this.project.layer = y + 1;
      this.placedBelow = -1;
      this.updatePlaced();
      Projects.get().update(this.project);
      this.restarts = 0;
      this.lastLeft = Integer.MAX_VALUE;
      this.builderLayer = -1;
      this.scan = null;
      this.detail = null;
      this.lastProgressMs = System.currentTimeMillis();
      int height = this.plan.grid.height();
      if (this.project.layer < height && (this.project.layer % 5 == 0 || height <= 12)) {
         Debug.logMessage("Project " + this.project.label() + ": layer " + this.project.layer + "/" + height + " done ("
            + this.project.percent() + "%).");
      }

      JobJournal.get().progress("layer " + Math.min(height, this.project.layer + 1) + "/" + height, this.project.placed + "/" + this.project.total + " blocks");
   }

   private void finish() {
      this.stopBuilder();
      this.project.status = "done";
      this.project.placed = Math.max(this.project.placed, this.project.total - this.project.stuck);
      Projects.get().update(this.project);
      String extra = this.project.stuck > 0
         ? " " + this.project.stuck + " blocks couldn't be placed and were skipped (place them by hand, or run " + this.prefix() + "project "
            + this.projectId + " build again to retry them)."
         : "";
      this.stopWith("finished! " + this.project.total + " blocks." + extra);
   }

   // ------------------------------------------------------------ world access

   private BlockPos world(int x, int y, int z) {
      return new BlockPos(this.project.x + x, this.project.y + y, this.project.z + z);
   }

   private boolean near(int y) {
      AltoClef mod = this.mod();
      Vec3 p = mod.getPlayer().position();
      double cx = Math.max(this.project.x, Math.min(this.project.x + this.project.w, p.x));
      double cz = Math.max(this.project.z, Math.min(this.project.z + this.project.l, p.z));
      double dist = Math.hypot(p.x - cx, p.z - cz);
      return dist < 40 && mod.getChunkTracker().isChunkLoaded(this.world(this.plan.grid.width() / 2, y, this.plan.grid.length() / 2));
   }

   private Scan scanLayer(int y) {
      AltoClef mod = this.mod();
      ProjectPlan plan = this.plan;
      int baritoneLeft = 0;
      int detailLeft = 0;
      int done = 0;
      boolean loaded = true;
      Map<String, Integer> needs = new LinkedHashMap<>();
      List<BlockPos> details = new ArrayList<>();
      BlockPos firstLeft = null;
      String firstLeftBlock = null;
      for (int z = 0; z < plan.grid.length(); z++) {
         for (int x = 0; x < plan.grid.width(); x++) {
            int id = plan.id(x, y, z);
            ProjectPlan.Kind kind = plan.kinds[id];
            if (kind == ProjectPlan.Kind.SKIP || kind == ProjectPlan.Kind.AIR && !plan.clearAir) {
               continue;
            }

            BlockPos pos = this.world(x, y, z);
            if (!mod.getChunkTracker().isChunkLoaded(pos)) {
               loaded = false;
               continue;
            }

            if (this.skipped.contains(ProjectSchematic.key(x, y, z))) {
               if (kind != ProjectPlan.Kind.AIR) {
                  done++;
               }

               continue;
            }

            BlockState current = mod.getWorld().getBlockState(pos);
            if (plan.forBaritone(id) && !plan.baritoneDone(id, current)) {
               baritoneLeft++;
               if (firstLeft == null) {
                  firstLeft = pos;
                  firstLeftBlock = plan.grid.get(x, y, z);
               }

               plan.remainingCost(id, current, needs);
            } else if (kind != ProjectPlan.Kind.AIR && !plan.finished(id, current)) {
               detailLeft++;
               details.add(pos);
               plan.remainingCost(id, current, needs);
            } else if (kind != ProjectPlan.Kind.AIR) {
               done++;
            }
         }
      }

      if (baritoneLeft < this.lastLeft) {
         this.lastLeft = baritoneLeft;
         this.lastProgressMs = System.currentTimeMillis();
         this.restarts = 0;
      }

      return new Scan(y, baritoneLeft, detailLeft, done, needs, details, firstLeft, firstLeftBlock, loaded);
   }

   /** Blocks in place: whole layers below plus this layer's finished cells. */
   private void updatePlaced() {
      if (this.plan == null || this.project == null) {
         return;
      }

      if (this.placedBelow < 0) {
         int n = 0;
         for (int y = 0; y < Math.min(this.project.layer, this.plan.grid.height()); y++) {
            n += this.plan.buildCells(y);
         }

         this.placedBelow = n;
      }

      int here = this.scan != null && this.scan.y == this.project.layer ? this.scan.done : 0;
      this.project.placed = Math.min(this.project.total, this.placedBelow + here);
   }

   // ------------------------------------------------------------ materials

   private int invCount(String id) {
      Item item = McStates.item(id);
      return item == null ? 0 : this.mod().getItemStorage().getItemCountInventoryOnly(item);
   }

   private int stored(String id) {
      Item item = McStates.item(id);
      return item == null ? 0 : StorageSources.count(this.mod(), item);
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

   private int throwaways() {
      int n = 0;
      for (ItemStack stack : this.mod().getItemStorage().getItemStacksPlayerInventory(false)) {
         if (!stack.isEmpty() && this.mod().getModSettings().isThrowaway(stack.getItem())) {
            n += stack.getCount();
         }
      }

      return n;
   }

   private Task materialsTask(int y, boolean near) {
      AltoClef mod = this.mod();
      if (this.loadTask != null) {
         if (!this.loadTask.isFinished()) {
            return this.loadTask;
         }

         this.loadTask = null;
         this.lastLoadMs = System.currentTimeMillis();
         // Storage that keeps giving nothing (stale counts, a chest out of reach) is left alone for a while.
         if (this.loadItems != null && mod.getItemStorage().getItemCountInventoryOnly(this.loadItems) <= this.loadBefore) {
            if (++this.loadsWithoutGain >= 2) {
               this.loadsWithoutGain = 0;
               this.storageBlockedUntilMs = System.currentTimeMillis() + 300_000L;
               Debug.logMessage("Project " + this.project.label() + ": taking from storage got nothing twice; not trying it again for 5 minutes ("
                  + this.prefix() + "depot scan re-reads what the depot holds).");
            }
         } else {
            this.loadsWithoutGain = 0;
         }
      }

      boolean storageOk = System.currentTimeMillis() >= this.storageBlockedUntilMs;

      Map<String, Integer> needs = near && this.scan != null && this.scan.y == y && this.scan.loaded
         ? new LinkedHashMap<>(this.scan.needs)
         : this.plan.layerNeeds(y, y);
      int water = needs.getOrDefault("water", 0);
      int lava = needs.getOrDefault("lava", 0);
      needs.remove("water");
      needs.remove("lava");
      boolean justLoadedFull = System.currentTimeMillis() - this.lastLoadMs < 60_000L && this.freeSlots() < 2;
      // Junk filling the inventory (dug terrain, ...): into the depot.
      if (this.freeSlots() < 2 && !justLoadedFull && Depot.get().usable() && Depot.get().freeSlots() > 0
         && DepotStoreTask.storableStacks(mod, this.plan.allItems()) >= 3) {
         this.setDebugState("Storing junk in the depot");
         this.sideTask = DepotStoreTask.all().except(this.plan.allItems()).quiet();
         this.lastLoadMs = System.currentTimeMillis();
         return this.sideTask;
      }

      List<String> missing = new ArrayList<>();
      boolean storageCanHelp = false;
      for (Map.Entry<String, Integer> e : needs.entrySet()) {
         int have = this.invCount(e.getKey());
         if (have >= e.getValue()) {
            continue;
         }

         if (storageOk && this.stored(e.getKey()) > 0) {
            storageCanHelp = true;
         } else if (have == 0) {
            missing.add(e.getKey());
         }
      }

      if (storageCanHelp && !justLoadedFull) {
         Map<Item, Integer> take = this.planLoad(y, needs);
         if (!take.isEmpty()) {
            this.setDebugState("Fetching materials for layer " + (y + 1) + " from storage");
            return this.startLoad(take);
         }
      }

      if (!missing.isEmpty()) {
         String first = missing.get(0);
         boolean storedButStuck = !storageOk && this.stored(first) > 0;
         this.stopWith("out of " + McStates.niceName(first) + " (" + needs.get(first) + " needed for layer " + (y + 1) + ", "
            + (storedButStuck ? "the depot lists some but taking them failed: " + this.prefix() + "depot scan re-reads it"
               : "none in " + (StorageSources.any(mod) ? "the depot or bank" : "your inventory")) + "). Run " + this.prefix() + "project " + this.projectId
            + " gather, or put some in the depot, or swap it: " + this.prefix() + "schem substitute " + McStates.niceName(first).replace(' ', '_')
            + " <other block>. Then build again.");
         return null;
      }

      // Buckets for water/lava sources.
      if ((water > 0 || lava > 0) && mod.getItemStorage().getItemCountInventoryOnly(Items.BUCKET, Items.WATER_BUCKET, Items.LAVA_BUCKET) == 0) {
         if (storageOk && StorageSources.count(mod, Items.BUCKET) > 0) {
            Map<Item, Integer> take = new LinkedHashMap<>();
            take.put(Items.BUCKET, Math.min(water + lava, 4));
            return this.startLoad(take);
         }

         this.setDebugState("Getting a bucket for water/lava");
         this.sideTask = TaskCatalogue.getItemTask("bucket", 1);
         return this.sideTask;
      }

      // Scaffold blocks for Baritone to climb with, once the build is off the ground.
      if (y >= 2 && this.throwaways() < 16) {
         if (storageOk && StorageSources.count(mod, Items.COBBLESTONE) >= 16 && !justLoadedFull) {
            Map<Item, Integer> take = new LinkedHashMap<>();
            take.put(Items.COBBLESTONE, mod.getItemStorage().getItemCountInventoryOnly(Items.COBBLESTONE) + 64);
            return this.startLoad(take);
         }

         if (storageOk && StorageSources.count(mod, Items.DIRT) >= 16 && !justLoadedFull) {
            Map<Item, Integer> take = new LinkedHashMap<>();
            take.put(Items.DIRT, mod.getItemStorage().getItemCountInventoryOnly(Items.DIRT) + 64);
            return this.startLoad(take);
         }

         this.setDebugState("Getting scaffold blocks");
         this.sideTask = TaskCatalogue.getItemTask("cobblestone", mod.getItemStorage().getItemCountInventoryOnly(Items.COBBLESTONE) + 48);
         return this.sideTask;
      }

      return null;
   }

   private Task startLoad(Map<Item, Integer> take) {
      this.loadItems = take.keySet().toArray(Item[]::new);
      this.loadBefore = this.mod().getItemStorage().getItemCountInventoryOnly(this.loadItems);
      this.loadTask = StorageSources.takeTask(take);
      return this.loadTask;
   }

   /**
    * What to take from storage: this layer's remaining needs, then whole following layers, as much as the free slots
    * allow (3 kept free) - see {@link RefillPlanner}.
    */
   private Map<Item, Integer> planLoad(int y, Map<String, Integer> current) {
      List<Map<String, Integer>> stages = new ArrayList<>();
      stages.add(current);
      for (int l = y + 1; l < Math.min(this.plan.grid.height(), y + 1 + LOOKAHEAD_LAYERS); l++) {
         Map<String, Integer> n = this.plan.layerNeeds(l, l);
         n.remove("water");
         n.remove("lava");
         stages.add(n);
      }

      Map<String, Integer> inventory = new LinkedHashMap<>();
      Map<String, Integer> storage = new LinkedHashMap<>();
      for (Map<String, Integer> st : stages) {
         for (String id : st.keySet()) {
            if (!inventory.containsKey(id)) {
               inventory.put(id, this.invCount(id));
               storage.put(id, this.stored(id));
            }
         }
      }

      RefillPlanner.Plan plan = RefillPlanner.plan(stages, Map.of(), inventory, storage, this.freeSlots(), 3, id -> {
         Item item = McStates.item(id);
         return item == null ? 64 : Math.max(1, item.getDefaultMaxStackSize());
      });
      this.bandEnd = y + Math.max(0, plan.stagesCovered() - 1);
      Map<Item, Integer> take = new LinkedHashMap<>();
      for (Map.Entry<String, Integer> e : plan.take().entrySet()) {
         Item item = McStates.item(e.getKey());
         if (item != null && e.getValue() > 0) {
            take.put(item, this.mod().getItemStorage().getItemCountInventoryOnly(item) + e.getValue());
         }
      }

      return take;
   }

   // ------------------------------------------------------------ travel / flight

   private Task travelTask(int y) {
      int cx = this.project.x + this.project.w / 2;
      int cz = this.project.z + this.project.l / 2;
      this.setDebugState("Going to " + this.project.label() + " (" + cx + ", " + cz + ")");
      return new GetToXZTask(cx, cz);
   }

   /** With flight allowed, fly up onto the finished part when the layer is high above the player. */
   private Task flightTask(int y) {
      AltoClef mod = this.mod();
      if (this.ascendStartMs == 0) {
         if (!this.project.flight || this.flightFailed || !MeteorFlight.available()) {
            return null;
         }

         int layerY = this.project.y + y;
         if (layerY - mod.getPlayer().getY() < 5) {
            return null;
         }
      }

      BlockPos land = this.landingSpot(y);
      if (land == null) {
         this.endFlight();
         return null;
      }

      if (this.ascendStartMs == 0) {
         if (!MeteorFlight.set(true)) {
            this.flightFailed = true;
            Debug.logMessage("Project " + this.project.label() + ": couldn't switch Meteor flight on; Baritone will climb instead.");
            return null;
         }

         this.ascendStartMs = System.currentTimeMillis();
      }

      if (System.currentTimeMillis() - this.ascendStartMs > 60_000L) {
         this.flightFailed = true;
         this.endFlight();
         Debug.logMessage("Project " + this.project.label() + ": flying up took too long; Baritone will climb instead.");
         return null;
      }

      Vec3 p = mod.getPlayer().position();
      double targetY = land.getY() + 1.2;
      if (p.y < targetY) {
         this.setDebugState("Flying up to layer " + (y + 1));
         mod.getInputControls().release(Input.MOVE_FORWARD);
         mod.getInputControls().hold(Input.JUMP);
         return null;
      }

      mod.getInputControls().release(Input.JUMP);
      double cx = land.getX() + 0.5;
      double cz = land.getZ() + 0.5;
      if (Math.hypot(p.x - cx, p.z - cz) > 0.3) {
         this.setDebugState("Flying over the build");
         LookHelper.lookAt(mod, new Vec3(cx, p.y + mod.getPlayer().getEyeHeight(), cz));
         mod.getInputControls().hold(Input.MOVE_FORWARD);
         return null;
      }

      this.setDebugState("Landing");
      this.endFlight();
      return null;
   }

   /** A finished solid cell of the layer below, near the player, with room to stand on it. */
   private BlockPos landingSpot(int y) {
      if (y == 0) {
         return null;
      }

      AltoClef mod = this.mod();
      Vec3 p = mod.getPlayer().position();
      BlockPos best = null;
      double bestD = Double.MAX_VALUE;
      for (int z = 0; z < this.plan.grid.length(); z++) {
         for (int x = 0; x < this.plan.grid.width(); x++) {
            BlockPos floor = this.world(x, y - 1, z);
            BlockState s = mod.getWorld().getBlockState(floor);
            if (s.isAir() || !s.isSolidRender()) {
               continue;
            }

            BlockPos feet = floor.above();
            if (!mod.getWorld().getBlockState(feet).isAir() || !mod.getWorld().getBlockState(feet.above()).isAir()) {
               continue;
            }

            double d = Math.hypot(p.x - (floor.getX() + 0.5), p.z - (floor.getZ() + 0.5));
            if (d < bestD) {
               bestD = d;
               best = floor;
            }
         }
      }

      return best;
   }

   private void endFlight() {
      MeteorFlight.releaseIfOurs();
      this.ascendStartMs = 0;
      this.mod().getInputControls().release(Input.JUMP);
      this.mod().getInputControls().release(Input.MOVE_FORWARD);
   }

   // ------------------------------------------------------------ Baritone

   private void stopBuilder() {
      IBuilderProcess builder = this.mod().getClientBaritone().getBuilderProcess();
      if (this.builderLayer >= 0 && builder.isActive()) {
         builder.onLostControl();
      }

      this.builderLayer = -1;
   }

   private Task buildTick(int y) {
      AltoClef mod = this.mod();
      IBuilderProcess builder = mod.getClientBaritone().getBuilderProcess();
      boolean running = builder.isActive() && this.builderLayer == y;
      if (!builder.isActive() && this.builderLayer == y) {
         // Baritone stopped by itself (thinks it's done, or got cancelled): look again, maybe go again.
         this.builderLayer = -1;
         this.scan = this.scanLayer(y);
         if (this.scan.baritoneLeft == 0) {
            return null;
         }

         this.restarts++;
      }

      long stalledMs = System.currentTimeMillis() - this.lastProgressMs;
      if (running && (builder.isPaused() || stalledMs > STALL_MS)) {
         builder.onLostControl();
         this.builderLayer = -1;
         this.restarts++;
         this.lastProgressMs = System.currentTimeMillis();
         Debug.logInternal("Project builder " + (builder.isPaused() ? "gave up" : "stalled") + " on layer " + (y + 1) + ", restart " + this.restarts);
      }

      if (this.restarts > MAX_RESTARTS) {
         this.giveUpOnLayer(y);
         return null;
      }

      if (this.builderLayer != y) {
         Settings s = mod.getClientBaritoneSettings();
         s.buildIgnoreProperties.value = new ArrayList<>(ProjectPlan.IGNORED_PROPS);
         s.allowPlace.value = true;
         s.okIfWater.value = true;
         builder.build("altoclef_project_" + this.projectId + "_" + y, new ProjectSchematic(this.plan, y, this.skipped), this.project.origin());
         this.builderLayer = y;
         this.lastProgressMs = Math.max(this.lastProgressMs, System.currentTimeMillis() - STALL_MS / 2);
      }

      this.setDebugState("Building layer " + (y + 1) + "/" + this.plan.grid.height() + " (" + this.scan.baritoneLeft + " left)");
      return null;
   }

   /** The blocks Baritone can't manage on this layer are skipped (and reported), so the build goes on. */
   private void giveUpOnLayer(int y) {
      AltoClef mod = this.mod();
      int n = 0;
      String example = null;
      for (int z = 0; z < this.plan.grid.length(); z++) {
         for (int x = 0; x < this.plan.grid.width(); x++) {
            int id = this.plan.id(x, y, z);
            if (!this.plan.forBaritone(id) || this.skipped.contains(ProjectSchematic.key(x, y, z))) {
               continue;
            }

            BlockPos pos = this.world(x, y, z);
            if (!this.plan.baritoneDone(id, mod.getWorld().getBlockState(pos))) {
               this.skipped.add(ProjectSchematic.key(x, y, z));
               if (this.plan.kinds[id] != ProjectPlan.Kind.AIR) {
                  n++;
               }

               if (example == null) {
                  example = McStates.niceName(adris.altoclef.design.BlockStateString.parse(this.plan.grid.get(x, y, z)).block()) + " at "
                     + pos.toShortString();
               }
            }
         }
      }

      this.project.stuck += n;
      this.restarts = 0;
      this.builderLayer = -1;
      this.scan = this.scanLayer(y);
      Projects.get().update(this.project);
      Debug.logMessage("Project " + this.project.label() + ": couldn't finish " + (n > 0 ? n + " blocks" : "clearing") + " on layer " + (y + 1)
         + (example == null ? "" : " (e.g. " + example + ")") + "; skipping them and going on.");
   }

   // ------------------------------------------------------------ details (second slabs, counts, water)

   private Task detailTick(int y) {
      AltoClef mod = this.mod();
      if (this.detail != null) {
         BlockPos local = this.detail.subtract(this.project.origin());
         int id = this.plan.id(local.getX(), local.getY(), local.getZ());
         if (this.plan.finished(id, mod.getWorld().getBlockState(this.detail))) {
            this.detail = null;
         } else if (System.currentTimeMillis() - this.detailSinceMs > 30_000L) {
            int tries = this.detailTries.merge(this.detail, 1, Integer::sum);
            if (tries >= 2) {
               this.skipped.add(ProjectSchematic.key(local.getX(), local.getY(), local.getZ()));
               this.project.stuck++;
               Debug.logMessage("Project " + this.project.label() + ": couldn't finish the block at " + this.detail.toShortString() + "; skipping it.");
               this.scan = this.scanLayer(y);
            }

            this.detail = null;
         }
      }

      if (this.detail == null) {
         Vec3 p = mod.getPlayer().position();
         double best = Double.MAX_VALUE;
         for (BlockPos pos : this.scan.details) {
            BlockPos local = pos.subtract(this.project.origin());
            if (this.skipped.contains(ProjectSchematic.key(local.getX(), local.getY(), local.getZ()))) {
               continue;
            }

            int id = this.plan.id(local.getX(), local.getY(), local.getZ());
            if (this.plan.finished(id, mod.getWorld().getBlockState(pos))) {
               continue;
            }

            double d = p.distanceToSqr(Vec3.atCenterOf(pos));
            if (d < best) {
               best = d;
               this.detail = pos;
            }
         }

         this.detailSinceMs = System.currentTimeMillis();
         if (this.detail == null) {
            this.scan = this.scanLayer(y);
            return null;
         }
      }

      return this.detailAction(this.detail);
   }

   private Task detailAction(BlockPos pos) {
      AltoClef mod = this.mod();
      BlockPos local = pos.subtract(this.project.origin());
      int id = this.plan.id(local.getX(), local.getY(), local.getZ());
      ProjectPlan.Kind kind = this.plan.kinds[id];
      BlockState current = mod.getWorld().getBlockState(pos);
      BlockState target = this.plan.targets[id];
      boolean sameBlock = target != null && current.getBlock() == target.getBlock();
      if (kind == ProjectPlan.Kind.DOUBLE_SLAB && sameBlock && current.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE) {
         Item slab = this.plan.item(id);
         this.setDebugState("Doubling the slab at " + pos.toShortString());
         Direction face = current.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP ? Direction.DOWN : Direction.UP;
         return new InteractWithBlockTask(new ItemTarget(slab, 1), face, pos, false);
      }

      if (kind == ProjectPlan.Kind.COUNT && sameBlock) {
         var p = ProjectPlan.countProperty(current);
         if (p != null && current.getValue(p) < this.plan.countTarget[id]) {
            this.setDebugState("Adding to the " + McStates.niceName(McStates.blockId(current.getBlock())) + " at " + pos.toShortString());
            return new InteractWithBlockTask(new ItemTarget(this.plan.item(id), 1), Direction.UP, pos, false);
         }
      }

      if (kind == ProjectPlan.Kind.BLOCK && sameBlock && !ProjectPlan.openOk(current, target)) {
         this.setDebugState("Opening the " + McStates.niceName(McStates.blockId(current.getBlock())) + " at " + pos.toShortString());
         return new InteractWithBlockTask(pos);
      }

      boolean lava = this.plan.costs[id].lava() > 0;
      if (kind == ProjectPlan.Kind.FLUID) {
         return this.placeFluid(pos, lava);
      }

      // Waterlogging a placed block: click it with a water bucket.
      if (mod.getItemStorage().getItemCountInventoryOnly(Items.WATER_BUCKET) == 0) {
         return this.fillBuckets(false);
      }

      this.setDebugState("Waterlogging the block at " + pos.toShortString());
      return new InteractWithBlockTask(new ItemTarget(Items.WATER_BUCKET, 1), Direction.UP, pos, false);
   }

   private Task fillBuckets(boolean lava) {
      AltoClef mod = this.mod();
      Item full = lava ? Items.LAVA_BUCKET : Items.WATER_BUCKET;
      int have = mod.getItemStorage().getItemCountInventoryOnly(full);
      int empty = mod.getItemStorage().getItemCountInventoryOnly(Items.BUCKET);
      int want = 0;
      for (BlockPos pos : this.scan.details) {
         BlockPos local = pos.subtract(this.project.origin());
         int id = this.plan.id(local.getX(), local.getY(), local.getZ());
         if (lava ? this.plan.costs[id].lava() > 0 : this.plan.costs[id].water() > 0) {
            want++;
         }
      }

      int target = Math.max(1, Math.min(have + empty, want));
      this.setDebugState("Filling " + (lava ? "lava" : "water") + " buckets");
      return lava ? new CollectBucketLiquidTask.CollectLavaBucketTask(target) : new CollectBucketLiquidTask.CollectWaterBucketTask(target);
   }

   private Task placeFluid(BlockPos pos, boolean lava) {
      AltoClef mod = this.mod();
      Item full = lava ? Items.LAVA_BUCKET : Items.WATER_BUCKET;
      if (mod.getItemStorage().getItemCountInventoryOnly(full) == 0) {
         return this.fillBuckets(lava);
      }

      // Click a solid face next to the spot: below first, then the sides, then above.
      Direction[] order = {Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP};
      for (Direction d : order) {
         BlockPos support = pos.relative(d);
         BlockState s = mod.getWorld().getBlockState(support);
         if (!s.isAir() && s.getFluidState().isEmpty() && s.isSolidRender()) {
            this.setDebugState("Placing " + (lava ? "lava" : "water") + " at " + pos.toShortString());
            return new InteractWithBlockTask(new ItemTarget(full, 1), d.getOpposite(), support, false);
         }
      }

      // Nothing to click against: give up on this one.
      BlockPos local = pos.subtract(this.project.origin());
      this.skipped.add(ProjectSchematic.key(local.getX(), local.getY(), local.getZ()));
      this.project.stuck++;
      Debug.logMessage("Project " + this.project.label() + ": nothing to place the " + (lava ? "lava" : "water") + " at " + pos.toShortString()
         + " against; skipping it.");
      this.detail = null;
      return null;
   }

   // ------------------------------------------------------------ status

   private void showProgress() {
      if (++this.overlayTicks % 10 != 0) {
         return;
      }

      this.updatePlaced();
      int height = this.plan.grid.height();
      String text = "Project " + this.project.label() + ": layer " + Math.min(height, this.project.layer + 1) + "/" + height + " - " + this.project.placed
         + "/" + this.project.total + " blocks (" + this.project.percent() + "%)";
      try {
         this.mod().getPlayer().sendOverlayMessage(Component.literal(text));
      } catch (Exception e) {
         Debug.logInternal("overlay: " + e.getMessage());
      }

      if (System.currentTimeMillis() - this.lastSaveMs > 30_000L) {
         this.lastSaveMs = System.currentTimeMillis();
         JobJournal.get().progress("layer " + Math.min(height, this.project.layer + 1) + "/" + height, this.project.placed + "/" + this.project.total + " blocks");
         Projects.get().update(this.project);
      }
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof ProjectBuildTask t && t.projectId == this.projectId;
   }

   @Override
   protected String toDebugString() {
      return "Building project #" + this.projectId;
   }
}
