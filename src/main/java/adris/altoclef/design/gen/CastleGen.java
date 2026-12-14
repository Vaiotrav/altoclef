package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import adris.altoclef.design.Transform;
import java.util.Locale;

/**
 * A square castle: curtain walls (see {@link WallGen}) facing outwards between four round corner towers (see
 * {@link TowerGen}) entered from the wall walks, a gate in the front wall flanked by two smaller towers, and a keep at
 * the back: four tall walls with walkways round a flat roof, corner turrets, floors inside and a door. A paved path runs
 * from the gate to the keep. The front (gate side) is the low-z side.
 */
public final class CastleGen {
   public static final int MIN_SIZE = 28;
   public static final int MAX_SIZE = 96;
   public static final int DEFAULT_SIZE = 40;

   private final BlockGrid g;
   private final Style style;
   private final Rng rng;
   private final int size;
   private final int wallH;
   private final int towerR;
   private final int towerH;

   private CastleGen(int size, Style style, long seed) {
      this.size = size;
      this.style = style;
      this.rng = new Rng(seed);
      this.wallH = size <= 32 ? 10 : size <= 48 ? 12 : 14;
      this.towerR = size <= 32 ? 4 : size <= 56 ? 5 : 6;
      this.towerH = this.wallH + 6;
      int keepH = this.wallH + 8;
      int height = 1 + Math.max(this.towerH + TowerGen.roofHeight(this.towerR) + 3, keepH + 2 + 3);
      this.g = new BlockGrid(size, height, size);
   }

   /** A size from a word or number: small 32, medium 40, large 56; null if neither. */
   public static Integer resolveSize(String word) {
      if (word == null) {
         return null;
      }

      return switch (word.toLowerCase(Locale.ROOT)) {
         case "small", "s" -> 32;
         case "medium", "m", "normal" -> DEFAULT_SIZE;
         case "large", "l", "big" -> 56;
         default -> {
            try {
               yield Integer.parseInt(word);
            } catch (NumberFormatException e) {
               yield null;
            }
         }
      };
   }

   public static GenResult generate(int size, String styleName, long seed) {
      int s = Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
      Style style = Style.of(styleName, seed);
      CastleGen c = new CastleGen(s, style, seed);
      c.build();
      Finish.supportLadders(c.g, style.dressed.main().block());
      Finish.apply(c.g, 1, style.filler);
      return new GenResult(c.g, 1, "castle-" + style.name + "-" + s, "castle " + s + " x " + s + ", " + style.name + ", seed " + seed);
   }

   /** Copy src into the castle at (ox, 0, oz): structure void is skipped, air only if {@code air}. */
   private void stamp(BlockGrid src, int ox, int oz, boolean air) {
      int[] map = new int[src.palette().size()];
      for (int i = 0; i < map.length; i++) {
         BlockStateString s = BlockStateString.parse(src.palette().get(i));
         map[i] = s.isVoid() || s.isAir() && !air ? -1 : this.g.idOf(src.palette().get(i));
      }

      for (int y = 0; y < src.height() && y < this.g.height(); y++) {
         for (int z = 0; z < src.length(); z++) {
            for (int x = 0; x < src.width(); x++) {
               int id = map[src.id(x, y, z)];
               if (id >= 0 && this.g.inside(ox + x, y, oz + z)) {
                  this.g.setId(ox + x, y, oz + z, id);
               }
            }
         }
      }
   }

   /**
    * A wall from (ax, az) to (bx, bz) (along one axis), its core centred on that line and its front facing
    * {@code outward}; solids only, so it can't cut into towers.
    */
   private void wall(int ax, int az, int bx, int bz, int height, String outward, long seed, boolean ladder) {
      int length = Math.abs(bx - ax) + Math.abs(bz - az) + 1;
      BlockGrid w = WallGen.raw(length, height, this.style, seed, true, ladder);
      int turns = switch (outward) {
         case "east" -> 1;
         case "south" -> 2;
         case "west" -> 3;
         default -> 0;
      };
      Transform t = new Transform(turns, false, false);
      BlockGrid turned = w.transformed(t);
      int depth = w.length() - 3;
      int coreMid = 2 + (depth - 1) / 2;
      int[] start = t.apply(0, coreMid, w.width(), w.length());
      this.stamp(turned, ax - start[0], az - start[1], false);
   }

   /** A tower centred at (cx, cz); its door (if any) facing {@code doorFacing}; a cone roof or a flat battlemented top. */
   private void tower(int cx, int cz, int radius, int height, String doorFacing, long seed, boolean cone) {
      this.tower(cx, cz, radius, height, doorFacing, doorFacing != null, seed, cone, -1);
   }

