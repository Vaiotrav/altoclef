package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Activity tab and the toast stack must fit at GUI scales 2-4 on a 2560x1440 screen (and on small windows). */
class LayoutTest {
   private static final int[][] SCREENS = {{1280, 720}, {854, 480}, {640, 360}, {512, 288}, {427, 240}};

   @Test
   void activityTabFits() {
      for (int[] s : SCREENS) {
         ActivityLayout l = ActivityLayout.of(s[0], s[1]);
         String at = s[0] + "x" + s[1];
         assertTrue(l.listX + l.listW <= s[0] - ActivityLayout.MARGIN, at);
         assertTrue(l.footerY + ActivityLayout.FOOTER_H <= s[1], at + " footer");
         assertTrue(l.visibleRows >= 10, at + " rows " + l.visibleRows);
         assertTrue(l.searchW >= 80, at + " search box " + l.searchW);
         assertEquals(l.listX + l.listW, l.clearX + ActivityLayout.CLEAR_W, at + " clear button lines up with the list");
         assertTrue(l.textWidth(42) >= 140, at + " text width");
         if (l.hasRightPanel()) {
            assertTrue(l.rightX + l.rightW <= s[0] - ActivityLayout.MARGIN + 1, at);
         }
      }
   }

   @Test
   void rowHitTesting() {
      ActivityLayout l = ActivityLayout.of(640, 360);
      assertEquals(0, l.rowAt(l.listX + 5, l.rowY(0)));
      assertEquals(2, l.rowAt(l.listX + 5, l.rowY(2) + ActivityLayout.LINE_H - 1));
      assertEquals(-1, l.rowAt(l.listX - 1, l.rowY(0)));
      assertEquals(-1, l.rowAt(l.listX + 5, l.rowY(l.visibleRows)));
   }

   @Test
   void threeToastsFitTopRight() {
      for (int[] s : SCREENS) {
         assertEquals(s[0] - ToastLayout.EDGE, Math.round(ToastLayout.x(s[0], 1F) + ToastLayout.WIDTH), "right edge");
         assertEquals(s[0], Math.round(ToastLayout.x(s[0], 0F)), "slides in from the edge");
         float bottom = ToastLayout.y(ToastLayout.MAX_VISIBLE - 1) + ToastLayout.HEIGHT;
         assertTrue(bottom <= s[1] / 2F, "three toasts take at most the top half at " + s[0] + "x" + s[1]);
         assertTrue(ToastLayout.WIDTH <= s[0] / 2, "a toast takes at most half the width");
      }

      assertTrue(ToastLayout.HEIGHT <= ToastLayout.SLOT, "one vanilla toast slot each");
      assertTrue(ToastLayout.DETAIL_Y + 9 <= ToastLayout.HEIGHT, "detail line inside the card");
   }

   @Test
   void fade() {
      assertEquals(0xFF123456, ToastLayout.fade(0xFF123456, 1F));
      assertEquals(0x80123456, ToastLayout.fade(0xFF123456, 0.5F + 0.001F));
      assertEquals(0x00123456, ToastLayout.fade(0xFF123456, -1F));
      assertEquals(0x73101215, ToastLayout.fade(ToastLayout.BACKGROUND, 0.5F));
   }

   @Test
   void toastTextFitting() {
      java.util.function.ToIntFunction<String> mono = t -> t.length() * 6;
      int chars = ToastLayout.textWidth() / 6;
      ToastLayout.Fitted plain = ToastLayout.fit(ToastSpec.of(Level.INFO, "Bot stopped", ""), mono);
      assertEquals(ToastLayout.TITLE_Y_ALONE, plain.titleY(), "a title alone is centred");
      assertEquals(null, plain.hint());
      ToastLayout.Fitted two = ToastLayout.fit(ToastSpec.of(Level.ATTENTION, "Unfinished job: @build house",
         "Go to the End to resume it\nOr @resume anyway to start it here."), mono);
      assertEquals(ToastLayout.TITLE_Y, two.titleY());
      assertEquals("Go to the End to resume it", two.detail(), "only the first detail line");
      ToastLayout.Fitted hinted = ToastLayout.fit(new ToastSpec(ToastSpec.ERROR, Level.ERROR, "Something went wrong", "See Activity", "x3"), mono);
      assertEquals("x3", hinted.hint());
      assertEquals(ToastLayout.WIDTH - ToastLayout.TEXT_RIGHT - 12, hinted.hintX());
      assertTrue(hinted.hintX() >= ToastLayout.TEXT_X + mono.applyAsInt(hinted.title()) + ToastLayout.HINT_GAP, "title and hint do not touch");
      String longTitle = "x".repeat(chars + 10);
      ToastLayout.Fitted cut = ToastLayout.fit(ToastSpec.of(Level.INFO, longTitle, longTitle), mono);
      assertTrue(cut.title().endsWith(ToastText.ELLIPSIS) && mono.applyAsInt(cut.title()) <= ToastLayout.textWidth());
      assertTrue(cut.detail().endsWith(ToastText.ELLIPSIS) && mono.applyAsInt(cut.detail()) <= ToastLayout.textWidth());
   }
}
