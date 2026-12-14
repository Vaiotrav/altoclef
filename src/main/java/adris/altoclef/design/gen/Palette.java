package adris.altoclef.design.gen;

import java.util.ArrayList;
import java.util.List;

/**
 * Weighted materials that clump into natural patches: each material's chance at a block is its weight raised or lowered
 * by its own smooth noise, so moss, cracks and odd stones come in patches like on old walls instead of salt and pepper.
 */
public final class Palette {
   private final List<Mat> mats = new ArrayList<>();
   private final List<Double> weights = new ArrayList<>();
   private final List<Noise> noises = new ArrayList<>();
   private final long seed;
   private final double clump;

   /**
    * @param seed  design seed
    * @param patch patch size in blocks
    * @param clump how strongly materials gather in patches (0 = evenly mixed, 3 = clear patches)
    */
   public Palette(long seed, double patch, double clump, Object... matsAndWeights) {
      this.seed = seed;
      this.clump = clump;
      for (int i = 0; i + 1 < matsAndWeights.length; i += 2) {
         Mat m = (Mat)matsAndWeights[i];
         double w = ((Number)matsAndWeights[i + 1]).doubleValue();
         this.mats.add(m);
         this.weights.add(w);
         this.noises.add(new Noise(Rng.mix(seed * 31 + m.full().hashCode()), patch));
      }

      if (this.mats.isEmpty()) {
         throw new IllegalArgumentException("Empty palette");
      }
   }

   public static Palette of(Mat only) {
      return new Palette(0, 4, 0, only, 1);
   }

   public Mat pick(int x, int y, int z) {
      int n = this.mats.size();
      if (n == 1) {
         return this.mats.get(0);
      }

      double[] w = new double[n];
      double total = 0;
      for (int i = 0; i < n; i++) {
         double noise = this.noises.get(i).at(x, y, z);
         w[i] = this.weights.get(i) * Math.exp(this.clump * (noise - 0.5) * 2);
         total += w[i];
      }

      double u = Rng.unit(this.seed, x, y, z) * total;
      for (int i = 0; i < n; i++) {
         u -= w[i];
         if (u < 0) {
            return this.mats.get(i);
         }
      }

      return this.mats.get(n - 1);
   }

   /** The material with the biggest weight (for trims that should stay plain). */
   public Mat main() {
      int best = 0;
      for (int i = 1; i < this.mats.size(); i++) {
         if (this.weights.get(i) > this.weights.get(best)) {
            best = i;
         }
      }

      return this.mats.get(best);
   }

   /**
    * Palettes by height: {@link #pick} blends from one band to the next with a ragged edge, so a mossy base fades into
    * plain upper courses.
    */
   public static final class Banded {
      private final Palette[] bands;
      private final Noise edge;
      private final long seed;

      public Banded(long seed, Palette... bottomToTop) {
         this.bands = bottomToTop;
         this.edge = new Noise(Rng.mix(seed ^ 0x5DEECE66DL), 3);
         this.seed = seed;
      }

      /** @param t height from 0 (bottom) to 1 (top) */
      public Mat pick(int x, int y, int z, double t) {
         if (this.bands.length == 1) {
            return this.bands[0].pick(x, y, z);
         }

         double jittered = t + (this.edge.at(x, y * 0.5, z) - 0.5) * 0.35;
         double pos = Math.max(0, Math.min(this.bands.length - 1, jittered * (this.bands.length - 1)));
         int i = (int)Math.floor(pos);
         double f = pos - i;
         if (i < this.bands.length - 1 && Rng.unit(this.seed ^ 0x2545F4914F6CDD1DL, x, y, z) < f) {
            i++;
         }

         return this.bands[i].pick(x, y, z);
      }

      public Palette band(int i) {
         return this.bands[Math.max(0, Math.min(this.bands.length - 1, i))];
      }
   }
}
