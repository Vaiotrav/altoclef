package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.goals.GoalDefinition;

/** The first-run tour: five short pages, each a title, two or three lines and a small picture made of icons. */
final class TutorialView {
   /** Each page's picture fits in this height (the step rows on page 3 are the tallest, 69 px). */
   private static final int PICTURE_H = 84;
   private static final int PICTURE_MIN_H = 72;
   private static final int PICTURE_GAP = 18;

   private TutorialView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      int page = Math.max(0, Math.min(ViewState.TUTORIAL_PAGES - 1, v.tutorialPage));
      c.card(a, 0xFF151C24, Theme.CARD_BORDER);
      int cx = a.x() + a.w() / 2;
      int textW = Math.min(a.w() - 40, 420);
      String[] text = switch (page) {
         case 0 -> new String[]{"Hi! I'm Autopilot.",
            "Pick a goal and I plan the steps, then mine, craft, build and keep you alive while I work. No flying, no cheats."};
         case 1 -> new String[]{"What I'm doing now",
            "The Home tab shows the step I'm on, why, and how long it takes. Pause takes a break; Resume continues where I stopped."};
         case 2 -> new String[]{"The plan",
            "Plan lists every step. Skip what you don't want, or move a step up. If a step fails " + m.maxFixAttempts + " times, I skip it and say why."};
         case 3 -> new String[]{"Catalog: farms and builds",
            "Pick one and press Get it. I check your materials, show a yellow outline where it goes, and build it when you say Build here."};
         default -> new String[]{"Stop any time",
            "The Stop key pauses me at once. After a disconnect I continue by myself a few seconds after you join. " + m.keyOpen + " opens this screen."};
      };
      // Title, text and picture as one block, centred in the space above the buttons.
      java.util.List<String> lines = Text.wrap(c.m, text[1], textW);
      int textH = 16 + lines.size() * 10;
      int top = a.y() + 8;
      int bottom = a.bottom() - 32;
      int picH = Math.min(PICTURE_H, bottom - top - textH - PICTURE_GAP);
      boolean withPicture = picH >= PICTURE_MIN_H;
      int blockH = textH + (withPicture ? PICTURE_GAP + picH : 0);
      int y = top + Math.max(4, (bottom - top - blockH) / 2);
      int tw = c.m.boldWidth(text[0]);
      c.bold(cx - tw / 2, y, text[0], Theme.TEXT).shadow();
      y += 16;
      for (String line : lines) {
         c.textAligned(a.x(), y, a.w(), line, Theme.TEXT_DIM, El.Align.CENTER);
         y += 10;
      }

      if (withPicture) {
         picture(c, new Rect(a.x() + 20, y + PICTURE_GAP, a.w() - 40, picH), page, m);
      }

      // Dots and buttons.
      int by = a.bottom() - 26;
      int dotsW = ViewState.TUTORIAL_PAGES * 10;
      for (int i = 0; i < ViewState.TUTORIAL_PAGES; i++) {
         c.icon(cx - dotsW / 2 + i * 10 + 1, by + 6, i == page ? Icon.DOT : Icon.PENDING, i == page ? Theme.BLUE : Theme.TEXT_FAINT);
      }

      c.button(a.x() + 10, by, 18, "Skip the tour", null, "tut:skip", "Close the tour (Help in the top bar shows it again)", Paint.Style.GHOST);
      int right = a.right() - 10;
      if (page == ViewState.TUTORIAL_PAGES - 1) {
         right = c.buttonLeftOf(right, by, 18, "Let's go", Icon.PLAY, "tut:done", "Close the tour and pick a goal", Paint.Style.PRIMARY).rect.x() - 4;
      } else {
         right = c.buttonLeftOf(right, by, 18, "Next", Icon.RIGHT, "tut:next", "Next page", Paint.Style.PRIMARY).rect.x() - 4;
      }

