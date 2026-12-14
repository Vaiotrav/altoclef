package adris.altoclef.design.gen;

/** Smooth value noise in 3D (0..1), for patches of moss, cracks and colour that look natural instead of speckled. */
public final class Noise {
   private final long seed;
   private final double scale;

   /** @param scale roughly the patch size in blocks */
   public Noise(long seed, double scale) {
      this.seed = seed;
      this.scale = Math.max(0.5, scale);
   }

   private static double smooth(double t) {
      return t * t * (3 - 2 * t);
   }

   private double lattice(int x, int y, int z) {
      return Rng.unit(this.seed, x, y, z);
   }

   private double raw(double x, double y, double z) {
      int x0 = (int)Math.floor(x);
      int y0 = (int)Math.floor(y);
      int z0 = (int)Math.floor(z);
      double fx = smooth(x - x0);
      double fy = smooth(y - y0);
      double fz = smooth(z - z0);
      double c000 = this.lattice(x0, y0, z0);
      double c100 = this.lattice(x0 + 1, y0, z0);
      double c010 = this.lattice(x0, y0 + 1, z0);
      double c110 = this.lattice(x0 + 1, y0 + 1, z0);
      double c001 = this.lattice(x0, y0, z0 + 1);
      double c101 = this.lattice(x0 + 1, y0, z0 + 1);
      double c011 = this.lattice(x0, y0 + 1, z0 + 1);
      double c111 = this.lattice(x0 + 1, y0 + 1, z0 + 1);
      double x00 = c000 + (c100 - c000) * fx;
      double x10 = c010 + (c110 - c010) * fx;
      double x01 = c001 + (c101 - c001) * fx;
      double x11 = c011 + (c111 - c011) * fx;
      double y0v = x00 + (x10 - x00) * fy;
      double y1v = x01 + (x11 - x01) * fy;
      return y0v + (y1v - y0v) * fz;
   }

   /** Two octaves, 0..1 (mostly 0.2..0.8). */
   public double at(double x, double y, double z) {
      double s = 1.0 / this.scale;
      double a = this.raw(x * s, y * s, z * s);
      double b = this.raw(x * s * 2.3 + 17.1, y * s * 2.3 + 5.7, z * s * 2.3 + 11.3);
      return (a * 2 + b) / 3;
   }
}
