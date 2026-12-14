package adris.altoclef.ui.notify;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayDeque;
import java.util.function.LongSupplier;

/**
 * The notifier's rules, without Minecraft (so they are unit tested): what goes to the activity history only, what gets
 * a toast, how a command's messages become one reply, and what the toast says when a task ends. {@link Notifier} is
 * the Minecraft side: it draws the toasts, writes the game log and, with {@code chatMessages}, the old chat lines.
 *
 * <ul>
 *   <li>Detail, info and warnings: history only. While a command runs they are its reply instead (see below).</li>
 *   <li>A command's reply (everything it says while it runs, collected between {@link #beginCommand} and
 *   {@link #endCommand}): one history entry titled with the command, and one toast if the player ran it
 *   ({@link #userCall}) or if it holds a warning.</li>
 *   <li>A user task ending by itself: "Done: @cmd" (or "Stopped:"/"Needs you:" when its last word was a warning or a
 *   request), quoting what it said just before the end, else how long it took ({@link OutcomeTracker}).</li>
 *   <li>Errors: full text and stack trace to the history and game log, a short "Something went wrong" toast (the
 *   same error at most once a minute).</li>
 *   <li>Explicit toasts ({@link #toast}, {@link #needsYou}): a toast and a history entry, right away.</li>
 * </ul>
 *
 * <p>Thread-safe. Command scopes are only tracked on the client thread, where commands run.</p>
 */
public final class Router {
   /** The same error text gets a toast at most once in this time (the history counts every repeat). */
   public static final long ERROR_TOAST_QUIET_MS = 60_000;

   /** Where the router's decisions go: the game in {@link Notifier}, a recorder in the tests. */
   public interface Output {
      /** Whether this is the thread commands run on (the client thread). */
      boolean onClientThread();

      /** Show a toast, or update the one of the same kind that is still showing. */
      void toast(ToastSpec spec);

      /** The old chat line for {@code chatMessages} (the output decides whether to print it). */
      void chat(Level level, String text);

      /** Write a history entry to the game log; {@code error} and {@code where} are set for errors. */
      void gameLog(ActivityEntry entry, Throwable error, String where);

      /** Width of {@code text} in GUI pixels (to split a message into the toast's two lines). */
      int width(String text);

      /** The key that opens the H screen ("H"). */
      String screenKey();
   }

   private final ActivityLog history;
   private final Output out;
   private final LongSupplier clock;
   private final OutcomeTracker outcome = new OutcomeTracker();
   /** Open command scopes, innermost first (client thread). */
   private final ArrayDeque<Scope> scopes = new ArrayDeque<>();
   private int userCalls;
   private Object currentTask;
   private String taskLabel;
   private long taskStart;
   private String lastErrorText;
   private long lastErrorToastAt = Long.MIN_VALUE / 2;

   public Router(ActivityLog history, Output out, LongSupplier clock) {
      this.history = history;
      this.out = out;
      this.clock = clock;
   }

   public ActivityLog history() {
      return this.history;
   }

   /** Log the 1st, 10th, 100th, ... time an entry happened (repeats are counted on the entry, not logged again). */
   public static boolean shouldLog(int count) {
      int n = count;
      while (n >= 10 && n % 10 == 0) {
         n /= 10;
      }

      return n == 1;
   }

   // ------------------------------------------------------------------ messages

   /**
    * A message of {@code level} (detail, info, warning): history only, or the reply of the running command. {@code chat}:
    * also print the old chat line when {@code chatMessages} is on (false for lines that have their own chat path).
    */
   public synchronized void post(Level level, String text, boolean chat) {
      Level lvl = level == null ? Level.INFO : level;
      if (lvl == Level.ERROR) {
         this.error(text, null, null);
         return;
      }

      if (chat) {
         this.out.chat(lvl, text);
      }

      if (lvl != Level.DETAIL) {
         Scope outer = this.outerScope();
         if (outer != null) {
            outer.reply.add(lvl, text);
            return;
         }
      }

      this.log(this.history.add(lvl, text));
      if (this.taskLabel != null) {
         this.outcome.message(lvl, text, this.clock.getAsLong());
      }
   }

