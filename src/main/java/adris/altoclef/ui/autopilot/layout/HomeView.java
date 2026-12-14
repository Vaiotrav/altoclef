package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.state.History;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import java.util.List;
import java.util.Map;

/** Home: "What I'm doing now" on top, the goal cards below, and the latest history lines when there is room. */
final class HomeView {
   static final int NOW_H = 106;
   static final int GOAL_H = 88;
   private static final Map<String, String> GOAL_TIPS = Map.of(
      "progress", "Wood, stone and iron tools, then diamonds: pickaxe, sword and armor. I mine and craft everything myself.",
      "base", "Storage chests (the depot), furnaces, a crafting corner and torches around your home.",
      "farms", "Builds your farm projects, then empties their chests every so often and stores the loot.",
      "build", "Gathers every block your next project needs, then builds it where you placed it.",
      "busy", "Always does the most useful chore: empty farms, sort storage, smelt, light up, gather."
   );

   private HomeView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      int y = a.y();
      nowCard(c, new Rect(a.x(), y, a.w(), NOW_H), m, v);
      y += NOW_H + 8;
      c.bold(a.x(), y, "Goals", Theme.TEXT);
      c.text(a.x() + c.m.boldWidth("Goals") + 6, y, "Pick what I should work on.", Theme.TEXT_DIM);
      y += 13;
      List<GoalDefinition> goals = m.goals;
      int n = Math.max(1, goals.size());
      int gap = 6;
      int cw = (a.w() - gap * (n - 1)) / n;
      for (int i = 0; i < goals.size(); i++) {
         goalCard(c, new Rect(a.x() + i * (cw + gap), y, cw, GOAL_H), goals.get(i), m, v);
      }

