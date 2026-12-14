package adris.altoclef.ui.autopilot.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * Adds elements to a {@link Scene}: shapes, text that is cut to fit, buttons with tooltips, and scroll areas (a child
 * canvas whose elements move with the scroll position and are clipped to the viewport).
 */
public final class Canvas {
   public static final int SCROLLBAR_W = 4;
   /** Room the content of a scroll area leaves for the scroll bar. */
   public static final int SCROLL_GUTTER = 7;

   public final Scene scene;
   public final Measure m;
   public final long now;
   private final Rect clip;
   private final List<El> collected;
   private final String scrollId;
   private final ViewState view;

   public Canvas(Scene scene, Measure m, long now) {
      this(scene, m, now, null, null, null, null);
   }

   private Canvas(Scene scene, Measure m, long now, Rect clip, List<El> collected, String scrollId, ViewState view) {
      this.scene = scene;
      this.m = m;
      this.now = now;
      this.clip = clip;
      this.collected = collected;
      this.scrollId = scrollId;
      this.view = view;
   }

   public El add(El e) {
      e.clip = this.clip;
      if (this.collected != null) {
         this.collected.add(e);
      } else {
         this.scene.add(e);
      }

      return e;
   }

   // ================================================================ shapes

   public El fill(Rect r, int color) {
      return this.add(new El(El.Kind.FILL, r).color(color));
   }

   public El gradient(Rect r, int top, int bottom) {
      El e = this.add(new El(El.Kind.GRADIENT, r).color(top));
      e.color2 = bottom;
      return e;
   }

   public El outline(Rect r, int color) {
      return this.add(new El(El.Kind.OUTLINE, r).color(color));
   }

   /** A card: background and border. */
   public void card(Rect r, int background, int border) {
      this.fill(r, background);
      this.outline(r, border);
   }

   public void card(Rect r) {
      this.card(r, Theme.CARD, Theme.CARD_BORDER);
   }

   public El hline(int x, int y, int w, int color) {
      return this.fill(new Rect(x, y, w, 1), color);
   }

   // ================================================================ text

   public int width(String s) {
      return this.m.width(s);
   }

   /** Text at (x, y), as wide as it is. */
   public El text(int x, int y, String s, int color) {
      return this.add(new El(El.Kind.TEXT, new Rect(x, y, this.m.width(s), 9)).color(color)).textOf(s);
   }

   public El bold(int x, int y, String s, int color) {
      El e = this.add(new El(El.Kind.TEXT, new Rect(x, y, this.m.boldWidth(s), 9)).color(color)).textOf(s);
      e.bold = true;
      return e;
   }

   /** Text cut to {@code w} with "...", and the whole text as tooltip when it was cut. */
   public El textFit(int x, int y, int w, String s, int color) {
      return this.textFit(x, y, w, s, color, false);
   }

   public El textFit(int x, int y, int w, String s, int color, boolean bold) {
      String full = s == null ? "" : s;
      String shown = bold ? Text.fitBold(this.m, full, w) : Text.fit(this.m, full, w);
      El e = this.add(new El(El.Kind.TEXT, new Rect(x, y, this.m.width(shown, bold), 9)).color(color)).textOf(shown);
      e.bold = bold;
      if (!shown.equals(full) && !full.isEmpty()) {
         e.tooltip = full;
      }

      return e;
   }

   /** Text placed by alignment inside {@code w} (cut to fit). */
   public El textAligned(int x, int y, int w, String s, int color, El.Align align) {
      String shown = Text.fit(this.m, s, w);
      int tw = this.m.width(shown);
      int tx = switch (align) {
         case LEFT -> x;
         case CENTER -> x + (w - tw) / 2;
         case RIGHT -> x + w - tw;
      };
      El e = this.add(new El(El.Kind.TEXT, new Rect(tx, y, tw, 9)).color(color)).textOf(shown);
      if (!shown.equals(s)) {
         e.tooltip = s;
      }

      return e;
   }

   /** Wrapped text; returns the y below it. */
   public int paragraph(int x, int y, int w, String s, int color, int maxLines) {
      return this.paragraph(x, y, w, s, color, maxLines, Theme.LINE);
   }

   public int paragraph(int x, int y, int w, String s, int color, int maxLines, int lineStep) {
      List<String> lines = Text.wrap(this.m, s, w, maxLines);
      boolean cut = Text.wrap(this.m, s, w).size() > lines.size();
      int yy = y;
      for (String line : lines) {
         El e = this.text(x, yy, line, color);
         if (cut) {
            e.tooltip = s;
         }

         yy += lineStep;
      }

      return yy;
   }

   public int lines(String s, int w, int maxLines) {
      return Text.wrap(this.m, s, w, maxLines).size();
   }

   // ================================================================ controls

   public int buttonWidth(String label, Icon icon) {
      int w = label == null || label.isEmpty() ? 0 : this.m.width(label);
      if (icon != null) {
         w += Icon.SIZE + (w > 0 ? 4 : 0);
      }

      return w + 12;
   }

