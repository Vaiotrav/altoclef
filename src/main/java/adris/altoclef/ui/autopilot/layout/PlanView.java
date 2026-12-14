package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.StepStatus;
import adris.altoclef.autopilot.core.goals.GoalDefinition;

/** Plan: every step with its status and why; Move up, Skip, Bring back, I did it. */
final class PlanView {
   static final int ROW_H = 28;

   private PlanView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      GoalDefinition goal = m.goal();
      if (goal == null || m.steps.isEmpty()) {
         empty(c, a, "No plan yet", "Pick a goal on the Home tab; its steps show up here.", "Go to Home", "tab:home");
         return;
      }

      int y = a.y();
      c.item(a.x(), y, goal.icon());
      c.bold(a.x() + 20, y + 4, goal.title(), Theme.TEXT);
      int sx = a.x() + 20 + c.m.boldWidth(goal.title()) + 8;
      String summary = m.stepsDone + " of " + m.steps.size() + " steps done" + (m.stepsSkipped > 0 ? " · " + m.stepsSkipped + " skipped" : "");
      int right = a.right();
      boolean stopArmed = v.confirming("ap:stop", c.now);
      if (m.mode != UiModel.Mode.OFF) {
         right = c.buttonLeftOf(right, y, 18, stopArmed ? "Sure? Stop" : "Stop", Icon.STOP, "ap:stop",
            stopArmed ? "Click again to end the goal" : "End the goal (click twice)", Paint.Style.DANGER).rect.x() - 4;
      }

      if (m.mode == UiModel.Mode.RUNNING && m.resumeInMs < 0) {
         right = c.buttonLeftOf(right, y, 18, "Pause", Icon.PAUSE, "ap:pause", "Pause; Resume continues where I stopped", Paint.Style.WARN).rect.x() - 4;
      } else if (m.inWorld && (m.mode == UiModel.Mode.PAUSED || m.resumeInMs >= 0 || m.canResume && !m.planComplete)) {
         right = c.buttonLeftOf(right, y, 18, "Resume", Icon.PLAY, "ap:resume", "Continue the plan", Paint.Style.PRIMARY).rect.x() - 4;
      }

      c.textFit(sx, y + 4, right - sx - 8, summary, Theme.TEXT_DIM);
      y += 24;
      c.textFit(a.x(), y, a.w(), "Steps run top to bottom. After " + m.maxFixAttempts + " failed fixes I skip a step and say why.", Theme.TEXT_FAINT);
      y += 14;
      Rect vp = new Rect(a.x(), y, a.w(), a.bottom() - y);
      Canvas s = c.beginScroll("plan", vp, v);
      int w = vp.w() - Canvas.SCROLL_GUTTER;
      int ry = vp.y();
      String firstOpen = null;
      for (Step st : m.steps) {
         if (st.isOpen() && firstOpen == null) {
            firstOpen = st.id();
         }
      }

      int index = 0;
      for (Step st : m.steps) {
         index++;
         row(s, new Rect(vp.x(), ry, w, ROW_H), st, index, m, st.id().equals(firstOpen));
         ry += ROW_H + 2;
      }

