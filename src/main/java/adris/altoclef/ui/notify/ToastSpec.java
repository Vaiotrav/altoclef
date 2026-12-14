package adris.altoclef.ui.notify;

/**
 * What a toast says: one title line and one short detail line, plus an optional dim hint at the right of the title
 * ("+3 more"). {@code kind} groups toasts: a new toast of a kind that is still on screen updates it instead of
 * stacking another one.
 */
public record ToastSpec(String kind, Level level, String title, String detail, String hint) {
   /** Command replies ("@depot set" / "Depot set at ..."). */
   public static final String COMMAND = "command";
   /** A task finished or stopped by itself. */
   public static final String TASK = "task";
   /** The bot needs something from the player. */
   public static final String ATTENTION = "attention";
   /** Something went wrong. */
   public static final String ERROR = "error";
   /** Anything else worth a toast. */
   public static final String INFO = "info";

   public ToastSpec {
      kind = kind == null || kind.isBlank() ? defaultKind(level) : kind;
      level = level == null ? Level.INFO : level;
      title = title == null ? "" : ActivityLog.stripColors(title);
      detail = detail == null ? "" : ActivityLog.stripColors(detail);
   }

   public static String defaultKind(Level level) {
      if (level == null) {
         return INFO;
      }

      return switch (level) {
         case ERROR -> ERROR;
         case ATTENTION -> ATTENTION;
         case SUCCESS -> TASK;
         default -> INFO;
      };
   }

   public static ToastSpec of(Level level, String title, String detail) {
      return new ToastSpec(null, level, title, detail, null);
   }
}