   public El button(Rect r, String label, Icon icon, String action, String tooltip, Paint.Style style) {
      El e = new El(El.Kind.BUTTON, r).textOf(label == null ? "" : label).icon(icon).act(action).tip(tooltip).style(style);
      return this.add(e);
   }

   /** A button as wide as its label, at (x, y); returns it (its rect gives the width). */
   public El button(int x, int y, int h, String label, Icon icon, String action, String tooltip, Paint.Style style) {
      return this.button(new Rect(x, y, this.buttonWidth(label, icon), h), label, icon, action, tooltip, style);
   }

   /** A button whose right edge is at {@code right}. */
   public El buttonLeftOf(int right, int y, int h, String label, Icon icon, String action, String tooltip, Paint.Style style) {
      int w = this.buttonWidth(label, icon);
      return this.button(new Rect(right - w, y, w, h), label, icon, action, tooltip, style);
   }

   public El chip(int x, int y, String label, boolean on, String action, String tooltip) {
      return this.button(new Rect(x, y, this.buttonWidth(label, null) - 2, 14), label, null, action, tooltip, Paint.Style.CHIP).selected(on);
   }

   public El icon(int x, int y, Icon icon, int color) {
      return this.add(new El(El.Kind.ICON, new Rect(x, y, Icon.SIZE, Icon.SIZE)).icon(icon).color(color));
   }

   public El icon(int x, int y, Icon icon, int color, int scale) {
      return this.add(new El(El.Kind.ICON, new Rect(x, y, Icon.SIZE * scale, Icon.SIZE * scale)).icon(icon).color(color).scale(scale));
   }

   public El item(int x, int y, String item) {
      return this.item(x, y, item, 1);
   }

   public El item(int x, int y, String item, int scale) {
      El e = this.add(new El(El.Kind.ITEM, new Rect(x, y, 16 * scale, 16 * scale)).scale(scale));
      e.item = item;
      return e;
   }

   public El progress(Rect r, double value, int color) {
      El e = this.add(new El(El.Kind.PROGRESS, r).color(color));
      e.value = Math.max(0, Math.min(1, value));
      e.color2 = Theme.TRACK;
      return e;
   }

   /** A clickable list row (highlight on hover / when selected). Add it before the row's contents. */
   public El row(Rect r, String action, boolean selected, String tooltip) {
      return this.add(new El(El.Kind.ROW, r).act(action).selected(selected).tip(tooltip));
   }

   public El key(int x, int y, String key) {
      int w = Math.max(11, this.m.width(key) + 6);
      return this.add(new El(El.Kind.KEY, new Rect(x, y, w, 11)).textOf(key).color(Theme.TEXT));
   }

   /** A small coloured label with a background ("Running", "Tested"); returns its rectangle. */
   public Rect pill(int x, int y, String label, Icon icon, int color) {
      int w = this.m.width(label) + (icon == null ? 0 : Icon.SIZE + 3) + 8;
      Rect r = new Rect(x, y, w, 12);
      this.fill(r, Theme.alpha(color, 0x2E));
      this.outline(r, Theme.alpha(color, 0x90));
      int tx = x + 4;
      if (icon != null) {
         this.icon(tx, y + 2, icon, color);
         tx += Icon.SIZE + 3;
      }

      this.text(tx, y + 2, label, color);
      return r;
   }

   public int pillWidth(String label, Icon icon) {
      return this.m.width(label) + (icon == null ? 0 : Icon.SIZE + 3) + 8;
   }

   // ================================================================ scrolling

   /** A child canvas for a scroll area: add content at scroll 0, then call {@link #endScroll}. */
   public Canvas beginScroll(String id, Rect viewport, ViewState view) {
      return new Canvas(this.scene, this.m, this.now, viewport, new ArrayList<>(), id, view);
   }

   /** Place the collected content at the scroll position, clip it to the viewport, and add the scroll bar. */
   public void endScroll(int contentHeight) {
      if (this.collected == null) {
         return;
      }

      Rect vp = this.clip;
      int max = Math.max(0, contentHeight - vp.h());
      int s = Math.max(0, Math.min(max, this.view.scroll(this.scrollId)));
      this.view.scroll.put(this.scrollId, s);
      for (El e : this.collected) {
         e.rect = e.rect.withY(e.rect.y() - s);
         if (e.rect.intersects(vp)) {
            this.scene.add(e);
         }
      }

      this.scene.scrolls.add(new Scene.ScrollArea(this.scrollId, vp, contentHeight, s));
      if (max > 0) {
         El bar = new El(El.Kind.SCROLLBAR, new Rect(vp.right() - SCROLLBAR_W, vp.y(), SCROLLBAR_W, vp.h())).id(this.scrollId).act("scroll:" + this.scrollId);
         bar.value = (double)s / max;
         bar.color2 = (int)Math.round(1000.0 * vp.h() / contentHeight);
         bar.color = Theme.TEXT_FAINT;
         this.scene.add(bar);
      }
   }
}