      if (page > 0) {
         c.buttonLeftOf(right, by, 18, "Back", Icon.LEFT, "tut:back", "Previous page", Paint.Style.SECONDARY);
      }
   }

   private static void picture(Canvas c, Rect r, int page, UiModel m) {
      int cx = r.x() + r.w() / 2;
      int cy = r.y() + r.h() / 2;
      switch (page) {
         case 0 -> {
            int n = m.goals.size();
            int step = Math.min(96, r.w() / Math.max(1, n));
            int x0 = cx - step * n / 2;
            for (int i = 0; i < n; i++) {
               GoalDefinition g = m.goals.get(i);
               int gx = x0 + i * step + step / 2;
               c.item(gx - 16, cy - 22, g.icon(), 2);
               c.textAligned(gx - step / 2, cy + 14, step, g.title(), Theme.TEXT, El.Align.CENTER);
            }
         }
         case 1 -> {
            int w = Math.min(300, r.w());
            Rect card = new Rect(cx - w / 2, cy - 30, w, 60);
            c.card(card, Theme.CARD, Theme.CARD_BORDER);
            c.fill(new Rect(card.x(), card.y(), 2, card.h()), Theme.GREEN);
            c.item(card.x() + 10, card.y() + 8, "iron_pickaxe", 2);
            c.bold(card.x() + 50, card.y() + 10, "Make iron tools", Theme.TEXT);
            c.text(card.x() + 50, card.y() + 22, "They mine faster and can mine diamonds.", Theme.TEXT_DIM);
            c.progress(new Rect(card.x() + 50, card.y() + 38, w - 110, 5), 0.6, Theme.BLUE);
            c.text(card.right() - 52, card.y() + 36, "60% · 3 min", Theme.TEXT_DIM);
         }
         case 2 -> {
            int w = Math.min(300, r.w());
            String[][] rows = {{"CHECK", "Get wood", "oak_log"}, {"PLAY", "Make iron tools", "iron_pickaxe"}, {"PENDING", "Find diamonds", "diamond"}};
            int y = cy - 33;
            for (String[] row : rows) {
               Rect rr = new Rect(cx - w / 2, y, w, 20);
               c.fill(rr, row[0].equals("PLAY") ? Theme.CARD_HIGHLIGHT : Theme.CARD);
               Icon icon = Icon.valueOf(row[0]);
               c.icon(rr.x() + 6, rr.y() + 7, icon, icon == Icon.CHECK ? Theme.GREEN : icon == Icon.PLAY ? Theme.BLUE : Theme.TEXT_FAINT);
               c.item(rr.x() + 18, rr.y() + 2, row[2]);
               c.text(rr.x() + 40, rr.y() + 6, row[1], Theme.TEXT);
               if (icon == Icon.PENDING) {
                  c.fill(new Rect(rr.right() - 46, rr.y() + 3, 18, 14), 0xFF222D39);
                  c.icon(rr.right() - 41, rr.y() + 6, Icon.UP, Theme.TEXT_DIM);
                  c.fill(new Rect(rr.right() - 26, rr.y() + 3, 22, 14), 0xFF222D39);
                  c.icon(rr.right() - 19, rr.y() + 6, Icon.SKIP, Theme.TEXT_DIM);
               }

               y += 23;
            }
         }
         case 3 -> {
            String[][] flow = {{"chest", "Your materials"}, {"yellow_stained_glass", "Yellow outline"}, {"bricks", "Built"}};
            int step = Math.min(120, r.w() / 3);
            int x0 = cx - step * 3 / 2;
            for (int i = 0; i < flow.length; i++) {
               int gx = x0 + i * step + step / 2;
               c.item(gx - 16, cy - 22, flow[i][0], 2);
               c.textAligned(gx - step / 2, cy + 14, step, flow[i][1], Theme.TEXT, El.Align.CENTER);
               if (i < flow.length - 1) {
                  c.icon(gx + step / 2 - 7, cy - 10, Icon.RIGHT, Theme.TEXT_DIM, 2);
               }
            }
         }
         default -> {
            int w = 230;
            int x = cx - w / 2;
            keyRow(c, x, cy - 24, m.keyStop, "Stop key: pauses me");
            keyRow(c, x, cy - 4, m.keyOpen, "Opens this screen");
            keyRow(c, x, cy + 16, m.keyAltoClef, "AltoClef's own commands");
         }
      }
   }

   private static void keyRow(Canvas c, int x, int y, String key, String what) {
      El k = c.key(x, y, key);
      k.scale = 1;
      c.text(x + 28, y + 2, what, Theme.TEXT);
   }
}
