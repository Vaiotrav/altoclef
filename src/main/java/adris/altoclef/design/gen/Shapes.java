package adris.altoclef.design.gen;

import adris.altoclef.design.BlockStateString;
import java.util.ArrayList;
import java.util.List;

/**
 * Rough block shapes in sixteenths ({x0, y0, z0, x1, y1, z1}), enough to draw previews and to tell full, opaque blocks
 * (which may hide cheap filler behind them) from stairs, slabs, glass and decorations.
 */
public final class Shapes {
   private static final int[] FULL = {0, 0, 0, 16, 16, 16};

   private Shapes() {
   }

   private static String path(BlockStateString s) {
      return s.path();
   }

   /** A full cube you can't see through. */
   public static boolean isFullOpaque(BlockStateString s) {
      if (s.isAir() || s.isVoid()) {
         return false;
      }

      String p = path(s);
      if (p.endsWith("_slab")) {
         return "double".equals(s.get("type"));
      }

      if (p.endsWith("_leaves") || p.contains("glass") || p.endsWith("ice") && !p.equals("packed_ice") && !p.equals("blue_ice") || p.equals("barrier")
         || p.equals("spawner") || p.equals("slime_block") || p.equals("honey_block") || p.equals("mangrove_roots")) {
         return false;
      }

      List<int[]> boxes = boxes(s, false, false, false, false);
      return boxes.size() == 1 && java.util.Arrays.equals(boxes.get(0), FULL);
   }

   /** Light passes and you can see through it (glass, leaves, bars, ...), though it is a solid block. */
   public static boolean isSeeThrough(BlockStateString s) {
      String p = path(s);
      return p.endsWith("_leaves") || p.contains("glass") || p.equals("iron_bars") || p.endsWith("_pane");
   }

   /** Walls, fences, panes and bars join to neighbours. */
   public static boolean connects(BlockStateString s) {
      String p = path(s);
      return p.endsWith("_wall") || p.endsWith("_fence") || p.endsWith("_pane") || p.equals("iron_bars") || p.equals("glass_pane");
   }

   private static int[] box(int x0, int y0, int z0, int x1, int y1, int z1) {
      return new int[]{x0, y0, z0, x1, y1, z1};
   }

   /** A plate {@code t} thick against one side ("north" = the low-z side). */
   private static int[] plate(String side, int t, int y0, int y1) {
      return switch (side) {
         case "north" -> box(0, y0, 0, 16, y1, t);
         case "south" -> box(0, y0, 16 - t, 16, y1, 16);
         case "west" -> box(0, y0, 0, t, y1, 16);
         case "east" -> box(16 - t, y0, 0, 16, y1, 16);
         case "up" -> box(0, 16 - t, 0, 16, 16, 16);
         default -> box(0, 0, 0, 16, t, 16);
      };
   }

   private static String opposite(String side) {
      return switch (side) {
         case "north" -> "south";
         case "south" -> "north";
         case "east" -> "west";
         case "west" -> "east";
         case "up" -> "down";
         default -> "up";
      };
   }

