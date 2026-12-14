package adris.altoclef;

import adris.altoclef.ui.notify.Notifier;

/**
 * AltoClef's logging front door. quiet-ui: nothing here prints to chat any more; messages go to the notifier
 * ({@link Notifier}): the H screen's Activity tab, toasts for what matters, and the game log. See docs/NO-CHAT.md.
 *
 * <ul>
 *   <li>{@link #logInternal}: console only (logLevel ALL), as before.</li>
 *   <li>{@link #logDetail}: routine chatter, Activity tab only.</li>
 *   <li>{@link #logMessage}: a normal message, Activity tab (or the reply toast of the command that is running).</li>
 *   <li>{@link #logWarning}: a warning, Activity tab (orange; in the reply toast when a command is running).</li>
 *   <li>{@link #logError}: an error: short toast, full text and stack trace in the Activity tab and the game log.</li>
 * </ul>
 */
public class Debug {
   public static void logInternal(String message) {
      if (canLog(0)) {
         System.out.println("ALTO CLEF: " + message);
      }
   }

   public static void logInternal(String format, Object... args) {
      logInternal(String.format(format, args));
   }

   /** Routine chatter ("Refreshed inventory..."): Activity tab only, hidden by its "No details" filter. */
   public static void logDetail(String message) {
      Notifier.detail(message);
   }

   /** {@code prefix} used to choose whether chat showed "[Alto Clef]"; the Activity tab has no prefix. */
   public static void logMessage(String message, boolean prefix) {
      Notifier.info(message);
   }

   public static void logMessage(String message) {
      Notifier.info(message);
   }

   public static void logMessage(String format, Object... args) {
      logMessage(String.format(format, args));
   }

   public static void logWarning(String message) {
      Notifier.warn(message);
   }

   public static void logWarning(String format, Object... args) {
      logWarning(String.format(format, args));
   }

   /** An error, with the stack trace of where it was logged from. */
   public static void logError(String message) {
      Notifier.error(message);
   }

   /** An error caused by an exception: the exception's own stack trace is kept. */
   public static void logError(String message, Throwable error) {
      Notifier.error(message, error);
   }

   public static void logError(String format, Object... args) {
      logError(String.format(format, args));
   }

   public static void logStack() {
      logInternal("STACKTRACE: \n" + getStack(2));
   }

   private static String getStack(int toSkip) {
      StringBuilder stacktrace = new StringBuilder();

      for (StackTraceElement ste : Thread.currentThread().getStackTrace()) {
         if (toSkip-- <= 0) {
            stacktrace.append(ste.toString()).append("\n");
         }
      }

      return stacktrace.toString();
   }

   private static boolean canLog(int level) {
      if (AltoClef.getInstance() != null && AltoClef.getInstance().getModSettings() != null) {
         String enabledLogLevel = AltoClef.getInstance().getModSettings().getLogLevel();

         return switch (enabledLogLevel) {
            case "NONE" -> false;
            case "ALL" -> true;
            case "NORMAL" -> level == 1 || level == 2;
            case "WARN" -> level == 1;
            case "ERROR" -> level == 2;
            default -> level != 0;
         };
      } else {
         return true;
      }
   }
}
