package adris.altoclef.design.gen;

/** sRGB to and from OKLab, a colour space where distances match how different colours look. */
public final class Oklab {
   private Oklab() {
   }

   public static double toLinear(int c8) {
      double c = c8 / 255.0;
      return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
   }

   public static int fromLinear(double l) {
      double c = l <= 0.0031308 ? 12.92 * l : 1.055 * Math.pow(Math.max(0, l), 1 / 2.4) - 0.055;
      return Math.max(0, Math.min(255, (int)Math.round(c * 255)));
   }

   /** {L, a, b} of a 0xRRGGBB colour. */
   public static double[] fromRgb(int rgb) {
      double r = toLinear((rgb >> 16) & 255);
      double g = toLinear((rgb >> 8) & 255);
      double b = toLinear(rgb & 255);
      double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
      double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
      double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
      return new double[]{
         0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
         1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
         0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
      };
   }

   /** 0xRRGGBB of an OKLab colour (clipped into sRGB). */
   public static int toRgb(double[] lab) {
      double l = lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2];
      double m = lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2];
      double s = lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2];
      l = l * l * l;
      m = m * m * m;
      s = s * s * s;
      double r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s;
      double g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s;
      double b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s;
      return fromLinear(r) << 16 | fromLinear(g) << 8 | fromLinear(b);
   }

   public static double distance2(double[] a, double[] b) {
      double dl = a[0] - b[0];
      double da = a[1] - b[1];
      double db = a[2] - b[2];
      return dl * dl + da * da + db * db;
   }
}