      s.endScroll(ry - vp.y());
   }

   private static void row(Canvas c, Rect r, Step st, int index, UiModel m, boolean firstOpen) {
      boolean current = st.id().equals(m.currentStepId) && st.status == StepStatus.RUNNING;
      boolean finished = st.status == StepStatus.DONE || st.status == StepStatus.SKIPPED;
      c.fill(r, current ? Theme.CARD_HIGHLIGHT : finished ? 0xFF161D25 : Theme.CARD);
      if (current) {
         c.fill(new Rect(r.x(), r.y(), 2, r.h()), Theme.BLUE);
      }

      c.add(new El(El.Kind.ROW, r).tip(rowTip(st, current)));
      c.icon(r.x() + 7, r.y() + 10, statusIcon(st), statusColor(st));
      if (st.spec.icon != null) {
         c.item(r.x() + 19, r.y() + 6, st.spec.icon);
      } else {
         c.text(r.x() + 22, r.y() + 10, String.valueOf(index), Theme.TEXT_FAINT);
      }

      // Buttons from the right.
      int bx = r.right() - 5;
      int by = r.y() + 6;
      String id = st.id();
      switch (st.status) {
         case PENDING, RUNNING, BLOCKED -> {
            bx = c.buttonLeftOf(bx, by, 16, "Skip", Icon.SKIP, "step:skip:" + id, "Skip this step (Bring back undoes it)", Paint.Style.GHOST).rect.x() - 3;
            El up = c.button(new Rect(bx - 18, by, 18, 16), "", Icon.UP, "step:up:" + id,
               firstOpen ? "Already the next step" : "Move up: do this step sooner", Paint.Style.GHOST);
            up.enabled(!firstOpen);
            bx = up.rect.x() - 3;
            if (st.status == StepStatus.BLOCKED) {
               bx = c.buttonLeftOf(bx, by, 16, "I did it", Icon.CHECK, "step:done:" + id, "Tell me you did what this step needs", Paint.Style.PRIMARY).rect.x() - 3;
            }
         }
         case SKIPPED -> bx = c.buttonLeftOf(bx, by, 16, "Bring back", Icon.REFRESH, "step:unskip:" + id, "Do this step again", Paint.Style.GHOST).rect.x() - 3;
         case DONE -> {
         }
      }

      int tx = r.x() + 40;
      int tw = bx - tx - 6;
      String title = st.spec.title == null ? id : st.spec.title;
      c.textFit(tx, r.y() + 5, tw, title, finished ? Theme.TEXT_DIM : Theme.TEXT, current);
      String second;
      int color;
      if ((st.status == StepStatus.SKIPPED || st.status == StepStatus.BLOCKED) && st.note != null && !st.note.isBlank()) {
         second = (st.status == StepStatus.BLOCKED ? "Needs you: " : st.skippedByUser ? "" : "Skipped: ") + st.note;
         color = st.status == StepStatus.BLOCKED ? Theme.AMBER : 0xFFD9A55B;
      } else if (st.isOpen() && st.problems > 0) {
         second = st.problems + (st.problems == 1 ? " problem so far" : " problems so far") + (st.note == null || st.note.isBlank() ? "" : ": " + st.note);
         color = Theme.AMBER;
      } else {
         second = st.spec.why == null ? "" : st.spec.why;
         color = finished ? Theme.TEXT_FAINT : Theme.TEXT_DIM;
      }

      c.textFit(tx, r.y() + 16, tw, second, color);
   }

   static Icon statusIcon(Step st) {
      return switch (st.status) {
         case DONE -> Icon.CHECK;
         case RUNNING -> Icon.PLAY;
         case PENDING -> Icon.PENDING;
         case SKIPPED -> Icon.SKIP;
         case BLOCKED -> Icon.HAND;
      };
   }

   static int statusColor(Step st) {
      return switch (st.status) {
         case DONE -> Theme.GREEN;
         case RUNNING -> Theme.BLUE;
         case PENDING -> Theme.TEXT_FAINT;
         case SKIPPED -> Theme.AMBER;
         case BLOCKED -> Theme.AMBER;
      };
   }

   private static String rowTip(Step st, boolean current) {
      String why = st.spec.why == null || st.spec.why.isBlank() ? "" : " Why: " + st.spec.why;
      return switch (st.status) {
         case DONE -> "Done." + why;
         case RUNNING -> (current ? "Doing this now." : "Started.") + why;
         case PENDING -> "Waiting its turn." + why + (st.spec.optional ? " (Optional.)" : "");
         case SKIPPED -> (st.skippedByUser ? "You skipped this." : "Skipped") + (st.note == null || st.note.isBlank() ? "." : ": " + st.note) + why;
         case BLOCKED -> "Waiting for you" + (st.note == null || st.note.isBlank() ? "." : ": " + st.note) + why;
      };
   }

   static void empty(Canvas c, Rect a, String title, String text, String button, String action) {
      int cy = a.y() + a.h() / 2 - 30;
      int tw = c.m.boldWidth(title);
      c.bold(a.x() + (a.w() - tw) / 2, cy, title, Theme.TEXT);
      int w = Math.min(a.w() - 40, 320);
      int y = cy + 14;
      for (String line : Text.wrap(c.m, text, w)) {
         c.textAligned(a.x(), y, a.w(), line, Theme.TEXT_DIM, El.Align.CENTER);
         y += 10;
      }

      if (button != null) {
         int bw = c.buttonWidth(button, null) + 16;
         c.button(new Rect(a.x() + (a.w() - bw) / 2, y + 8, bw, 18), button, null, action, text, Paint.Style.PRIMARY);
      }
   }
}