   /**
    * The boxes of a block; {@code n e s w}: whether walls, fences and panes join to that side (from the neighbours).
    * Stair corners are drawn straight.
    */
   public static List<int[]> boxes(BlockStateString s, boolean n, boolean e, boolean so, boolean w) {
      List<int[]> out = new ArrayList<>();
      if (s.isAir() || s.isVoid()) {
         return out;
      }

      String p = path(s);
      String facing = s.get("facing") == null ? "north" : s.get("facing");
      if (p.endsWith("_stairs")) {
         boolean top = "top".equals(s.get("half"));
         out.add(top ? box(0, 8, 0, 16, 16, 16) : box(0, 0, 0, 16, 8, 16));
         int y0 = top ? 0 : 8;
         int y1 = top ? 8 : 16;
         switch (facing) {
            case "north" -> out.add(box(0, y0, 0, 16, y1, 8));
            case "south" -> out.add(box(0, y0, 8, 16, y1, 16));
            case "west" -> out.add(box(0, y0, 0, 8, y1, 16));
            default -> out.add(box(8, y0, 0, 16, y1, 16));
         }
      } else if (p.endsWith("_slab")) {
         String type = s.get("type") == null ? "bottom" : s.get("type");
         out.add(switch (type) {
            case "top" -> box(0, 8, 0, 16, 16, 16);
            case "double" -> FULL.clone();
            default -> box(0, 0, 0, 16, 8, 16);
         });
      } else if (p.endsWith("_wall")) {
         out.add(box(4, 0, 4, 12, 16, 12));
         arms(out, n, e, so, w, 5, 11, 0, 14);
      } else if (p.endsWith("_fence")) {
         out.add(box(6, 0, 6, 10, 16, 10));
         arms(out, n, e, so, w, 7, 9, 6, 9);
         arms(out, n, e, so, w, 7, 9, 12, 15);
      } else if (p.endsWith("_pane") || p.equals("iron_bars")) {
         out.add(box(7, 0, 7, 9, 16, 9));
         arms(out, n, e, so, w, 7, 9, 0, 16);
      } else if (p.endsWith("_trapdoor")) {
         if ("true".equals(s.get("open"))) {
            out.add(plate(opposite(facing), 3, 0, 16));
         } else {
            out.add("top".equals(s.get("half")) ? box(0, 13, 0, 16, 16, 16) : box(0, 0, 0, 16, 3, 16));
         }
      } else if (p.endsWith("_door")) {
         out.add(plate(opposite(facing), 3, 0, 16));
      } else if (p.endsWith("_fence_gate")) {
         boolean alongX = facing.equals("north") || facing.equals("south");
         out.add(alongX ? box(0, 5, 7, 16, 15, 9) : box(7, 5, 0, 9, 15, 16));
      } else if (p.equals("ladder")) {
         out.add(plate(opposite(facing), 2, 0, 16));
      } else if (p.equals("vine")) {
         for (String side : new String[]{"north", "east", "south", "west", "up"}) {
            if ("true".equals(s.get(side))) {
               out.add(plate(side, 1, 0, 16));
            }
         }
      } else if (p.equals("lantern") || p.equals("soul_lantern")) {
         out.add("true".equals(s.get("hanging")) ? box(5, 1, 5, 11, 10, 11) : box(5, 0, 5, 11, 9, 11));
      } else if (p.endsWith("torch")) {
         out.add(box(7, 0, 7, 9, 10, 9));
      } else if (p.endsWith("chain")) {
         out.add(box(7, 0, 7, 9, 16, 9));
      } else if (p.endsWith("campfire")) {
         out.add(box(0, 0, 0, 16, 7, 16));
      } else if (p.endsWith("chest")) {
         out.add(box(1, 0, 1, 15, 14, 15));
      } else if (p.endsWith("_bed")) {
         out.add(box(0, 0, 0, 16, 9, 16));
      } else if (p.endsWith("_carpet")) {
         out.add(box(0, 0, 0, 16, 1, 16));
      } else if (p.equals("flower_pot") || p.startsWith("potted_")) {
         out.add(box(5, 0, 5, 11, 6, 11));
      } else if (p.endsWith("_pressure_plate")) {
         out.add(box(1, 0, 1, 15, 1, 15));
      } else if (p.endsWith("_button") || p.endsWith("_sign") || p.endsWith("_banner") || p.equals("lever") || p.equals("tripwire")
         || p.equals("redstone_wire") || p.endsWith("rail")) {
         out.add(box(6, 0, 6, 10, 2, 10));
      } else if (p.equals("snow")) {
         int layers = 1;
         try {
            layers = Integer.parseInt(s.get("layers") == null ? "1" : s.get("layers"));
         } catch (NumberFormatException ignored) {
         }

         out.add(box(0, 0, 0, 16, Math.min(16, layers * 2), 16));
      } else if (p.equals("short_grass") || p.equals("fern") || p.endsWith("_sapling") || p.endsWith("flower") || p.equals("dandelion")
         || p.equals("poppy") || p.endsWith("_tulip") || p.endsWith("_orchid") || p.equals("allium") || p.equals("azure_bluet")
         || p.equals("oxeye_daisy") || p.equals("cornflower") || p.equals("lily_of_the_valley") || p.endsWith("_mushroom") || p.equals("dead_bush")
         || p.equals("tall_grass") || p.equals("large_fern") || p.equals("sweet_berry_bush")) {
         out.add(box(3, 0, 3, 13, 12, 13));
      } else {
         out.add(FULL.clone());
      }

      return out;
   }

   private static void arms(List<int[]> out, boolean n, boolean e, boolean s, boolean w, int a0, int a1, int y0, int y1) {
      if (n) {
         out.add(box(a0, y0, 0, a1, y1, 8));
      }

      if (s) {
         out.add(box(a0, y0, 8, a1, y1, 16));
      }

      if (w) {
         out.add(box(0, y0, a0, 8, y1, a1));
      }

      if (e) {
         out.add(box(8, y0, a0, 16, y1, a1));
      }
   }
}
