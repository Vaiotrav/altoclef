package adris.altoclef.commandsystem;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.args.StringArgRest;
import adris.altoclef.commandsystem.exception.CommandException;
import java.util.Arrays;
import java.util.List;

/** A command with sub-commands that parses its own words (e.g. {@code @farm build}, {@code @furnaces forget}). */
public abstract class RawLineCommand extends Command {
   public RawLineCommand(String name, String description, String usage) {
      super(name, description, new StringArgRest(usage));
   }

   @Override
   public void run(AltoClef mod, String line, Runnable onFinish) throws CommandException {
      String rest = line == null ? "" : line.strip();
      int space = rest.indexOf(' ');
      rest = space == -1 ? "" : rest.substring(space + 1).strip();
      List<String> words = rest.isEmpty() ? List.of() : Arrays.asList(rest.split("\\s+"));
      super.run(mod, line, onFinish);
      this.callWords(mod, words);
   }

   @Override
   protected final void call(AltoClef mod, ArgParser parser) {
      // Words are handled in callWords, after the base class stored the finish callback.
   }

   protected abstract void callWords(AltoClef mod, List<String> words) throws CommandException;

   /** Public so tasks started by a sub-command can report back. */
   public void done() {
      this.finish();
   }

   protected static int parseInt(List<String> words, int index, int fallback) {
      if (words.size() <= index) {
         return fallback;
      }

      try {
         return Integer.parseInt(words.get(index));
      } catch (NumberFormatException e) {
         return fallback;
      }
   }
}
