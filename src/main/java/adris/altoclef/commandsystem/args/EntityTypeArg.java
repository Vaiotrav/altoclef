package adris.altoclef.commandsystem.args;

import adris.altoclef.commandsystem.StringReader;
import adris.altoclef.commandsystem.exception.BadCommandSyntaxException;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.CommandNotFinishedException;
import adris.altoclef.util.helpers.HuntTargets;
import java.util.stream.Stream;

/** A huntable mob type name such as "zombie" or "minecraft:creeper", or "hostile" for any hostile mob. Protected mobs are rejected. */
public class EntityTypeArg extends Arg<String> {
   public EntityTypeArg(String name) {
      super(name);
   }

   public static String parse(StringReader reader) throws CommandException {
      String value = reader.next();
      if (HuntTargets.isHostileKeyword(value) || HuntTargets.parseHuntableType(value).isPresent()) {
         return value;
      }

      if (HuntTargets.parseType(value).filter(HuntTargets::isProtectedType).isPresent()) {
         throw new BadCommandSyntaxException("'" + value + "' is protected and will never be hunted");
      }

      if (listSuggestions().anyMatch(s -> s.startsWith(value))) {
         throw new CommandNotFinishedException("No mob type named '" + value + "'");
      }

      throw new BadCommandSyntaxException("No mob type named '" + value + "'");
   }

   public static Stream<String> listSuggestions() {
      return Stream.concat(Stream.of(HuntTargets.HOSTILE), HuntTargets.huntableTypes().stream().map(HuntTargets::typeName));
   }

   @Override
   public Class<String> getType() {
      return String.class;
   }

   @Override
   public Stream<String> getSuggestions(StringReader reader) {
      return listSuggestions();
   }

   @Override
   protected Arg.StringParser<String> getParser() {
      return EntityTypeArg::parse;
   }

   @Override
   public String getTypeName() {
      return "Mob type or 'hostile'";
   }
}