   /** {@code front}: the side the door would be on (the ladder is on the opposite side); {@code door}: make the door. */
   private void tower(int cx, int cz, int radius, int height, String front, boolean door, long seed, boolean cone, int floorAt) {
      String doorFacing = front;
      BlockGrid t = TowerGen.raw(radius, height, this.style, seed, door, cone, floorAt);
      int turns = doorFacing == null ? 0 : switch (doorFacing) {
         case "east" -> 1;
         case "south" -> 2;
         case "west" -> 3;
         default -> 0;
      };
      BlockGrid turned = t.transformed(new Transform(turns, false, false));
      int half = turned.width() / 2;
      this.stamp(turned, cx - half, cz - half, true);
   }

   private void build() {
      int s = this.size;
      int c = this.towerR + 2;
      int far = s - 1 - c;
      long seed = this.rng.nextLong();
      // Corner towers first, entered from the wall walkways (the walls cover their feet); then the walls between them.
      int walk = this.wallH - 4;
      // Each tower's ladder is on its outer side, away from the doorways.
      this.tower(c, c, this.towerR, this.towerH, "south", false, seed + 1, true, walk);
      this.tower(far, c, this.towerR, this.towerH, "south", false, seed + 2, true, walk);
      this.tower(c, far, this.towerR, this.towerH, "north", false, seed + 3, true, walk);
      this.tower(far, far, this.towerR, this.towerH, "north", false, seed + 4, true, walk);
      this.doorway(c, c, 1, 0, walk);
      this.doorway(c, c, 0, 1, walk);
      this.doorway(far, c, -1, 0, walk);
      this.doorway(far, c, 0, 1, walk);
      this.doorway(c, far, 1, 0, walk);
      this.doorway(c, far, 0, -1, walk);
      this.doorway(far, far, -1, 0, walk);
      this.doorway(far, far, 0, -1, walk);
      int in = this.towerR - 1;
      this.wall(c + in, c, far - in, c, this.wallH, "north", seed + 5, true);
      this.wall(far, c + in, far, far - in, this.wallH, "east", seed + 6, true);
      this.wall(far - in, far, c + in, far, this.wallH, "south", seed + 7, true);
      this.wall(c, far - in, c, c + in, this.wallH, "west", seed + 8, true);
      this.keep(c, far);
      this.gate(c);
   }

   /** A doorway 2 high through a corner tower's wall, from its middle toward (dx, dz), where a wall walkway meets it. */
   private void doorway(int cx, int cz, int dx, int dz, int walk) {
      int thick = this.towerR <= 4 ? 1 : 2;
      double rIn = this.towerR - thick + 0.5;
      double rOut = this.towerR + 0.5;
      for (int step = 1; step <= this.towerR + 1; step++) {
         int x = cx + dx * step;
         int z = cz + dz * step;
         double d = Math.sqrt((double)(x - cx) * (x - cx) + (double)(z - cz) * (z - cz));
         if (d >= rIn && d < rOut) {
            this.g.set(x, walk + 2, z, BlockStateString.AIR);
            this.g.set(x, walk + 3, z, BlockStateString.AIR);
         }
      }
   }

   /** The gate in the middle of the front wall: an arched passage flanked by two small towers. */
   private void gate(int wallZ) {
      int mid = this.size / 2;
      int depth = this.wallH < 9 ? 3 : this.wallH < 18 ? 4 : 5;
      int front = wallZ - (depth - 1) / 2 - 2;
      int back = front + depth + 2;
      int gateR = 3;
      this.tower(mid - 4, front + 1, gateR, this.wallH + 3, null, this.rng.nextLong(), false);
      this.tower(mid + 4, front + 1, gateR, this.wallH + 3, null, this.rng.nextLong(), false);
      for (int z = front - 3; z <= back; z++) {
         for (int x = mid - 1; x <= mid + 1; x++) {
            for (int y = 1; y <= 4; y++) {
               this.g.set(x, y, z, BlockStateString.AIR);
            }

            this.g.set(x, 0, z, this.style.floor.pick(x, 0, z).block());
         }

         // An arch: upside-down stairs in the top corners of the passage.
         this.g.set(mid - 1, 4, z, this.style.trim.pick(mid - 1, 4, z).stairs("west", true));
         this.g.set(mid + 1, 4, z, this.style.trim.pick(mid + 1, 4, z).stairs("east", true));
      }

      this.g.set(mid, 4, front - 1, "minecraft:iron_bars");
      for (int x : new int[]{mid - 2, mid + 2}) {
         this.g.set(x, 4, front - 4, "minecraft:lantern[hanging=true]");
         this.g.set(x, 5, front - 4, this.style.dressed.pick(x, 5, front - 4).block());
      }
   }

