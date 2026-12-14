package adris.altoclef.ui;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.CommandHistory;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.ui.notify.Level;
import adris.altoclef.ui.notify.Notifier;
import adris.altoclef.ui.notify.ToastSpec;

/**
 * One place for the UI to run or queue an AltoClef command, record it in history and confirm it to the player.
 * quiet-ui: confirmations are toasts and Activity entries (docs/NO-CHAT.md), never chat.
 */
public final class CommandDispatch {
   private CommandDispatch() {
   }

   public static String prefix() {
      AltoClef mod = AltoClef.getInstance();
      return mod != null && mod.getModSettings() != null ? mod.getModSettings().getCommandPrefix() : "@";
   }

   /** Run now (replacing the current user task, as typing it in chat would). */
   public static boolean run(String line) {
      if (AltoClef.getCommandExecutor() == null || !AltoClef.inGame()) {
         return false;
      }

      String cmd = CommandQueue.stripPrefix(line);
      if (cmd.isEmpty()) {
         return false;
      }

      CommandHistory.record(cmd);
      // quiet-ui: the command's reply toast says it started (or why not); the old chat line only with chatMessages.
      Notifier.legacyChat("Running " + prefix() + cmd);
      Notifier.userCall(prefix() + cmd, () -> AltoClef.getCommandExecutor().executeWithPrefix(cmd));
      return true;
   }

   /** Append to the command queue; it starts by itself once the bot is free. */
   public static boolean enqueue(String line) {
      String cmd = CommandQueue.stripPrefix(line);
      if (cmd.isEmpty()) {
         return false;
      }

      CommandHistory.record(cmd);
      CommandQueue.getInstance().add(cmd);
      int waiting = CommandQueue.getInstance().getPending().size();
      Notifier.toast(new ToastSpec(ToastSpec.COMMAND, Level.INFO, "Queued " + prefix() + cmd, waiting + " waiting", null)); // quiet-ui
      return true;
   }

   /** Exactly what {@code @stop} does (stop every task, clear the queue), plus a "Bot stopped" toast. */
   public static void stopBot() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || !AltoClef.inGame()) {
         return;
      }

      mod.stopTasks();
      adris.altoclef.journal.JobJournal.get().clear("stopped");
      Notifier.toast(new ToastSpec(ToastSpec.COMMAND, Level.INFO, "Bot stopped", "", null)); // quiet-ui
   }

   /** True while a user task (not the idle command) runs, or the queue has work: when a Stop button makes sense. */
   public static boolean isBotBusy() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || mod.getUserTaskChain() == null) {
         return false;
      }

      boolean task = mod.getUserTaskChain().isActive() && !mod.getUserTaskChain().isRunningIdleTask();
      return task || mod.isPaused() || CommandQueue.getInstance().isActive();
   }

   public static boolean runOrQueue(String line, boolean queue) {
      return queue ? enqueue(line) : run(line);
   }

   /**
    * A short confirmation: a toast and an Activity entry (quiet-ui: no chat line). While a command runs it becomes part
    * of that command's reply; while a task is finishing, its "Done" toast quotes it.
    */
   public static void confirm(String message) {
      Notifier.notice(Level.INFO, message);
   }
}
