package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;

/**
 * A round tower with a conical roof: a stepped plinth, a door at the front (the low-z side), slit windows on every floor,
 * a string course, a corbelled eave ring, plank floors joined by a ladder, lanterns inside, and a cone of stairs with a
 * finial on top.
 */
public final class TowerGen {
   public static final int MIN_RADIUS = 3;
   public static final int MAX_RADIUS = 16;
   public static final int MIN_HEIGHT = 8;
   public static final int MAX_HEIGHT = 64;

   private final BlockGrid g;
   private final Style style;
   private final Rng rng;
   private final int r;
   private final int h;
   private final int thick;
   private final int c;
   private final int roofH;
   private final Mat floor;
   private final double rOut;
   private final double rIn;
   private final boolean cone;
   /** A floor level that must be there (-1: none). */
   private final int floorAt;

   private TowerGen(int radius, int height, Style style, long seed, boolean cone) {
      this(radius, height, style, seed, cone, -1);
   }

   private TowerGen(int radius, int height, Style style, long seed, boolean cone, int floorAt) {
      this.cone = cone;
      this.floorAt = floorAt;
      this.r = radius;
      this.h = height;
      this.style = style;
      this.rng = new Rng(seed);
      this.thick = radius <= 4 ? 1 : 2;
      this.c = radius + 2;
      this.rOut = radius + 0.5;
      this.rIn = radius - this.thick + 0.5;
      this.roofH = cone ? roofHeight(radius) : 2;
      this.floor = style.name.equals("overgrown") ? Mat.planks("dark_oak") : Mat.planks("spruce");
      int size = 2 * this.c + 1;
      this.g = new BlockGrid(size, 1 + height + this.roofH + 2, size);
   }