   /** The keep: four tall walls round a hollow, floored inside, with corner turrets and a door facing the gate. */
   private void keep(int c, int far) {
      int mid = this.size / 2;
      int side = Math.max(11, (this.size - 2 * c) * 2 / 5);
      side += side % 2 == 0 ? 1 : 0;
      int x0 = mid - side / 2;
      int x1 = mid + side / 2;
      int z1 = far - this.towerR - 3;
      int z0 = z1 - side + 1;
      int h = this.wallH + 8;
      int tr = 3;
      this.tower(x0, z0, tr, h + 2, null, this.rng.nextLong(), false);
      this.tower(x1, z0, tr, h + 2, null, this.rng.nextLong(), false);
      this.tower(x0, z1, tr, h + 2, null, this.rng.nextLong(), false);
      this.tower(x1, z1, tr, h + 2, null, this.rng.nextLong(), false);
      long seed = this.rng.nextLong();
      this.wall(x0, z0, x1, z0, h, "north", seed, false);
      this.wall(x1, z0, x1, z1, h, "east", seed + 1, false);
      this.wall(x1, z1, x0, z1, h, "south", seed + 2, false);
      this.wall(x0, z1, x0, z0, h, "west", seed + 3, false);
      int depth = h < 9 ? 3 : h < 18 ? 4 : 5;
      int half = (depth - 1) / 2;
      int walk = h - 4;
      // Floors every five blocks inside, the roof deck at walkway level, a ladder on the back wall.
      int ix0 = x0 + depth - half;
      int ix1 = x1 - depth + half;
      int iz0 = z0 + depth - half;
      int iz1 = z1 - depth + half;
      Mat planks = this.style.overgrown ? Mat.planks("dark_oak") : Mat.planks("spruce");
      for (int vy = 4; vy <= walk; vy += 5) {
         int level = vy > walk - 3 ? walk : vy;
         for (int x = ix0; x <= ix1; x++) {
            for (int z = iz0; z <= iz1; z++) {
               this.g.set(x, level + 1, z, level == walk ? this.style.floor.pick(x, level + 1, z).block() : planks.block());
            }
         }

         if (level != walk) {
            this.g.set(mid, level, (iz0 + iz1) / 2, "minecraft:lantern[hanging=true]");
         }

         if (level == walk) {
            break;
         }
      }

      for (int x = ix0; x <= ix1; x++) {
         for (int z = iz0; z <= iz1; z++) {
            this.g.set(x, 0, z, planks.block());
            for (int y = 1; y < 4; y++) {
               if (BlockStateString.parse(this.g.get(x, y, z)).path().endsWith("_stairs")) {
                  this.g.set(x, y, z, BlockStateString.AIR);
               }
            }
         }
      }

      for (int y = 1; y <= walk + 1; y++) {
         this.g.set(ix0, y, iz1, "minecraft:ladder[facing=north]");
      }

      // The door: two wide, three high, with a lantern over it.
      int front = z0 - half - 2;
      for (int z = front; z <= iz0; z++) {
         for (int x = mid - 1; x <= mid; x++) {
            for (int y = 1; y <= 3; y++) {
               this.g.set(x, y, z, BlockStateString.AIR);
            }
         }
      }

      String door = "minecraft:spruce_door[facing=south,half=";
      this.g.set(mid - 1, 1, z0 - half, door + "lower,hinge=left]");
      this.g.set(mid - 1, 2, z0 - half, door + "upper,hinge=left]");
      this.g.set(mid, 1, z0 - half, door + "lower,hinge=right]");
      this.g.set(mid, 2, z0 - half, door + "upper,hinge=right]");
      this.g.set(mid - 1, 3, front, this.style.trim.pick(mid - 1, 3, front).stairs("west", true));
      this.g.set(mid, 3, front, this.style.trim.pick(mid, 3, front).stairs("east", true));
      // The path from the gate to the door.
      for (int z = c; z < front; z++) {
         for (int x = mid - 1; x <= mid + 1; x++) {
            this.g.set(x, 0, z, this.style.floor.pick(x, 0, z).block());
         }
      }
   }
}
