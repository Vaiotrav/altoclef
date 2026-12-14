package adris.altoclef.ui.autopilot.layout;

/**
 * Lays out the whole Autopilot screen for a window of {@code width} x {@code height} GUI pixels: a centred panel with a
 * header, tabs, the tab's content and a footer with the keys. Pure: the same call makes the game screen and the PNG
 * mockups.
 */
public final class AutopilotLayout {
   public static final int FOOTER_H = 14;

   private AutopilotLayout() {
   }

   public static Scene build(UiModel model, ViewState view, Measure m, int width, int height) {
      Scene scene = new Scene(width, height);
      Canvas c = new Canvas(scene, m, model.now);
      int pw = Math.max(200, Math.min(width - 16, Theme.MAX_PANEL_W));
      int ph = Math.max(160, Math.min(height - 12, Theme.MAX_PANEL_H));
      Rect panel = new Rect((width - pw) / 2, (height - ph) / 2, pw, ph);
      scene.panel = panel;
      c.fill(panel, Theme.PANEL);
      header(c, panel, model, view);
      boolean tutorial = view.tutorialPage >= 0;
      int top = panel.y() + Theme.HEADER_H;
      if (!tutorial) {
         tabs(c, new Rect(panel.x() + 1, top, panel.w() - 2, Theme.TABS_H), model, view);
         top += Theme.TABS_H;
      }

      footer(c, new Rect(panel.x() + 1, panel.bottom() - FOOTER_H - 1, panel.w() - 2, FOOTER_H), model);
      Rect content = new Rect(panel.x() + Theme.PAD, top + 6, panel.w() - 2 * Theme.PAD, panel.bottom() - FOOTER_H - 5 - (top + 6));
      if (tutorial) {
         TutorialView.build(c, content, model, view);
      } else {
         switch (view.tab) {
            case HOME -> HomeView.build(c, content, model, view);
            case PLAN -> PlanView.build(c, content, model, view);
            case CATALOG -> CatalogView.build(c, content, model, view);
            case FARMS -> FarmsView.build(c, content, model, view);
            case HISTORY -> HistoryView.build(c, content, model, view);
         }
      }

      c.outline(panel, Theme.PANEL_BORDER);
      return scene;
   }

   private static void header(Canvas c, Rect panel, UiModel model, ViewState view) {
      Rect h = new Rect(panel.x() + 1, panel.y() + 1, panel.w() - 2, Theme.HEADER_H - 1);
      c.gradient(h, 0xFF1C2733, Theme.HEADER);
      c.hline(h.x(), h.bottom(), h.w(), Theme.PANEL_BORDER);
      c.item(h.x() + 5, h.y() + 3, "compass");
      int x = h.x() + 26;
      c.bold(x, h.y() + 8, "Autopilot", Theme.TEXT).shadow();
      x += c.m.boldWidth("Autopilot") + 8;
      int color = modeColor(model);
      String label = modeLabel(model);
      Rect pill = c.pill(x, h.y() + 6, label, modeIcon(model), color);
      c.add(new El(El.Kind.ROW, pill).tip(modeTooltip(model)));
      // Right side: close, AltoClef's screen, help.
      int bx = h.right() - 4;
      int by = h.y() + 4;
      El close = c.button(new Rect(bx - 16, by, 16, 16), "", Icon.CROSS, "close", "Close (Esc). I keep working.", Paint.Style.GHOST);
      bx = close.rect.x() - 4;
      El alto = c.buttonLeftOf(bx, by, 16, "AltoClef (" + model.keyAltoClef + ")", null, "altoclef", "AltoClef's command screen (" + model.keyAltoClef + ")", Paint.Style.GHOST);
      bx = alto.rect.x() - 4;
      boolean tutorial = view.tutorialPage >= 0;
      c.buttonLeftOf(bx, by, 16, tutorial ? "" : "Help", Icon.HELP, tutorial ? "tut:skip" : "tut:open",
         tutorial ? "Close the tour" : "A short tour of this screen (5 pages)", Paint.Style.GHOST).selected(tutorial);
   }

