package adris.altoclef.commandsystem.args;

import adris.altoclef.commandsystem.StringReader;
import adris.altoclef.commandsystem.exception.BadCommandSyntaxException;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.CommandNotFinishedException;
import java.util.Locale;
import java.util.stream.Stream;

/** A positive whole number or "all". Parses to {@link #ALL} (-1) for "all". */
public class CountOrAllArg extends Arg<Integer> {
   public static final int ALL = -1;

   public CountOrAllArg(String name, Integer defaultValue) {
      super(name, defaultValue, false);
   }

   public static Integer parse(StringReader reader) throws CommandException {
      String value = reader.next();
      String v = value.strip().toLowerCase(Locale.ROOT);
      if (v.equals("all") || v.equals("*")) {
         return ALL;
      }

      try {
         int n = Integer.parseInt(v);
         if (n < 1) {
            throw new BadCommandSyntaxException("Count must be at least 1 (or 'all')");
         }

         return n;
      } catch (NumberFormatException e) {
         if (!v.isEmpty() && "all".startsWith(v)) {
            throw new CommandNotFinishedException("Expected a number or 'all'");
         }

         throw new BadCommandSyntaxException("Expected a number or 'all', got '" + value + "'");
      }
   }

   @Override
   public Class<Integer> getType() {
      return Integer.class;
   }

   @Override
   public Stream<String> getSuggestions(StringReader reader) {
      return Stream.of("all", "1", "3", "5", "10");
   }

   @Override
   protected Arg.StringParser<Integer> getParser() {
      return CountOrAllArg::parse;
   }

   @Override
   public String getTypeName() {
      return "Count or 'all'";
   }
}
