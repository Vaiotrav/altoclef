package adris.altoclef.catalog.core;

/** Size filter: by the larger side of the footprint. */
public enum SizeClass {
   SMALL("Small", "fits in 16 x 16"),
   MEDIUM("Medium", "up to 48 x 48"),
   LARGE("Large", "bigger than 48 x 48"),
   UNKNOWN("Unknown", "size shown after download");

   public final String label;
   public final String hint;

   SizeClass(String label, String hint) {
      this.label = label;
      this.hint = hint;
   }

   public static SizeClass of(int[] size) {
      if (size == null || size.length < 3 || size[0] <= 0 || size[2] <= 0) {
         return UNKNOWN;
      }

      int side = Math.max(size[0], size[2]);
      if (side <= 16) {
         return SMALL;
      }

      return side <= 48 ? MEDIUM : LARGE;
   }
}