   /** Something went wrong: everything to the history and the game log, a short toast. */
   public synchronized void error(String message, Throwable error, String where) {
      String text = ActivityLog.clean(message);
      if (text.isEmpty()) {
         text = error != null ? String.valueOf(error) : "Unknown error";
      }

      ActivityEntry entry = this.history.add(Level.ERROR, null, text, error != null ? stackTrace(error) : where);
      if (shouldLog(entry.count())) {
         this.out.gameLog(entry, error, where);
      }

      this.out.chat(Level.ERROR, message == null ? text : message);
      Scope outer = this.outerScope();
      if (outer != null) {
         // The error toast answers for the running command: no "Done" toast after it.
         outer.reply.markChildReported();
      }

      long now = this.clock.getAsLong();
      if (!text.equals(this.lastErrorText) || now - this.lastErrorToastAt > ERROR_TOAST_QUIET_MS) {
         this.lastErrorText = text;
         this.lastErrorToastAt = now;
         this.history.markToasted(entry);
         String hint = entry.count() > 1 ? "x" + entry.count() : null;
         this.out.toast(new ToastSpec(ToastSpec.ERROR, Level.ERROR, "Something went wrong", "See Activity on the " + this.out.screenKey() + " screen", hint));
      }
   }

   /**
    * A toast plus a history entry, shown right away (even while a command runs: then the command's own "Started"/"Done"
    * toast is skipped). {@code legacy}: the old chat line for {@code chatMessages}, or null for none.
    */
   public synchronized void toast(ToastSpec spec, String legacy) {
      ActivityEntry entry = this.history.add(spec.level(), spec.title(), spec.detail(), null);
      this.history.markToasted(entry);
      this.log(entry);
      if (legacy != null) {
         this.out.chat(spec.level(), legacy);
      }

      Scope outer = this.outerScope();
      if (outer != null) {
         outer.reply.markChildReported();
      }

      if (this.taskLabel != null) {
         this.outcome.toastShown(this.clock.getAsLong());
      }

      this.out.toast(spec);
   }

   /** The old chat line of a toast: "title: detail". */
   public static String legacyLine(ToastSpec spec) {
      return spec.detail().isEmpty() ? spec.title() : spec.title() + ": " + spec.detail();
   }

   /**
    * A one-line confirmation from the UI: part of the reply while a command runs, the outcome while a task is finishing
    * (its "Done" toast quotes it), otherwise a toast of its own (split into title and detail).
    */
   public synchronized void notice(Level level, String text) {
      Level lvl = level == null ? Level.INFO : level;
      if (this.outerScope() != null || this.taskLabel != null && this.outcome.isEnding()) {
         this.post(lvl, text, true);
         return;
      }

      String[] lines = ToastText.split(text, ToastLayout.textWidth(), this.out::width);
      ActivityEntry entry = this.history.add(lvl, text);
      this.history.markToasted(entry);
      this.log(entry);
      this.out.chat(lvl, text);
      this.out.toast(new ToastSpec(null, lvl, lines[0], lines[1], null));
   }

   private void log(ActivityEntry entry) {
      if (shouldLog(entry.count())) {
         this.out.gameLog(entry, null, null);
      }
   }

   static String stackTrace(Throwable error) {
      StringWriter text = new StringWriter();
      error.printStackTrace(new PrintWriter(text));
      return text.toString();
   }

   // ------------------------------------------------------------------ command scopes

   /** One running command. Only the outermost scope collects the reply. */
   private static final class Scope {
      final String label;
      final CommandReply reply;

      Scope(String label, CommandReply reply) {
         this.label = label;
         this.reply = reply;
      }
   }

   /** A command starts (its synchronous part). Returns the handle for {@link #endCommand}; null off the client thread. */
   public synchronized Object beginCommand(String label) {
      if (!this.out.onClientThread()) {
         return null;
      }

      Scope scope = new Scope(label, this.scopes.isEmpty() ? new CommandReply(label, this.userCalls > 0) : null);
      this.scopes.push(scope);
      return scope;
   }

   /** The command returned (or threw). The outermost one records its reply and shows its toast. */
   public synchronized void endCommand(Object handle) {
      if (!(handle instanceof Scope scope) || !this.scopes.contains(scope)) {
         return;
      }

      while (!this.scopes.isEmpty()) {
         if (this.scopes.pop() == scope) {
            break;
         }
      }

      if (scope.reply != null) {
         this.report(scope.reply);
      }
   }

