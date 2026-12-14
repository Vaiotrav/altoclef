package adris.altoclef.design.gen;

/**
 * A small seeded random source (SplitMix64) whose sequence never changes between Java versions, so the same seed always
 * gives the same design. Also stateless per-position hashes for textures that must not depend on generation order.
 */
public final class Rng {
   private long state;

   public Rng(long seed) {
      this.state = seed;
   }

   public static long mix(long z) {
      z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
      z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
      return z ^ (z >>> 31);
   }

   public long nextLong() {
      this.state += 0x9E3779B97F4A7C15L;
      return mix(this.state);
   }

   /** 0 (inclusive) to n (exclusive). */
   public int nextInt(int n) {
      if (n <= 1) {
         return 0;
      }

      return (int)Math.floorMod(this.nextLong(), (long)n);
   }

   /** lo to hi, both inclusive. */
   public int range(int lo, int hi) {
      return hi <= lo ? lo : lo + this.nextInt(hi - lo + 1);
   }

   public double nextDouble() {
      return (this.nextLong() >>> 11) * 0x1.0p-53;
   }

   public boolean chance(double p) {
      return this.nextDouble() < p;
   }

   /** An independent stream for one part of a design (adding parts elsewhere doesn't shift this one). */
   public Rng fork(String part) {
      return new Rng(mix(this.state ^ mix(part.hashCode() * 0x9E3779B97F4A7C15L)));
   }

   public <T> T pick(T[] options) {
      return options[this.nextInt(options.length)];
   }

   /** A hash of a seed and a position. */
   public static long hash(long seed, int x, int y, int z) {
      long h = mix(seed + 0x9E3779B97F4A7C15L);
      h = mix(h ^ x * 0xC2B2AE3D27D4EB4FL);
      h = mix(h ^ y * 0x165667B19E3779F9L);
      return mix(h ^ z * 0x27D4EB2F165667C5L);
   }

   /** 0 (inclusive) to 1 (exclusive), fixed for a seed and position. */
   public static double unit(long seed, int x, int y, int z) {
      return (hash(seed, x, y, z) >>> 11) * 0x1.0p-53;
   }
}
