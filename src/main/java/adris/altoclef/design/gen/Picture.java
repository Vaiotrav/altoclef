package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import java.util.HashMap;
import java.util.Map;

/**
 * A small flat picture of a design for the H screen: the front as the player sees it when placing (its left is the
 * design's +x side), or the view from above with the front at the bottom. One pixel per block, colours from the block
 * textures, darker further back (or lower down).
 */
public record Picture(int width, int height, int[] rgb) {
   public static final int EMPTY = -1;

   public int at(int i, int j) {
      return this.rgb[j * this.width + i];
   }

   public static Picture front(BlockGrid g, ColorSource colors) {
      int w = g.width();
      int h = g.height();
      int l = g.length();
      int[] out = new int[w * h];
      Map<Integer, Integer> cache = new HashMap<>();
      for (int x = 0; x < w; x++) {
         for (int y = 0; y < h; y++) {
            int c = EMPTY;
            for (int z = 0; z < l; z++) {
               int id = g.id(x, y, z);
               int rgb = colorOf(g, id, colors, cache);
               if (rgb != EMPTY) {
                  c = shade(rgb, 1.0 - Math.min(0.45, z * 0.07));
                  break;
               }
            }

            out[(h - 1 - y) * w + (w - 1 - x)] = c;
         }
      }

      return new Picture(w, h, out);
   }

   public static Picture top(BlockGrid g, ColorSource colors) {
      int w = g.width();
      int h = g.height();
      int l = g.length();
      int[] out = new int[w * l];
      Map<Integer, Integer> cache = new HashMap<>();
      for (int x = 0; x < w; x++) {
         for (int z = 0; z < l; z++) {
            int c = EMPTY;
            for (int y = h - 1; y >= 0; y--) {
               int rgb = colorOf(g, g.id(x, y, z), colors, cache);
               if (rgb != EMPTY) {
                  c = shade(rgb, 0.55 + 0.45 * (y + 1) / h);
                  break;
               }
            }

            out[(l - 1 - z) * w + (w - 1 - x)] = c;
         }
      }

      return new Picture(w, l, out);
   }

   private static int colorOf(BlockGrid g, int id, ColorSource colors, Map<Integer, Integer> cache) {
      Integer known = cache.get(id);
      if (known != null) {
         return known;
      }

      BlockStateString s = BlockStateString.parse(g.palette().get(id));
      int rgb;
      if (s.isAir() || s.isVoid()) {
         rgb = EMPTY;
      } else {
         rgb = colors.rgb(s.block());
         if (rgb < 0) {
            rgb = 0x8A8A8A;
         }
      }

      cache.put(id, rgb);
      return rgb;
   }

   private static int shade(int rgb, double f) {
      int r = (int)Math.min(255, ((rgb >> 16) & 255) * f);
      int gg = (int)Math.min(255, ((rgb >> 8) & 255) * f);
      int b = (int)Math.min(255, (rgb & 255) * f);
      return r << 16 | gg << 8 | b;
   }
}
