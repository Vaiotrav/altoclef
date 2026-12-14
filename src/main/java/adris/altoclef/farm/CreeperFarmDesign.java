package adris.altoclef.farm;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

/**
 * Parametric creeper sky farm, as code (no schematic file).
 *
 * <p>Local coordinates: x 0..21, z 0..19; local y = worldY - (baseY - 30). "dy" below is worldY - baseY, where baseY
 * is the bottom floor's pad level (default Y=200).</p>
 *
 * <pre>
 *  Farm footprint 20x20 (x,z 0..19): outer ring (x/z = 0 or 19) is the 2-high wall, interior 18x18 (1..18):
 *    hole 2x2 at 9..10 / 9..10, four 2x8 water channels from the hole to the ring, four 8x8 pads in the corners.
 *  Tier i (i = 0..floors-1), F = 3i:
 *    dy F-1  channel floor (cobble) | pads of tier i-1 get top-half trapdoors here | ring
 *    dy F    pads (cobble), channel water (2 sources at the outer end), ring
 *    dy F+1  spawn space (air), ring
 *  dy 3n-1   trapdoors under the roof (top tier), ring;  dy 3n roof (20x20 cobble);  dy 3n+1 four torches on the roof.
 *  Shaft: 2x2 hole down to dy -26, 4x4 cobble tube from dy -25 to -1 (fall from dy 0 to the hoppers is 26 blocks).
 *  Collection room (x,z 6..13): floor dy -29, hoppers dy -27 over chests dy -28, glass ceiling dy -26, torches,
 *    a 2x2 infinite water basin in the floor (7..8, 7..8). Corridor east along z=11 to the access column.
 *  Access: pillar x=21,z=11 and ladder x=20,z=11 from the room (dy -29/-28) up to the AFK platform. With the access
 *    option the pillar and ladder also run down to the sea, entered through a hatch in the corridor floor
 *    ({@link FarmAccessPlan}); they are built outside the numbered stages (see {@link #accessStage()}): the column
 *    first, the hatch once the base stage has laid the corridor floor.
 *  AFK platform: 5x5 glass at dy 3n+30 (x,z 8..12) with a fence edge, glass walkway z=11 from x=13 to the ladder.
 * </pre>
 */
public final class CreeperFarmDesign {
   public static final int WIDTH_X = 22;
   public static final int LENGTH_Z = 20;
   public static final int BELOW = 30;
   public static final int AFK_ABOVE_ROOF = 30;

   public enum Cell {
      DONT_CARE,
      AIR,
      SOLID,
      /** Any full solid block (cobble when we place it; the bot's dirt pillar counts too). */
      ANY_SOLID,
      GLASS,
      TRAPDOOR_TOP,
      LADDER,
      FENCE,
      TORCH,
      CHEST,
      HOPPER,
      /** Water source placed with a bucket (channel ends, basin). */
      WATER_SOURCE,
      /** Flowing channel water: left alone by the builder. */
      WATER_FLOW
   }

   public final int floors;
   public final int baseY;
   public final int siteX;
   public final int siteZ;
   /** With the ladder from the sea up to the collection room ({@link FarmAccessPlan}). */
   public final boolean access;

   public CreeperFarmDesign(int siteX, int siteZ, int floors, int baseY) {
      this(siteX, siteZ, floors, baseY, false);
   }

   public CreeperFarmDesign(int siteX, int siteZ, int floors, int baseY, boolean access) {
      this.siteX = siteX;
      this.siteZ = siteZ;
      this.floors = Math.max(1, floors);
      this.baseY = baseY;
      this.access = access && FarmAccessPlan.possible(baseY);
   }

   // ---------------------------------------------------------------- geometry

   /** World position of local (0,0,0). Hole cells 9..10 sit at siteX-1..siteX. */
   public BlockPos origin() {
      return new BlockPos(this.siteX - 10, this.baseY - BELOW, this.siteZ - 10);
   }

   public int heightY() {
      return BELOW + this.platformDy() + 3;
   }

