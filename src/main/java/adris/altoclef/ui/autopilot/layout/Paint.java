package adris.altoclef.ui.autopilot.layout;

/** How buttons, chips and tabs look in each state. Both renderers use this, so the mockups match the game. */
public final class Paint {
   public enum Style {
      /** The main action (Start, Resume, Get it, Build here). */
      PRIMARY,
      SECONDARY,
      /** Stop, Remove. */
      DANGER,
      /** Pause. */
      WARN,
      /** Small, quiet actions (Up, Skip in lists). */
      GHOST,
      TAB,
      /** Filters that stay on. */
      CHIP
   }

   public record Colors(int background, int border, int text) {
   }

   private Paint() {
   }

   public static Colors of(Style style, boolean hovered, boolean enabled, boolean selected) {
      if (!enabled) {
         return switch (style) {
            case TAB -> new Colors(0x00000000, 0x00000000, Theme.TEXT_FAINT);
            case CHIP -> new Colors(selected ? 0xFF22303E : 0x00000000, 0xFF26303A, Theme.TEXT_FAINT);
            default -> new Colors(0xFF1A2129, 0xFF26303A, Theme.TEXT_FAINT);
         };
      }

      return switch (style) {
         case PRIMARY -> new Colors(hovered ? 0xFF35C07D : 0xFF2AA866, hovered ? 0xFF7DF0B6 : 0xFF46D48E, 0xFFFFFFFF);
         case SECONDARY -> new Colors(hovered ? 0xFF2C3A4A : 0xFF222D39, hovered ? 0xFF6F8296 : 0xFF3A4858, Theme.TEXT);
         case DANGER -> new Colors(hovered ? 0xFF5A2328 : 0xFF2A1C21, hovered ? 0xFFFF8A8A : 0xFF8A3A40, hovered ? 0xFFFFD0D0 : 0xFFFF9C9C);
         case WARN -> new Colors(hovered ? 0xFF4A3A1C : 0xFF2C2619, hovered ? 0xFFFFD27A : 0xFF8C6A2A, hovered ? 0xFFFFE6B0 : 0xFFFFCB70);
         case GHOST -> new Colors(hovered ? 0xFF2A3644 : 0x00000000, hovered ? 0xFF5C6E82 : 0xFF33404E, hovered ? Theme.TEXT : Theme.TEXT_DIM);
         case TAB -> selected
            ? new Colors(0xFF1E2A37, Theme.BLUE, Theme.TEXT)
            : new Colors(hovered ? 0xFF1C2631 : 0x00000000, 0x00000000, hovered ? Theme.TEXT : Theme.TEXT_DIM);
         case CHIP -> selected
            ? new Colors(hovered ? 0xFF2D5A80 : 0xFF244B6C, 0xFF4EA8FF, 0xFFFFFFFF)
            : new Colors(hovered ? 0xFF26323F : 0xFF1B242E, hovered ? 0xFF5C6E82 : 0xFF33404E, hovered ? Theme.TEXT : Theme.TEXT_DIM);
      };
   }
}
