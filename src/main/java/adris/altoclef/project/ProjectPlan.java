package adris.altoclef.project;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockItems;
import adris.altoclef.design.BlockStateString;
import adris.altoclef.design.Bom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;

/**
 * How each palette entry of a placed design is built: Baritone places ordinary blocks (and clears air); double slabs,
 * extra candles/pickles/eggs/snow/petals, waterlogging and fluid sources are finished afterwards by right-clicking
 * ("detail" work). Also the per-layer bill of materials, in game items.
 */
public final class ProjectPlan {
   /** Properties Baritone may leave as placement makes them (connections, power, growth, counts, ...). */
   public static final List<String> IGNORED_PROPS = List.of(
      "waterlogged", "distance", "persistent", "powered", "power", "lit", "snowy", "north", "east", "south", "west", "up", "shape", "age",
      "stage", "note", "instrument", "triggered", "enabled", "extended", "occupied", "has_book", "has_record", "bites", "charges",
      "honey_level", "hatch", "moisture", "open", "in_wall", "attached", "disarmed", "mode", "delay", "locked", "hinge", "rotation",
      "candles", "pickles", "eggs", "layers", "flower_amount", "segment_amount", "drag", "berries", "bloom", "can_summon", "shrieking",
      "sculk_sensor_phase", "cracked", "tip", "unstable", "signal_fire", "has_bottle_0", "has_bottle_1", "has_bottle_2", "slot_0_occupied",
      "slot_1_occupied", "slot_2_occupied", "slot_3_occupied", "slot_4_occupied", "slot_5_occupied", "inverted", "level", "short",
      "thickness", "vertical_direction", "tilt", "conditional", "orientation", "crafting", "ominous", "trial_spawner_state", "vault_state",
      "natural", "side_chain", "copper_golem_pose", "creaking_heart_state", "dusted", "tip"
   );
   private static final Set<String> IGNORED = Set.copyOf(IGNORED_PROPS);

   public enum Kind {
      /** Not part of the build (structure void, unobtainable, a part that comes with another block). */
      SKIP,
      /** Air: cleared unless terrain is kept. */
      AIR,
      /** An ordinary block Baritone places. */
      BLOCK,
      /** A double slab: Baritone places one slab, the second is clicked on. */
      DOUBLE_SLAB,
      /** Candles, sea pickles, turtle eggs, snow layers, petals: one placed, the rest clicked on. */
      COUNT,
      /** A water or lava source, placed from a bucket. */
      FLUID
   }

   public final BlockGrid grid;
   public final Kind[] kinds;
   /** The game state to end up with (null for SKIP/AIR). */
   public final BlockState[] targets;
   /** What Baritone is asked to place first (a single slab for double slabs, count 1). */
   public final BlockState[] placeFirst;
   /** Item cost of one finished cell (items, water/lava placements). */
   public final BlockItems.Cost[] costs;
   /** How many items the count-kind entries need (e.g. 3 candles). */
   public final int[] countTarget;
   public final boolean clearAir;
   /** Per layer: cells per palette index. */
   private final int[][] layerCounts;

   public ProjectPlan(BlockGrid grid, Map<String, String> subs, boolean clearAir) {
      this.grid = grid;
      this.clearAir = clearAir;
      List<String> palette = grid.palette();
      int n = palette.size();
      this.kinds = new Kind[n];
      this.targets = new BlockState[n];
      this.placeFirst = new BlockState[n];
      this.costs = new BlockItems.Cost[n];
      this.countTarget = new int[n];
      for (int i = 0; i < n; i++) {
         BlockStateString s = Bom.substitute(BlockStateString.parse(palette.get(i)), subs);
         this.costs[i] = s == null ? BlockItems.Cost.NOTHING : BlockItems.cost(s, McStates::itemExists);
         this.kinds[i] = this.classify(i, s);
      }

      this.layerCounts = new int[grid.height()][n];
      for (int y = 0; y < grid.height(); y++) {
         for (int z = 0; z < grid.length(); z++) {
            for (int x = 0; x < grid.width(); x++) {
               this.layerCounts[y][grid.id(x, y, z)]++;
            }
         }
      }
   }

