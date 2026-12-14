package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;

/** Last touches shared by all generators. */
public final class Finish {
   private Finish() {
   }

   /** Make sure every ladder has a full block behind it (where stamped parts overlap, a stair could end up there). */
   public static void supportLadders(BlockGrid g, String fullBlock) {
      for (int y = 0; y < g.height(); y++) {
         for (int z = 0; z < g.length(); z++) {
            for (int x = 0; x < g.width(); x++) {
               BlockStateString s = g.state(x, y, z);
               if (!s.block().equals("minecraft:ladder") || s.get("facing") == null) {
                  continue;
               }

               int bx = x;
               int bz = z;
               switch (s.get("facing")) {
                  case "north" -> bz++;
                  case "south" -> bz--;
                  case "east" -> bx--;
                  default -> bx++;
               }

               if (g.inside(bx, y, bz) && !Shapes.isFullOpaque(g.state(bx, y, bz))) {
                  g.set(bx, y, bz, fullBlock);
               }
            }
         }
      }
   }

   /**
    * Blocks nobody can see (full blocks closed in on all six sides, or against the ground below the design) become the
    * cheap {@code filler}; air below ground level and columns with nothing in them become structure void, so building
    * leaves the ground and the land around the design alone.
    */
   public static void apply(BlockGrid g, int groundOffset, String filler) {
      int w = g.width();
      int h = g.height();
      int l = g.length();
      int n = g.palette().size();
      boolean[] opaque = new boolean[n];
      for (int i = 0; i < n; i++) {
         opaque[i] = Shapes.isFullOpaque(BlockStateString.parse(g.palette().get(i)));
      }

      boolean[] hidden = new boolean[w * h * l];
      for (int y = 0; y < h; y++) {
         for (int z = 0; z < l; z++) {
            for (int x = 0; x < w; x++) {
               if (opaque[g.id(x, y, z)]) {
                  hidden[(y * l + z) * w + x] = closed(g, opaque, x + 1, y, z, groundOffset) && closed(g, opaque, x - 1, y, z, groundOffset)
                     && closed(g, opaque, x, y + 1, z, groundOffset) && closed(g, opaque, x, y - 1, z, groundOffset)
                     && closed(g, opaque, x, y, z + 1, groundOffset) && closed(g, opaque, x, y, z - 1, groundOffset);
               }
            }
         }
      }

      if (filler != null) {
         int fill = g.idOf(filler);
         for (int y = 0; y < h; y++) {
            for (int z = 0; z < l; z++) {
               for (int x = 0; x < w; x++) {
                  if (hidden[(y * l + z) * w + x]) {
                     g.setId(x, y, z, fill);
                  }
               }
            }
         }
      }

      int air = g.idOf(BlockStateString.AIR);
      int empty = g.idOf(BlockStateString.VOID);
      for (int z = 0; z < l; z++) {
         for (int x = 0; x < w; x++) {
            boolean any = false;
            for (int y = 0; y < h && !any; y++) {
               int id = g.id(x, y, z);
               any = id != air && id != empty;
            }

            for (int y = 0; y < h; y++) {
               if (g.id(x, y, z) == air && (!any || y < groundOffset)) {
                  g.setId(x, y, z, empty);
               }
            }
         }
      }
   }

   /** Is the neighbour cell a full opaque block (or ground: below the design, or beside it below ground level)? */
   private static boolean closed(BlockGrid g, boolean[] opaque, int x, int y, int z, int groundOffset) {
      if (y < 0) {
         return true;
      }

      if (!g.inside(x, y, z)) {
         return y < groundOffset;
      }

      return opaque[g.id(x, y, z)];
   }
}
