package adris.altoclef.commandsystem;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.commandsystem.args.Arg;
import adris.altoclef.commandsystem.args.GoToTargetArg;
import adris.altoclef.commandsystem.args.ListArg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

public abstract class Command {
   private final ArgParser parser;
   private final Arg<?>[] args;
   private final List<String> names;
   private final String description;
   private AltoClef mod;
   private Runnable onFinish = null;
   private int minArgCount = 0;

   public Command(String name, String description, Arg<?>... args) {
      this(List.of(name), description, args);
   }

   public Command(List<String> names, String description, Arg<?>... args) {
      this.names = names;
      this.description = description;
      this.parser = new ArgParser(args);
      this.args = args;
   }

   public void run(AltoClef mod, String line, Runnable onFinish) throws CommandException {
      this.onFinish = onFinish;
      this.mod = mod;
      this.parser.loadArgs(line, true);
      this.call(mod, this.parser);
   }

   protected void finish() {
      if (this.onFinish != null) {
         this.onFinish.run();
      }
   }

   public String getHelpRepresentation(String usedName) throws RuntimeCommandException {
      return this.getHelpRepresentation(usedName, -1);
   }

   public String getHelpRepresentation(String usedName, int fromArg) throws RuntimeCommandException {
      if (!this.names.contains(usedName)) {
         throw new RuntimeCommandException("Cannot invoke command with name '" + usedName + "', " + this.names);
      }

      StringBuilder sb;
      if (fromArg < 0) {
         fromArg = 0;
         sb = new StringBuilder(usedName).append(" ");
      } else {
         sb = new StringBuilder();
      }

      Arg<?>[] parserArgs = this.parser.getArgs();

      for (int i = fromArg; i < parserArgs.length; i++) {
         Arg<?> arg = parserArgs[i];
         sb.append(arg.getHelpRepresentation());
         if (i + 1 < parserArgs.length) {
            sb.append(" ");
         }
      }

      return sb.toString();
   }

   protected void log(Object message) {
      Debug.logMessage(message.toString());
   }

   protected void logError(Object message) {
      Debug.logError(message.toString());
   }

   protected abstract void call(AltoClef var1, ArgParser var2) throws CommandException;

   public List<String> getNames() {
      return Collections.unmodifiableList(this.names);
   }

   public String getDescription() {
      return this.description;
   }

   public final Stream<String> resolveTabCompletions(String line) throws CommandException {
      StringReader reader = new StringReader(line);
      reader.next();

      for (int i = 0; i < this.args.length; i++) {
         Arg<?> arg = this.args[i];
         if (!reader.hasNext() && !line.endsWith(" ")) {
            return Stream.empty();
         }

         Arg.ParseResult result = arg.consumeIfSupplied(reader);
         if (result == Arg.ParseResult.BAD_SYNTAX) {
            return Stream.empty();
         }

         if (result == Arg.ParseResult.NOT_FINISHED) {
            if (reader.hasNext() && i == this.args.length - 1) {
               StringReader copy = reader.copy();

               try {
                  arg.parseArg(copy);
               } catch (CommandException var8) {
               }

               String wasParsing = reader.peek();
               if ((copy.hasNext() || line.endsWith(" ") && !wasParsing.isBlank() && !(arg instanceof ListArg)) && !(arg instanceof GoToTargetArg)) {
                  return Stream.empty();
               }
            }

            return arg.getSuggestions(reader);
         }
      }

      return Stream.empty();
   }

   public Arg<?>[] getArgs() {
      return this.args;
   }

   /** If true, the executor passes this command the rest of the line unsplit, ';' included (used by @queue). */
   public boolean takesWholeLine() {
      return false;
   }

   /**
    * The line to save in the job journal (altoclef/jobs.json) so this job can be resumed after a disconnect, or null
    * if this run of the command is not a resumable job. {@code line} is the command as run, without prefix.
    */
   public String journalLine(String line) {
      return null;
   }

   /** True if this run replaces the running task with something that can't be resumed (ends the journaled job). */
   public boolean endsJob(String line) {
      return false;
   }

   /** First word after the command name, lower case ("" if none): handy for sub-command based journalLine. */
   protected static String subCommand(String line) {
      String[] parts = line == null ? new String[0] : line.strip().split("\\s+");
      return parts.length > 1 ? parts[1].toLowerCase(java.util.Locale.ROOT) : "";
   }
}
