package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.autopilot.bridge.DepotAccess;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.tasksystem.Task;
import baritone.api.process.IBuilderProcess;
import baritone.api.schematic.IStaticSchematic;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds a schematic with Baritone's builder, fetching materials from the depot (or getting them with AltoClef) when
 * the inventory runs out. Resumable: Baritone skips blocks that are already right, so a restart continues.
 */
public final class BuildSchematicTask extends Task {
   private static final long STALL_MS = 120_000L;
   private final String name;
   private final File file;
   private final BlockPos origin;
   private final DepotAccess depot;
   private IStaticSchematic schematic;
   private String problem;
   private int total = -1;
   private int incorrect = -1;
   private final Map<String, Integer> needed = new LinkedHashMap<>();
   private long lastScanMs;
   private long lastProgressMs;
   private int bestIncorrect = Integer.MAX_VALUE;
   private boolean builderStarted;
   private int restarts;
   private Task supplyTask;

   public BuildSchematicTask(String name, File file, BlockPos origin, DepotAccess depot) {
      this.name = name;
      this.file = file;
      this.origin = origin;
      this.depot = depot;
   }

   public String problem() {
      return this.problem;
   }

   public boolean complete() {
      return this.incorrect == 0;
   }

   public int blocksLeft() {
      return this.incorrect;
   }

   public double fraction() {
      return this.total <= 0 || this.incorrect < 0 ? 0.0 : (double)(this.total - this.incorrect) / this.total;
   }

   @Override
   protected void onStart() {
      if (this.schematic == null && this.problem == null) {
         try {
            this.schematic = SchematicFiles.load(this.file).schematic();
         } catch (Exception e) {
            this.problem = "Could not read the schematic: " + e.getMessage();
            return;
         }
      }

      this.builderStarted = false;
      this.supplyTask = null;
      this.lastProgressMs = System.currentTimeMillis();
      this.scan();
   }

   private void scan() {
      AltoClef mod = AltoClef.getInstance();
      Level level = mod.getWorld();
      if (this.schematic == null || level == null) {
         return;
      }

      int t = 0;
      int wrong = 0;
      this.needed.clear();
      for (int x = 0; x < this.schematic.widthX(); x++) {
         for (int y = 0; y < this.schematic.heightY(); y++) {
            for (int z = 0; z < this.schematic.lengthZ(); z++) {
               BlockState want = this.schematic.getDirect(x, y, z);
               BlockPos pos = this.origin.offset(x, y, z);
               if (!want.getFluidState().isEmpty() && SchematicFiles.itemFor(want) == null) {
                  // Fluids are not placed by the builder; the player adds water/lava.
                  continue;
               }

               t++;
               if (!level.isLoaded(pos)) {
                  wrong++;
                  continue;
               }

               BlockState have = level.getBlockState(pos);
               boolean right = want.isAir() ? have.isAir() || have.canBeReplaced() : have.getBlock() == want.getBlock();
               if (!right) {
                  wrong++;
                  String item = SchematicFiles.itemFor(want);
                  if (item != null) {
                     this.needed.merge(item, SchematicFiles.itemsFor(want), Integer::sum);
                  }
               }
            }
         }
      }

      this.total = t;
      this.incorrect = wrong;
      this.lastScanMs = System.currentTimeMillis();
      if (wrong < this.bestIncorrect) {
         this.bestIncorrect = wrong;
         this.lastProgressMs = this.lastScanMs;
      }
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.problem != null || this.schematic == null) {
         return null;
      }

      long now = System.currentTimeMillis();
      long volume = (long)this.schematic.widthX() * this.schematic.heightY() * this.schematic.lengthZ();
      if (now - this.lastScanMs > Math.max(2_000L, volume / 50L)) {
         this.scan();
      }

      if (this.incorrect == 0) {
         this.stopBuilder();
         return null;
      }

      if (this.supplyTask != null) {
         if (!this.supplyTask.isFinished()) {
            this.setDebugState("Fetching materials");
            return this.supplyTask;
         }

         this.supplyTask = null;
         this.scan();
      }

