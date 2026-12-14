package adris.altoclef.ui;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.commandsystem.CommandHistory;
import adris.altoclef.commandsystem.CommandQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** One place for the UI to run or queue an AltoClef command, record it in history and confirm it to the player. */
public final class CommandDispatch {
   private static final SystemToast.SystemToastId TOAST_ID = new SystemToast.SystemToastId(2500L);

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
      confirm("Running " + prefix() + cmd);
      AltoClef.getCommandExecutor().executeWithPrefix(cmd);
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
      confirm("Queued " + prefix() + cmd + " (" + CommandQueue.getInstance().getPending().size() + " waiting)");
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
      confirm("Bot stopped");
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

   /** Chat line plus a short toast, so it is visible even with chat hidden. */
   public static void confirm(String message) {
      Debug.logMessage(message);
      try {
         SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), TOAST_ID, Component.literal("AltoClef"), Component.literal(message));
      } catch (Exception e) {
         Debug.logInternal("Toast failed: " + e.getMessage());
      }
   }
}
