package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.bank.BankStorageTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.farm.CreeperFarmDesign.Cell;
import adris.altoclef.farm.CreeperFarmDesign.Stage;
import adris.altoclef.farm.CreeperFarmDesign.StageKind;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasks.movement.GetToXZTask;
import adris.altoclef.tasks.resources.CollectBucketLiquidTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.LookHelper;
import adris.altoclef.util.helpers.WorldHelper;
import baritone.api.Settings;
import baritone.api.process.IBuilderProcess;
import baritone.api.utils.input.Input;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@code @farm build}: builds {@link CreeperFarmDesign} stage by stage from the bottom with Baritone's builder.
 *
 * <p>Per stage: make sure the inventory holds the stage's materials (fetching from the furnace bank chests if not;
 * stops and asks for {@code @farm gather} if the bank has none), get to the site (fly up with Meteor's flight module
 * if allowed, else let Baritone pillar up with dirt), run the builder on the stage's slice, and check the result
 * block by block. Water stages place sources with buckets, refilling at the room's infinite basin (or the ocean
 * before the basin exists). The last stage removes dirt scaffold around the farm. Progress is saved per stage in
 * {@code altoclef/creeper_farm.json}, so {@code @farm build} resumes after {@code @stop}.</p>
 */
public class FarmBuildTask extends Task {
   private static final int SEA_Y = 62;
   private static final List<String> IGNORE_PROPS = List.of("facing", "north", "south", "east", "west", "waterlogged", "type", "powered", "shape", "attached");
   private static final List<String> IGNORE_PROPS_HOPPER = List.of("waterlogged", "enabled");
   private static final String[] MATERIALS = new String[]{"cobblestone", "glass", "trapdoor", "ladder", "fence", "torch", "chest", "hopper", "dirt", "bucket"};
   private FarmSite.Site site;
   private CreeperFarmDesign design;
   private List<Stage> stages;
   private boolean finished;
   private final Map<String, Object> savedSettings = new LinkedHashMap<>();
   // builder bookkeeping
   private String builderFor;
   private int lastIncorrect = Integer.MAX_VALUE;
   private long lastProgressMs;
   private int restarts;
   private int scanTicks;
   private int cachedIncorrect = -1;
   private Map<String, Integer> cachedNeeds = Map.of();
   private long lastLoadMs;
   private BankStorageTask loadTask;
   private int overlayTicks;
   // flight ascent
   private boolean flightFailed;
   private long ascendStartMs;
   private int airPlaceWait;

   public FarmBuildTask() {
   }

   private AltoClef mod() {
      return AltoClef.getInstance();
   }

   // ------------------------------------------------------------ lifecycle