   private Kind classify(int i, BlockStateString s) {
      if (s == null || s.isVoid()) {
         return Kind.SKIP;
      }

      if (s.isAir()) {
         return Kind.AIR;
      }

      BlockItems.Cost cost = this.costs[i];
      if (cost.unobtainable() != null) {
         return Kind.SKIP;
      }

      if (cost.skip()) {
         return Kind.SKIP;
      }

      if (cost.items().isEmpty() && (cost.water() > 0 || cost.lava() > 0)) {
         return Kind.FLUID;
      }

      BlockState target = McStates.state(s);
      if (target == null) {
         return Kind.SKIP;
      }

      // Farmland and paths are placed as dirt (and accepted as dirt).
      if (target.getBlock() == Blocks.FARMLAND || target.getBlock() == Blocks.DIRT_PATH) {
         target = Blocks.DIRT.defaultBlockState();
      }

      this.targets[i] = target;
      this.placeFirst[i] = target;
      if (target.hasProperty(BlockStateProperties.SLAB_TYPE) && target.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
         // A double slab can't hold water, whatever the file says.
         if (target.hasProperty(BlockStateProperties.WATERLOGGED)) {
            target = target.setValue(BlockStateProperties.WATERLOGGED, false);
            this.targets[i] = target;
         }

         this.placeFirst[i] = target.setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
         return Kind.DOUBLE_SLAB;
      }

      IntegerProperty count = countProperty(target);
      if (count != null && target.getValue(count) > 1) {
         this.countTarget[i] = target.getValue(count);
         this.placeFirst[i] = target.setValue(count, 1);
         return Kind.COUNT;
      }

      return Kind.BLOCK;
   }

   /** The count property of candles, pickles, eggs, snow layers, petals, leaf litter, or null. */
   public static IntegerProperty countProperty(BlockState s) {
      for (IntegerProperty p : new IntegerProperty[]{BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.EGGS,
         BlockStateProperties.LAYERS, BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.SEGMENT_AMOUNT}) {
         if (s.hasProperty(p)) {
            return p;
         }
      }

      return null;
   }

   public int id(int x, int y, int z) {
      return this.grid.id(x, y, z);
   }

   /** Whether Baritone should touch this cell. */
   public boolean forBaritone(int id) {
      return switch (this.kinds[id]) {
         case AIR -> this.clearAir;
         case BLOCK, DOUBLE_SLAB, COUNT -> true;
         default -> false;
      };
   }

   /** The state Baritone should aim for, given what is there now. */
   public BlockState desired(int id, BlockState current) {
      Kind kind = this.kinds[id];
      if (kind == Kind.AIR) {
         return Blocks.AIR.defaultBlockState();
      }

      BlockState target = this.targets[id];
      if (target == null) {
         return current;
      }

      if (kind != Kind.BLOCK && current.getBlock() == target.getBlock()) {
         // A single slab or fewer candles: the rest is detail work.
         return current;
      }

      if (kind == Kind.BLOCK && matches(current, target)) {
         return current;
      }

      return this.placeFirst[id];
   }

   /** Baritone's part of the cell is done (detail work may remain). */
   public boolean baritoneDone(int id, BlockState current) {
      return switch (this.kinds[id]) {
         case AIR -> !this.clearAir || current.isAir() || !current.getFluidState().isEmpty() || current.canBeReplaced();
         case BLOCK -> matches(current, this.targets[id]);
         case DOUBLE_SLAB, COUNT -> current.getBlock() == this.targets[id].getBlock();
         default -> true;
      };
   }

   /** The cell is completely finished (waterlogging, second slab, counts, fluids included). */
   public boolean finished(int id, BlockState current) {
      Kind kind = this.kinds[id];
      switch (kind) {
         case SKIP:
            return true;
         case AIR:
            return this.baritoneDone(id, current);
         case FLUID:
            return this.costs[id].lava() > 0 ? current.getFluidState().isSourceOfType(Fluids.LAVA) : current.getFluidState().isSourceOfType(Fluids.WATER);
         case DOUBLE_SLAB:
            return current.getBlock() == this.targets[id].getBlock() && current.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE
               && waterOk(current, this.targets[id]);
         case COUNT: {
            IntegerProperty p = countProperty(current);
            return current.getBlock() == this.targets[id].getBlock() && p != null && current.getValue(p) >= this.countTarget[id]
               && waterOk(current, this.targets[id]);
         }
         default:
            return matches(current, this.targets[id]) && waterOk(current, this.targets[id]) && openOk(current, this.targets[id]);
      }
   }

   /**
    * A trapdoor, fence gate or wooden door the design wants open (shutters) must be open; placing leaves it shut, so it
    * is opened by hand afterwards. Never asks to shut one (players and mobs open doors while the bot works).
    */
   public static boolean openOk(BlockState current, BlockState target) {
      if (current.getBlock() != target.getBlock() || !target.hasProperty(BlockStateProperties.OPEN) || !target.getValue(BlockStateProperties.OPEN)) {
         return true;
      }

      Block b = target.getBlock();
      if (b == Blocks.IRON_TRAPDOOR || b == Blocks.IRON_DOOR) {
         return true;
      }

      return current.getValue(BlockStateProperties.OPEN);
   }