   public static GenResult generate(int radius, int height, String styleName, long seed) {
      int r = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
      int h = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height));
      Style style = Style.of(styleName, seed);
      TowerGen t = new TowerGen(r, h, style, seed, true);
      t.build(true);
      Finish.apply(t.g, 1, style.filler);
      return new GenResult(t.g, 1, "tower-" + style.name + "-r" + r + "x" + h,
         "round tower, radius " + r + ", " + h + " high to the eaves, " + style.name + ", seed " + seed);
   }

   /**
    * The raw tower (no filler pass) for castles; {@code door}: a door at the front. Air outside the tower's rooms is
    * structure void, so stamping it into a castle only clears its own inside.
    */
   static BlockGrid raw(int radius, int height, Style style, long seed, boolean door, boolean cone) {
      return raw(radius, height, style, seed, door, cone, -1);
   }

   /** As above, with one of the floors at {@code floorAt} (a wall walkway's level), or -1 for the usual floors. */
   static BlockGrid raw(int radius, int height, Style style, long seed, boolean door, boolean cone, int floorAt) {
      TowerGen t = new TowerGen(Math.max(MIN_RADIUS, radius), Math.max(MIN_HEIGHT, height), style, seed, cone, floorAt);
      t.build(door);
      int air = t.g.idOf(BlockStateString.AIR);
      int empty = t.g.idOf(BlockStateString.VOID);
      for (int y = 0; y < t.g.height(); y++) {
         for (int z = 0; z < t.g.length(); z++) {
            for (int x = 0; x < t.g.width(); x++) {
               if (t.g.id(x, y, z) == air && t.dist(x, z) >= t.rIn) {
                  t.g.setId(x, y, z, empty);
               }
            }
         }
      }

      return t.g;
   }

   /** Grid size across (the tower's middle is at size / 2). */
   static int size(int radius) {
      return 2 * (Math.max(MIN_RADIUS, radius) + 2) + 1;
   }

   /** Height of the eaves above ground for a tower stamped into a castle (walls only, roof above). */
   static int roofHeight(int radius) {
      return (int)Math.round((Math.max(MIN_RADIUS, radius) + 1.5) * 1.7) + 1;
   }

   private double dist(int x, int z) {
      double dx = x - this.c;
      double dz = z - this.c;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private void put(int x, int vy, int z, String state) {
      this.g.set(x, vy + 1, z, state);
   }

   private String get(int x, int vy, int z) {
      return this.g.get(x, vy + 1, z);
   }

   /** Toward the middle, as a stair facing (the tall back toward the tower). */
   private String inward(int x, int z) {
      int dx = this.c - x;
      int dz = this.c - z;
      if (Math.abs(dx) > Math.abs(dz)) {
         return dx > 0 ? "east" : "west";
      }

      return dz > 0 ? "south" : "north";
   }

   private Mat face(int x, int vy, int z) {
      return this.style.face.pick(x, vy + 1, z, vy / (double)Math.max(1, this.h - 1));
   }

   private void build(boolean door) {
      int size = this.g.width();
      int course = this.h >= 12 ? this.h / 2 : -1;
      for (int x = 0; x < size; x++) {
         for (int z = 0; z < size; z++) {
            double d = this.dist(x, z);
            if (d < this.rOut + 1) {
               this.g.set(x, 0, z, d < this.rIn ? this.floor.block() : this.style.foundation);
            }

            // Plinth ring, sloping away.
            if (d >= this.rOut && d < this.rOut + 1) {
               this.put(x, 0, z, this.face(x, 0, z).stairs(this.inward(x, z), false));
            }

            if (d >= this.rIn && d < this.rOut) {
               for (int vy = 0; vy < this.h; vy++) {
                  this.put(x, vy, z, this.face(x, vy, z).block());
               }
            }

            // String course and the eave corbels: upside-down stairs ringing the tower.
            if (d >= this.rOut && d < this.rOut + 1) {
               if (course > 0) {
                  this.put(x, course, z, this.style.trim.pick(x, course + 1, z).stairs(this.inward(x, z), true));
               }

               this.put(x, this.h - 1, z, this.style.trim.pick(x, this.h, z).stairs(this.inward(x, z), true));
            }
         }
      }

      this.floors();
      this.windows();
      if (door) {
         this.door();
      }

      if (this.cone) {
         this.roof();
      } else {
         this.battlements();
      }

      if (this.style.overgrown) {
         this.overgrowth();
      }
   }

   /** Plank floors every five blocks with a lantern hanging under each, joined by a ladder on the back wall. */
   private void floors() {
      int size = this.g.width();
      int ladderZ = this.c + this.r - this.thick;
      int first = 4;
      if (this.floorAt > 0 && this.floorAt < this.h - 1) {
         first = this.floorAt;
         while (first - 5 >= 3) {
            first -= 5;
         }
      }

      for (int fy = first; fy <= this.h - 1; fy += 5) {
         boolean top = fy > this.h - 6;
         int level = top ? this.h - 1 : fy;
         for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
               if (this.dist(x, z) < this.rIn) {
                  this.put(x, level, z, this.floor.block());
               }
            }
         }

         this.put(this.c, level - 1, this.c, "minecraft:lantern[hanging=true]");
         if (top) {
            break;
         }
      }

      for (int vy = 0; vy < this.h; vy++) {
         this.put(this.c, vy, ladderZ, "minecraft:ladder[facing=north]");
      }
   }

   /** Slits on the front and sides of every floor (the back carries the ladder). */
   private void windows() {
      for (int base = 0; base < this.h - 4; base += 5) {
         int y0 = base + 1;
         int[][] dirs = {{0, -1}, {1, 0}, {-1, 0}};
         for (int[] d : dirs) {
            if (base == 0 && d[1] == -1) {
               continue;
            }

            for (int step = 0; step <= this.r + 1; step++) {
               int x = this.c + d[0] * step;
               int z = this.c + d[1] * step;
               double dist = this.dist(x, z);
               if (dist >= this.rIn && dist < this.rOut) {
                  for (int vy = y0; vy < y0 + 2 && vy < this.h - 2; vy++) {
                     this.put(x, vy, z, BlockStateString.AIR);
                  }
               }
            }
         }
      }
   }

   /** A door on the front with an upside-down stair arch over it. */
   private void door() {
      for (int step = 0; step <= this.r + 1; step++) {
         int z = this.c - step;
         double dist = this.dist(this.c, z);
         if (dist >= this.rIn && dist < this.rOut) {
            boolean outer = dist >= this.rOut - 1;
            if (outer) {
               this.put(this.c, 0, z, "minecraft:spruce_door[facing=south,half=lower]");
               this.put(this.c, 1, z, "minecraft:spruce_door[facing=south,half=upper]");
            } else {
               this.put(this.c, 0, z, BlockStateString.AIR);
               this.put(this.c, 1, z, BlockStateString.AIR);
            }
         }

         if (dist >= this.rOut && dist < this.rOut + 1) {
            // A step up to the door instead of the plinth stair.
            this.put(this.c, 0, z, this.style.trim.pick(this.c, 1, z).slab(false));
            this.put(this.c - 1, 2, z + 1, this.style.dressed.pick(this.c - 1, 3, z + 1).block());
            this.put(this.c + 1, 2, z + 1, this.style.dressed.pick(this.c + 1, 3, z + 1).block());
         }
      }

      // A lantern over the door.
      int front = this.c - this.r;
      this.put(this.c, 2, front - 1, "minecraft:lantern[hanging=true]");
      this.put(this.c, 3, front - 1, this.style.trim.pick(this.c, 4, front - 1).slab(false));
   }

   /** A cone of stairs on full blocks, hollow inside, with a finial. */
   private void roof() {
      int size = this.g.width();
      double base = this.r + 1.5;
      int y0 = this.h;
      for (int i = 0; i < this.roofH; i++) {
         double rad = base * (1 - i / (double)this.roofH);
         double next = base * (1 - (i + 1) / (double)this.roofH);
         for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
               double d = this.dist(x, z);
               if (d >= rad || d < rad - 2.2 && i < this.roofH - 2) {
                  continue;
               }

               Mat m = this.style.roof;
               if (d >= next) {
                  this.put(x, y0 + i, z, m.stairs(this.inward(x, z), false));
               } else {
                  this.put(x, y0 + i, z, m.block());
               }
            }
         }
      }

      int top = y0 + this.roofH;
      this.put(this.c, top - 1, this.c, this.style.roof.block());
      this.put(this.c, top, this.c, this.style.dressed.main().wall());
      this.put(this.c, top + 1, this.c, "minecraft:lantern[hanging=false]");
   }

   /** A flat top: a crenellated parapet on the corbel ring round the top floor. */
   private void battlements() {
      int size = this.g.width();
      double ring = this.rOut + 0.5;
      for (int x = 0; x < size; x++) {
         for (int z = 0; z < size; z++) {
            double d = this.dist(x, z);
            if (d < this.rOut || d >= this.rOut + 1) {
               continue;
            }

            this.put(x, this.h, z, this.face(x, this.h, z).block());
            double angle = Math.atan2(z - this.c, x - this.c) + Math.PI;
            int segment = (int)Math.floor(angle * ring / 1.5);
            if (segment % 2 == 0) {
               this.put(x, this.h + 1, z, this.face(x, this.h + 1, z).block());
            }
         }
      }
   }

   private void overgrowth() {
      Rng rr = this.rng.fork("growth");
      int size = this.g.width();
      for (int x = 0; x < size; x++) {
         for (int z = 0; z < size; z++) {
            double d = this.dist(x, z);
            if (d < this.rOut || d >= this.rOut + 1 || !rr.chance(0.3)) {
               continue;
            }

            // A vine hanging down the outside from under the eaves.
            String in = this.inward(x, z);
            int len = rr.range(3, Math.max(3, this.h - 3));
            for (int vy = this.h - 2, n = 0; vy > 1 && n < len; vy--, n++) {
               int wx = x + (in.equals("east") ? 1 : in.equals("west") ? -1 : 0);
               int wz = z + (in.equals("south") ? 1 : in.equals("north") ? -1 : 0);
               if (!Shapes.isFullOpaque(BlockStateString.parse(this.get(wx, vy, wz))) || !BlockStateString.parse(this.get(x, vy, z)).isAir()) {
                  break;
               }

               this.put(x, vy, z, "minecraft:vine[" + in + "=true]");
            }
         }
      }
   }
}