   @Override
   protected void onStart() {
      AltoClef mod = this.mod();
      this.site = FarmSite.site().orElse(null);
      if (this.site == null) {
         Debug.logMessage("No farm site saved. Stand over deep ocean and run " + mod.getModSettings().getCommandPrefix() + "farm site first.");
         this.finished = true;
         return;
      }

      this.design = this.site.design();
      this.stages = this.design.stages();
      mod.getBehaviour().push();
      for (String m : MATERIALS) {
         mod.getBehaviour().addProtectedItems(TaskCatalogue.getItemMatches(m));
      }

      mod.getBehaviour().addProtectedItems(Items.WATER_BUCKET, Items.BUCKET);
      this.applyBaritoneSettings(false);
      this.lastProgressMs = System.currentTimeMillis();
      this.restarts = 0;
      this.builderFor = null;
      this.loadTask = null;
      this.ascendStartMs = 0;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = this.mod();
      IBuilderProcess builder = mod.getClientBaritone().getBuilderProcess();
      if (builder.isActive()) {
         builder.onLostControl();
      }

      this.builderFor = null;
      mod.getInputControls().release(Input.JUMP);
      mod.getInputControls().release(Input.MOVE_FORWARD);
      MeteorFlight.releaseIfOurs();
      this.restoreBaritoneSettings();
      if (this.site != null) {
         mod.getBehaviour().pop();
      }
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private void applyBaritoneSettings(boolean cleanup) {
      Settings s = this.mod().getClientBaritoneSettings();
      this.remember("buildInLayers", s.buildInLayers);
      this.remember("buildIgnoreProperties", s.buildIgnoreProperties);
      this.remember("acceptableThrowawayItems", s.acceptableThrowawayItems);
      this.remember("buildIgnoreExisting", s.buildIgnoreExisting);
      this.remember("allowPlace", s.allowPlace);
      this.remember("breakFromAbove", s.breakFromAbove);
      s.buildInLayers.value = false;
      s.buildIgnoreProperties.value = new ArrayList<>(IGNORE_PROPS);
      ((Settings.Setting)s.acceptableThrowawayItems).value = new ArrayList<>(List.of(Items.DIRT));
      s.buildIgnoreExisting.value = false;
      s.allowPlace.value = !cleanup;
      s.breakFromAbove.value = true;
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
      ((Settings.Setting)s.acceptableThrowawayItems).value = this.savedSettings.get("acceptableThrowawayItems");
      ((Settings.Setting)s.buildIgnoreExisting).value = this.savedSettings.get("buildIgnoreExisting");
      ((Settings.Setting)s.allowPlace).value = this.savedSettings.get("allowPlace");
      ((Settings.Setting)s.breakFromAbove).value = this.savedSettings.get("breakFromAbove");
      this.savedSettings.clear();
   }

   private void stopWith(String message) {
      Debug.logMessage("Farm build: " + message);
      this.finished = true;
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   // ------------------------------------------------------------ main loop

   @Override
   protected Task onTick() {
      if (this.finished || this.site == null) {
         return null;
      }

      AltoClef mod = this.mod();
      if (this.site.stage >= this.stages.size()) {
         this.stopWith("finished. AFK spot: " + this.design.afkSpot().toShortString() + " (ladder from the collection room).");
         return null;
      }

      if (WorldHelper.getCurrentDimension() != Dimension.OVERWORLD) {
         this.stopWith("the farm is in the overworld; go there first.");
         return null;
      }

      Stage stage = this.stages.get(this.site.stage);
      this.showOverlay(stage);
      boolean onSite = this.onSite();
      if (onSite && ++this.scanTicks % 20 == 1) {
         this.rescan(stage);
      }

      // 1) Materials.
      Task load = this.materialsTask(stage, onSite);
      if (load != null) {
         this.stopBuilder();
         return load;
      }

      if (this.finished) {
         return null;
      }

      // 2) Get there.
      if (!onSite) {
         this.stopBuilder();
         return this.travelTask(stage);
      }

      MeteorFlight.releaseIfOurs();
      mod.getInputControls().release(Input.JUMP);
      // 3) Work on the stage.
      return switch (stage.kind()) {
         case BUILD -> this.buildTick(stage);
         case WATER -> this.waterTick(stage);
         case CLEANUP -> this.cleanupTick(stage);
      };
   }

   private void advance(Stage stage) {
      this.stopBuilder();
      this.site.stage++;
      FarmSite.save();
      this.restarts = 0;
      this.lastIncorrect = Integer.MAX_VALUE;
      this.cachedIncorrect = -1;
      this.scanTicks = 0;
      this.lastProgressMs = System.currentTimeMillis();
      Debug.logMessage("Farm build: " + stage.label() + " done (" + this.site.stage + "/" + this.stages.size() + ").");
   }

   private boolean onSite() {
      AltoClef mod = this.mod();
      if (this.ascendStartMs > 0) {
         // Still flying up: not there until we've landed.
         return false;
      }

      BlockPos o = this.design.origin();
      Vec3 p = mod.getPlayer().position();
      return p.x >= o.getX() - 4 && p.x <= o.getX() + CreeperFarmDesign.WIDTH_X + 4
         && p.z >= o.getZ() - 4 && p.z <= o.getZ() + CreeperFarmDesign.LENGTH_Z + 4
         && p.y >= o.getY() - 2 && mod.getChunkTracker().isChunkLoaded(this.design.worldAtDy(10, 0, 10));
   }

   // ------------------------------------------------------------ scanning

   private List<BlockPos> stagePositions(Stage stage, List<Cell> cellsOut) {
      List<BlockPos> out = new ArrayList<>();
      for (int dy = stage.dyMin(); dy <= stage.dyMax(); dy++) {
         int y = dy + CreeperFarmDesign.BELOW;
         for (int x = 0; x < CreeperFarmDesign.WIDTH_X; x++) {
            for (int z = 0; z < CreeperFarmDesign.LENGTH_Z; z++) {
               Cell cell = this.design.cell(x, y, z);
               if (stage.includes(cell, dy)) {
                  out.add(this.design.toWorld(x, y, z));
                  if (cellsOut != null) {
                     cellsOut.add(cell);
                  }
               }
            }
         }
      }

      return out;
   }

   private static String materialFor(Cell cell) {
      return switch (cell) {
         case SOLID, ANY_SOLID -> "cobblestone";
         case GLASS -> "glass";
         case TRAPDOOR_TOP -> "trapdoor";
         case LADDER -> "ladder";
         case FENCE -> "fence";
         case TORCH -> "torch";
         case CHEST -> "chest";
         case HOPPER -> "hopper";
         default -> null;
      };
   }

   /** Count wrong cells and per-material needs for this stage (only meaningful with the chunks loaded). */
   private void rescan(Stage stage) {
      if (stage.kind() == StageKind.CLEANUP) {
         return;
      }

      List<Cell> cells = new ArrayList<>();
      List<BlockPos> positions = this.stagePositions(stage, cells);
      Map<String, Integer> needs = new LinkedHashMap<>();
      int incorrect = 0;
      for (int i = 0; i < positions.size(); i++) {
         BlockPos pos = positions.get(i);
         BlockState state = this.mod().getWorld().getBlockState(pos);
         if (!FarmSchematic.isCorrect(cells.get(i), state, this.mod().getWorld(), pos)) {
            incorrect++;
            String m = materialFor(cells.get(i));
            if (m != null) {
               needs.merge(m, 1, Integer::sum);
            }
         }
      }

      this.cachedIncorrect = incorrect;
      this.cachedNeeds = needs;
      if (incorrect < this.lastIncorrect) {
         this.lastIncorrect = incorrect;
         this.lastProgressMs = System.currentTimeMillis();
         this.restarts = 0;
      }
   }

   /** Full need of a stage, ignoring what is already built (used when away from the site). */
   private Map<String, Integer> fullNeeds(Stage stage) {
      Map<String, Integer> needs = new LinkedHashMap<>();
      if (stage.kind() == StageKind.WATER) {
         needs.put("bucket", Math.min(8, this.stagePositions(stage, null).size()));
         return needs;
      }

      if (stage.kind() == StageKind.CLEANUP) {
         return needs;
      }

      List<Cell> cells = new ArrayList<>();
      this.stagePositions(stage, cells);
      for (Cell c : cells) {
         String m = materialFor(c);
         if (m != null) {
            needs.merge(m, 1, Integer::sum);
         }
      }

      return needs;
   }

   private int inv(String material) {
      AltoClef mod = this.mod();
      if (material.equals("bucket")) {
         return mod.getItemStorage().getItemCountInventoryOnly(Items.BUCKET, Items.WATER_BUCKET);
      }

      return mod.getItemStorage().getItemCountInventoryOnly(TaskCatalogue.getItemMatches(material));
   }

   private int bank(String material) {
      Item[] items = material.equals("bucket") ? new Item[]{Items.BUCKET, Items.WATER_BUCKET} : TaskCatalogue.getItemMatches(material);
      return FurnaceBank.get().chestCount(this.mod(), items);
   }

   // ------------------------------------------------------------ materials

   private Task materialsTask(Stage stage, boolean onSite) {
      Map<String, Integer> needs = onSite && this.cachedIncorrect >= 0 ? new LinkedHashMap<>(this.cachedNeeds) : this.fullNeeds(stage);
      if (stage.kind() == StageKind.WATER) {
         needs = this.fullNeeds(stage);
      }

      if (stage.kind() == StageKind.BUILD && !stage.hoppersOnly()) {
         needs.merge("dirt", 32, Math::max);
      }

      if (this.loadTask != null) {
         if (!this.loadTask.isFinished()) {
            return this.loadTask;
         }

         this.loadTask = null;
         this.lastLoadMs = System.currentTimeMillis();
      }

      String blocker = null;
      int blockerShort = 0;
      boolean bankCanHelp = false;
      for (Map.Entry<String, Integer> e : needs.entrySet()) {
         int have = this.inv(e.getKey());
         if (have >= e.getValue()) {
            continue;
         }

         if (this.bank(e.getKey()) > 0) {
            bankCanHelp = true;
         } else if (have == 0 && !e.getKey().equals("dirt")) {
            blocker = e.getKey();
            blockerShort = e.getValue();
         }
      }

      // Inventory full right after a load: build with what we carry before fetching again.
      boolean justLoadedFull = System.currentTimeMillis() - this.lastLoadMs < 90_000L && this.freeSlots() < 2;
      if (bankCanHelp && FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension() && !justLoadedFull) {
         Map<Item, Integer> take = this.planLoad();
         if (!take.isEmpty()) {
            this.setDebugState("Fetching farm materials from the bank");
            this.loadTask = new BankStorageTask(BankStorageTask.Mode.TAKE, take);
            return this.loadTask;
         }
      }

      if (blocker != null) {
         this.stopWith("out of " + blocker + " (" + blockerShort + " needed for " + stage.label() + ", none in the bank). Run "
            + this.mod().getModSettings().getCommandPrefix() + "farm gather, then " + this.mod().getModSettings().getCommandPrefix() + "farm build again.");
      }

      return null;
   }

   private int freeSlots() {
      int free = 0;
      for (var stack : this.mod().getItemStorage().getItemStacksPlayerInventory(false)) {
         if (stack.isEmpty()) {
            free++;
         }
      }

      return free;
   }

   /** What to take from the bank: needs of the remaining stages, in order, as far as inventory slots allow. */
   private Map<Item, Integer> planLoad() {
      AltoClef mod = this.mod();
      int budget = this.freeSlots() - 2;
      for (String m : MATERIALS) {
         for (Item item : m.equals("bucket") ? new Item[]{Items.BUCKET} : TaskCatalogue.getItemMatches(m)) {
            int c = mod.getItemStorage().getItemCountInventoryOnly(item);
            budget += (c + item.getDefaultMaxStackSize() - 1) / item.getDefaultMaxStackSize();
         }
      }

      Map<String, Integer> wanted = new LinkedHashMap<>();
      wanted.put("dirt", 64);
      wanted.put("bucket", 8);
      for (int i = this.site.stage; i < this.stages.size(); i++) {
         this.fullNeeds(this.stages.get(i)).forEach((k, v) -> wanted.merge(k, v, Integer::sum));
         if (stacks(wanted) > budget) {
            break;
         }
      }

      // Trim the last additions to fit, cobblestone last.
      while (stacks(wanted) > budget && wanted.getOrDefault("cobblestone", 0) > 64) {
         wanted.merge("cobblestone", -64, Integer::sum);
      }

      Map<Item, Integer> take = new LinkedHashMap<>();
      for (Map.Entry<String, Integer> e : wanted.entrySet()) {
         String m = e.getKey();
         int want = e.getValue();
         int have = this.inv(m);
         if (want <= have || this.bank(m) <= 0) {
            continue;
         }

         // Split over item kinds by what the bank holds (e.g. oak and spruce trapdoors).
         Item[] items = m.equals("bucket") ? new Item[]{Items.BUCKET} : TaskCatalogue.getItemMatches(m);
         int missing = want - have;
         for (Item item : items) {
            if (missing <= 0) {
               break;
            }

            int inBank = FurnaceBank.get().chestCount(mod, item);
            if (inBank > 0) {
               int n = Math.min(inBank, missing);
               take.put(item, mod.getItemStorage().getItemCountInventoryOnly(item) + n);
               missing -= n;
            }
         }
      }

      return take;
   }

   private static int stacks(Map<String, Integer> wanted) {
      int total = 0;
      for (Map.Entry<String, Integer> e : wanted.entrySet()) {
         int size = e.getKey().equals("bucket") ? 16 : 64;
         total += (e.getValue() + size - 1) / size;
      }

      return total;
   }

   // ------------------------------------------------------------ travel + ascent

   /** Top of the access pillar (built contiguously from the room floor), or null if not started. */
   private BlockPos pillarTop() {
      BlockPos top = null;
      for (int dy = -29; dy <= this.design.platformDy(); dy++) {
         BlockPos p = this.design.pillarColumn(dy);
         BlockState s = this.mod().getWorld().getBlockState(p);
         if (s.isAir() || !s.isSolidRender()) {
            break;
         }

         top = p;
      }

      return top;
   }

   private Task travelTask(Stage stage) {
      AltoClef mod = this.mod();
      BlockPos approach = this.design.worldAtDy(24, 0, 11);
      double dx = mod.getPlayer().getX() - (approach.getX() + 0.5);
      double dz = mod.getPlayer().getZ() - (approach.getZ() + 0.5);
      boolean nearColumn = dx * dx + dz * dz < 16.0;
      if (!nearColumn && !(this.flying())) {
         this.setDebugState("Travelling to the farm site");
         return new GetToXZTask(approach.getX(), approach.getZ());
      }

      // Fill buckets at the ocean before going up (needed until the room's basin exists).
      int buckets = mod.getItemStorage().getItemCountInventoryOnly(Items.BUCKET);
      int water = mod.getItemStorage().getItemCountInventoryOnly(Items.WATER_BUCKET);
      if (!this.flying() && buckets > 0 && mod.getPlayer().getY() < SEA_Y + 4 && !this.basinReady() && water < 8) {
         this.setDebugState("Filling buckets at the ocean");
         return new CollectBucketLiquidTask.CollectWaterBucketTask(Math.min(8, water + buckets));
      }

      if (!mod.getChunkTracker().isChunkLoaded(this.design.pillarColumn(-29))) {
         return new GetToXZTask(approach.getX(), approach.getZ());
      }

      BlockPos top = this.pillarTop();
      BlockPos land = top == null ? this.design.pillarColumn(-28) : top.above();
      if (this.site.flightAssist && !this.flightFailed && MeteorFlight.available()) {
         return this.flyUp(land);
      }

      this.setDebugState("Pillaring up to the farm at " + land.toShortString());
      return new GetToBlockTask(land, false);
   }

   private boolean flying() {
      return MeteorFlight.available() && MeteorFlight.isOn() && this.ascendStartMs > 0;
   }

   /** Fly straight up beside the access pillar, slide over onto its top, then switch flight off. */
   private Task flyUp(BlockPos land) {
      AltoClef mod = this.mod();
      if (this.ascendStartMs == 0) {
         this.ascendStartMs = System.currentTimeMillis();
         if (!MeteorFlight.set(true)) {
            this.flightFailed = true;
            this.ascendStartMs = 0;
            Debug.logMessage("Farm build: couldn't switch Meteor flight on; pillaring instead.");
            return null;
         }

         Debug.logMessage("Farm build: flying up (Meteor flight on until we land).");
      }

      if (System.currentTimeMillis() - this.ascendStartMs > 90_000L) {
         this.flightFailed = true;
         this.endFlight();
         Debug.logMessage("Farm build: flying up took too long; pillaring instead.");
         return null;
      }

      Vec3 p = mod.getPlayer().position();
      double targetY = land.getY() + 1.2;
      if (p.y < targetY) {
         this.setDebugState("Flying up to Y=" + land.getY());
         mod.getInputControls().release(Input.MOVE_FORWARD);
         mod.getInputControls().hold(Input.JUMP);
         return null;
      }

      mod.getInputControls().release(Input.JUMP);
      double cx = land.getX() + 0.5;
      double cz = land.getZ() + 0.5;
      double dist = Math.hypot(p.x - cx, p.z - cz);
      if (dist > 0.3) {
         this.setDebugState("Flying over the pillar");
         LookHelper.lookAt(mod, new Vec3(cx, p.y + mod.getPlayer().getEyeHeight(), cz));
         mod.getInputControls().hold(Input.MOVE_FORWARD);
         return null;
      }

      mod.getInputControls().release(Input.MOVE_FORWARD);
      BlockPos under = land.below();
      if (mod.getWorld().getBlockState(under).isAir()) {
         this.setDebugState("Placing the first pillar block");
         if (this.airPlaceWait-- <= 0) {
            this.airPlace(under);
            this.airPlaceWait = 10;
         }

         return null;
      }

      this.setDebugState("Landing");
      this.endFlight();
      return null;
   }

   private void endFlight() {
      MeteorFlight.releaseIfOurs();
      this.ascendStartMs = 0;
      this.mod().getInputControls().release(Input.JUMP);
      this.mod().getInputControls().release(Input.MOVE_FORWARD);
   }

   /** Place a block into an empty spot with no neighbour (vanilla accepts a hit on the air block itself). */
   private void airPlace(BlockPos pos) {
      AltoClef mod = this.mod();
      if (!mod.getSlotHandler().forceEquipItem(Items.COBBLESTONE) && !mod.getSlotHandler().forceEquipItem(Items.DIRT)) {
         Debug.logWarning("Farm build: no cobblestone or dirt to start the pillar with.");
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.gameMode != null && mc.player != null) {
         mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
      }
   }

   // ------------------------------------------------------------ build stages

   private void stopBuilder() {
      IBuilderProcess builder = this.mod().getClientBaritone().getBuilderProcess();
      if (this.builderFor != null && builder.isActive()) {
         builder.onLostControl();
      }

      this.builderFor = null;
   }

   private Task buildTick(Stage stage) {
      AltoClef mod = this.mod();
      if (this.cachedIncorrect < 0) {
         this.rescan(stage);
      }

      if (this.cachedIncorrect == 0) {
         this.advance(stage);
         return null;
      }

      IBuilderProcess builder = mod.getClientBaritone().getBuilderProcess();
      long stalledMs = System.currentTimeMillis() - this.lastProgressMs;
      boolean running = builder.isActive() && stage.id().equals(this.builderFor);
      boolean endedOnItsOwn = !builder.isActive() && stage.id().equals(this.builderFor);
      if (endedOnItsOwn) {
         // Baritone thinks it's done (or was cancelled by another chain); re-check and maybe go again.
         this.builderFor = null;
         this.rescan(stage);
         if (this.cachedIncorrect == 0) {
            this.advance(stage);
            return null;
         }

         this.restarts++;
      }

      if (running && (builder.isPaused() || stalledMs > 120_000L)) {
         String why = builder.isPaused() ? "gave up" : "stalled";
         builder.onLostControl();
         this.builderFor = null;
         this.restarts++;
         this.lastProgressMs = System.currentTimeMillis();
         Debug.logMessage("Farm build: builder " + why + " on " + stage.label() + ", restarting (" + this.restarts + "/6).");
      }

      if (this.restarts > 6) {
         {
            BlockPos first = this.firstIncorrect(stage);
            this.stopWith("stuck on " + stage.label() + ": " + this.cachedIncorrect + " blocks left"
               + (first == null ? "" : ", e.g. at " + first.toShortString()) + ". Fix that spot by hand or run farm build again.");
         }

         return null;
      }

      if (!running) {
         Settings s = mod.getClientBaritoneSettings();
         s.buildIgnoreProperties.value = new ArrayList<>(stage.hoppersOnly() ? IGNORE_PROPS_HOPPER : IGNORE_PROPS);
         s.allowPlace.value = true;
         builder.build("creeper_farm_" + stage.id(), new FarmSchematic(this.design, stage), this.design.origin());
         this.builderFor = stage.id();
         this.lastProgressMs = System.currentTimeMillis();
      }

      this.setDebugState("Building " + stage.label() + " (" + this.cachedIncorrect + " blocks left)");
      return null;
   }

   private BlockPos firstIncorrect(Stage stage) {
      List<Cell> cells = new ArrayList<>();
      List<BlockPos> positions = this.stagePositions(stage, cells);
      for (int i = 0; i < positions.size(); i++) {
         if (!FarmSchematic.isCorrect(cells.get(i), this.mod().getWorld().getBlockState(positions.get(i)), this.mod().getWorld(), positions.get(i))) {
            return positions.get(i);
         }
      }

      return null;
   }

   // ------------------------------------------------------------ water

   private boolean isWaterSource(BlockPos pos) {
      return this.mod().getWorld().getBlockState(pos).getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
   }

   private boolean basinReady() {
      int n = 0;
      for (int x = 7; x <= 8; x++) {
         for (int z = 7; z <= 8; z++) {
            if (this.mod().getChunkTracker().isChunkLoaded(this.design.worldAtDy(x, -29, z)) && this.isWaterSource(this.design.worldAtDy(x, -29, z))) {
               n++;
            }
         }
      }

      return n >= 3;
   }

   private Task waterTick(Stage stage) {
      AltoClef mod = this.mod();
      List<BlockPos> sources = this.stagePositions(stage, null);
      List<BlockPos> missing = new ArrayList<>();
      for (BlockPos pos : sources) {
         if (!this.isWaterSource(pos)) {
            missing.add(pos);
         }
      }

      if (missing.isEmpty()) {
         this.advance(stage);
         return null;
      }

      int water = mod.getItemStorage().getItemCountInventoryOnly(Items.WATER_BUCKET);
      int empty = mod.getItemStorage().getItemCountInventoryOnly(Items.BUCKET);
      boolean isBasinStage = stage.id().equals("basin");
      // Refill: at the basin once it works, all empties at once.
      if (water == 0 || this.refilling && empty > 0 && water < missing.size()) {
         if (empty == 0) {
            this.stopWith("no buckets left (need " + missing.size() + " water sources for " + stage.label() + ").");
            return null;
         }

         if (!isBasinStage && this.basinReady()) {
            this.refilling = true;
            BlockPos basinFloor = this.design.worldAtDy(water % 2 == 0 ? 7 : 8, -30, water % 2 == 0 ? 7 : 8);
            this.setDebugState("Filling buckets at the basin (" + water + " full)");
            return new InteractWithBlockTask(new ItemTarget(Items.BUCKET, 1), Direction.UP, basinFloor, false);
         }

         this.setDebugState("Filling buckets in the ocean");
         return new CollectBucketLiquidTask.CollectWaterBucketTask(Math.min(water + empty, Math.max(2, missing.size())));
      }

      this.refilling = false;
      BlockPos target = missing.get(0);
      this.setDebugState("Placing water at " + target.toShortString() + " (" + (sources.size() - missing.size()) + "/" + sources.size() + ")");
      return new InteractWithBlockTask(new ItemTarget(Items.WATER_BUCKET, 1), Direction.UP, target.below(), false);
   }

   private boolean refilling;

   // ------------------------------------------------------------ cleanup

   private int cleanupLeft = -1;
   private int cleanupTicks;

   private int countScaffold(CleanupSchematic schematic) {
      AltoClef mod = this.mod();
      int n = 0;
      BlockPos o = schematic.origin();
      for (int x = 0; x < schematic.widthX(); x++) {
         for (int z = 0; z < schematic.lengthZ(); z++) {
            for (int y = 0; y < schematic.heightY(); y++) {
               BlockPos p = o.offset(x, y, z);
               if (mod.getChunkTracker().isChunkLoaded(p) && schematic.inSchematic(x, y, z, mod.getWorld().getBlockState(p))) {
                  n++;
               }
            }
         }
      }

      return n;
   }

   private Task cleanupTick(Stage stage) {
      AltoClef mod = this.mod();
      CleanupSchematic schematic = new CleanupSchematic(this.design, SEA_Y);
      if (this.cleanupTicks++ % 40 == 0) {
         int left = this.countScaffold(schematic);
         if (left < this.cleanupLeft || this.cleanupLeft < 0) {
            this.lastProgressMs = System.currentTimeMillis();
         }

         this.cleanupLeft = left;
      }

      if (this.cleanupLeft == 0) {
         this.advance(stage);
         return null;
      }

      IBuilderProcess builder = mod.getClientBaritone().getBuilderProcess();
      boolean running = builder.isActive() && stage.id().equals(this.builderFor);
      if (running && (builder.isPaused() || System.currentTimeMillis() - this.lastProgressMs > 120_000L)) {
         Debug.logMessage("Farm build: " + this.cleanupLeft + " scaffold blocks could not be reached; leaving them.");
         this.advance(stage);
         return null;
      }

      if (!running) {
         mod.getClientBaritoneSettings().allowPlace.value = false;
         builder.build("creeper_farm_cleanup", schematic, schematic.origin());
         this.builderFor = stage.id();
      }

      this.setDebugState("Removing scaffold (" + this.cleanupLeft + " left)");
      return null;
   }

   // ------------------------------------------------------------ status

   private void showOverlay(Stage stage) {
      if (++this.overlayTicks % 10 != 0) {
         return;
      }

      String detail = switch (stage.kind()) {
         case BUILD -> this.cachedIncorrect >= 0 ? this.cachedIncorrect + " blocks left" : "";
         case WATER -> "water";
         case CLEANUP -> this.cleanupLeft >= 0 ? this.cleanupLeft + " scaffold left" : "";
      };
      adris.altoclef.journal.JobJournal.get().progress("stage " + (this.site.stage + 1) + "/" + this.stages.size() + ": " + stage.label(), detail);
      try {
         this.mod().getPlayer().sendOverlayMessage(Component.literal(
            "Farm build " + (this.site.stage + 1) + "/" + this.stages.size() + ": " + stage.label() + (detail.isEmpty() ? "" : " - " + detail)
         ));
      } catch (Exception e) {
         Debug.logInternal("overlay: " + e.getMessage());
      }
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof FarmBuildTask;
   }

   @Override
   protected String toDebugString() {
      return "Building creeper farm";
   }
}
