package adris.altoclef.ui.autopilot.layout;

/** Colours (ARGB) and spacing shared by the game screen and the PNG mockups. */
public final class Theme {
   public static final int SHADE = 0x88000000;
   public static final int PANEL = 0xF2111820;
   public static final int PANEL_BORDER = 0xFF2E3A48;
   public static final int HEADER = 0xFF17202A;
   public static final int CARD = 0xFF19222C;
   public static final int CARD_BORDER = 0xFF2B3644;
   public static final int CARD_HIGHLIGHT = 0xFF1E2B3A;
   public static final int ROW_HOVER = 0x18FFFFFF;
   public static final int ROW_SELECTED = 0x304EA8FF;
   public static final int TEXT = 0xFFEEF2F6;
   public static final int TEXT_DIM = 0xFFA7B2BE;
   public static final int TEXT_FAINT = 0xFF6F7B88;
   public static final int GREEN = 0xFF3DD68C;
   public static final int GREEN_DARK = 0xFF1E7F50;
   public static final int BLUE = 0xFF4EA8FF;
   public static final int AMBER = 0xFFFFB547;
   public static final int RED = 0xFFFF6B6B;
   public static final int GOLD = 0xFFFFD866;
   public static final int TRACK = 0xFF27313C;
   public static final int TOOLTIP_WIDTH = 220;

   public static final int PAD = 8;
   public static final int GAP = 4;
   public static final int BUTTON_H = 18;
   public static final int LINE = 10;
   public static final int HEADER_H = 24;
   public static final int TABS_H = 18;
   public static final int MAX_PANEL_W = 820;
   public static final int MAX_PANEL_H = 480;

   private Theme() {
   }

   /** Same colour with another alpha (0..255). */
   public static int alpha(int argb, int alpha) {
      return (alpha & 0xFF) << 24 | argb & 0xFFFFFF;
   }

   /** Mix two colours; t = 0 gives a, 1 gives b. */
   public static int mix(int a, int b, double t) {
      double u = Math.max(0, Math.min(1, t));
      int ca = a >>> 24;
      int ra = a >> 16 & 0xFF;
      int ga = a >> 8 & 0xFF;
      int ba = a & 0xFF;
      int cb = b >>> 24;
      int rb = b >> 16 & 0xFF;
      int gb = b >> 8 & 0xFF;
      int bb = b & 0xFF;
      return (int)Math.round(ca + (cb - ca) * u) << 24 | (int)Math.round(ra + (rb - ra) * u) << 16
         | (int)Math.round(ga + (gb - ga) * u) << 8 | (int)Math.round(ba + (bb - ba) * u);
   }
}
