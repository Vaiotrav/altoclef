package adris.altoclef.commandsystem;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;
import java.util.Collection;
import java.util.HashMap;
import java.util.function.Consumer;

public class CommandExecutor {
   private final HashMap<String, Command> commandSheet = new HashMap<>();
   private final AltoClef mod;

   public CommandExecutor(AltoClef mod) {
      this.mod = mod;
   }

   public void registerNewCommand(Command... commands) {
      for (Command command : commands) {
         for (String name : command.getNames()) {
            if (this.commandSheet.containsKey(name)) {
               Debug.logInternal("Command with name " + name + " already exists! Can't register that name twice.");
            } else {
               this.commandSheet.put(name, command);
            }
         }
      }
   }

   public String getCommandPrefix() {
      return this.mod.getModSettings().getCommandPrefix();
   }

   public boolean isClientCommand(String line) {
      return line.startsWith(this.getCommandPrefix());
   }

   private void executeRecursive(Command[] commands, String[] parts, int index, Runnable onFinish, Consumer<CommandException> getException) {
      if (index >= commands.length) {
         onFinish.run();
      } else {
         Command command = commands[index];
         String part = parts[index];
         // quiet-ui: what the command says while it runs becomes its reply (one Activity entry, one toast).
         String label = part.strip().startsWith(this.getCommandPrefix()) ? part.strip() : this.getCommandPrefix() + part.strip();
         Object scope = adris.altoclef.ui.notify.Notifier.beginCommand(label);

         try {
            if (command == null) {
               getException.accept(new RuntimeCommandException("Invalid command:" + part));
               this.executeRecursive(commands, parts, index + 1, onFinish, getException);
            } else {
               String stripped = part.strip();
               adris.altoclef.journal.JobJournal.get().onCommandStart(command, stripped);
               command.run(this.mod, stripped, () -> {
                  adris.altoclef.journal.JobJournal.get().onCommandFinished(command, stripped);
                  this.executeRecursive(commands, parts, index + 1, onFinish, getException);
               });
            }
         } catch (CommandException var11) {
            CommandException ae = var11;

            try {
               getException.accept(
                  new RuntimeCommandException(ae.getMessage() + "\nUsage: " + command.getHelpRepresentation(new StringReader(part).nextOrEmpty()), ae)
               );
            } catch (RuntimeCommandException e) {
               throw new IllegalStateException("Should not happen!");
            }
         } finally {
            adris.altoclef.ui.notify.Notifier.endCommand(scope); // quiet-ui
         }
      }
   }

   public void execute(String line, Runnable onFinish, Consumer<CommandException> getException) {
      if (this.isClientCommand(line)) {
         // quiet-ui: parse errors ("Command foo does not exist.") belong to this line's reply too.
         Object scope = adris.altoclef.ui.notify.Notifier.beginCommand(line.strip());

         try {
            line = line.substring(this.getCommandPrefix().length());
            String[] parts = this.takesWholeLine(line) ? new String[]{line} : line.split(";");
            Command[] commands = new Command[parts.length];

            try {
               for (int i = 0; i < parts.length; i++) {
                  String part = parts[i].strip();
                  if (part.startsWith(this.getCommandPrefix())) {
                     part = part.substring(this.getCommandPrefix().length());
                  }

                  commands[i] = this.getCommand(part);
               }
            } catch (CommandException e) {
               getException.accept(e);
            }

            this.executeRecursive(commands, parts, 0, onFinish, getException);
         } finally {
            adris.altoclef.ui.notify.Notifier.endCommand(scope); // quiet-ui
         }
      }
   }

   public void execute(String line, Consumer<CommandException> getException) {
      this.execute(line, () -> {}, getException);
   }

   public void execute(String line) {
      this.execute(line, ex -> Debug.logWarning(ex.getMessage()));
   }

   public void executeWithPrefix(String line) {
      if (!line.startsWith(this.getCommandPrefix())) {
         line = this.getCommandPrefix() + line;
      }

      this.execute(line);
   }

   private boolean takesWholeLine(String line) {
      String first = line.strip();
      int space = first.indexOf(' ');
      if (space != -1) {
         first = first.substring(0, space);
      }

      Command command = this.commandSheet.get(first);
      return command != null && command.takesWholeLine();
   }

   private Command getCommand(String line) throws RuntimeCommandException {
      line = line.trim();
      if (line.length() != 0) {
         String command = line;
         int firstSpace = line.indexOf(32);
         if (firstSpace != -1) {
            command = line.substring(0, firstSpace);
         }

         if (!this.commandSheet.containsKey(command)) {
            throw new RuntimeCommandException("Command " + command + " does not exist.");
         } else {
            return this.commandSheet.get(command);
         }
      } else {
         return null;
      }
   }

   public Collection<Command> allCommands() {
      return this.commandSheet.values();
   }

   public Collection<String> allCommandNames() {
      return this.commandSheet.keySet();
   }

   public Command get(String name) {
      return this.commandSheet.getOrDefault(name, null);
   }
}
