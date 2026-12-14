package adris.altoclef.ui.notify;

/**
 * Geometry and colours of the H screen's Activity tab, in GUI pixels, from the screen size. The screen
 * ({@code ActivityScreen}) and the Java2D mock (docs/quiet-ui) both use it. Same split as the other H-screen tabs: the
 * list on the left ({@link #leftW} wide), the status panel on the right. Pure Java.
 */
public final class ActivityLayout {
   public static final int MARGIN = 6;
   /** {@code ScreenTabs.addRow} returns this far below its y. */
   public static final int TAB_ROW = 20;
   public static final int BOX_H = 18;
   public static final int BUTTON_H = 20;
   public static final int FILTER_W = 92;
   public static final int CLEAR_W = 44;
   public static final int GAP = 2;
   /** One text row of the list. */
   public static final int LINE_H = 10;
   /** Inner padding of the list box. */
   public static final int PAD = 3;
   public static final int ACCENT_W = 2;
   /** Entries with more rows than this are collapsed to COLLAPSE_AFTER - 1 rows plus a "more" row. */
   public static final int COLLAPSE_AFTER = 4;
   /** Stack trace lines shown when an error entry is expanded. */
   public static final int MAX_DETAIL_LINES = 40;
   public static final int FOOTER_H = 12;
   /** Same translucent black as the other tabs' lists and panels. */
   public static final int LIST_BG = 0x90000000;
   public static final int PANEL_BG = 0x90000000;
   public static final int HOVER_BG = 0x26FFFFFF;
   public static final int SEPARATOR = 0x22FFFFFF;
   public static final int TIME_COLOR = 0xFF7C8088;
   public static final int BODY_COLOR = 0xFFD6D6D6;
   public static final int MORE_COLOR = 0xFF8FB8FF;
   public static final int MORE_HOVER_COLOR = 0xFFC8DCFF;
   public static final int MUTED = 0xFFA0A0A0;
   public static final int STATUS_COLOR = 0xFFFFFF80;
   public static final int EMPTY_COLOR = 0xFFC0C0C0;

   /** The notes under the legend in the right-hand panel, one paragraph each. */
   public static final String[] PANEL_NOTES = {
      "Toasts (top right) show replies to your commands, finished tasks, what the bot needs from you, and errors. "
         + "Everything else waits here.",
      "The game log (logs/latest.log) has all of it too.",
      "Old chat lines back: chatMessages true in altoclef_settings.json."
   };

   public final int width;
   public final int height;
   public final int leftW;
   public final int rightX;
   public final int rightW;
   public final int tabY;
   public final int toolbarY;
   public final int searchW;
   public final int filterX;
   public final int clearX;
   public final int listX;
   public final int listY;
   public final int listW;
   public final int listH;
   public final int visibleRows;
   public final int footerY;

   private ActivityLayout(int width, int height) {
      this.width = width;
      this.height = height;
      // Same formula as CommandScreen / DepotScreen, so the tab row stays put when switching tabs.
      this.leftW = Math.max(200, Math.min((int)(width * 0.62), width - 170));
      this.rightX = MARGIN * 2 + this.leftW;
      this.rightW = width - this.rightX - MARGIN;
      this.tabY = MARGIN;
      this.toolbarY = this.tabY + TAB_ROW;
      this.clearX = MARGIN + this.leftW - CLEAR_W;
      this.filterX = this.clearX - GAP - FILTER_W;
      this.searchW = this.filterX - GAP - MARGIN;
      this.listX = MARGIN;
      // Same rhythm as the Commands tab: tabs, then the search row, then the list.
      this.listY = this.toolbarY + 22;
      this.listW = this.leftW;
      int bottom = height - MARGIN - FOOTER_H;
      this.visibleRows = Math.max(3, (bottom - this.listY - PAD * 2) / LINE_H);
      this.listH = this.visibleRows * LINE_H + PAD * 2;
      this.footerY = this.listY + this.listH + 3;
   }

   public static ActivityLayout of(int width, int height) {
      return new ActivityLayout(width, height);
   }

   /** Whether there is room for the right-hand panel (same rule as the other tabs). */
   public boolean hasRightPanel() {
      return this.rightW >= 60;
   }

   /** Wrap width of an entry's tooltip. */
   public int tooltipWidth() {
      return Math.max(150, Math.min(320, this.width / 2));
   }

   /** x of the level bar of each entry. */
   public int accentX() {
      return this.listX + PAD;
   }

   /** x of the time column. */
   public int timeX() {
      return this.accentX() + ACCENT_W + 4;
   }

   /** x of the message text; {@code timeWidth} is the font width of "00:00:00". */
   public int textX(int timeWidth) {
      return this.timeX() + timeWidth + 6;
   }

   /** Width for the message text (the scrollbar keeps 4 px on the right). */
   public int textWidth(int timeWidth) {
      return this.listX + this.listW - PAD - 4 - this.textX(timeWidth);
   }

   /** y of visible row {@code i} (0 = top of the list). */
   public int rowY(int i) {
      return this.listY + PAD + i * LINE_H;
   }

   /** Visible row index at {@code my}, or -1. */
   public int rowAt(double mx, double my) {
      if (mx < this.listX || mx >= this.listX + this.listW || my < this.listY + PAD || my >= this.listY + PAD + this.visibleRows * LINE_H) {
         return -1;
      }

      return (int)((my - this.listY - PAD) / LINE_H);
   }
}
