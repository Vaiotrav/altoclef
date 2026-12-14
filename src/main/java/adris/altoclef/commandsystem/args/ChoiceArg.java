package adris.altoclef.commandsystem.args;

import adris.altoclef.commandsystem.StringReader;
import adris.altoclef.commandsystem.exception.BadCommandSyntaxException;
import adris.altoclef.commandsystem.exception.CommandNotFinishedException;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** One word out of a fixed list (case-insensitive), e.g. "drops" / "nodrops". */
public class ChoiceArg extends Arg<String> {
   private final List<String> choices;

   public ChoiceArg(String name, String defaultValue, String... choices) {
      super(name, defaultValue, true);
      this.choices = List.of(choices);
   }

   @Override
   public Class<String> getType() {
      return String.class;
   }

   @Override
   public Stream<String> getSuggestions(StringReader reader) {
      return this.choices.stream();
   }

   @Override
   protected Arg.StringParser<String> getParser() {
      return reader -> {
         String value = reader.next().strip().toLowerCase(Locale.ROOT);
         if (this.choices.contains(value)) {
            return value;
         }

         if (!value.isEmpty() && this.choices.stream().anyMatch(c -> c.startsWith(value))) {
            throw new CommandNotFinishedException("Expected one of " + this.choices);
         }

         throw new BadCommandSyntaxException("Expected one of " + this.choices + ", got '" + value + "'");
      };
   }

   @Override
   public String getTypeName() {
      return String.join("|", this.choices);
   }
}