      // Materials: anything the remaining blocks need that the inventory lacks.
      Map<String, Integer> inv = McItems.inventory(mod.getPlayer());
      Map<String, Integer> missing = new LinkedHashMap<>();
      boolean canPlaceSomething = false;
      for (Map.Entry<String, Integer> e : this.needed.entrySet()) {
         int have = ItemNames.count(inv, e.getKey());
         if (have > 0) {
            canPlaceSomething = true;
         }

         if (have < e.getValue()) {
            missing.put(e.getKey(), e.getValue() - have);
         }
      }

      IBuilderProcess builder = mod.getClientBaritone().getBuilderProcess();
      boolean paused = this.builderStarted && builder.isActive() && builder.isPaused();
      if (!missing.isEmpty() && (!canPlaceSomething || paused)) {
         this.stopBuilder();
         this.supplyTask = this.supply(missing, inv);
         if (this.supplyTask != null) {
            return this.supplyTask;
         }

         if (!canPlaceSomething) {
            this.problem = "Missing " + describe(missing) + ". Bring them, then press Resume.";
            return null;
         }
      }

      if (this.builderStarted && !builder.isActive()) {
         // Baritone thinks it's done or was stopped; look again and go on.
         this.builderStarted = false;
         this.restarts++;
         this.scan();
      }

      if (this.builderStarted && (paused || now - this.lastProgressMs > STALL_MS)) {
         this.stopBuilder();
         this.restarts++;
         this.lastProgressMs = now;
      }

      if (this.restarts > 8) {
         this.problem = "Baritone keeps getting stuck on this build (" + this.incorrect + " blocks left).";
         this.stopBuilder();
         return null;
      }

      if (!this.builderStarted) {
         mod.getClientBaritoneSettings().allowPlace.value = true;
         builder.build("autopilot_" + this.name, this.schematic, this.origin);
         this.builderStarted = true;
      }

      this.setDebugState("Building " + this.name + ": " + (this.total - this.incorrect) + "/" + this.total);
      return null;
   }

   /** Take from the depot what it has; otherwise let AltoClef get one missing item. */
   private Task supply(Map<String, Integer> missing, Map<String, Integer> inv) {
      AltoClef mod = AltoClef.getInstance();
      int free = McItems.emptySlots(mod.getPlayer());
      if (this.depot != null && this.depot.exists()) {
         Map<String, Integer> inDepot = this.depot.counts();
         Map<String, Integer> wanted = new LinkedHashMap<>();
         int slots = 0;
         for (Map.Entry<String, Integer> e : missing.entrySet()) {
            int there = ItemNames.count(inDepot, e.getKey());
            if (there <= 0 || slots >= free) {
               continue;
            }

            int take = Math.min(there, e.getValue());
            slots += ItemNames.stacks(e.getKey(), take);
            wanted.put(e.getKey(), ItemNames.count(inv, e.getKey()) + take);
         }

         if (!wanted.isEmpty()) {
            return this.depot.take(wanted);
         }
      }

      for (Map.Entry<String, Integer> e : missing.entrySet()) {
         if (TaskCatalogue.taskExists(e.getKey())) {
            int batch = Math.min(e.getValue(), Math.max(1, free - 1) * ItemNames.stackSize(e.getKey()));
            return TaskCatalogue.getItemTask(e.getKey(), ItemNames.count(inv, e.getKey()) + batch);
         }
      }

      return null;
   }

   private static String describe(Map<String, Integer> missing) {
      StringBuilder sb = new StringBuilder();
      int n = 0;
      for (Map.Entry<String, Integer> e : missing.entrySet()) {
         if (n++ == 3) {
            sb.append(", ...");
            break;
         }

         if (sb.length() > 0) {
            sb.append(", ");
         }

         sb.append(e.getValue()).append(' ').append(ItemNames.pretty(e.getKey()));
      }

      return sb.toString();
   }

   private void stopBuilder() {
      AltoClef mod = AltoClef.getInstance();
      if (this.builderStarted && mod.getClientBaritone().getBuilderProcess().isActive()) {
         mod.getClientBaritone().getBuilderProcess().onLostControl();
      }

      this.builderStarted = false;
   }

   @Override
   protected void onStop(Task interruptTask) {
      this.stopBuilder();
   }

   @Override
   public boolean isFinished() {
      return this.problem != null || this.incorrect == 0;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Build " + this.name;
   }
}
