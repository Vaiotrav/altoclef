package adris.altoclef.mixins;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.CommandExecutor;
import adris.altoclef.commandsystem.StringReader;
import adris.altoclef.commandsystem.args.Arg;
import adris.altoclef.commandsystem.args.ListArg;
import adris.altoclef.commandsystem.exception.BadCommandSyntaxException;
import adris.altoclef.commandsystem.exception.CommandException;
import adris.altoclef.commandsystem.exception.CommandNotFinishedException;
import adris.altoclef.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommandSuggestions.class)
public abstract class ChatInputSuggestorMixin {
   @Unique
   private static final Style SEMICOLOMN_STYLE = Style.EMPTY.withColor(ChatFormatting.LIGHT_PURPLE);
   @Shadow
   @Final
   private static Style UNPARSED_STYLE;
   @Shadow
   @Final
   private static Style LITERAL_STYLE;
   @Shadow
   @Final
   private static List<Style> ARGUMENT_STYLES;
   @Shadow
   @Final
   private EditBox input;
   @Shadow
   @Final
   private List<FormattedCharSequence> commandUsage;
   @Shadow
   private int commandUsageWidth;
   @Shadow
   @Final
   private Screen screen;
   @Shadow
   private int commandUsagePosition;
   @Shadow
   @Final
   private Font font;
   @Unique
   private final HashMap<Pair<String, Integer>, Pair<MutableComponent, Optional<Pair<MutableComponent, Integer>>>> parseCache = new HashMap<>();

   @Unique
   private static String addStyledText(List<Pair<String, Style>> styledText, String original, String currentStr, Style style, StringReader reader) throws CommandException {
      if (!reader.hasNext()) {
         styledText.add(new Pair<>(currentStr, style));
         return "";
      } else {
         int diff = original.length() - currentStr.length();
         int index = reader.getIndex() - diff;
         String processed = currentStr.substring(0, index);
         styledText.add(new Pair<>(processed, style));
         return currentStr.substring(index);
      }
   }

   @Inject(method = "updateCommandInfo", at = @At("HEAD"))
   public void injectRefresh(CallbackInfo ci) {
      this.parseCache.clear();
   }

   @Inject(method = "formatChat", at = @At("HEAD"), cancellable = true)
   public void inj(String original, int firstCharacterIndex, CallbackInfoReturnable<FormattedCharSequence> cir) {
      String full = this.input.getValue();
      if (full.startsWith(AltoClef.getCommandExecutor().getCommandPrefix())) {
         Pair<String, Integer> key = new Pair<>(original, firstCharacterIndex);
         Pair<MutableComponent, Optional<Pair<MutableComponent, Integer>>> result;
         if (this.parseCache.containsKey(key)) {
            result = this.parseCache.get(key);
         } else {
            result = this.highlightText(original, firstCharacterIndex, full);
            this.parseCache.put(key, result);
         }

         if (result != null) {
            this.commandUsage.clear();
            if (result.getRight().isPresent()) {
               MutableComponent text = result.getRight().get().getLeft();
               int severity = result.getRight().get().getRight();
               this.commandUsage.add(text.getVisualOrderText());
               if (severity == 1) {
                  this.commandUsagePosition = Math.clamp(this.input.getScreenX(original.length()), 0, this.input.getScreenX(0) + this.input.getInnerWidth());
                  this.commandUsageWidth = this.font.width(text.getString());
               } else if (severity == 2) {
                  this.commandUsageWidth = this.screen.width;
                  this.commandUsagePosition = 0;
               }
            }

            cir.setReturnValue(result.getLeft().getVisualOrderText());
         }
      }
   }

   @Unique
   private Pair<MutableComponent, Optional<Pair<MutableComponent, Integer>>> highlightText(String original, int firstCharacterIndex, String full) {
      MutableComponent text = Component.empty();
      MutableComponent errorMsg = null;
      Style splitColor = SEMICOLOMN_STYLE;
      int errorSeverity = 0;

      try {
         List<Pair<String, Style>> styledText = new ArrayList<>();
         String[] split = full.split(";", -1);
         int index = 0;

         for (int i = 0; i < split.length; i++) {
            String command = split[i];
            index += command.length();
            if (command.endsWith(" ") && i + 1 < split.length) {
               errorSeverity = 2;
               errorMsg = this.buildErrorMessage("Unexpected argument", full, index);
            } else if (command.isBlank()) {
               errorSeverity = Math.max(errorSeverity, 1);
            }

            if (errorSeverity > 0) {
               splitColor = UNPARSED_STYLE;
               styledText.add(new Pair<>(command, UNPARSED_STYLE));
               if (i + 1 < split.length) {
                  styledText.add(new Pair<>(";", splitColor));
               }
            } else {
               Pair<List<Pair<String, Style>>, Pair<Integer, MutableComponent>> part = this.getText(
                  command.stripLeading(), original.length() + firstCharacterIndex, i + 1 < split.length
               );
               errorSeverity = part.getRight().getLeft();
               if (errorSeverity > 0) {
                  splitColor = UNPARSED_STYLE;
                  errorMsg = part.getRight().getRight();
               }

               List<Pair<String, Style>> styled = new ArrayList<>(part.getLeft());
               String leadingSpace = command.substring(0, command.length() - command.stripLeading().length());
               String first = styled.getFirst().getLeft();
               styled.set(0, new Pair<>(leadingSpace + first, styled.getFirst().getRight()));
               styledText.addAll(styled);
               if (i + 1 < split.length) {
                  styledText.add(new Pair<>(";", splitColor));
               }
            }
         }

         int maxLen = firstCharacterIndex + original.length();
         int length = 0;

         for (Pair<String, Style> pair : styledText) {
            String str = pair.getLeft();
            int nextLength = length + str.length();
            if (nextLength <= firstCharacterIndex) {
               length = nextLength;
            } else {
               int start = Math.max(firstCharacterIndex - length, 0);
               int end = Math.min(str.length(), maxLen - length + start);
               String segment = str.substring(start, end);
               text.append(Component.literal(segment).setStyle(pair.getRight()));
               if (length + end >= maxLen) {
                  break;
               }

               length = nextLength;
            }
         }
      } catch (CommandException e) {
         return null;
      }

      return errorMsg != null ? new Pair<>(text, Optional.of(new Pair<>(errorMsg, errorSeverity))) : new Pair<>(text, Optional.empty());
   }