   public int roofDy() {
      return 3 * this.floors;
   }

   public int platformDy() {
      return this.roofDy() + AFK_ABOVE_ROOF;
   }

   public BlockPos toWorld(int x, int y, int z) {
      return this.origin().offset(x, y, z);
   }

   public BlockPos worldAtDy(int x, int dy, int z) {
      return this.origin().offset(x, dy + BELOW, z);
   }

   public Vec3i size() {
      return new Vec3i(WIDTH_X, this.heightY(), LENGTH_Z);
   }

   /** Where the bot stands on top of the access pillar when it is built up to {@code topDy}. */
   public BlockPos pillarColumn(int dy) {
      return this.worldAtDy(21, dy, 11);
   }

   public BlockPos afkSpot() {
      return this.worldAtDy(10, this.platformDy() + 1, 10);
   }

   /** Where to stand in the collection room: beside the chests. */
   public BlockPos roomSpot() {
      return this.worldAtDy(11, -28, 11);
   }

   /** The chests under the hoppers (two double chests). */
   public List<BlockPos> chests() {
      List<BlockPos> out = new ArrayList<>();
      for (int x = 9; x <= 10; x++) {
         for (int z = 9; z <= 10; z++) {
            out.add(this.worldAtDy(x, -28, z));
         }
      }

      return out;
   }

   // ---------------------------------------------------------------- access ladder from the sea

   /** One block of the access column. */
   public record AccessCell(BlockPos pos, Cell cell, int dy) {
   }

   /** The access column from the sea up, level by level, the pillar before the step or ladder; empty without access. */
   public List<AccessCell> accessCells() {
      List<AccessCell> out = new ArrayList<>();
      if (!this.access) {
         return out;
      }

      for (int dy = FarmAccessPlan.bottomDy(this.baseY); dy <= FarmAccessPlan.TOP_DY; dy++) {
         for (int x : new int[]{FarmAccessPlan.PILLAR_X, FarmAccessPlan.LADDER_X}) {
            Cell cell = switch (FarmAccessPlan.kindAt(x, dy, FarmAccessPlan.Z, this.baseY)) {
               case PILLAR -> Cell.ANY_SOLID;
               case STEP -> Cell.ANY_SOLID;
               case LADDER -> Cell.LADDER;
               case NONE -> null;
            };
            if (cell != null) {
               out.add(new AccessCell(this.worldAtDy(x, dy, FarmAccessPlan.Z), cell, dy));
            }
         }
      }

      return out;
   }

   /** The corridor floor over the access ladder, opened into a ladder once the farm is built. */
   public BlockPos hatch() {
      return this.worldAtDy(FarmAccessPlan.LADDER_X, FarmAccessPlan.HATCH_DY, FarmAccessPlan.Z);
   }

   /** Whether a world position is in the farm's box or its access column (kept from Baritone's picks and scaffold on trips). */
   public boolean contains(BlockPos world) {
      BlockPos o = this.origin();
      int x = world.getX() - o.getX();
      int y = world.getY() - o.getY();
      int z = world.getZ() - o.getZ();
      if (x >= 0 && x < WIDTH_X && z >= 0 && z < LENGTH_Z && y >= 0 && y < this.heightY()) {
         return true;
      }

      return this.access && FarmAccessPlan.kindAt(x, y - BELOW, z, this.baseY) != FarmAccessPlan.Kind.NONE;
   }

   /** In the water two blocks west of the ladder, where the climb starts. */
   public BlockPos accessFoot() {
      return this.worldAtDy(FarmAccessPlan.LADDER_X - 2, FarmAccessPlan.bottomDy(this.baseY), FarmAccessPlan.Z);
   }

   /** Building the access column: not one of {@link #stages()} (their numbers stay as saved), done before or after them. */
   public Stage accessStage() {
      return new Stage("access", "access ladder from the sea", StageKind.ACCESS, FarmAccessPlan.bottomDy(this.baseY), FarmAccessPlan.TOP_DY, false);
   }

