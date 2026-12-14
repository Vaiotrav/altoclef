package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import java.util.ArrayList;
import java.util.List;

/**
 * A medieval curtain wall. Its front (outer face) is the low-z side; x runs along the wall. From the bottom: a stepped
 * plinth, buttresses and pilasters framing recessed panels, a string course at mid height, corbels carrying a projecting
 * crenellated parapet, arrow slits, a walkway with a railing and lanterns on top, and a ladder up on the inside.
 */
public final class WallGen {
   public static final int MIN_LENGTH = 5;
   public static final int MAX_LENGTH = 256;
   public static final int MIN_HEIGHT = 6;
   public static final int MAX_HEIGHT = 48;

   private final BlockGrid g;
   private final Style style;
   private final Rng rng;
   private final int len;
   private final int h;
   /** Core thickness (3 to 5). */
   private final int depth;
   private final boolean lanterns;
   private final boolean ladder;
   // Heights, counted from ground level (grid y = vy + 1).
   private int plinth;
   private int plinthTop;
   private int walk;
   private int corbelLow;
   private int course = -1;
   private int setoff;
   /** Recessed panel rows: {low, high} below and above the string course (high < low when there is none). */
   private int[] lowerPanel = {1, 0};
   private int[] upperPanel = {1, 0};
   /** Per x: 0 = panel, 1 = pilaster (sticks out 1), 2 = buttress (2, then 1 above the set-off). */
   private int[] pier;
   /** Panels between piers: {first x, last x}. */
   private final List<int[]> bays = new ArrayList<>();

   private WallGen(int length, int height, Style style, long seed, boolean lanterns, boolean ladder) {
      this.len = length;
      this.h = height;
      this.style = style;
      this.rng = new Rng(seed);
      this.lanterns = lanterns;
      this.ladder = ladder;
      this.depth = height < 9 ? 3 : height < 18 ? 4 : 5;
      this.g = new BlockGrid(length, height + 1, this.depth + 3);
   }