   @Unique
   private Pair<List<Pair<String, Style>>, Pair<Integer, MutableComponent>> getText(String s, int maxLen, boolean showUnfinishedErrors) throws CommandException {
      CommandExecutor executor = AltoClef.getCommandExecutor();
      StringReader reader = new StringReader(s);
      String original = s;
      MutableComponent errorMsg = null;
      if (!s.isBlank() && !reader.peek().isEmpty()) {
         String cmd = reader.next();
         boolean hasPrefix = false;
         if (cmd.startsWith(executor.getCommandPrefix())) {
            hasPrefix = true;
            cmd = cmd.substring(executor.getCommandPrefix().length());
         }

         Command command = executor.get(cmd);
         if (command == null) {
            MutableComponent error = Component.literal("Unknown command '" + cmd + "'");
            ArrayList<Pair<String, Style>> res = new ArrayList<>();
            if (hasPrefix) {
               res.add(new Pair<>(executor.getCommandPrefix(), LITERAL_STYLE));
               res.add(new Pair<>(s.substring(executor.getCommandPrefix().length()), UNPARSED_STYLE));
            } else {
               res.add(new Pair<>(s, UNPARSED_STYLE));
            }

            return new Pair<>(res, new Pair<>(2, error));
         } else {
            List<Pair<String, Style>> styledText = new ArrayList<>();
            s = addStyledText(styledText, original, s, LITERAL_STYLE, reader);
            Arg<?>[] args = command.getArgs();
            int styleIndex = 0;
            int errorSeverity = 0;

            for (int i = 0; i < args.length; i++) {
               Arg<?> arg = args[i];
               if (!reader.hasNext()) {
                  if (!arg.hasDefault) {
                     errorMsg = this.buildErrorMessage("Expected " + arg.getTypeName(), original + " ", original.length() + 1);
                     errorSeverity = 2;
                  }
                  break;
               }

               Arg.ParseResult result = arg.consumeIfSupplied(reader);
               if (result != Arg.ParseResult.CONSUMED) {
                  StringReader copy = reader.copy();

                  try {
                     arg.parseArg(copy);
                  } catch (CommandNotFinishedException e) {
                     if (showUnfinishedErrors) {
                        errorMsg = this.buildErrorMessage(e.getMessage(), original, copy.getIndex());
                        errorSeverity = 2;
                     } else if ((original.endsWith(" ") || original.endsWith("[") || original.endsWith(",") || original.endsWith(";") || arg instanceof ListArg)
                        && original.length() == maxLen) {
                        String str = command.getHelpRepresentation(cmd, i);
                        errorMsg = Component.literal(str).setStyle(LITERAL_STYLE);
                        errorSeverity = 1;
                     }
                  } catch (BadCommandSyntaxException e) {
                     errorMsg = this.buildErrorMessage(e.getMessage(), original, copy.getIndex());
                     errorSeverity = 2;
                  }

                  styledText.add(new Pair<>(s, UNPARSED_STYLE));
                  s = "";
                  break;
               }

               s = addStyledText(styledText, original, s, ARGUMENT_STYLES.get(styleIndex), reader);
               if (++styleIndex >= ARGUMENT_STYLES.size()) {
                  styleIndex = 0;
               }
            }

            if (!s.isEmpty() || original.endsWith(" ")) {
               styledText.add(new Pair<>(s, UNPARSED_STYLE));
               if (errorMsg == null) {
                  errorMsg = this.buildErrorMessage("Unexpected argument", original, reader.getIndex());
               }

               errorSeverity = 2;
            }

            return new Pair<>(styledText, new Pair<>(errorSeverity, errorMsg));
         }
      } else {
         return new Pair<>(List.of(new Pair<>(s, LITERAL_STYLE)), new Pair<>(0, null));
      }
   }

   @Unique
   private MutableComponent buildErrorMessage(String message, String original, int index) {
      String substr = original.substring(0, index);
      int ind = substr.lastIndexOf(" ");
      if (ind == -1) {
         ind = substr.length();
      }

      substr = substr.substring(0, ind);
      int maxLen = 15;
      if (substr.length() > maxLen) {
         substr = "..." + substr.substring(substr.length() - (maxLen - 3));
      }

      return Component.literal(message).append(Component.literal(" at position " + index + ": " + substr + " <--[HERE]"));
   }
}