   /** Opening the corridor floor over the access ladder, once the farm is built. */
   public Stage hatchStage() {
      return new Stage("hatch", "hatch from the access ladder into the room", StageKind.HATCH, FarmAccessPlan.HATCH_DY, FarmAccessPlan.HATCH_DY, false);
   }

   private static boolean in(int v, int lo, int hi) {
      return v >= lo && v <= hi;
   }

   public static boolean isHole(int x, int z) {
      return in(x, 9, 10) && in(z, 9, 10);
   }

   public static boolean isChannel(int x, int z) {
      boolean ns = in(x, 9, 10) && (in(z, 1, 8) || in(z, 11, 18));
      boolean ew = in(z, 9, 10) && (in(x, 1, 8) || in(x, 11, 18));
      return ns || ew;
   }

   public static boolean isChannelSource(int x, int z) {
      return isChannel(x, z) && (z == 1 || z == 18 || x == 1 || x == 18);
   }

   public static boolean isRing(int x, int z) {
      return in(x, 0, 19) && in(z, 0, 19) && (x == 0 || x == 19 || z == 0 || z == 19);
   }

   public static boolean isPad(int x, int z) {
      return in(x, 1, 18) && in(z, 1, 18) && !isHole(x, z) && !isChannel(x, z);
   }

   private static boolean isShaftRing(int x, int z) {
      return in(x, 8, 11) && in(z, 8, 11) && !isHole(x, z);
   }

   private static boolean isBasin(int x, int z) {
      return in(x, 7, 8) && in(z, 7, 8);
   }

   /** Basin cells that get a bucket; the other two become sources by themselves. */
   public static boolean isBasinSource(int x, int z) {
      return x == 7 && z == 7 || x == 8 && z == 8;
   }

   /** Local (x, y, z) -> what belongs there. */
   public Cell cell(int x, int y, int z) {
      if (x < 0 || x >= WIDTH_X || z < 0 || z >= LENGTH_Z || y < 0 || y >= this.heightY()) {
         return Cell.DONT_CARE;
      }

      int dy = y - BELOW;
      int roof = this.roofDy();
      int platform = this.platformDy();
      // Access column: pillar + ladder from the room to the platform.
      if (x == 21 && z == 11) {
         if (in(dy, -29, platform)) {
            return Cell.ANY_SOLID;
         }

         return dy == platform + 1 ? Cell.TORCH : Cell.DONT_CARE;
      }

      if (x == 20 && z == 11) {
         if (dy == -29) {
            return Cell.SOLID;
         }

         return in(dy, -28, platform) ? Cell.LADDER : Cell.DONT_CARE;
      }

      // AFK platform + walkway.
      if (dy == platform) {
         if (in(x, 8, 12) && in(z, 8, 12) || in(x, 13, 19) && z == 11) {
            return Cell.GLASS;
         }

         return Cell.DONT_CARE;
      }

      if (dy == platform + 1) {
         if (in(x, 8, 12) && in(z, 8, 12)) {
            boolean edge = x == 8 || x == 12 || z == 8 || z == 12;
            if (edge && !(x == 12 && z == 11)) {
               return Cell.FENCE;
            }

            return Cell.AIR;
         }

         if (in(x, 13, 19) && z == 11) {
            return Cell.AIR;
         }

         return Cell.DONT_CARE;
      }

      // Collection room, corridor, basin.
      if (in(dy, -30, -26)) {
         return this.roomCell(x, dy, z);
      }

      // Shaft.
      if (in(dy, -25, -2)) {
         if (isHole(x, z)) {
            return Cell.AIR;
         }

         return isShaftRing(x, z) ? Cell.SOLID : Cell.DONT_CARE;
      }

      // Tiers, roof.
      if (in(dy, -1, roof + 1) && in(x, 0, 19) && in(z, 0, 19)) {
         return this.tierCell(x, dy, z);
      }

      return Cell.DONT_CARE;
   }

