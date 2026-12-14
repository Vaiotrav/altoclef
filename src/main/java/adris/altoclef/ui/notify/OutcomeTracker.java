package adris.altoclef.ui.notify;

/**
 * Works out what the "task finished" toast says. A task usually explains how it ended in its last message ("Stored 120
 * items in the depot", "Farm build: out of trapdoors ... Run @farm gather"); the toast shows that message when it came
 * at most {@link #WINDOW_MS} before the end, otherwise how long the task took.
 *
 * <p>Title by the outcome's level: nothing / info / success = "Done: @cmd", warning = "Stopped: @cmd", needs you =
 * "Needs you: @cmd". When another toast about this task popped up within the window (say "Depot full"), the end is
 * recorded in the history but gets no toast of its own. Pure Java; times are whatever clock the caller uses (ms).</p>
 */
public final class OutcomeTracker {
   public static final long WINDOW_MS = 1500;
   private Level level;
   private String text;
   private long at;
   private boolean ending;
   private long toastAt = Long.MIN_VALUE / 2;

   /** The result for the history and the toast. */
   public record TaskEnd(Level level, String title, String detail, boolean toast) {
   }

   /** A new user task started: forget the old outcome. */
   public void reset() {
      this.level = null;
      this.text = null;
      this.ending = false;
      this.toastAt = Long.MIN_VALUE / 2;
   }

   /** The task is ending: what is said from now on (its finish callback) is the outcome, whatever the clock says. */
   public void beginEnding() {
      this.ending = true;
   }

   public boolean isEnding() {
      return this.ending;
   }

   /** A message while the task runs (not a command reply). Detail and error messages don't count. */
   public void message(Level level, String message, long now) {
      if (level == null || level == Level.DETAIL || level == Level.ERROR || message == null || message.isBlank()) {
         return;
      }

      this.level = level;
      this.text = ActivityLog.clean(message).split("\n", 2)[0];
      this.at = now;
   }

   /** A toast about the running task popped up (not a command reply). */
   public void toastShown(long now) {
      this.toastAt = now;
   }

   /** The task ended by itself after {@code durationMs}. {@code label} is the command that started it. */
   public TaskEnd end(String label, long durationMs, long now) {
      String what = label == null || label.isBlank() ? "task" : label.strip();
      boolean recent = this.text != null && (this.ending && this.at >= now - WINDOW_MS || now - this.at <= WINDOW_MS);
      Level outcome = recent ? this.level : null;
      boolean toast = now - this.toastAt > WINDOW_MS;
      String prefix;
      Level lvl;
      if (outcome == Level.WARNING) {
         prefix = "Stopped: ";
         lvl = Level.WARNING;
      } else if (outcome == Level.ATTENTION) {
         prefix = "Needs you: ";
         lvl = Level.ATTENTION;
      } else {
         prefix = "Done: ";
         lvl = Level.SUCCESS;
      }

      String detail = recent ? this.text : "Finished in " + ToastText.duration(durationMs);
      this.reset();
      return new TaskEnd(lvl, prefix + what, detail, toast);
   }
}
