package adris.altoclef.commandsystem.args;

import adris.altoclef.commandsystem.StringReader;
import java.util.stream.Stream;

/** Placeholder argument for commands that read their raw line themselves; only used for help text. */
public class StringArgRest extends Arg<String> {
   public StringArgRest(String name) {
      super(name, "", false);
   }

   @Override
   public Class<String> getType() {
      return String.class;
   }

   @Override
   public Stream<String> getSuggestions(StringReader reader) {
      return Stream.empty();
   }

   @Override
   protected Arg.StringParser<String> getParser() {
      return reader -> {
         StringBuilder sb = new StringBuilder();

         while (reader.size() > 0) {
            sb.append(reader.next()).append(' ');
         }

         return sb.toString().strip();
      };
   }

   @Override
   public String getTypeName() {
      return "Commands";
   }
}