   /** Run something the player asked for: its reply always gets a toast (even just "Started"/"Done", or a typo). */
   public void userCall(String line, Runnable action) {
      if (!this.out.onClientThread()) {
         action.run();
         return;
      }

      Object scope;
      synchronized (this) {
         this.userCalls++;
         scope = this.beginCommand(line);
      }

      try {
         action.run();
      } finally {
         synchronized (this) {
            this.endCommand(scope);
            this.userCalls--;
         }
      }
   }

   /** The innermost running command ("@get furnace 1"), or null. */
   public synchronized String currentCommandLabel() {
      if (!this.out.onClientThread()) {
         return null;
      }

      Scope inner = this.scopes.peekFirst();
      return inner == null ? null : inner.label;
   }

   private Scope outerScope() {
      return this.out.onClientThread() ? this.scopes.peekLast() : null;
   }

   private void report(CommandReply reply) {
      String text = reply.historyText();
      if (text == null) {
         return;
      }

      ActivityEntry entry = this.history.add(reply.level(), reply.label(), text, null);
      this.log(entry);
      ToastSpec toast = reply.toast();
      if (toast != null) {
         this.history.markToasted(entry);
         this.out.toast(toast);
      }
   }

   // ------------------------------------------------------------------ user tasks

   /**
    * A user task starts. It is named after the running command ("@get furnace 1"), else {@code fallbackLabel}. The same
    * task again (unpause) keeps its name and start time. A task that was still finishing (a "@a; @b" chain) is reported
    * first; one that was simply replaced is noted in the history.
    */
   public synchronized void taskStarted(Object task, String fallbackLabel) {
      String command = this.currentCommandLabel();
      Scope outer = this.outerScope();
      if (outer != null) {
         outer.reply.markStartedTask();
      }

      if (task != null && task == this.currentTask && this.taskLabel != null) {
         return;
      }

      String label = command != null ? command : fallbackLabel;
      label = label == null || label.isBlank() ? "task" : ActivityLog.stripColors(label).strip();
      if (this.taskLabel != null) {
         if (this.outcome.isEnding()) {
            this.finishTask(false);
         } else {
            this.log(this.history.add(Level.DETAIL, "Stopped " + this.taskLabel + " (replaced by " + label + ")"));
         }
      }

      this.currentTask = task;
      this.taskLabel = label;
      this.taskStart = this.clock.getAsLong();
      this.outcome.reset();
   }

   /** The user task is finishing: what is said from now on is its outcome. */
   public synchronized void taskEnding() {
      if (this.taskLabel != null) {
         this.outcome.beginEnding();
      }
   }

   /**
    * The user task ended. {@code cancelled}: stopped by the player (history only; the stop answers for itself), else a
    * "Done"/"Stopped" entry and toast. {@code legacy}: the old chat line for {@code chatMessages}, or null.
    */
   public synchronized void taskEnded(boolean cancelled, String legacy) {
      if (legacy != null) {
         this.out.chat(Level.INFO, legacy);
      }

      this.finishTask(cancelled);
   }

   /** The idle command took over: no user task to report on. */
   public synchronized void taskIdle() {
      this.currentTask = null;
      this.taskLabel = null;
      this.outcome.reset();
   }

   /** The name of the running user task, or null. */
   public synchronized String taskLabel() {
      return this.taskLabel;
   }

   private void finishTask(boolean cancelled) {
      if (this.taskLabel == null) {
         return;
      }

      long now = this.clock.getAsLong();
      long duration = Math.max(0, now - this.taskStart);
      String label = this.taskLabel;
      this.currentTask = null;
      this.taskLabel = null;
      if (cancelled) {
         this.outcome.reset();
         this.log(this.history.add(Level.DETAIL, "Stopped " + label + " after " + ToastText.duration(duration)));
         return;
      }

      OutcomeTracker.TaskEnd end = this.outcome.end(label, duration, now);
      ActivityEntry entry = this.history.add(end.level(), end.title(), end.detail(), null);
      this.log(entry);
      if (end.toast()) {
         this.history.markToasted(entry);
         this.out.toast(new ToastSpec(ToastSpec.TASK, end.level(), end.title(), end.detail(), null));
      }
   }
}