   private static boolean waterOk(BlockState current, BlockState target) {
      if (!target.hasProperty(BlockStateProperties.WATERLOGGED) || !target.getValue(BlockStateProperties.WATERLOGGED)) {
         return true;
      }

      return current.hasProperty(BlockStateProperties.WATERLOGGED) && current.getValue(BlockStateProperties.WATERLOGGED);
   }

   /** Same block, and every property that placement controls (not in {@link #IGNORED_PROPS}) equal. */
   public static boolean matches(BlockState current, BlockState target) {
      if (target == null || current.getBlock() != target.getBlock()) {
         if (target != null && target.getBlock() == Blocks.DIRT) {
            Block b = current.getBlock();
            return b == Blocks.DIRT || b == Blocks.FARMLAND || b == Blocks.DIRT_PATH;
         }

         return false;
      }

      for (Property<?> p : target.getProperties()) {
         if (!IGNORED.contains(p.getName()) && !current.getValue(p).equals(target.getValue(p))) {
            return false;
         }
      }

      return true;
   }

   /** Cells to place in a layer (not air or skipped). */
   public int buildCells(int y) {
      int n = 0;
      int[] counts = this.layerCounts[y];
      for (int i = 0; i < counts.length; i++) {
         if (this.kinds[i] != Kind.SKIP && this.kinds[i] != Kind.AIR) {
            n += counts[i];
         }
      }

      return n;
   }

   /** Items (and water/lava placements under the keys "water"/"lava") for whole layers y0..y1. */
   public Map<String, Integer> layerNeeds(int y0, int y1) {
      Map<String, Integer> needs = new LinkedHashMap<>();
      for (int y = Math.max(0, y0); y <= Math.min(this.grid.height() - 1, y1); y++) {
         int[] counts = this.layerCounts[y];
         for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0 && this.kinds[i] != Kind.SKIP && this.kinds[i] != Kind.AIR) {
               addCost(needs, this.costs[i], counts[i]);
            }
         }
      }

      return needs;
   }

   static void addCost(Map<String, Integer> needs, BlockItems.Cost cost, int times) {
      for (Map.Entry<String, Integer> e : cost.items().entrySet()) {
         needs.merge(e.getKey(), e.getValue() * times, Integer::sum);
      }

      if (cost.water() > 0) {
         needs.merge("water", cost.water() * times, Integer::sum);
      }

      if (cost.lava() > 0) {
         needs.merge("lava", cost.lava() * times, Integer::sum);
      }
   }

   /** What finishing this cell still takes, given what is there (items and water/lava). */
   public void remainingCost(int id, BlockState current, Map<String, Integer> needs) {
      Kind kind = this.kinds[id];
      BlockItems.Cost cost = this.costs[id];
      switch (kind) {
         case SKIP, AIR -> {
         }
         case FLUID -> addCost(needs, cost, 1);
         case DOUBLE_SLAB -> {
            if (current.getBlock() == this.targets[id].getBlock()) {
               needs.merge(this.firstItem(id), 1, Integer::sum);
               if (cost.water() > 0 && !waterOk(current, this.targets[id])) {
                  needs.merge("water", 1, Integer::sum);
               }
            } else {
               addCost(needs, cost, 1);
            }
         }
         case COUNT -> {
            IntegerProperty p = countProperty(current);
            if (current.getBlock() == this.targets[id].getBlock() && p != null) {
               needs.merge(this.firstItem(id), Math.max(0, this.countTarget[id] - current.getValue(p)), Integer::sum);
               if (cost.water() > 0 && !waterOk(current, this.targets[id])) {
                  needs.merge("water", 1, Integer::sum);
               }
            } else {
               addCost(needs, cost, 1);
            }
         }
         default -> {
            if (matches(current, this.targets[id])) {
               if (cost.water() > 0 && !waterOk(current, this.targets[id])) {
                  needs.merge("water", 1, Integer::sum);
               }
            } else {
               addCost(needs, cost, 1);
            }
         }
      }
   }

   /** The (first) item a cell uses, as a namespaced id. */
   public String firstItem(int id) {
      Map<String, Integer> items = this.costs[id].items();
      return items.isEmpty() ? null : items.keySet().iterator().next();
   }

   public Item item(int id) {
      String first = this.firstItem(id);
      return first == null ? null : McStates.item(first);
   }

   /** Every item the design uses (for protecting them from being thrown away). */
   public Item[] allItems() {
      java.util.LinkedHashSet<Item> items = new java.util.LinkedHashSet<>();
      for (BlockItems.Cost c : this.costs) {
         for (String id : c.items().keySet()) {
            Item item = McStates.item(id);
            if (item != null) {
               items.add(item);
            }
         }
      }

      return items.toArray(Item[]::new);
   }
}
