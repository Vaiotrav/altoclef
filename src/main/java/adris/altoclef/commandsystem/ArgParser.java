package adris.altoclef.commandsystem;

import adris.altoclef.commandsystem.args.Arg;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.RuntimeCommandException;

public class ArgParser {
   private final Arg<?>[] args;
   private int argCounter;
   private StringReader reader;

   public ArgParser(Arg<?>... args) {
      this.args = args;
      this.argCounter = 0;
   }

   public void loadArgs(String line, boolean removeFirst) throws CommandException {
      this.reader = new StringReader(line);
      if (removeFirst && this.reader.hasNext()) {
         this.reader.next();
      }

      this.argCounter = 0;
   }

   public <T> T get(Class<T> type) throws CommandException {
      if (this.argCounter >= this.args.length) {
         throw new RuntimeCommandException("You tried grabbing more arguments than you had... Bad move.");
      }

      if (this.args[this.argCounter].getType().isAssignableFrom(type)) {
         Arg<T> arg = (Arg<T>)this.args[this.argCounter];
         if (!this.reader.hasNext()) {
            if (this.args[this.argCounter].hasDefault) {
               // Move on, so the next get() reads the next argument's default instead of this one's again.
               this.argCounter++;
               return arg.defaultValue;
            } else {
               throw new RuntimeCommandException("Command not finished, expected " + arg.getTypeName());
            }
         } else {
            T result = arg.parseArg(this.reader);
            this.argCounter++;
            return result;
         }
      } else {
         throw new RuntimeCommandException("Not the same type! (" + this.args[this.argCounter].getType() + " VS " + type + ")");
      }
   }

   public Arg<?>[] getArgs() {
      return this.args;
   }
}
