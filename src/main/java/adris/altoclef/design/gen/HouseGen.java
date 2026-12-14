package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A half-timbered town house: a stone ground floor, timber-framed upper floors jettied out front and back over carved
 * brackets, white infill between the posts, shuttered windows, a steep gabled roof of stairs with a cornice of
 * upside-down stairs under the eaves, a brick chimney with a smoking campfire, and furnished rooms joined by a ladder.
 * The front (door side) is the low-z side; the ridge runs along x.
 */
public final class HouseGen {
   public static final String[] STYLES = {"oak", "spruce", "dark_oak", "birch"};
   public static final int MIN_WIDTH = 5;
   public static final int MAX_WIDTH = 31;
   public static final int MIN_DEPTH = 5;
   public static final int MAX_DEPTH = 25;
   public static final int MAX_FLOORS = 4;

   private final BlockGrid g;
   private final Rng rng;
   private final int w;
   private final int d;
   private final int floors;
   private final String wood;
   private final Mat roof;
   private final String infill = "minecraft:calcite";
   private final Palette groundStone;
   private final Palette quoins;
   /** Roof rows run z = 0 .. span-1. */
   private final int span;
   private final int doorX;
   private final int ladderZ;

   private HouseGen(int width, int depth, int floors, String wood, long seed) {
      this.w = width;
      this.d = depth;
      this.floors = floors;
      this.wood = wood;
      this.rng = new Rng(seed);
      this.roof = Mat.planks(switch (wood) {
         case "oak" -> "spruce";
         case "birch", "dark_oak" -> "dark_oak";
         default -> "dark_oak";
      });
      long s = Rng.mix(seed ^ 0x40E5EL);
      this.groundStone = new Palette(s, 3.5, 1.6, Mat.COBBLESTONE, 34, Mat.STONE_BRICKS, 22, Mat.ANDESITE, 16, Mat.MOSSY_COBBLESTONE, 12, Mat.STONE, 8,
         Mat.CRACKED_STONE_BRICKS, 8);
      this.quoins = new Palette(s + 1, 3, 1.0, Mat.STONE_BRICKS, 80, Mat.CRACKED_STONE_BRICKS, 20);
      this.span = depth + 4;
      this.doorX = (width + 1) / 2 + (width % 2 == 0 ? this.rng.nextInt(2) : 0);
      this.ladderZ = depth;
      this.g = new BlockGrid(width + 2, 1 + 4 * floors + (this.span + 1) / 2 + 3, this.span);
   }

   public static String resolveStyle(String word) {
      if (word == null) {
         return null;
      }

      String s = word.toLowerCase(Locale.ROOT).replace("-", "_");
      return switch (s) {
         case "oak" -> "oak";
         case "spruce", "pine" -> "spruce";
         case "dark_oak", "darkoak", "dark" -> "dark_oak";
         case "birch", "white" -> "birch";
         default -> null;
      };
   }

