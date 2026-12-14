package adris.altoclef.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.autopilot.tasks.CraftingCornerTask;
import adris.altoclef.autopilot.tasks.DarkSpots;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BedBlock;

/** Fills a {@link Snapshot} from the game, the depot and the saved state. */
final class Snapshots {
   /** Scans around home are costly; they run at most this often, and only while home is loaded. */
   private static final long HOME_SCAN_MS = 15_000L;
   private long homeScanAt;
   private Pos homeScanned;
   private int darkSpots = -1;
   private boolean tableNearHome;

   Snapshot build(Autopilot ap) {
      AltoClef mod = AltoClef.getInstance();
      LocalPlayer p = mod.getPlayer();
      WorldState ws = ap.world();
      Snapshot s = new Snapshot();
      s.now = System.currentTimeMillis();
      s.inventory = McItems.inventory(p);
      s.depotExists = ap.depot().exists();
      s.depot = s.depotExists ? ap.depot().counts() : new LinkedHashMap<>();
      s.depotCanSort = s.depotExists && ap.depot().canSort();
      s.armor = McItems.armor(p);
      s.durability = McItems.durability(p);
      s.health = p.getHealth();
      s.maxHealth = p.getMaxHealth();
      s.hunger = p.getFoodData().getFoodLevel();
      s.foodUnits = StorageHelper.calculateInventoryFoodScore();
      s.timeOfDay = WorldHelper.getTimeOfDay();
      s.dimension = WorldHelper.getCurrentDimension().name().toLowerCase(Locale.ROOT);
      s.furnaceBankExists = FurnaceBank.get().exists();
      s.furnaceCount = FurnaceBank.get().furnaces().size();
      s.baseSet = ws.home != null;
      this.scanHome(ws, p, s.now);
      s.craftingTableNearBase = this.tableNearHome;
      s.darkSpotsNearBase = ws.home == null ? -1 : this.darkSpots;
      s.spawnBedKnown = bedStillThere(ws.bed);
      s.emptySlots = McItems.emptySlots(p);
      s.hostilesNear = false;
      for (LivingEntity e : mod.getEntityTracker().getHostiles()) {
         if (e.isAlive() && e.distanceTo(p) < 12.0F) {
            s.hostilesNear = true;
            break;
         }
      }

      s.projectsAvailable = true;
      s.generatorsAvailable = false;
      for (FarmRecord f : ws.farms.values()) {
         Snapshot.FarmView v = new Snapshot.FarmView();
         v.id = f.id;
         v.name = f.name;
         v.built = true;
         v.registered = f.registered;
         v.lastCollectedMs = f.lastCollectedMs;
         v.collectEveryMinutes = f.collectEveryMinutes;
         v.containers = f.containers.size();
         s.farms.put(f.id, v);
      }

      for (ProjectRecord r : ap.projects().all()) {
         // AltoClef's project list (@projects); materials are what the layers not built yet still need.
         Snapshot.ProjectView v = new Snapshot.ProjectView();
         v.id = r.id;
         v.name = r.name;
         v.category = r.category;
         v.built = r.built;
         v.placed = r.placed;
         v.materials.putAll(r.materials);
         v.requirements.addAll(r.requirements);
         s.projects.put(r.id, v);
         for (String item : r.materials.keySet()) {
            String bare = ItemNames.bare(item);
            if (!TaskCatalogue.taskExists(bare)) {
               s.unobtainable.add(bare);
            }
         }
      }

      s.flags.addAll(ws.flags);
      s.lastDepotSortMs = ws.lastDepotSortMs;
      return s;
   }

   /** Forget cached scans (home moved, new world). */
   void reset() {
      this.homeScanAt = 0;
      this.homeScanned = null;
      this.darkSpots = -1;
      this.tableNearHome = false;
   }

   /** Ask for a new scan on the next snapshot (after placing torches or a table). */
   void rescanSoon() {
      this.homeScanAt = 0;
   }

   private void scanHome(WorldState ws, LocalPlayer p, long now) {
      if (ws.home == null) {
         this.darkSpots = -1;
         this.tableNearHome = false;
         return;
      }

      if (!ws.home.equals(this.homeScanned)) {
         this.reset();
      }

      BlockPos home = new BlockPos(ws.home.x, ws.home.y, ws.home.z);
      if (now - this.homeScanAt < HOME_SCAN_MS || !"OVERWORLD".equals(WorldHelper.getCurrentDimension().name())) {
         return;
      }

      if (Math.sqrt(p.blockPosition().distSqr(home)) > 96) {
         return;
      }

      this.homeScanAt = now;
      this.homeScanned = ws.home;
      AltoClef mod = AltoClef.getInstance();
      BlockPos table = CraftingCornerTask.find(mod.getWorld(), home, 6);
      this.tableNearHome = table != null;
      if (table != null) {
         ws.craftingTable = new Pos(table.getX(), table.getY(), table.getZ());
      }

      int radius = Autopilot.get().settings().lightRadius;
      this.darkSpots = DarkSpots.find(mod.getWorld(), home, radius).size();
   }

   private static boolean bedStillThere(Pos bed) {
      if (bed == null) {
         return false;
      }

      AltoClef mod = AltoClef.getInstance();
      BlockPos pos = new BlockPos(bed.x, bed.y, bed.z);
      if (!"OVERWORLD".equals(WorldHelper.getCurrentDimension().name()) || !mod.getWorld().isLoaded(pos)) {
         return true;
      }

      return mod.getWorld().getBlockState(pos).getBlock() instanceof BedBlock;
   }

   static Map<String, Integer> copy(Map<String, Integer> m) {
      return new LinkedHashMap<>(m);
   }
}