   private static void tabs(Canvas c, Rect r, UiModel model, ViewState view) {
      c.fill(r, 0xFF141B23);
      c.hline(r.x(), r.bottom() - 1, r.w(), Theme.PANEL_BORDER);
      int x = r.x() + Theme.PAD - 1;
      for (ViewState.Tab t : ViewState.Tab.values()) {
         String label = t.label + badge(t, model);
         int w = c.m.width(label) + 16;
         El tab = c.button(new Rect(x, r.y(), w, r.h()), label, null, "tab:" + t.name().toLowerCase(java.util.Locale.ROOT), t.tooltip, Paint.Style.TAB)
            .selected(view.tab == t);
         if (view.tab == t) {
            c.fill(new Rect(tab.rect.x(), r.bottom() - 2, w, 2), Theme.BLUE);
         }

         x += w + 2;
      }
   }

   private static String badge(ViewState.Tab t, UiModel m) {
      return switch (t) {
         case PLAN -> m.steps.isEmpty() ? "" : " " + m.stepsDone + "/" + m.steps.size();
         case FARMS -> m.farms.isEmpty() ? "" : " " + m.farms.size();
         default -> "";
      };
   }

   private static void footer(Canvas c, Rect r, UiModel model) {
      c.hline(r.x(), r.y(), r.w(), 0xFF222C37);
      int x = r.x() + Theme.PAD - 1;
      int y = r.y() + 2;
      x = keyHint(c, x, y, model.keyOpen, "this screen");
      x = keyHint(c, x, y, model.keyStop, "Stop: pauses me");
      x = keyHint(c, x, y, "Esc", "close");
      String right = model.catalogRefreshing ? "Catalog: looking online..." : model.catalogTotal > 0 ? "Catalog: " + model.catalogTotal + " entries" : "";
      if (!right.isEmpty() && c.m.width(right) < r.right() - Theme.PAD - x - 10) {
         c.textAligned(x, y + 2, r.right() - Theme.PAD - x, right, Theme.TEXT_FAINT, El.Align.RIGHT);
      }
   }

   private static int keyHint(Canvas c, int x, int y, String key, String what) {
      El k = c.key(x, y, key);
      c.text(k.rect.right() + 4, y + 2, what, Theme.TEXT_FAINT);
      return k.rect.right() + 4 + c.m.width(what) + 12;
   }

   static int modeColor(UiModel m) {
      if (!m.inWorld) {
         return Theme.TEXT_FAINT;
      }

      return switch (m.mode) {
         case RUNNING -> m.resumeInMs >= 0 ? Theme.BLUE : Theme.GREEN;
         case PAUSED -> Theme.AMBER;
         case OFF -> Theme.TEXT_DIM;
      };
   }

   static String modeLabel(UiModel m) {
      if (!m.inWorld) {
         return "Not in a world";
      }

      return switch (m.mode) {
         case RUNNING -> m.resumeInMs >= 0 ? "Starting" : "Running";
         case PAUSED -> "Paused";
         case OFF -> m.goalId != null && m.planComplete ? "Done" : "Off";
      };
   }

   static Icon modeIcon(UiModel m) {
      return switch (m.mode) {
         case RUNNING -> m.resumeInMs >= 0 ? Icon.CLOCK : Icon.PLAY;
         case PAUSED -> Icon.PAUSE;
         case OFF -> m.goalId != null && m.planComplete ? Icon.CHECK : Icon.DOT;
      };
   }

   private static String modeTooltip(UiModel m) {
      return switch (m.mode) {
         case RUNNING -> m.resumeInMs >= 0 ? "I continue by myself in a few seconds (press Pause to stay paused)." : "I'm working on the goal.";
         case PAUSED -> "Paused" + (m.pauseReason == null || m.pauseReason.isBlank() ? "." : ": " + m.pauseReason) + " Press Resume to continue.";
         case OFF -> "No goal running. Pick one on the Home tab.";
      };
   }
}
