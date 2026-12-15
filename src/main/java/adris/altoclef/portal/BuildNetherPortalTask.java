package adris.altoclef.portal;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.portal.PortalPlan.Cell;
import adris.altoclef.portal.PortalPlan.Kind;
import adris.altoclef.smartget.SmartGetTask;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.construction.ClearLiquidTask;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasks.construction.PlaceObsidianBucketTask;
import adris.altoclef.tasks.movement.EnterNetherPortalTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasks.resources.CollectBucketLiquidTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * {@code @portal} (and the K key): build a nether portal where the player stands (or the nearest flat, open spot within
 * {@link #SITE_RADIUS} blocks), light it, and stop. {@code enter} also walks in.
 *
 * <p>Bucket method (default, the speedrun way): every frame block is cast by {@link PlaceObsidianBucketTask}: a cup of
 * throwaway blocks, lava in it, water poured on top. One water bucket and one lava bucket; the lava is re-filled from
 * the nearest lava pool for each block. Obsidian method: places 10 obsidian.</p>
 *
 * <p>Safety: the site is chosen by {@link PortalPlan} (flat floor, empty room, no water nearby, nothing flammable within
 * 3 blocks); the bot never digs into the ground or breaks a block that was there before; lava is only poured into a
 * closed cup; water and lava it leaves behind are picked up and the mold blocks are taken down before lighting; it lights
 * the portal from outside the frame.</p>
 */
public class BuildNetherPortalTask extends Task {
   public static final int SITE_RADIUS = 6;
   public static final double LAVA_RADIUS = 48.0;
   public static final double WATER_RADIUS = 48.0;
   private static final int FRAME_OBSIDIAN = PortalPlan.FRAME.size();

   private final boolean bucket;
   private final boolean enter;
   private BlockPos origin;
   private Dimension startDimension;
   /** Cells (absolute) that were empty when the site was chosen: only these are ever built in or cleared. */
   private final Set<BlockPos> wasClear = new LinkedHashSet<>();
   private int moldNeeded;
   private boolean moldChecked;
   private boolean lit;
   private String failTitle;
   private String failDetail;
   private Task fetch;
   private String fetchName;
   private int fetchRetries;
   private Task enterTask;

   public BuildNetherPortalTask(boolean bucket, boolean enter) {
      this.bucket = bucket;
      this.enter = enter;
   }

   // ------------------------------------------------------------------ results

   /** "Portal lit at x y z", once it is lit. */
   public String resultMessage() {
      return this.lit && this.origin != null ? "Portal lit at " + this.origin.getX() + " " + this.origin.getY() + " " + this.origin.getZ() : null;
   }

   /** Why it stopped (a toast title), or null. */
   public String failTitle() {
      return this.failTitle;
   }

   public String failDetail() {
      return this.failDetail;
   }

   public BlockPos origin() {
      return this.origin;
   }

   private Task fail(String title, String detail) {
      this.failTitle = title;
      this.failDetail = detail;
      Debug.logWarning(title + (detail == null || detail.isEmpty() ? "" : ": " + detail));
      return null;
   }

   // ------------------------------------------------------------------ world view

   /** The world as {@link PortalPlan} sees it. */
   static Kind kindAt(AltoClef mod, BlockPos pos) {
      if (!mod.getChunkTracker().isChunkLoaded(pos)) {
         return Kind.OTHER;
      }

      Level level = mod.getWorld();
      BlockState s = level.getBlockState(pos);
      if (!s.getFluidState().isEmpty()) {
         return Kind.LIQUID;
      }

      if (s.isAir() || s.canBeReplaced()) {
         return Kind.CLEAR;
      }

      if (s.ignitedByLava()) {
         return Kind.FLAMMABLE;
      }

      return s.isFaceSturdy(level, pos, Direction.UP) && s.isFaceSturdy(level, pos, Direction.DOWN) ? Kind.SOLID : Kind.OTHER;
   }

   private BlockPos abs(Cell c) {
      return this.origin.offset(c.x(), c.y(), c.z());
   }

   private boolean is(AltoClef mod, BlockPos pos, Block block) {
      return mod.getWorld().getBlockState(pos).getBlock() == block;
   }

   private static boolean isSource(AltoClef mod, BlockPos pos, net.minecraft.world.level.material.Fluid fluid) {
      FluidState f = mod.getWorld().getFluidState(pos);
      return f.isSourceOfType(fluid);
   }

   private boolean inSite(BlockPos p) {
      return this.origin != null && p.getX() >= this.origin.getX() - 3 && p.getX() <= this.origin.getX() + 3 && p.getZ() >= this.origin.getZ() - 4
         && p.getZ() <= this.origin.getZ() + 5 && p.getY() >= this.origin.getY() - 3 && p.getY() <= this.origin.getY() + 6;
   }

   private Optional<BlockPos> knownSource(AltoClef mod, Block block, net.minecraft.world.level.material.Fluid fluid, double radius) {
      return mod.getBlockScanner()
         .getNearestBlock(mod.getPlayer().position(), p -> !this.inSite(p) && isSource(mod, p, fluid) && p.closerToCenterThan(mod.getPlayer().position(), radius), block);
   }

   private static Item[] moldItems(AltoClef mod) {
      List<Item> out = new ArrayList<>();
      for (Item item : mod.getModSettings().getThrowawayItems(mod)) {
         Block b = ItemHelper.itemsToBlocks(new Item[]{item}).length > 0 ? ItemHelper.itemsToBlocks(new Item[]{item})[0] : null;
         if (PlaceObsidianBucketTask.isMoldBlock(b)) {
            out.add(item);
         }
      }

      return out.toArray(Item[]::new);
   }

   // ------------------------------------------------------------------ task

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(Items.WATER_BUCKET, Items.LAVA_BUCKET, Items.BUCKET, Items.FLINT_AND_STEEL, Items.FIRE_CHARGE, Items.OBSIDIAN);
      // Never break a frame block that is already obsidian, or anything that was there before we came.
      mod.getBehaviour().avoidBlockBreaking(pos -> {
         if (this.origin == null || !this.inSite(pos)) {
            return false;
         }

         for (Cell f : PortalPlan.FRAME) {
            if (this.abs(f).equals(pos)) {
               return this.is(mod, pos, Blocks.OBSIDIAN);
            }
         }

         return !this.wasClear.contains(pos);
      });
      if (this.startDimension == null) {
         this.startDimension = WorldHelper.getCurrentDimension();
      }
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.failTitle != null) {
         return null;
      }

      if (this.origin == null) {
         Task t = this.chooseSite(mod);
         if (this.origin == null) {
            return t;
         }
      }

      // Lit?
      if (this.is(mod, this.origin, Blocks.NETHER_PORTAL)) {
         if (!this.lit) {
            this.lit = true;
            mod.getBlockScanner().addBlock(Blocks.NETHER_PORTAL, this.origin);
         }

         if (!this.enter) {
            return null;
         }

         this.setDebugState("Walking in");
         if (this.enterTask == null) {
            Dimension to = this.startDimension == Dimension.NETHER ? Dimension.OVERWORLD : Dimension.NETHER;
            BlockPos o = this.origin;
            this.enterTask = new EnterNetherPortalTask(to, p -> p.closerThan(o, 4.0));
         }

         return this.enterTask;
      }

      if (this.lit && !this.enter) {
         return null; // went out while we watched: we stop anyway
      }

      // 1. Something to light it with.
      if (!mod.getItemStorage().hasItem(Items.FLINT_AND_STEEL, Items.FIRE_CHARGE)) {
         this.setDebugState("Getting flint and steel");
         return this.fetch("flint_and_steel", 1);
      }

      // 2. The frame.
      Task build = this.bucket ? this.castFrame(mod) : this.placeFrame(mod);
      if (build != null || this.failTitle != null) {
         return build;
      }

      // 3. Tidy up: water and lava left behind, mold blocks (inside the frame first matters for lighting).
      for (BlockPos p : this.wasClear) {
         if (isSource(mod, p, Fluids.WATER) || isSource(mod, p, Fluids.LAVA)) {
            this.setDebugState("Picking up leftover water/lava");
            return new ClearLiquidTask(p);
         }
      }

      List<BlockPos> mold = new ArrayList<>(this.wasClear);
      mold.sort(Comparator.comparingInt((BlockPos p) -> p.getY()).reversed());
      for (BlockPos p : mold) {
         BlockState s = mod.getWorld().getBlockState(p);
         if (!s.isAir() && !s.canBeReplaced() && s.getFluidState().isEmpty() && s.getBlock() != Blocks.OBSIDIAN && s.getBlock() != Blocks.NETHER_PORTAL
            && s.getBlock() != Blocks.FIRE) {
            this.setDebugState("Taking the mold down");
            return new DestroyBlockTask(p);
         }
      }

      // 4. Light it, from outside the frame (never standing in it, never with the fire on us).
      BlockPos feet = mod.getPlayer().blockPosition();
      if (feet.getX() == this.origin.getX() && feet.getZ() >= this.origin.getZ() - 1 && feet.getZ() <= this.origin.getZ() + 2
         && feet.getY() >= this.origin.getY() - 1 && feet.getY() <= this.origin.getY() + 3) {
         this.setDebugState("Stepping out of the frame");
         return new GetToBlockTask(this.origin.offset(-2, -1, 0), false);
      }

      this.setDebugState("Lighting the portal");
      return new InteractWithBlockTask(new ItemTarget(new Item[]{Items.FLINT_AND_STEEL, Items.FIRE_CHARGE}, 1), Direction.UP, this.origin.below(), false);
   }

   private Task chooseSite(AltoClef mod) {
      if (this.bucket && WorldHelper.getCurrentDimension() == Dimension.NETHER) {
         return this.fail("Water boils away in the Nether", "Use @portal obsidian here");
      }

      BlockPos feet = mod.getPlayer().blockPosition();
      PortalPlan.Terrain terrain = (x, y, z) -> kindAt(mod, new BlockPos(x, y, z));
      Optional<Cell> site = PortalPlan.findSite(terrain, new Cell(feet.getX(), feet.getY(), feet.getZ()), SITE_RADIUS);
      if (site.isEmpty()) {
         return this.fail("No room for a portal here", "Needs flat ground with open space, away from water and wood, within " + SITE_RADIUS + " blocks");
      }

      Cell o = site.get();
      this.origin = new BlockPos(o.x(), o.y(), o.z());
      this.moldNeeded = this.bucket ? PortalPlan.moldBlocksNeeded(terrain, o) : PortalPlan.obsidianScaffold().size() + 1;
      for (int x = PortalPlan.CLEAR_MIN_X; x <= PortalPlan.CLEAR_MAX_X; x++) {
         for (int y = PortalPlan.CLEAR_MIN_Y; y <= PortalPlan.CLEAR_MAX_Y; y++) {
            for (int z = PortalPlan.CLEAR_MIN_Z; z <= PortalPlan.CLEAR_MAX_Z; z++) {
               this.wasClear.add(this.origin.offset(x, y, z));
            }
         }
      }

      for (Cell m : PortalPlan.moldCells()) {
         BlockPos p = this.abs(m);
         if (kindAt(mod, p) == Kind.CLEAR) {
            this.wasClear.add(p);
         }
      }

      for (Cell f : PortalPlan.FRAME) {
         this.wasClear.remove(this.abs(f));
      }

      mod.log("Building a nether portal at " + this.origin.getX() + " " + this.origin.getY() + " " + this.origin.getZ()
         + (this.bucket ? " (water + lava)" : " (obsidian)"));
      return null;
   }

   /** The bucket way: cast each frame block in turn. Null once every frame block is obsidian. */
   private Task castFrame(AltoClef mod) {
      Cell current = null;
      for (Cell f : PortalPlan.FRAME) {
         BlockPos p = this.abs(f);
         if (!this.is(mod, p, Blocks.OBSIDIAN) || this.is(mod, p.above(), Blocks.WATER) && isSource(mod, p.above(), Fluids.WATER)) {
            current = f;
            break;
         }
      }

      if (current == null) {
         return null;
      }

      BlockPos cell = this.abs(current);
      boolean midCast = this.is(mod, cell, Blocks.LAVA) || this.is(mod, cell, Blocks.OBSIDIAN) || isSource(mod, cell.above(), Fluids.WATER);
      if (!midCast) {
         Task supply = this.bucketSupplies(mod);
         if (supply != null || this.failTitle != null) {
            return supply;
         }
      }

      this.fetch = null;
      this.fetchName = null;
      this.setDebugState("Casting obsidian " + (PortalPlan.FRAME.indexOf(current) + 1) + "/" + FRAME_OBSIDIAN);
      return new PlaceObsidianBucketTask(cell);
   }

   private Task bucketSupplies(AltoClef mod) {
      // Two buckets in all: one for water, one for lava.
      int buckets = mod.getItemStorage().getItemCount(Items.BUCKET, Items.WATER_BUCKET, Items.LAVA_BUCKET);
      if (buckets < 2) {
         this.setDebugState("Getting buckets");
         return this.fetch("bucket", mod.getItemStorage().getItemCount(Items.BUCKET) + 2 - buckets);
      }

      if (!mod.getItemStorage().hasItem(Items.WATER_BUCKET)) {
         boolean depot = Depot.get().usable() && Depot.get().count(Items.WATER_BUCKET) > 0;
         if (!depot && this.knownSource(mod, Blocks.WATER, Fluids.WATER, WATER_RADIUS).isEmpty()) {
            return this.fail("Missing: water bucket", "No water within " + (int)WATER_RADIUS + " blocks and none in the depot");
         }

         this.setDebugState("Getting water");
         return this.fetch("water_bucket", 1);
      }

      if (!this.moldChecked) {
         Item[] moldItems = moldItems(mod);
         int have = moldItems.length == 0 ? 0 : mod.getItemStorage().getItemCount(moldItems);
         if (have < this.moldNeeded) {
            this.setDebugState("Getting mold blocks");
            return this.fetch("dirt", mod.getItemStorage().getItemCount(Items.DIRT) + this.moldNeeded - have);
         }

         this.moldChecked = true;
      }

      if (!mod.getItemStorage().hasItem(Items.LAVA_BUCKET)) {
         // Re-filled from the nearest lava pool for each block (the speedrun way); a depot lava bucket only if no pool.
         if (this.knownSource(mod, Blocks.LAVA, Fluids.LAVA, LAVA_RADIUS).isPresent()) {
            this.setDebugState("Filling the lava bucket");
            this.fetch = null;
            this.fetchName = null;
            return new CollectBucketLiquidTask.CollectLavaBucketTask(1);
         }

         if (Depot.get().usable() && Depot.get().count(Items.LAVA_BUCKET) > 0) {
            this.setDebugState("Getting lava from the depot");
            return this.fetch("lava_bucket", 1);
         }

         return this.fail("Missing: lava", "No lava within " + (int)LAVA_RADIUS + " blocks. Bring a lava bucket or move nearer lava");
      }

      return null;
   }

   /** The obsidian way: place the 10 blocks (two scaffold corners hold the top ones). */
   private Task placeFrame(AltoClef mod) {
      int placed = 0;
      for (Cell f : PortalPlan.FRAME) {
         if (this.is(mod, this.abs(f), Blocks.OBSIDIAN)) {
            placed++;
         }
      }

      if (placed == FRAME_OBSIDIAN) {
         return null;
      }

      int need = FRAME_OBSIDIAN - placed;
      if (mod.getItemStorage().getItemCount(Items.OBSIDIAN) < need) {
         this.setDebugState("Getting obsidian");
         if ("obsidian".equals(this.fetchName)) {
            return this.fetch;
         }

         return this.fetch("obsidian", need);
      }

      this.fetch = null;
      this.fetchName = null;
      for (Cell f : PortalPlan.FRAME) {
         BlockPos p = this.abs(f);
         if (this.is(mod, p, Blocks.OBSIDIAN)) {
            continue;
         }

         if (f.y() == 3) {
            for (Cell s : PortalPlan.obsidianScaffold()) {
               BlockPos sp = this.abs(s);
               if (kindAt(mod, sp) == Kind.CLEAR) {
                  this.setDebugState("Placing a scaffold block");
                  return new PlaceBlockTask(sp, PlaceObsidianBucketTask.moldBlocks(mod));
               }
            }
         }

         if (!mod.getWorld().getBlockState(p).isAir() && !mod.getWorld().getBlockState(p).canBeReplaced()) {
            return new DestroyBlockTask(p);
         }

         this.setDebugState("Placing obsidian " + (PortalPlan.FRAME.indexOf(f) + 1) + "/" + FRAME_OBSIDIAN);
         return new PlaceBlockTask(p, Blocks.OBSIDIAN);
      }

      return null;
   }

   /** Smart get (inventory, depot, craft, gather) for {@code count} of {@code name}; the target is fixed when it starts. */
   private Task fetch(String name, int count) {
      boolean again = name.equals(this.fetchName) && this.fetch != null && this.fetch.isFinished();
      if (again && ++this.fetchRetries > 2) {
         return this.fail("Missing: " + name.replace('_', ' '), "Could not get it nearby");
      }

      if (!name.equals(this.fetchName) || this.fetch == null || again) {
         if (!again) {
            this.fetchRetries = 0;
         }

         ItemTarget t = new ItemTarget(name, count);
         this.fetch = new SmartGetTask(new ItemTarget[]{t}, TaskCatalogue.getItemTask(t), true);
         this.fetchName = name;
      }

      return this.fetch;
   }

   @Override
   public boolean isFinished() {
      if (this.failTitle != null) {
         return true;
      }

      if (this.enter) {
         return this.lit && this.startDimension != null && WorldHelper.getCurrentDimension() != this.startDimension;
      }

      return this.lit;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof BuildNetherPortalTask t && t.bucket == this.bucket && t.enter == this.enter;
   }

   @Override
   protected String toDebugString() {
      return "Build nether portal" + (this.bucket ? "" : " (obsidian)") + (this.enter ? " and enter" : "");
   }
}
