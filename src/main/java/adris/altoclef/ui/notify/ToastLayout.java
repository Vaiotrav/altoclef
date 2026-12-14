package adris.altoclef.ui.notify;

import java.util.function.ToIntFunction;

/**
 * Size, spacing and colours of AltoClef's compact toast, in GUI pixels. The in-game toast ({@link ActivityToast}) and
 * the Java2D mock (docs/quiet-ui) both draw from these numbers. Pure Java.
 *
 * <pre>
 *  +--------------------------------------------+   4 px from the top and right screen edges
 *  || Done: @get furnace 1             +2 more  |   title in the level colour, dim hint on the right
 *  || Finished in 20 s                          |   detail line, light grey
 *  +--------------------------------------------+   26 px high, stacked every 32 px (Minecraft's toast slot)
 * </pre>
 */
public final class ToastLayout {
   public static final int WIDTH = 180;
   public static final int HEIGHT = 26;
   /** Minecraft's toast slot height: the manager stacks toasts in 32 px slots. */
   public static final int SLOT = 32;
   /** Gap between the toasts and the top/right edges of the screen. */
   public static final int EDGE = 4;
   /** At most this many AltoClef toasts at once; a new kind pushes out the oldest. */
   public static final int MAX_VISIBLE = 3;
   /** The level-coloured bar on the left, inside the border. */
   public static final int ACCENT_X = 1;
   public static final int ACCENT_W = 2;
   public static final int TEXT_X = 8;
   public static final int TEXT_RIGHT = 6;
   public static final int TITLE_Y = 5;
   public static final int DETAIL_Y = 15;
   /** Title position when there is no detail line: centred. */
   public static final int TITLE_Y_ALONE = 9;
   /** Space between the title and the hint on its right. */
   public static final int HINT_GAP = 6;
   public static final int BACKGROUND = 0xE6101215;
   public static final int BORDER = 0xFF2E333B;
   public static final int DETAIL_COLOR = 0xFFC8CCD2;
   public static final int HINT_COLOR = 0xFF8A9099;
   /** Fade in/out over Minecraft's 600 ms slide: alpha follows the visible portion. */
   public static final float MIN_ALPHA = 0.04F;

   private ToastLayout() {
   }

   /**
    * A toast's text fitted to the card: the title (ellipsized, leaving room for the hint), the dim hint on the right of
    * the title row (null when none) and the detail line (empty when none: the title is then centred).
    */
   public record Fitted(String title, int titleY, String hint, int hintX, String detail) {
   }

   /** Fit {@code spec}'s text to the card; {@code width} is the font width of a string. */
   public static Fitted fit(ToastSpec spec, ToIntFunction<String> width) {
      int textW = textWidth();
      String hint = spec.hint() == null || spec.hint().isBlank() ? null : ToastText.ellipsize(spec.hint(), textW / 3, width);
      int hintW = hint == null ? 0 : width.applyAsInt(hint);
      int titleW = hint == null ? textW : textW - hintW - HINT_GAP;
      String title = ToastText.ellipsize(ToastText.firstLine(spec.title()), titleW, width);
      String detail = ToastText.ellipsize(ToastText.firstLine(spec.detail()), textW, width);
      return new Fitted(title, detail.isEmpty() ? TITLE_Y_ALONE : TITLE_Y, hint, WIDTH - TEXT_RIGHT - hintW, detail);
   }

   /** Width available for the title/detail text. */
   public static int textWidth() {
      return WIDTH - TEXT_X - TEXT_RIGHT;
   }

   /** Left edge of a toast for a screen {@code screenWidth} wide while {@code portion} (0..1) of it has slid in. */
   public static float x(int screenWidth, float portion) {
      return screenWidth - (WIDTH + EDGE) * portion;
   }

   /** Top edge of a toast in Minecraft's toast slot {@code slot} (0 = top). */
   public static float y(int slot) {
      return EDGE + slot * SLOT;
   }

   /** {@code argb} with its alpha multiplied by {@code alpha} (0..1). */
   public static int fade(int argb, float alpha) {
      int a = Math.round((argb >>> 24) * Math.max(0F, Math.min(1F, alpha)));
      return a << 24 | argb & 0xFFFFFF;
   }
}
