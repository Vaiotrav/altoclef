package adris.altoclef.design.gen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Picks the block whose texture colour is closest to a colour, in OKLab (which matches how different colours look).
 * With dithering, a colour between two blocks is drawn as a fixed pattern of both, like a newspaper photo.
 */
public final class ColorMatch {
   /** 4x4 ordered (Bayer) thresholds. */
   private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
   private final List<String> blocks = new ArrayList<>();
   private final List<double[]> labs = new ArrayList<>();
   private final List<Integer> rgbs = new ArrayList<>();
   private final boolean dither;
   private final Map<Integer, Choice> cache = new HashMap<>();

   private record Choice(int a, int b, double t) {
   }

   /**
    * @param blocks block ids to choose from
    * @param colors their texture colours; blocks without one are left out
    */
   public ColorMatch(List<String> blocks, ColorSource colors, boolean dither) {
      this.dither = dither;
      for (String id : blocks) {
         int rgb = colors.rgb(id);
         if (rgb >= 0 && !this.blocks.contains(id)) {
            this.blocks.add(id);
            this.rgbs.add(rgb);
            this.labs.add(Oklab.fromRgb(rgb));
         }
      }
   }

   public int size() {
      return this.blocks.size();
   }

   public List<String> blocks() {
      return List.copyOf(this.blocks);
   }

   public int colorOf(String block) {
      int i = this.blocks.indexOf(block);
      return i < 0 ? -1 : this.rgbs.get(i);
   }

   /** The closest block to a colour (0xRRGGBB). */
   public String nearest(int rgb) {
      return this.blocks.get(this.choose(rgb & 0xFFFFFF).a);
   }

   /** The block for a colour at a position on a face: the closest, or with dithering a pattern of the two that mix best. */
   public String pick(int rgb, int u, int v) {
      Choice c = this.choose(rgb & 0xFFFFFF);
      if (!this.dither || c.b < 0) {
         return this.blocks.get(c.a);
      }

      double threshold = (BAYER[(v & 3) * 4 + (u & 3)] + 0.5) / 16.0;
      return this.blocks.get(c.t > threshold ? c.b : c.a);
   }

   private Choice choose(int rgb) {
      Choice cached = this.cache.get(rgb);
      if (cached != null) {
         return cached;
      }

      if (this.blocks.isEmpty()) {
         throw new IllegalStateException("no block colours");
      }

      double[] lab = Oklab.fromRgb(rgb);
      int best = 0;
      double bestD = Double.MAX_VALUE;
      for (int i = 0; i < this.labs.size(); i++) {
         double d = Oklab.distance2(lab, this.labs.get(i));
         if (d < bestD) {
            bestD = d;
            best = i;
         }
      }

      int partner = -1;
      double partnerT = 0;
      if (this.dither && bestD > 1.0E-5) {
         // The second block whose mix with the closest one comes nearest to the colour.
         double[] a = this.labs.get(best);
         double bestMix = bestD * 0.55;
         for (int i = 0; i < this.labs.size(); i++) {
            if (i == best) {
               continue;
            }

            double[] b = this.labs.get(i);
            double ab = Oklab.distance2(a, b);
            if (ab < 1.0E-9 || ab > 0.09) {
               continue;
            }

            double t = ((lab[0] - a[0]) * (b[0] - a[0]) + (lab[1] - a[1]) * (b[1] - a[1]) + (lab[2] - a[2]) * (b[2] - a[2])) / ab;
            if (t < 0.12 || t > 0.88) {
               continue;
            }

            double[] mix = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
            double d = Oklab.distance2(lab, mix);
            if (d < bestMix) {
               bestMix = d;
               partner = i;
               partnerT = t;
            }
         }
      }

      Choice c = new Choice(best, partner, partnerT);
      this.cache.put(rgb, c);
      return c;
   }
}