   private Cell roomCell(int x, int dy, int z) {
      boolean room = in(x, 6, 13) && in(z, 6, 13);
      boolean corridor = in(x, 14, 20) && in(z, 10, 12);
      if (dy == -30) {
         return room && isBasin(x, z) ? Cell.SOLID : Cell.DONT_CARE;
      }

      if (dy == -29) {
         if (room) {
            return isBasin(x, z) ? (isBasinSource(x, z) ? Cell.WATER_SOURCE : Cell.WATER_FLOW) : Cell.SOLID;
         }

         return corridor && z == 11 ? Cell.SOLID : Cell.DONT_CARE;
      }

      if (dy == -28 || dy == -27) {
         if (room) {
            boolean ring = x == 6 || x == 13 || z == 6 || z == 13;
            if (ring) {
               return x == 13 && z == 11 ? Cell.AIR : Cell.SOLID;
            }

            if (isHole(x, z)) {
               return dy == -28 ? Cell.CHEST : Cell.HOPPER;
            }

            if (dy == -28 && (x == 7 && z == 12 || x == 12 && z == 7 || x == 12 && z == 12 || x == 7 && z == 10)) {
               return Cell.TORCH;
            }

            return Cell.AIR;
         }

         if (corridor) {
            if (z != 11) {
               return Cell.SOLID;
            }

            return dy == -28 && x == 17 ? Cell.TORCH : Cell.AIR;
         }

         return Cell.DONT_CARE;
      }

      // dy == -26: glass ceiling with the drop hole open.
      if (room) {
         return isHole(x, z) ? Cell.AIR : Cell.GLASS;
      }

      return corridor ? Cell.GLASS : Cell.DONT_CARE;
   }

   private Cell tierCell(int x, int dy, int z) {
      int roof = this.roofDy();
      if (dy == roof) {
         return Cell.SOLID;
      }

      if (dy == roof + 1) {
         boolean torch = (x == 4 || x == 15) && (z == 4 || z == 15);
         return torch ? Cell.TORCH : Cell.DONT_CARE;
      }

      boolean ring = isRing(x, z);
      boolean hole = isHole(x, z);
      boolean channel = isChannel(x, z);
      boolean pad = isPad(x, z);
      int k = Math.floorDiv(dy + 1, 3);
      int r = dy - 3 * k;
      if (hole) {
         return Cell.AIR;
      }

      if (r == -1) {
         if (k == 0) {
            // Under the bottom floor: channel floors and the shaft tube's corners.
            if (channel || isShaftRing(x, z)) {
               return Cell.SOLID;
            }

            return Cell.DONT_CARE;
         }

         if (ring) {
            return Cell.SOLID;
         }

         if (pad) {
            return Cell.TRAPDOOR_TOP;
         }

         // Channel floor of tier k, or (above the top tier) open space over the top channels.
         return k < this.floors ? Cell.SOLID : Cell.AIR;
      }

      if (ring) {
         return Cell.SOLID;
      }

      if (r == 0) {
         if (pad) {
            return Cell.SOLID;
         }

         return isChannelSource(x, z) ? Cell.WATER_SOURCE : Cell.WATER_FLOW;
      }

      // r == 1: spawn space over pads, air over water.
      return Cell.AIR;
   }

   // ---------------------------------------------------------------- stages

   /** Build/water stages in order. */
   public java.util.List<Stage> stages() {
      java.util.List<Stage> list = new java.util.ArrayList<>();
      list.add(new Stage("base", "collection room, shaft and ladder", StageKind.BUILD, -30, -2, false));
      list.add(new Stage("hoppers", "hoppers over the chests", StageKind.BUILD, -27, -27, true));
      list.add(new Stage("basin", "water basin in the room", StageKind.WATER, -29, -29, false));

      for (int i = 0; i < this.floors; i++) {
         list.add(new Stage("tier" + i, "floor " + (i + 1) + "/" + this.floors, StageKind.BUILD, 3 * i - 1, 3 * i + 1, false));
         list.add(new Stage("water" + i, "water channels, floor " + (i + 1), StageKind.WATER, 3 * i, 3 * i, false));
      }

      list.add(new Stage("top", "trapdoors, roof, ladder and AFK platform", StageKind.BUILD, this.roofDy() - 1, this.platformDy() + 1, false));
      list.add(new Stage("cleanup", "remove scaffold blocks", StageKind.CLEANUP, 0, 0, false));
      return list;
   }

