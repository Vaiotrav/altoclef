package adris.altoclef.ui.autopilot.layout;

/** Text width in GUI pixels: the game's font in game, the same bitmap font in the mockups. */
@FunctionalInterface
public interface Measure {
   int width(String text);

   /** Bold text: every character is one pixel wider (as in Minecraft's font). */
   default int boldWidth(String text) {
      return text == null ? 0 : this.width(text) + text.codePointCount(0, text.length());
   }

   default int width(String text, boolean bold) {
      return bold ? this.boldWidth(text) : this.width(text);
   }

   default int lineHeight() {
      return 9;
   }

   /** For tests without a font: every character the same width. */
   static Measure fixed(int perChar) {
      return s -> s == null ? 0 : s.codePointCount(0, s.length()) * perChar;
   }
}