      y += GOAL_H + 8;
      if (a.bottom() - y >= 32) {
         recent(c, new Rect(a.x(), y, a.w(), a.bottom() - y), m);
      }
   }

   // ================================================================ now card

   private static void nowCard(Canvas c, Rect r, UiModel m, ViewState v) {
      int accent = AutopilotLayout.modeColor(m);
      c.card(r, Theme.CARD, Theme.CARD_BORDER);
      c.fill(new Rect(r.x(), r.y(), 2, r.h()), accent);
      int x = r.x() + 12;
      int y = r.y() + 8;
      c.text(x, y, "WHAT I'M DOING NOW", Theme.TEXT_FAINT);
      GoalDefinition goal = m.goal();
      if (goal != null) {
         String g = "Goal: " + goal.title();
         int gw = c.m.width(g);
         c.text(r.right() - 10 - gw, y, g, Theme.TEXT_DIM);
         c.item(r.right() - 10 - gw - 18, y - 4, goal.icon());
      }

      int tx = x + 32 + 10;
      int tw = r.right() - 12 - tx;
      int iy = r.y() + 22;
      String title;
      String why;
      if (!m.inWorld) {
         c.icon(x + 2, iy + 2, Icon.DOT, Theme.TEXT_FAINT, 4);
         title = "Not in a world";
         why = "Join a world to use Autopilot.";
      } else if (m.mode == UiModel.Mode.PAUSED) {
         c.icon(x + 2, iy + 2, Icon.PAUSE, Theme.AMBER, 4);
         title = "Paused";
         why = m.pauseReason == null || m.pauseReason.isBlank() ? "Press Resume to continue where I stopped." : m.pauseReason;
      } else if (m.mode == UiModel.Mode.RUNNING && m.resumeInMs >= 0) {
         c.icon(x + 2, iy + 2, Icon.CLOCK, Theme.BLUE, 4);
         title = "Continuing in " + Math.max(1, (m.resumeInMs + 999) / 1000) + " s";
         why = "You were away while I worked on " + (goal == null ? "the goal" : goal.title()) + ". Press Pause to stay paused.";
      } else if (m.mode == UiModel.Mode.RUNNING) {
         if (m.nowIcon != null) {
            c.item(x, iy, m.nowIcon, 2);
         } else {
            c.icon(x + 2, iy + 2, Icon.PLAY, Theme.GREEN, 4);
         }

         title = m.nowTitle.isBlank() ? "Thinking..." : m.nowTitle;
         why = m.nowWhy;
      } else if (goal != null && m.planComplete) {
         c.icon(x + 2, iy + 2, Icon.CHECK, Theme.GREEN, 4);
         title = "Done: " + goal.title();
         why = "Every step is done. Pick the next goal below.";
      } else if (goal != null) {
         c.icon(x + 2, iy + 2, Icon.STOP, Theme.TEXT_DIM, 4);
         title = "Stopped: " + goal.title();
         why = "The goal was ended. Resume it, or pick another goal below.";
      } else {
         c.item(x, iy, "compass", 2);
         title = "Ready when you are";
         why = "Pick a goal below and press Start. The Stop key (" + m.keyStop + ") pauses me at any time.";
      }

      c.textFit(tx, iy + 2, tw, title, Theme.TEXT, true).shadow();
      c.paragraph(tx, iy + 14, tw, why == null ? "" : why, Theme.TEXT_DIM, 2);
      int py = r.y() + 58;
      if (m.mode == UiModel.Mode.RUNNING && m.resumeInMs < 0 && m.progress >= 0) {
         String pct = Math.round(m.progress * 100) + "%" + (m.eta.isBlank() ? "" : " · " + m.eta + " left");
         int pw = c.m.width(pct);
         c.progress(new Rect(tx, py + 2, Math.max(20, tw - pw - 10), 5), m.progress, Theme.BLUE).tip("Progress of this step");
         c.text(r.right() - 12 - pw, py, pct, Theme.TEXT_DIM);
      } else if (m.mode == UiModel.Mode.RUNNING && m.resumeInMs < 0 && !m.steps.isEmpty()) {
         c.text(tx, py, "Step " + Math.max(1, m.stepIndex()) + " of " + m.steps.size(), Theme.TEXT_FAINT);
      }

      // Buttons, right-aligned; the note uses the space to their left.
      int by = r.bottom() - 8 - 18;
      int bx = r.right() - 10;
      if (m.inWorld) {
         bx = nowButtons(c, bx, by, m, v);
      }

      String note = m.mode == UiModel.Mode.RUNNING && m.resumeInMs < 0 ? m.nowNote : "";
      if (note != null && !note.isBlank() && bx - tx - 8 > 40) {
         c.icon(tx, by + 6, Icon.WARN, Theme.AMBER);
         c.textFit(tx + 11, by + 5, bx - tx - 19, note, Theme.AMBER);
      } else if (m.mode == UiModel.Mode.RUNNING && m.resumeInMs < 0 && !m.steps.isEmpty() && m.progress >= 0) {
         c.text(tx, by + 5, "Step " + Math.max(1, m.stepIndex()) + " of " + m.steps.size() + " · " + m.stepsDone + " done", Theme.TEXT_FAINT);
      }
   }

   /** Returns the x left of the buttons. */
   private static int nowButtons(Canvas c, int right, int y, UiModel m, ViewState v) {
      int x = right;
      if (m.goalId != null) {
         x = c.buttonLeftOf(x, y, 18, "Plan", Icon.LIST, "tab:plan", "See every step of the plan", Paint.Style.GHOST).rect.x() - 4;
      }

      boolean stopArmed = v.confirming("ap:stop", c.now);
      switch (m.mode) {
         case RUNNING -> {
            if (m.resumeInMs >= 0) {
               x = c.buttonLeftOf(x, y, 18, "Pause", Icon.PAUSE, "ap:pause", "Stay paused (Resume continues later)", Paint.Style.WARN).rect.x() - 4;
               x = c.buttonLeftOf(x, y, 18, "Continue now", Icon.PLAY, "ap:resume", "Don't wait: continue the plan now", Paint.Style.PRIMARY).rect.x() - 4;
            } else {
               x = c.buttonLeftOf(x, y, 18, stopArmed ? "Sure? Stop" : "Stop", Icon.STOP, "ap:stop",
                  stopArmed ? "Click again to end the goal" : "End the goal (click twice). To take a break, use Pause.", Paint.Style.DANGER).rect.x() - 4;
               x = c.buttonLeftOf(x, y, 18, "Pause", Icon.PAUSE, "ap:pause", "Pause; Resume continues where I stopped. The Stop key (" + m.keyStop + ") pauses too.",
                  Paint.Style.WARN).rect.x() - 4;
            }
         }
         case PAUSED -> {
            x = c.buttonLeftOf(x, y, 18, stopArmed ? "Sure? Stop" : "Stop", Icon.STOP, "ap:stop",
               stopArmed ? "Click again to end the goal" : "End the goal (click twice)", Paint.Style.DANGER).rect.x() - 4;
            El resume = c.buttonLeftOf(x, y - 2, 22, "  Resume  ", Icon.PLAY, "ap:resume", "Continue where I stopped", Paint.Style.PRIMARY);
            x = resume.rect.x() - 4;
         }
         case OFF -> {
            if (m.canResume && !m.planComplete) {
               x = c.buttonLeftOf(x, y, 18, "Resume", Icon.PLAY, "ap:resume", "Continue the plan where it stopped", Paint.Style.PRIMARY).rect.x() - 4;
            } else if (m.goalId == null) {
               x = c.buttonLeftOf(x, y, 18, "Take the tour", Icon.HELP, "tut:open", "A short tour of this screen (5 pages)", Paint.Style.GHOST).rect.x() - 4;
               x = c.buttonLeftOf(x, y, 18, "Browse the catalog", Icon.SEARCH, "tab:catalog", "Farms and builds I can get and build for you",
                  Paint.Style.SECONDARY).rect.x() - 4;
            }
         }
      }

      return x;
   }

   // ================================================================ goal cards

   private static void goalCard(Canvas c, Rect r, GoalDefinition g, UiModel m, ViewState v) {
      boolean current = g.id().equals(m.goalId) && m.mode != UiModel.Mode.OFF;
      int border = current ? (m.mode == UiModel.Mode.RUNNING ? Theme.GREEN : Theme.AMBER) : Theme.CARD_BORDER;
      c.card(r, current ? Theme.CARD_HIGHLIGHT : Theme.CARD, border);
      if (current) {
         c.fill(new Rect(r.x(), r.y(), r.w(), 2), border);
      }

      String tip = GOAL_TIPS.getOrDefault(g.id(), g.tagline());
      c.add(new El(El.Kind.ROW, r).tip(g.title() + ": " + tip));
      c.item(r.x() + 6, r.y() + 6, g.icon());
      c.textFit(r.x() + 26, r.y() + 10, r.w() - 32, g.title(), Theme.TEXT, true);
      c.paragraph(r.x() + 7, r.y() + 28, r.w() - 14, g.tagline(), Theme.TEXT_DIM, 3);
      Rect b = new Rect(r.x() + 6, r.bottom() - 6 - 18, r.w() - 12, 18);
      String action = "goal:" + g.id();
      if (!m.inWorld) {
         c.button(b, "Start", Icon.PLAY, action, "Join a world first", Paint.Style.PRIMARY).enabled(false);
      } else if (current && m.mode == UiModel.Mode.RUNNING) {
         c.button(b, "Running", null, action, "This goal is running. Pause or Stop it above.", Paint.Style.SECONDARY).enabled(false);
      } else if (current) {
         c.button(b, "Resume", Icon.PLAY, "ap:resume", "Continue " + g.title() + " where I stopped", Paint.Style.PRIMARY);
      } else if (g.id().equals("build") && m.projectsWaiting == 0) {
         c.button(b, "Pick a build", Icon.SEARCH, "tab:catalog", "No project yet: pick a farm or build in the Catalog and press Get it", Paint.Style.SECONDARY);
      } else if (m.active()) {
         boolean armed = v.confirming(action, c.now);
         GoalDefinition cur = m.goal();
         c.button(b, armed ? "Sure?" : "Switch", null, action,
            (armed ? "Click again: " : "") + "end " + (cur == null ? "the current goal" : cur.title()) + " and start " + g.title() + " (click twice)",
            armed ? Paint.Style.WARN : Paint.Style.SECONDARY);
      } else {
         c.button(b, g.id().equals(m.goalId) ? "Start again" : "Start", Icon.PLAY, action, "Start " + g.title() + ": " + tip, Paint.Style.PRIMARY);
      }
   }

   // ================================================================ recent history

   private static void recent(Canvas c, Rect r, UiModel m) {
      c.bold(r.x(), r.y(), "Recently", Theme.TEXT);
      c.buttonLeftOf(r.right(), r.y() - 3, 14, "All history", null, "tab:history", "Everything that happened, newest first", Paint.Style.GHOST);
      int y = r.y() + 14;
      if (m.history.isEmpty()) {
         String[] tips = {
            "Nothing happened yet. A few tips:",
            "Start with Progress: tools and armor come first.",
            "Catalog: pick a farm or build, press Get it, then Build here.",
            "Your own farm? Stand in it and press Add farm here on the Farms tab."
         };
         for (int i = 0; i < tips.length && y + 9 <= r.bottom(); i++) {
            if (i > 0) {
               c.icon(r.x(), y + 1, Icon.RIGHT, Theme.BLUE);
            }

            c.textFit(r.x() + (i == 0 ? 0 : 11), y, r.w() - 11, tips[i], i == 0 ? Theme.TEXT_FAINT : Theme.TEXT_DIM);
            y += 11;
         }

         return;
      }

      for (HistoryEntry e : m.history) {
         if (y + 9 > r.bottom()) {
            break;
         }

         c.icon(r.x(), y + 1, HistoryView.icon(e.kind), HistoryView.color(e.kind));
         String ago = History.ago(e.time, m.now);
         c.text(r.x() + 11, y, ago, Theme.TEXT_FAINT);
         int tx = r.x() + 11 + 62;
         c.textFit(tx, y, r.right() - tx, e.text, Theme.TEXT_DIM);
         y += 11;
      }
   }
}
