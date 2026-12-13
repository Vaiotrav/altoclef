package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.ArgParser;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.commandsystem.args.StringArgRest;
import adris.altoclef.commandsystem.exception.CommandException;
import java.util.Arrays;
import java.util.List;

/**
 * {@code @queue <cmd> ; <cmd> ...} adds commands to run one after another; {@code @queue clear|list|skip}.
 * The executor hands this command its whole line (see {@link Command#takesWholeLine()}), so ';' is not split early.
 */
public class QueueCommand extends Command {
   private String rawLine = "";

   public QueueCommand() {
      super("queue", "Run commands one after another: @queue get log 8 ; get crafting_table ; hunt cow 3   |  @queue list|clear|skip", new StringArgRest("cmd ; cmd ... | list | clear | skip"));
   }

   @Override
   public boolean takesWholeLine() {
      return true;
   }

   @Override
   public void run(AltoClef mod, String line, Runnable onFinish) throws CommandException {
      this.rawLine = line == null ? "" : line;
      super.run(mod, line, onFinish);
   }

   @Override
   protected void call(AltoClef mod, ArgParser parser) {
      CommandQueue queue = CommandQueue.getInstance();
      String rest = this.rawLine.strip();
      int space = rest.indexOf(' ');
      rest = space == -1 ? "" : rest.substring(space + 1).strip();
      String prefix = mod.getModSettings().getCommandPrefix();
      switch (rest) {
         case "", "list" -> {
            String current = queue.getCurrent();
            List<String> pending = queue.getPending();
            if (current == null && pending.isEmpty()) {
               mod.log("Queue is empty.");
            } else {
               mod.log("Queue: now " + (current == null ? "-" : prefix + current));

               for (int i = 0; i < pending.size(); i++) {
                  mod.log("  " + (i + 1) + ". " + prefix + pending.get(i));
               }
            }
         }
         case "clear" -> {
            queue.clear();
            mod.log("Queue cleared (the running task keeps going; use " + prefix + "stop to stop it).");
         }
         case "skip" -> {
            queue.skip();
            mod.log("Skipped the running queue entry.");
         }
         default -> {
            List<String> parts = Arrays.stream(rest.split(";")).map(String::strip).filter(s -> !s.isEmpty()).toList();
            queue.addAll(parts);
            mod.log("Queued " + parts.size() + " command(s); " + queue.getPending().size() + " waiting.");
         }
      }

      this.finish();
   }
}
