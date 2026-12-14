package adris.altoclef.ui.notify;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything one AltoClef command says while it runs (the synchronous part of {@code Command.run}): its reply.
 * The notifier collects the reply here and, when the command returns, records it as one Activity entry (title = the
 * command) and shows one toast for it.
 *
 * <p>{@code user}: the player ran it (chat, H screen, J popup, /altoclef). A user command always gets a toast, even
 * without a reply ("Started" / "Done"); a command the bot ran itself (queue entry, idle command, resume) only gets a
 * toast when its reply is a warning or worse. Pure Java.</p>
 */
public final class CommandReply {
   private final String label;
   private final boolean user;
   private final List<String> lines = new ArrayList<>();
   private Level level;
   private boolean startedTask;
   private boolean childReported;

   public CommandReply(String label, boolean user) {
      this.label = label == null ? "" : ActivityLog.stripColors(label).strip();
      this.user = user;
   }

   public String label() {
      return this.label;
   }

   public boolean user() {
      return this.user;
   }

   /** Add reply text (several lines allowed); blank lines are dropped. */
   public void add(Level level, String text) {
      String clean = ActivityLog.clean(text);
      if (clean.isEmpty()) {
         return;
      }

      for (String line : clean.split("\n")) {
         if (!line.isBlank()) {
            this.lines.add(line);
         }
      }

      this.level = Level.max(this.level, level == null ? Level.INFO : level);
   }

   /** The command started a user task (so "Started" is the right word when it said nothing). */
   public void markStartedTask() {
      this.startedTask = true;
   }

   public boolean startedTask() {
      return this.startedTask;
   }

   /** A command run inside this one already reported (so this outer one stays quiet if it has nothing to add). */
   public void markChildReported() {
      this.childReported = true;
   }

   public boolean isEmpty() {
      return this.lines.isEmpty();
   }

   public List<String> lines() {
      return List.copyOf(this.lines);
   }

   /** The most important level among the reply lines (INFO when there are none). */
   public Level level() {
      return this.level == null ? Level.INFO : this.level;
   }

   /** Whether this command reports anything at all when it returns. */
   public boolean reports() {
      return !this.label.isEmpty() && (!this.lines.isEmpty() || this.user && !this.childReported);
   }

   /** The Activity entry's text, or null when nothing is reported. */
   public String historyText() {
      if (!this.reports()) {
         return null;
      }

      return this.lines.isEmpty() ? this.quietWord() : String.join("\n", this.lines);
   }

   /** The toast for this reply, or null for none. */
   public ToastSpec toast() {
      if (!this.reports()) {
         return null;
      }

      if (this.lines.isEmpty()) {
         return new ToastSpec(ToastSpec.COMMAND, Level.INFO, this.label, this.quietWord(), null);
      }

      if (!this.user && !this.level().atLeast(Level.WARNING)) {
         return null;
      }

      int more = this.lines.size() - 1;
      return new ToastSpec(ToastSpec.COMMAND, this.level(), this.label, this.lines.get(0), more > 0 ? "+" + more + " more" : null);
   }

   private String quietWord() {
      return this.startedTask ? "Started" : "Done";
   }
}
