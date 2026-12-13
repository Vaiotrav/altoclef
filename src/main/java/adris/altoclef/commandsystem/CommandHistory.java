package adris.altoclef.commandsystem;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/** The most recent distinct commands (without prefix), newest first. Fed by chat, the command screen and point-to-command. */
public final class CommandHistory {
   public static final int MAX = 10;
   private static final LinkedList<String> recent = new LinkedList<>();
   private static int version;
   // Control commands are one click away on the screen already; keep "Recent" for real work.
   private static final Set<String> NOT_RECORDED = Set.of("help", "stop", "cancel", "pause", "resume", "unpause", "status", "coords", "inventory", "list");

   private CommandHistory() {
   }

   public static synchronized void record(String line) {
      String s = CommandQueue.stripPrefix(line);
      String first = s.split(" ", 2)[0];
      if (s.isEmpty() || NOT_RECORDED.contains(first) || s.equals("queue") || s.startsWith("queue list") || s.startsWith("queue clear") || s.startsWith("queue skip")) {
         return;
      }

      recent.remove(s);
      recent.addFirst(s);

      while (recent.size() > MAX) {
         recent.removeLast();
      }

      version++;
   }

   public static synchronized List<String> get() {
      return new ArrayList<>(recent);
   }

   public static synchronized int getVersion() {
      return version;
   }
}