   public enum StageKind {
      BUILD,
      WATER,
      CLEANUP,
      /** The access column, built by climbing it ({@link AccessLadderTask}). */
      ACCESS,
      /** The hatch: one ladder in place of the corridor floor block. */
      HATCH
   }

   /** One step of the build: a y-slice (dy, inclusive) of the design. Hopper stage is only the hoppers, with strict facing. */
   public record Stage(String id, String label, StageKind kind, int dyMin, int dyMax, boolean hoppersOnly) {
      public boolean includes(Cell cell, int dy) {
         if (dy < this.dyMin || dy > this.dyMax) {
            return false;
         }

         if (this.kind == StageKind.WATER) {
            return cell == Cell.WATER_SOURCE;
         }

         if (this.kind == StageKind.ACCESS || this.kind == StageKind.HATCH) {
            // Their blocks are listed by accessCells() and hatch(), not found in the grid.
            return false;
         }

         if (cell == Cell.DONT_CARE || cell == Cell.WATER_SOURCE || cell == Cell.WATER_FLOW) {
            return false;
         }

         return this.hoppersOnly == (cell == Cell.HOPPER);
      }
   }

   // ---------------------------------------------------------------- bill of materials

   /** Cell counts over the whole design. */
   public Map<Cell, Integer> countCells() {
      Map<Cell, Integer> counts = new EnumMap<>(Cell.class);
      for (int x = 0; x < WIDTH_X; x++) {
         for (int y = 0; y < this.heightY(); y++) {
            for (int z = 0; z < LENGTH_Z; z++) {
               counts.merge(this.cell(x, y, z), 1, Integer::sum);
            }
         }
      }

      return counts;
   }

   /** Scaffold estimate: a dirt pillar from the sea to the room if flying isn't used, plus working scaffold. */
   public int scaffoldEstimate() {
      int pillar = Math.max(0, this.baseY - BELOW - 63) + 8;
      return roundUp(pillar + 64, 64);
   }

   private static int roundUp(int v, int step) {
      return (v + step - 1) / step * step;
   }

   /** Catalogue name -> count for everything the build needs, scaffold and buckets included. */
   public Map<String, Integer> billOfMaterials() {
      Map<Cell, Integer> c = this.countCells();
      Map<String, Integer> bom = new LinkedHashMap<>();
      bom.put("cobblestone", c.getOrDefault(Cell.SOLID, 0) + c.getOrDefault(Cell.ANY_SOLID, 0));
      bom.put("glass", c.getOrDefault(Cell.GLASS, 0));
      bom.put("trapdoor", c.getOrDefault(Cell.TRAPDOOR_TOP, 0));
      bom.put("ladder", c.getOrDefault(Cell.LADDER, 0));
      bom.put("fence", c.getOrDefault(Cell.FENCE, 0));
      bom.put("torch", c.getOrDefault(Cell.TORCH, 0));
      bom.put("chest", c.getOrDefault(Cell.CHEST, 0));
      bom.put("hopper", c.getOrDefault(Cell.HOPPER, 0));
      bom.put("bucket", 8);
      bom.put("dirt", this.scaffoldEstimate());
      if (this.access) {
         bom.merge("cobblestone", FarmAccessPlan.cobblestone(this.baseY), Integer::sum);
         bom.merge("ladder", FarmAccessPlan.ladders(this.baseY), Integer::sum);
      }

      return bom;
   }

   public int waterSourceCount() {
      return this.countCells().getOrDefault(Cell.WATER_SOURCE, 0);
   }
}