   public static GenResult generate(int width, int depth, int floors, String style, long seed) {
      int w = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, width));
      int d = Math.max(MIN_DEPTH, Math.min(MAX_DEPTH, depth));
      int f = Math.max(1, Math.min(MAX_FLOORS, floors));
      String wood = resolveStyle(style) == null ? "oak" : resolveStyle(style);
      HouseGen h = new HouseGen(w, d, f, wood, seed);
      h.build();
      Finish.apply(h.g, 1, "minecraft:cobblestone");
      return new GenResult(h.g, 1, "house-" + wood + "-" + w + "x" + d,
         "house " + w + " wide, " + d + " deep, " + f + (f == 1 ? " floor" : " floors") + ", " + wood + ", seed " + seed);
   }

   private String log(String axis) {
      return "minecraft:" + this.wood + "_log[axis=" + axis + "]";
   }

   private String planks() {
      return "minecraft:" + this.wood + "_planks";
   }

   private void set(int x, int y, int z, String state) {
      this.g.set(x, y, z, state);
   }

   private boolean empty(int x, int y, int z) {
      return this.g.inside(x, y, z) && BlockStateString.parse(this.g.get(x, y, z)).isAir();
   }

   /** Furniture goes only into empty cells, never in the doorway or on the ladder. */
   private void furnish(int x, int y, int z, String state) {
      if (this.empty(x, y, z) && !(x == this.doorX && z <= 3) && !(x == 2 && z == this.ladderZ)) {
         this.set(x, y, z, state);
      }
   }

   /** Height of the roof row over z. */
   private int roofY(int z) {
      return 4 * this.floors + Math.min(z, this.span - 1 - z);
   }

   private void build() {
      this.foundation();
      this.groundFloor();
      for (int s = 1; s < this.floors; s++) {
         this.upperFloor(s);
      }

      this.attic();
      this.roof();
      this.chimney();
      this.ladder();
      this.furniture();
   }

   private void foundation() {
      for (int x = 1; x <= this.w; x++) {
         for (int z = 2; z <= this.d + 1; z++) {
            boolean wall = x == 1 || x == this.w || z == 2 || z == this.d + 1;
            this.set(x, 0, z, wall ? "minecraft:cobblestone" : this.planks());
         }
      }
   }

   /** Stone walls with dressed corners, a door, shuttered windows, then the jetty beams and brackets above. */
   private void groundFloor() {
      int z0 = 2;
      int z1 = this.d + 1;
      for (int y = 1; y <= 3; y++) {
         for (int x = 1; x <= this.w; x++) {
            for (int z = z0; z <= z1; z++) {
               boolean edgeX = x == 1 || x == this.w;
               boolean edgeZ = z == z0 || z == z1;
               if (!edgeX && !edgeZ) {
                  continue;
               }

               boolean corner = edgeX && edgeZ;
               Mat m = corner && (y + (x + z) / 2) % 2 == 1 ? this.quoins.pick(x, y, z) : this.groundStone.pick(x, y, z);
               this.set(x, y, z, m.block());
            }
         }
      }

      // Door with a lintel and a lantern under the jetty.
      this.set(this.doorX, 1, z0, "minecraft:" + this.wood + "_door[facing=south,half=lower]");
      this.set(this.doorX, 2, z0, "minecraft:" + this.wood + "_door[facing=south,half=upper]");
      this.set(this.doorX, 3, z0, this.quoins.pick(this.doorX, 3, z0).block());
      if (this.floors > 1) {
         this.set(this.doorX, 3, z0 - 1, "minecraft:lantern[hanging=true]");
      }

      for (int x : this.windowSpots(2, this.w - 1, this.doorX)) {
         this.window(x, 2, z0, "north");
      }

      for (int x : this.windowSpots(2, this.w - 1, -1)) {
         this.window(x, 2, z1, "south");
      }

      int midZ = (z0 + z1) / 2;
      if (z1 - z0 >= 4) {
         this.window(1, 2, midZ, "west");
         this.window(this.w, 2, midZ, "east");
      }
   }

   /** Window columns: every third block out from the middle (or the door), clear of the corners. */
   private List<Integer> windowSpots(int from, int to, int avoid) {
      List<Integer> out = new ArrayList<>();
      int centre = avoid > 0 ? avoid : (from + to) / 2;
      for (int x = from + 1; x <= to - 1; x++) {
         int off = Math.abs(x - centre);
         if (avoid > 0 ? off > 0 && off % 3 == 0 : off % 3 == 0) {
            out.add(x);
         }
      }

      return out;
   }

   /** A glass pane in the wall with open trapdoor shutters on either side outside; {@code out}: the way the wall faces. */
   private void window(int x, int y, int z, String out) {
      this.set(x, y, z, "minecraft:glass_pane");
      int ox = out.equals("east") ? 1 : out.equals("west") ? -1 : 0;
      int oz = out.equals("south") ? 1 : out.equals("north") ? -1 : 0;
      String shutter = "minecraft:spruce_trapdoor[facing=" + out + ",half=bottom,open=true]";
      if (ox == 0) {
         for (int dx : new int[]{-1, 1}) {
            if (this.empty(x + dx, y, z + oz)) {
               this.set(x + dx, y, z + oz, shutter);
            }
         }
      } else {
         for (int dz : new int[]{-1, 1}) {
            if (this.empty(x + ox, y, z + dz)) {
               this.set(x + ox, y, z + dz, shutter);
            }
         }
      }
   }

   /** Post positions along a wall from a to b: the ends and evenly spaced in between (panels about three wide). */
   private static List<Integer> posts(int a, int b) {
      List<Integer> out = new ArrayList<>();
      int n = Math.max(1, Math.round((b - a) / 4.0f));
      for (int i = 0; i <= n; i++) {
         out.add(a + Math.round(i * (b - a) / (float)n));
      }

      return out;
   }

   /**
    * Storey s (1 = first upper floor): a floor of beams and planks, posts about every four blocks with white infill
    * between them, a window in the middle of each panel and diagonal braces in the corner panels.
    */
   private void upperFloor(int s) {
      int base = 4 * s;
      int z0 = 1;
      int z1 = this.d + 2;
      // The floor: a ring of beams (the jetty beams front and back) around planks.
      for (int x = 1; x <= this.w; x++) {
         for (int z = z0; z <= z1; z++) {
            boolean edgeX = x == 1 || x == this.w;
            boolean edgeZ = z == z0 || z == z1;
            if (edgeZ) {
               this.set(x, base, z, this.log("x"));
            } else if (edgeX) {
               this.set(x, base, z, this.log("z"));
            } else if (!(x == 2 && z == this.ladderZ)) {
               this.set(x, base, z, this.planks());
            }
         }
      }

      List<Integer> frontPosts = posts(1, this.w);
      List<Integer> sidePosts = posts(z0, z1);
      if (s == 1) {
         // Brackets under the jetty, at the posts.
         for (int x : frontPosts) {
            this.set(x, base - 1, z0, this.roof.stairs("south", true));
            this.set(x, base - 1, z1, this.roof.stairs("north", true));
         }
      }

      for (int y = base + 1; y <= base + 3; y++) {
         for (int x = 1; x <= this.w; x++) {
            for (int z = z0; z <= z1; z++) {
               boolean edgeX = x == 1 || x == this.w;
               boolean edgeZ = z == z0 || z == z1;
               if (!edgeX && !edgeZ) {
                  continue;
               }

               boolean isPost = edgeZ && frontPosts.contains(x) || edgeX && sidePosts.contains(z);
               this.set(x, y, z, isPost ? this.log("y") : this.infill);
            }
         }
      }

      // Front and back.
      this.panels(frontPosts, base, (i, y) -> new int[]{i, y, z0}, "x", -1);
      this.panels(frontPosts, base, (i, y) -> new int[]{i, y, z1}, "x", -1);
      // Sides (no window where the ladder leans on the west wall).
      this.panels(sidePosts, base, (i, y) -> new int[]{1, y, i}, "z", this.ladderZ);
      this.panels(sidePosts, base, (i, y) -> new int[]{this.w, y, i}, "z", -1);
   }

   /** Windows in the panels between posts, braces in the corner panels (when there are three or more panels). */
   private void panels(List<Integer> posts, int base, java.util.function.BiFunction<Integer, Integer, int[]> at, String axis, int noWindowAt) {
      int count = posts.size() - 1;
      for (int i = 0; i < count; i++) {
         int a = posts.get(i);
         int b = posts.get(i + 1);
         int width = b - a - 1;
         if (width < 1) {
            continue;
         }

         boolean corner = count >= 3 && (i == 0 || i == count - 1);
         if (corner) {
            boolean rising = i == 0;
            for (int k = 0; k < Math.min(3, width); k++) {
               int along = rising ? a + 1 + k : b - 1 - k;
               int[] p = at.apply(along, base + 1 + k);
               this.set(p[0], p[1], p[2], this.log("y"));
            }

            continue;
         }

         int lo = a + 1 + (width - 1) / 2;
         int hi = a + 1 + width / 2;
         for (int along = lo; along <= hi; along++) {
            if (along == noWindowAt) {
               continue;
            }

            int[] p = at.apply(along, base + 2);
            this.set(p[0], p[1], p[2], "minecraft:glass_pane");
         }
      }
   }

   /** The top storey's ceiling and the gable walls under the roof, with a king post and a small window. */
   private void attic() {
      int top = 4 * this.floors;
      int z0 = this.floors > 1 ? 1 : 2;
      int z1 = this.floors > 1 ? this.d + 2 : this.d + 1;
      for (int x = 1; x <= this.w; x++) {
         for (int z = z0; z <= z1; z++) {
            boolean edgeX = x == 1 || x == this.w;
            boolean edgeZ = z == z0 || z == z1;
            this.set(x, top, z, edgeZ ? this.log("x") : edgeX ? this.log("z") : this.planks());
         }
      }

      int mid = (this.span - 1) / 2;
      for (int x : new int[]{1, this.w}) {
         for (int z = z0; z <= z1; z++) {
            for (int y = top + 1; y < this.roofY(z); y++) {
               boolean king = z == mid || this.span % 2 == 0 && z == mid + 1;
               this.set(x, y, z, king ? this.log("y") : this.infill);
            }
         }

         int wy = top + 2;
         for (int z : new int[]{mid - 1, this.span % 2 == 0 ? mid + 2 : mid + 1}) {
            if (wy < this.roofY(z) - 1 && z > z0 && z < z1) {
               this.set(x, wy, z, "minecraft:glass_pane");
            }
         }
      }
   }

   /** Gabled roof of stairs over the whole house, with overhangs and a cornice of upside-down stairs at the eaves. */
   private void roof() {
      int top = 4 * this.floors;
      for (int x = 0; x <= this.w + 1; x++) {
         for (int z = 0; z < this.span; z++) {
            int y = this.roofY(z);
            int front = z;
            int back = this.span - 1 - z;
            String state;
            if (front == back) {
               state = this.roof.block();
            } else {
               state = this.roof.stairs(front < back ? "south" : "north", false);
            }

            this.set(x, y, z, state);
            // Fill under the slope over the gable overhang's first row so the roof reads thick from the side.
            if ((x == 0 || x == this.w + 1) && y > top) {
               this.set(x, y - 1, z, this.roof.stairs(front < back ? "north" : "south", true));
            }
         }

         if (x >= 1 && x <= this.w) {
            this.set(x, top - 1, 0, this.roof.stairs("south", true));
            this.set(x, top - 1, this.span - 1, this.roof.stairs("north", true));
         }
      }
   }

   /** A brick chimney outside the east gable, smoking from a campfire. */
   private void chimney() {
      int x = this.w + 1;
      int z = this.span / 2 + (this.d >= 9 ? 1 : 0);
      int topY = this.roofY(z) + 2;
      for (int y = 0; y <= topY; y++) {
         String m = y <= 3 ? this.quoins.pick(x, y, z).block() : "minecraft:bricks";
         this.set(x, y, z, m);
      }

      this.set(x, topY + 1, z, "minecraft:campfire[facing=north,lit=true]");
   }

   private void ladder() {
      int top = 4 * this.floors;
      for (int y = 1; y < top; y++) {
         if (y % 4 == 0) {
            this.set(2, y, this.ladderZ, BlockStateString.AIR);
         }

         this.set(2, y, this.ladderZ, "minecraft:ladder[facing=east]");
      }
   }

   private void furniture() {
      String bed = "minecraft:white_bed";
      // Ground floor: kitchen along the back wall, a table with chairs, a lantern.
      int back = this.d;
      String[] kitchen = {"minecraft:crafting_table", "minecraft:furnace[facing=north]", "minecraft:smoker[facing=north]", "minecraft:chest[facing=north]",
         "minecraft:barrel[facing=north]"};
      int x = 3;
      for (String item : kitchen) {
         if (x > this.w - 1) {
            break;
         }

         this.furnish(x++, 1, back, item);
      }

      int tz = (3 + back) / 2;
      int tx = Math.max(3, this.doorX + (this.doorX + 2 <= this.w - 1 ? 1 : -1));
      if (back - 3 >= 3 && this.w >= 7) {
         this.furnish(tx, 1, tz, "minecraft:" + this.wood + "_fence");
         this.furnish(tx, 2, tz, "minecraft:" + this.wood + "_pressure_plate");
         this.furnish(tx - 1, 1, tz, "minecraft:" + this.wood + "_stairs[facing=west,half=bottom]");
         this.furnish(tx + 1, 1, tz, "minecraft:" + this.wood + "_stairs[facing=east,half=bottom]");
      }

      this.furnish((1 + this.w) / 2, 3, tz, "minecraft:lantern[hanging=true]");
      // Upper floors: a bed, a chest, bookshelves, a lantern.
      for (int s = 1; s < this.floors; s++) {
         int y = 4 * s + 1;
         int front = 2;
         this.furnish(this.w - 2, y, front + 1, bed + "[facing=east,part=foot]");
         if (BlockStateString.parse(this.g.get(this.w - 2, y, front + 1)).path().equals("white_bed")) {
            this.set(this.w - 1, y, front + 1, bed + "[facing=east,part=head]");
         }

         this.furnish(this.w - 1, y, this.d + 1, "minecraft:chest[facing=west]");
         for (int bx = 3; bx <= Math.min(this.w - 3, 5); bx++) {
            this.furnish(bx, y, this.d + 1, "minecraft:bookshelf");
         }

         this.furnish((1 + this.w) / 2, y + 2, (front + this.d + 1) / 2, "minecraft:lantern[hanging=true]");
      }
   }
}
