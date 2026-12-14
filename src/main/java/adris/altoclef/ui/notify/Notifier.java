package adris.altoclef.ui.notify;

import adris.altoclef.AltoClef;
import adris.altoclef.Settings;
import adris.altoclef.ui.AltoClefClientInit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one place AltoClef tells the player something (docs/NO-CHAT.md). Nothing goes to chat unless the
 * {@code chatMessages} setting asks for the old chat output.
 *
 * <ul>
 *   <li>Every message goes to the activity history ({@link #history()}, the H screen's Activity tab) and to the game
 *   log (logs/latest.log), where the chat lines used to end up.</li>
 *   <li>Routine chatter ({@link #detail}, {@link #info}, {@link #warn}) stays in the history.</li>
 *   <li>A small toast (top right, at most {@value ToastLayout#MAX_VISIBLE}, fades by itself) for what matters: the
 *   reply to a command you ran, a task that finished or stopped, the bot needing you ({@link #needsYou}), an
 *   unfinished job, errors ({@link #error}: short toast, full text and stack trace in the history and game log).</li>
 * </ul>
 *
 * <p>The rules live in {@link Router} (pure Java, unit tested); this class is the Minecraft side: it draws the toasts
 * ({@link ActivityToast}), writes the game log, prints the old chat lines when {@code chatMessages} is on, and keeps
 * Baritone's output in the history ({@link BaritoneOutput}). Thread-safe: toasts and chat hop to the client thread.</p>
 */
public final class Notifier {
   private static final Logger GAME_LOG = LoggerFactory.getLogger("AltoClef");
   private static final ActivityLog HISTORY = new ActivityLog();
   private static final ToastSlots<ActivityToast> SLOTS = new ToastSlots<>(ToastLayout.MAX_VISIBLE);
   private static final Router ROUTER = new Router(HISTORY, new GameOutput(), System::currentTimeMillis);
   private static long toastSerial;

   private Notifier() {
   }

   /** The activity history (newest first via {@link ActivityLog#newestFirst()}). */
   public static ActivityLog history() {
      return HISTORY;
   }

   // ------------------------------------------------------------------ messages

   /** Routine chatter: history only, hidden by the Activity tab's "No details" filter. */
   public static void detail(String text) {
      ROUTER.post(Level.DETAIL, text, true);
   }

   /** A normal message: history only, or part of the reply when a command is running. */
   public static void info(String text) {
      ROUTER.post(Level.INFO, text, true);
   }

   /** A warning: history only, or part of the reply when a command is running (then the toast is orange). */
   public static void warn(String text) {
      ROUTER.post(Level.WARNING, text, true);
   }

   /** A Baritone line: history only; with chatMessages it reaches chat through Baritone's own logger instead. */
   static void baritone(Level level, String text) {
      ROUTER.post(level, text, false);
   }

   /** Something went wrong: full text and the caller's stack trace to the history and game log, a short toast. */
   public static void error(String message) {
      ROUTER.error(message, null, callerStack());
   }

   /** Something went wrong with an exception: its stack trace goes to the history and game log, a short toast. */
   public static void error(String message, Throwable error) {
      ROUTER.error(message, error, error == null ? callerStack() : null);
   }

   /** The bot needs something from the player ("Type a goto target first", "Depot full"): a toast and a history entry. */
   public static void needsYou(String title, String detail) {
      toast(new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, title, detail, null));
   }

   /** Like {@link #needsYou(String, String)}; with chatMessages, {@code chatLine} (clickable buttons and all) is printed. */
   public static void needsYou(String title, String detail, Component chatLine) {
      ROUTER.toast(new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, title, detail, null), null);
      legacyChat(chatLine);
   }

   /** A toast plus a history entry (title and detail), right away. */
   public static void toast(Level level, String title, String detail) {
      toast(new ToastSpec(null, level, title, detail, null));
   }

   /** A toast plus a history entry (title and detail), right away. */
   public static void toast(ToastSpec spec) {
      ROUTER.toast(spec, Router.legacyLine(spec));
   }

   /**
    * A one-line confirmation from the UI ({@code CommandDispatch.confirm}): part of the reply while a command runs, the
    * outcome while a task is finishing (the "Done" toast quotes it), otherwise a toast of its own.
    */
   public static void notice(Level level, String text) {
      ROUTER.notice(level, text);
   }

   /** Old-style chat output only: printed when {@code chatMessages} is on, dropped otherwise. */
   public static void legacyChat(String text) {
      chatLine(Level.INFO, text);
   }

   /** A ready-made chat line (clickable buttons and all), printed only when {@code chatMessages} is on. */
   public static void legacyChat(Component line) {
      if (line != null && chatMessages()) {
         onClient(() -> {
            Minecraft mc = minecraft();
            if (mc != null && mc.player != null && mc.gui != null) {
               mc.gui.chatListener().handleSystemMessage(line, false);
            }
         });
      }
   }

   // ------------------------------------------------------------------ commands and tasks (see Router)

   /** A command starts running (CommandExecutor). Returns the handle for {@link #endCommand}. */
   public static Object beginCommand(String label) {
      return ROUTER.beginCommand(label);
   }

   /** The command returned: its reply becomes one history entry (and a toast when it should). */
   public static void endCommand(Object handle) {
      ROUTER.endCommand(handle);
   }

   /** Run something the player asked for (chat, H screen, J popup, /altoclef): its reply always gets a toast. */
   public static void userCall(String line, Runnable action) {
      ROUTER.userCall(line, action);
   }

   /** The command running right now ("@get furnace 1"), or null. */
   public static String currentCommandLabel() {
      return ROUTER.currentCommandLabel();
   }

   /** UserTaskChain.runTask. */
   public static void taskStarted(Object task, String fallbackLabel) {
      ROUTER.taskStarted(task, fallbackLabel);
   }

   /** UserTaskChain.onTaskFinish, before the finish callback runs. */
   public static void taskEnding() {
      ROUTER.taskEnding();
   }

   /** UserTaskChain.onTaskFinish, at the end. {@code legacy}: the old chat line, for chatMessages. */
   public static void taskEnded(boolean cancelled, String legacy) {
      ROUTER.taskEnded(cancelled, legacy);
   }

   /** The idle command took over. */
   public static void taskIdle() {
      ROUTER.taskIdle();
   }

   /** Client tick: keep Baritone's output in the history. */
   public static void tick() {
      BaritoneOutput.ensureInstalled();
   }

   // ------------------------------------------------------------------ toasts

   /** Hide all AltoClef toasts now (the Activity tab is open: they would only cover it). */
   public static void hideToasts() {
      onClient(() -> {
         for (ActivityToast toast : SLOTS.drain()) {
            toast.hide();
         }
      });
   }

   private static void showToast(ToastSpec spec) {
      onClient(() -> {
         Minecraft mc = minecraft();
         if (mc == null || mc.gui == null) {
            return;
         }

         ToastManager manager = mc.gui.toastManager();
         SLOTS.prune(t -> t.isHiding() || manager.getToast(ActivityToast.class, t.getToken()) != t);
         ActivityToast live = SLOTS.get(spec.kind());
         if (live != null) {
            live.replace(spec);
            SLOTS.touch(spec.kind());
            return;
         }

         ActivityToast toast = new ActivityToast(spec, ++toastSerial);
         for (ActivityToast old : SLOTS.admit(spec.kind(), toast)) {
            old.hide();
         }

         manager.addToast(toast);
      });
   }

   // ------------------------------------------------------------------ chat (chatMessages only) and game log

   /** The old chat output when the {@code chatMessages} setting asks for it, formatted as before. */
   private static void chatLine(Level level, String raw) {
      if (raw == null || !chatMessages()) {
         return;
      }

      Settings settings = settings();
      String prefix = prefix();
      String line;
      if (level == Level.ERROR) {
         line = "§2§l§c" + prefix + "[ERROR] " + raw + "§r";
      } else if (level == Level.WARNING) {
         if (settings != null && settings.shouldHideAllWarningLogs()) {
            return;
         }

         line = "§2§l§o" + prefix + "§c" + raw + "§r";
      } else {
         line = "§2§l§o" + prefix + "§r" + raw;
      }

      legacyChat(Component.literal(line));
   }

   private static void gameLog(ActivityEntry entry, Throwable error, String where) {
      Settings settings = settings();
      if (settings != null && "NONE".equals(settings.getLogLevel())) {
         return;
      }

      int n = entry.count();
      String line = prefix() + (entry.level() == Level.WARNING ? "WARNING: " : entry.level() == Level.ERROR ? "ERROR: " : "") + entry.flat()
         + (n > 1 ? " (x" + n + ")" : "");
      switch (entry.level()) {
         case ERROR -> {
            if (error != null) {
               GAME_LOG.error(line, error);
            } else {
               GAME_LOG.error(n == 1 && where != null && !where.isEmpty() ? line + "\nat:\n" + where : line);
            }
         }
         case WARNING -> GAME_LOG.warn(line);
         default -> GAME_LOG.info(line);
      }
   }

   /** The stack of whoever called into Debug/Notifier, without the notifier's own frames. */
   private static String callerStack() {
      StringBuilder sb = new StringBuilder();
      boolean skipping = true;
      for (StackTraceElement ste : Thread.currentThread().getStackTrace()) {
         String cls = ste.getClassName();
         if (skipping && (cls.equals(Thread.class.getName()) || cls.equals(Notifier.class.getName()) || cls.equals("adris.altoclef.Debug"))) {
            continue;
         }

         skipping = false;
         sb.append(ste).append('\n');
      }

      return sb.toString();
   }

   // ------------------------------------------------------------------ settings and threads

   private static Settings settings() {
      AltoClef mod = AltoClef.getInstance();
      return mod == null ? null : mod.getModSettings();
   }

   /** Whether the old chat output is wanted ({@code chatMessages} in altoclef_settings.json, default false). */
   public static boolean chatMessages() {
      Settings settings = settings();
      return settings != null && settings.shouldShowChatMessages();
   }

   private static String prefix() {
      Settings settings = settings();
      String prefix = settings == null ? null : settings.getChatLogPrefix();
      return prefix == null ? "[Alto Clef] " : prefix;
   }

   /** The key that opens the AltoClef screen, as the player sees it ("H"). */
   public static String screenKey() {
      try {
         KeyMapping key = AltoClefClientInit.openScreenKey();
         if (key != null && !key.isUnbound()) {
            return key.getTranslatedKeyMessage().getString();
         }
      } catch (RuntimeException ignored) {
      }

      return "H";
   }

   private static Minecraft minecraft() {
      try {
         return Minecraft.getInstance();
      } catch (RuntimeException | LinkageError e) {
         return null;
      }
   }

   private static void onClient(Runnable r) {
      Minecraft mc = minecraft();
      if (mc == null) {
         return;
      }

      if (mc.isSameThread()) {
         r.run();
      } else {
         mc.execute(r);
      }
   }

   /** The game side of the router. */
   private static final class GameOutput implements Router.Output {
      @Override
      public boolean onClientThread() {
         Minecraft mc = minecraft();
         return mc != null && mc.isSameThread();
      }

      @Override
      public void toast(ToastSpec spec) {
         showToast(spec);
      }

      @Override
      public void chat(Level level, String text) {
         chatLine(level, text);
      }

      @Override
      public void gameLog(ActivityEntry entry, Throwable error, String where) {
         Notifier.gameLog(entry, error, where);
      }

      @Override
      public int width(String text) {
         Minecraft mc = minecraft();
         return mc != null && mc.font != null ? mc.font.width(text) : text.length() * 6;
      }

      @Override
      public String screenKey() {
         return Notifier.screenKey();
      }
   }
}
