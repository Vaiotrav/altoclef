package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.History;
import java.util.Map;

/** Farms: what each farm makes, when it was emptied, Collect now. */
final class FarmsView {
   static final int CARD_H = 56;

   private FarmsView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      int y = a.y();
      int registered = 0;
      long nextDue = Long.MAX_VALUE;
      for (FarmRecord f : m.farms) {
         if (f.registered) {
            registered++;
            nextDue = Math.min(nextDue, dueAt(f, m));
         }
      }

      c.bold(a.x(), y + 4, "Farms", Theme.TEXT);
      int right = a.right();
      El all = c.buttonLeftOf(right, y, 18, "Collect all", Icon.DOWN, "farm:collect:all", registered == 0 ? "No farm in use yet" : "Empty every farm now and store the loot",
         Paint.Style.PRIMARY);
      all.enabled(registered > 0 && m.inWorld);
      right = all.rect.x() - 4;
      El add = c.buttonLeftOf(right, y, 18, "Add farm here", Icon.PLUS, "farm:add",
         "Stand inside your own farm and press this: I find its chests within 8 blocks and empty them from now on", Paint.Style.SECONDARY);
      add.enabled(m.inWorld);
      right = add.rect.x() - 4;
      String summary = m.farms.isEmpty() ? "" : registered + (registered == 1 ? " farm in use" : " farms in use")
         + (nextDue == Long.MAX_VALUE ? "" : nextDue <= m.now ? " · one is due now" : " · next in " + minutes(nextDue - m.now));
      int sx = a.x() + c.m.boldWidth("Farms") + 8;
      c.textFit(sx, y + 4, right - sx - 6, summary, Theme.TEXT_DIM);
      y += 26;
      if (m.farms.isEmpty()) {
         PlanView.empty(c, new Rect(a.x(), y, a.w(), a.bottom() - y), "No farms yet",
            "Get a farm from the Catalog and build it, or stand in your own farm and press Add farm here.", "Open the Catalog", "tab:catalog");
         return;
      }

      Rect vp = new Rect(a.x(), y, a.w(), a.bottom() - y);
      Canvas s = c.beginScroll("farms", vp, v);
      int w = vp.w() - Canvas.SCROLL_GUTTER;
      int fy = vp.y();
      for (FarmRecord f : m.farms) {
         card(s, new Rect(vp.x(), fy, w, CARD_H), f, m, v);
         fy += CARD_H + 4;
      }

      s.endScroll(fy - vp.y());
   }

   private static void card(Canvas c, Rect r, FarmRecord f, UiModel m, ViewState v) {
      c.card(r);
      String icon = f.outputPerHour.isEmpty() ? (f.lastHaul.isEmpty() ? "hopper" : f.lastHaul.keySet().iterator().next()) : f.outputPerHour.keySet().iterator().next();
      c.item(r.x() + 8, r.y() + 8, icon);
      int bx = r.right() - 8;
      int by = r.y() + 7;
      String remove = "farm:remove:" + f.id;
      boolean armed = v.confirming(remove, c.now);
      bx = c.buttonLeftOf(bx, by, 16, armed ? "Sure?" : "Remove", armed ? null : Icon.CROSS, remove,
         armed ? "Click again to forget this farm (its blocks stay)" : "Forget this farm (its blocks stay; click twice)", Paint.Style.DANGER).rect.x() - 4;
      El collect = c.buttonLeftOf(bx, by, 16, "Collect now", Icon.DOWN, "farm:collect:" + f.id, f.registered ? "Empty this farm now and store the loot" : "Build it first",
         Paint.Style.SECONDARY);
      collect.enabled(f.registered && m.inWorld);
      bx = collect.rect.x() - 6;
      int tx = r.x() + 30;
      c.textFit(tx, r.y() + 8, bx - tx, f.name == null || f.name.isBlank() ? f.id : f.name, Theme.TEXT, true);
      String line;
      int color = Theme.TEXT_DIM;
      if (!f.registered) {
         line = "Not in use yet: it gets built first (Farms goal).";
         color = Theme.AMBER;
      } else {
         long due = dueAt(f, m);
         line = f.containers.size() + (f.containers.size() == 1 ? " chest" : " chests") + " · "
            + (f.lastCollectedMs <= 0 ? "never emptied" : "emptied " + History.ago(f.lastCollectedMs, m.now)) + " · "
            + (due <= m.now ? "due now" : "next in " + minutes(due - m.now));
      }

      c.textFit(tx, r.y() + 19, bx - tx, line, color);
      int y = r.y() + 34;
      int x = tx;
      if (!f.outputPerHour.isEmpty()) {
         x = items(c, x, y, r.right() - 8, "Makes", f.outputPerHour, true);
      }

      if (!f.lastHaul.isEmpty()) {
         x = items(c, x + (x == tx ? 0 : 10), y, r.right() - 8, "Last haul", toDouble(f.lastHaul), false);
      }

      if (x == tx) {
         c.text(tx, y + 4, f.registered ? "What it makes shows up after the first collection." : "", Theme.TEXT_FAINT);
      }
   }

   private static Map<String, Double> toDouble(Map<String, Integer> m) {
      Map<String, Double> out = new java.util.LinkedHashMap<>();
      m.forEach((k, val) -> out.put(k, val.doubleValue()));
      return out;
   }

   /** Item icons with numbers; returns the x after them. */
   private static int items(Canvas c, int x, int y, int right, String label, Map<String, Double> items, boolean perHour) {
      c.text(x, y + 4, label + ":", Theme.TEXT_FAINT);
      x += c.m.width(label + ":") + 4;
      int shown = 0;
      for (Map.Entry<String, Double> e : items.entrySet()) {
         String n = perHour ? fmt(e.getValue()) + "/h" : String.valueOf(Math.round(e.getValue()));
         int w = 18 + c.m.width(n) + 6;
         if (x + w > right || shown == 5) {
            c.text(x, y + 4, "...", Theme.TEXT_FAINT);
            return x + 10;
         }

         c.item(x, y, e.getKey()).tip(ItemNames.pretty(e.getKey()) + ": " + n + (perHour ? " (per hour)" : ""));
         c.text(x + 18, y + 4, n, Theme.TEXT);
         x += w;
         shown++;
      }

      return x;
   }

   static long dueAt(FarmRecord f, UiModel m) {
      int every = f.collectEveryMinutes > 0 ? f.collectEveryMinutes : m.farmCollectMinutes;
      return f.lastCollectedMs <= 0 ? m.now : f.lastCollectedMs + every * 60_000L;
   }

   static String minutes(long ms) {
      long min = Math.max(1, (ms + 59_999) / 60_000);
      return min < 60 ? min + " min" : min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min");
   }

   static String fmt(double v) {
      return v >= 100 ? String.valueOf(Math.round(v)) : v >= 10 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
   }
}
