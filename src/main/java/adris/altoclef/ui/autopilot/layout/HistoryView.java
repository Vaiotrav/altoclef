package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.state.History;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import java.util.ArrayList;
import java.util.List;

/** History: plain sentences, newest first, with a filter for what got done and for problems. */
final class HistoryView {
   private HistoryView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      int y = a.y();
      int x = a.x();
      x = c.chip(x, y, "All", v.historyFilter.equals("all"), "hist:all", "Everything").rect.right() + 4;
      x = c.chip(x, y, "Done", v.historyFilter.equals("good"), "hist:good", "Only what got done").rect.right() + 4;
      c.chip(x, y, "Problems", v.historyFilter.equals("problems"), "hist:problems", "Only problems, fixes and skipped steps");
      List<HistoryEntry> shown = new ArrayList<>();
      for (HistoryEntry e : m.history) {
         boolean keep = switch (v.historyFilter) {
            case "good" -> e.kind == HistoryEntry.Kind.GOOD;
            case "problems" -> e.kind == HistoryEntry.Kind.WARN || e.kind == HistoryEntry.Kind.BAD;
            default -> true;
         };
         if (keep) {
            shown.add(e);
         }
      }

      c.textAligned(a.x(), y + 3, a.w(), shown.size() + (shown.size() == 1 ? " line" : " lines") + " · saved in altoclef/autopilot.log", Theme.TEXT_FAINT, El.Align.RIGHT);
      y += 20;
      if (shown.isEmpty()) {
         PlanView.empty(c, new Rect(a.x(), y, a.w(), a.bottom() - y), "Nothing here yet", "What I do shows up here as plain sentences.", null, null);
         return;
      }

      Rect vp = new Rect(a.x(), y, a.w(), a.bottom() - y);
      Canvas s = c.beginScroll("history", vp, v);
      int w = vp.w() - Canvas.SCROLL_GUTTER;
      int ty = vp.y();
      int textX = vp.x() + 12 + 62;
      int textW = vp.x() + w - textX;
      boolean odd = false;
      for (HistoryEntry e : shown) {
         List<String> lines = Text.wrap(c.m, e.text, textW, 3);
         int h = Math.max(1, lines.size()) * 10 + 5;
         if (odd) {
            s.fill(new Rect(vp.x(), ty, w, h), 0x0CFFFFFF);
         }

         odd = !odd;
         s.icon(vp.x() + 2, ty + 3, icon(e.kind), color(e.kind));
         s.text(vp.x() + 12, ty + 3, History.ago(e.time, m.now), Theme.TEXT_FAINT);
         s.paragraph(textX, ty + 3, textW, e.text, e.kind == HistoryEntry.Kind.INFO ? Theme.TEXT_DIM : Theme.TEXT, 3);
         ty += h;
      }

      s.endScroll(ty - vp.y());
   }

   static Icon icon(HistoryEntry.Kind kind) {
      return switch (kind) {
         case INFO -> Icon.DOT;
         case GOOD -> Icon.CHECK;
         case WARN -> Icon.WARN;
         case BAD -> Icon.CROSS;
      };
   }

   static int color(HistoryEntry.Kind kind) {
      return switch (kind) {
         case INFO -> Theme.BLUE;
         case GOOD -> Theme.GREEN;
         case WARN -> Theme.AMBER;
         case BAD -> Theme.RED;
      };
   }
}
