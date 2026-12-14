package adris.altoclef.ui.notify;

import baritone.api.BaritoneAPI;
import baritone.api.Settings;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Keeps Baritone out of chat. Everything Baritone prints goes through its {@code logger} setting (chat by default) or,
 * with {@code logAsToast}, its {@code toaster} setting; both are pointed at the activity history here, and checked
 * every tick so a "#reset" or another mod cannot put the chat logger back. Red Baritone lines (errors) are warnings,
 * the rest is detail. With {@code chatMessages} on, lines are also passed to Baritone's original chat logger.
 */
public final class BaritoneOutput {
   private static final Consumer<Component> LOGGER = BaritoneOutput::log;
   private static final BiConsumer<Component, Component> TOASTER = BaritoneOutput::toast;
   private static Consumer<Component> chatLogger;
   private static boolean installed;

   private BaritoneOutput() {
   }

   /** Point Baritone's output at the history and turn its chat debug and toast logging off. */
   public static void install() {
      Settings settings = BaritoneAPI.getSettings();
      if (settings == null) {
         return;
      }

      if (settings.logger.value != LOGGER) {
         chatLogger = settings.logger.value != null ? settings.logger.value : settings.logger.defaultValue;
         settings.logger.value = LOGGER;
      }

      settings.toaster.value = TOASTER;
      settings.chatDebug.value = false;
      settings.logAsToast.value = false;
      installed = true;
   }

   /** Every client tick: put the history logger back if something replaced it. */
   static void ensureInstalled() {
      if (!installed) {
         return;
      }

      Settings settings = BaritoneAPI.getSettings();
      if (settings != null && (settings.logger.value != LOGGER || settings.toaster.value != TOASTER)) {
         boolean reset = settings.logger.value == settings.logger.defaultValue;
         if (settings.logger.value != LOGGER && !reset && settings.logger.value != null) {
            Notifier.baritone(Level.DETAIL, "Baritone's logger was replaced by something else; AltoClef keeps Baritone out of chat and put its own back.");
         }

         if (settings.logger.value != LOGGER) {
            settings.logger.value = LOGGER;
         }

         settings.toaster.value = TOASTER;
      }
   }

   private static void log(Component message) {
      if (message == null) {
         return;
      }

      String text = BaritoneText.clean(message.getString());
      if (!text.isEmpty()) {
         Notifier.baritone(isRed(message) ? Level.WARNING : Level.DETAIL, text);
      }

      Consumer<Component> chat = chatLogger;
      if (chat != null && chat != LOGGER && Notifier.chatMessages()) {
         chat.accept(message); // chat-ok: chatMessages=true asks for the old chat output
      }
   }

   private static void toast(Component title, Component message) {
      String text = BaritoneText.clean((title == null ? "" : title.getString() + " ") + (message == null ? "" : message.getString()));
      if (!text.isEmpty()) {
         Notifier.baritone(Level.DETAIL, text);
      }
   }

   /** Whether any part of the message is red (Baritone's error colour). */
   private static boolean isRed(Component message) {
      TextColor red = TextColor.fromLegacyFormat(ChatFormatting.RED);
      TextColor darkRed = TextColor.fromLegacyFormat(ChatFormatting.DARK_RED);
      return message.visitUnbounded((FormattedText.StyledContentConsumer<Boolean>)(style, part) -> {
         TextColor color = style.getColor();
         return color != null && !part.isBlank() && (color.equals(red) || color.equals(darkRed)) ? java.util.Optional.of(Boolean.TRUE) : java.util.Optional.empty();
      }, Style.EMPTY).orElse(Boolean.FALSE);
   }
}