   public static GenResult generate(int length, int height, String styleName, long seed, boolean lanterns) {
      int len = Math.max(MIN_LENGTH, Math.min(MAX_LENGTH, length));
      int h = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height));
      Style style = Style.of(styleName, seed);
      WallGen w = new WallGen(len, h, style, seed, lanterns, true);
      w.build();
      Finish.apply(w.g, 1, style.filler);
      return new GenResult(w.g, 1, "wall-" + style.name + "-" + len + "x" + h,
         "wall " + len + " long, " + h + " high, " + style.name + ", seed " + seed + (lanterns ? "" : ", no lanterns"));
   }

   /** The raw wall (no filler pass), for castles. */
   static BlockGrid raw(int length, int height, Style style, long seed, boolean lanterns, boolean ladder) {
      WallGen w = new WallGen(Math.max(MIN_LENGTH, length), Math.max(MIN_HEIGHT, height), style, seed, lanterns, ladder);
      w.build();
      return w.g;
   }

   /** Visible height to grid y. */
   private static int gy(int vy) {
      return vy + 1;
   }

   private double t(int vy) {
      return vy / (double)Math.max(1, this.h - 1);
   }

   private void put(int x, int vy, int z, String state) {
      this.g.set(x, gy(vy), z, state);
   }

   private boolean solid(int x, int vy, int z) {
      return !BlockStateString.parse(this.g.get(x, gy(vy), z)).isAir();
   }

   private Mat face(int x, int vy, int z) {
      return this.style.face.pick(x, gy(vy), z, this.t(vy));
   }

   private void stone(int x, int vy, int z) {
      this.put(x, vy, z, this.face(x, vy, z).block());
   }

   private void dressed(int x, int vy, int z) {
      this.put(x, vy, z, this.style.dressed.pick(x, gy(vy), z).block());
   }

   private void build() {
      int top = this.h - 1;
      this.walk = this.h - 4;
      this.corbelLow = this.h >= 14 ? this.walk - 1 : this.walk;
      this.plinth = this.h < 9 ? 0 : this.h < 16 ? 1 : 2;
      this.plinthTop = this.plinth + 1;
      int bodyLow = this.plinthTop + 1;
      int bodyHigh = this.corbelLow - 1;
      int body = bodyHigh - bodyLow + 1;
      int margin = body >= 9 ? 1 : 0;
      if (body >= 4) {
         this.course = bodyLow + body / 2;
         this.lowerPanel = new int[]{bodyLow + margin, this.course - 1 - margin};
         this.upperPanel = new int[]{this.course + 1 + margin, bodyHigh - margin};
      } else if (body >= 2) {
         this.upperPanel = new int[]{bodyLow, bodyHigh};
      }

      this.setoff = this.course > 0 ? Math.max(this.plinthTop + 1, Math.min(this.course - 1, this.plinthTop + (this.course - this.plinthTop) * 2 / 3))
         : Math.max(this.plinthTop + 1, (bodyLow + bodyHigh) / 2);
      this.layOutPiers();
      this.foundation();
      this.core();
      this.plinth();
      this.piers();
      this.panels();
      if (this.course > 0) {
         this.stringCourse();
      }

      this.parapet(top);
      this.slits();
      this.inside();
      if (this.style.overgrown) {
         this.overgrowth(top);
      }
   }

   private void layOutPiers() {
      this.pier = new int[this.len];
      int spacing = this.rng.range(4, 6);
      boolean buttresses = this.h >= 10 && this.rng.chance(0.5);
      boolean wide = spacing >= 5 && this.rng.chance(0.45);
      int n = Math.max(1, Math.round((this.len - 1) / (float)spacing));
      for (int i = 0; i <= n; i++) {
         int px = Math.round(i * (this.len - 1) / (float)n);
         boolean end = i == 0 || i == n;
         int type = end || buttresses ? 2 : 1;
         this.pier[px] = Math.max(this.pier[px], type);
         if (end && this.len >= 8) {
            // End piers are two wide.
            int other = i == 0 ? px + 1 : px - 1;
            this.pier[other] = Math.max(this.pier[other], type);
         } else if (wide && !end) {
            int other = px < this.len / 2 ? px + 1 : px - 1;
            if (other > 0 && other < this.len - 1) {
               this.pier[other] = Math.max(this.pier[other], type);
            }
         }
      }

      int start = -1;
      for (int x = 0; x <= this.len; x++) {
         boolean panel = x < this.len && this.pier[x] == 0;
         if (panel && start < 0) {
            start = x;
         } else if (!panel && start >= 0) {
            this.bays.add(new int[]{start, x - 1});
            start = -1;
         }
      }
   }

   private void foundation() {
      for (int x = 0; x < this.len; x++) {
         for (int z = 0; z < this.g.length(); z++) {
            this.g.set(x, 0, z, this.style.foundation);
         }
      }
   }

   /** The core: z = 2 .. depth + 1, ground to walkway; its top is paved. */
   private void core() {
      for (int x = 0; x < this.len; x++) {
         for (int vy = 0; vy <= this.walk; vy++) {
            for (int z = 2; z <= this.depth + 1; z++) {
               if (vy == this.walk) {
                  this.put(x, vy, z, this.style.floor.pick(x, gy(vy), z).block());
               } else {
                  this.stone(x, vy, z);
               }
            }
         }
      }
   }

   /** Two steps out at the foot of the wall, each capped with stairs sloping away from it. */
   private void plinth() {
      for (int x = 0; x < this.len; x++) {
         for (int vy = 0; vy < this.plinth; vy++) {
            this.stone(x, vy, 0);
         }

         this.put(x, this.plinth, 0, this.face(x, this.plinth, 0).stairs("south", false));
         for (int vy = 0; vy <= this.plinth; vy++) {
            this.stone(x, vy, 1);
         }

         this.put(x, this.plinthTop, 1, this.face(x, this.plinthTop, 1).stairs("south", false));
      }
   }

   /** Pilasters (1 out) and buttresses (2 out up to a capped set-off, then 1), each with a capital. */
   private void piers() {
      for (int x = 0; x < this.len; x++) {
         if (this.pier[x] == 0) {
            continue;
         }

         for (int vy = 0; vy < this.corbelLow; vy++) {
            this.dressed(x, vy, 1);
         }

         if (this.pier[x] == 2) {
            for (int vy = 0; vy < this.setoff; vy++) {
               this.dressed(x, vy, 0);
            }

            this.put(x, this.setoff, 0, this.style.trim.pick(x, gy(this.setoff), 0).stairs("south", false));
         }

         // Capital where the pier meets the corbel table; the parapet carries on above it.
         this.put(x, this.corbelLow, 1, this.style.capital.block());
         for (int vy = this.corbelLow + 1; vy <= this.walk; vy++) {
            this.dressed(x, vy, 1);
         }
      }
   }

   /** Panels between the piers are sunk one block where the wall is thick enough, framed by a plain margin. */
   private void panels() {
      if (this.depth < 4) {
         return;
      }

      for (int[] bay : this.bays) {
         if (bay[1] - bay[0] + 1 < 3) {
            continue;
         }

         for (int x = bay[0] + 1; x <= bay[1] - 1; x++) {
            for (int[] rows : new int[][]{this.lowerPanel, this.upperPanel}) {
               for (int vy = rows[0]; vy <= rows[1]; vy++) {
                  this.put(x, vy, 2, BlockStateString.AIR);
                  this.put(x, vy, 3, this.style.infill.pick(x, gy(vy), 3).block());
               }
            }
         }
      }
   }

   /** A moulding at mid height: a row of upside-down stairs sticking out, wrapped around the piers. */
   private void stringCourse() {
      int vy = this.course;
      for (int x = 0; x < this.len; x++) {
         if (this.solid(x, vy, 1)) {
            this.put(x, vy, 0, this.style.trim.pick(x, gy(vy), 0).stairs("south", true));
            if (this.lanterns && this.isPierCentre(x)) {
               this.put(x, vy + 1, 0, "minecraft:lantern[hanging=false]");
            }
         } else {
            this.put(x, vy, 1, this.style.trim.pick(x, gy(vy), 1).stairs("south", true));
         }
      }
   }

   /** One lantern per pier: on its left column (or its only one). */
   private boolean isPierCentre(int x) {
      return this.pier[x] > 0 && (x == 0 || this.pier[x - 1] == 0);
   }

   /** Columns counted outwards from the middle of the wall, so patterns come out symmetric. */
   private int fromMiddle(int x) {
      return Math.abs(2 * x - (this.len - 1)) / 2;
   }

   /** Corbels (every other column, the gaps are machicolations) carry the parapet: merlons two wide, crenels one wide. */
   private void parapet(int top) {
      for (int x = 0; x < this.len; x++) {
         int k = this.fromMiddle(x);
         boolean merlon = k % 3 != 1 || x == 0 || x == this.len - 1;
         boolean corbel = this.pier[x] == 0 && k % 2 == 0;
         if (corbel) {
            if (this.corbelLow < this.walk) {
               this.put(x, this.corbelLow, 1, this.style.trim.pick(x, gy(this.corbelLow), 1).stairs("south", true));
               this.dressed(x, this.walk, 1);
            } else {
               this.put(x, this.walk, 1, this.style.trim.pick(x, gy(this.walk), 1).stairs("south", true));
            }
         }

         this.stone(x, this.walk + 1, 1);
         for (int vy = this.walk + 2; vy <= top; vy++) {
            if (merlon) {
               this.stone(x, vy, 1);
            }
         }

         if (!merlon) {
            // The crenel's sill: a slab on the parapet.
            this.put(x, this.walk + 2, 1, this.style.trim.pick(x, gy(this.walk + 2), 1).slab(false));
         }
      }
   }

   /** Arrow slits (some with cross arms) through the wall, one per panel. */
   private void slits() {
      boolean cross = this.rng.chance(0.5);
      int[] rows = this.upperPanel[1] - this.upperPanel[0] >= 1 ? this.upperPanel : this.lowerPanel;
      int low = rows[0];
      int high = rows[1];
      if (high - low < 1) {
         return;
      }

      int tall = Math.min(3, high - low + 1);
      for (int[] bay : this.bays) {
         if (bay[1] - bay[0] + 1 < 3) {
            continue;
         }

         int x = (bay[0] + bay[1]) / 2;
         int y0 = low + (high - low + 1 - tall) / 2;
         int faceZ = this.solid(x, y0, 2) ? 2 : 3;
         for (int vy = y0; vy < y0 + tall; vy++) {
            for (int z = faceZ; z <= this.depth + 1; z++) {
               this.put(x, vy, z, BlockStateString.AIR);
            }
         }

         if (cross && tall == 3 && bay[1] - bay[0] + 1 >= 5) {
            this.put(x - 1, y0 + 1, faceZ, BlockStateString.AIR);
            this.put(x + 1, y0 + 1, faceZ, BlockStateString.AIR);
         }
      }
   }

   /** The inner side: a stepped foot, a railing with lanterns along the walkway and a ladder up. */
   private void inside() {
      int inner = this.depth + 1;
      int foot = this.depth + 2;
      // The ladder goes beside the first pier, clear of the slit in the middle of the panel.
      int ladderX = this.ladder && !this.bays.isEmpty() ? this.bays.get(0)[0] : -1;
      for (int x = 0; x < this.len; x++) {
         if (x == ladderX) {
            for (int vy = 0; vy <= this.walk; vy++) {
               this.put(x, vy, foot, "minecraft:ladder[facing=south]");
            }

            continue;
         }

         this.put(x, 0, foot, this.face(x, 0, foot).stairs("north", false));
         this.put(x, this.walk + 1, inner, this.style.trim.pick(x, gy(this.walk + 1), inner).wall());
         if (this.lanterns && this.isPierCentre(x)) {
            this.put(x, this.walk + 2, inner, "minecraft:lantern[hanging=false]");
         }
      }
   }

   /** Moss is in the palette; add vines down the face, bushes at the foot and leaves on broken merlons. */
   private void overgrowth(int top) {
      Rng r = this.rng.fork("growth");
      String leaves = "minecraft:oak_leaves[persistent=true]";
      for (int x = 0; x < this.len; x++) {
         // Vines hang from under the corbels down the panels.
         if (this.pier[x] == 0 && r.chance(0.35)) {
            int length = r.range(2, Math.max(2, this.corbelLow - this.plinthTop));
            for (int vy = this.corbelLow - 1, n = 0; vy > this.plinthTop && n < length; vy--, n++) {
               int faceZ = -1;
               for (int z = 0; z <= this.depth + 1; z++) {
                  if (this.solid(x, vy, z)) {
                     faceZ = z;
                     break;
                  }
               }

               if (faceZ < 1 || !Shapes.isFullOpaque(BlockStateString.parse(this.g.get(x, gy(vy), faceZ)))) {
                  break;
               }

               this.put(x, vy, faceZ - 1, "minecraft:vine[south=true]");
            }
         }

         // Bushes on the plinth.
         if (r.chance(0.22) && !this.solid(x, this.plinth + 1, 0)) {
            this.put(x, this.plinth + 1, 0, leaves);
            if (r.chance(0.4) && !this.solid(x, this.plinth + 2, 1)) {
               this.put(x, this.plinth + 2, 1, leaves);
            }
         }

         // Some merlons have crumbled into a leafy top.
         if (this.solid(x, top, 1) && r.chance(0.18)) {
            this.put(x, top, 1, r.chance(0.6) ? leaves : BlockStateString.AIR);
         }
      }
   }
}
