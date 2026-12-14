package adris.altoclef.ui.screen;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The tab row at the top of the H screen. The H key reopens the tab used last. */
public final class ScreenTabs {
   public enum Tab {
      COMMANDS("Commands", "Cmds", "Items, mobs, goto and the command queue", CommandScreen::new),
      DEPOT("Depot", "Depot", "Your storage chests: contents, fetch, deposit, sort", DepotScreen::new),
      PROJECTS("Projects", "Projs", "Build projects and schematic files: place, gather, build, materials", ProjectsScreen::new),
      GENERATE("Generate", "Make", "Make original walls, houses, towers, castles and skin statues", GenerateScreen::new),
      // quiet-ui: everything AltoClef says, instead of chat.
      ACTIVITY("Activity", "Log", "Everything AltoClef said: replies, finished tasks, warnings and errors (instead of chat)", ActivityScreen::new);

      final String label;
      final String shortLabel;
      final String tooltip;
      final Supplier<Screen> factory;

      Tab(String label, String shortLabel, String tooltip, Supplier<Screen> factory) {
         this.label = label;
         this.shortLabel = shortLabel;
         this.tooltip = tooltip;
         this.factory = factory;
      }
   }

   private static Tab last = Tab.COMMANDS;

   private ScreenTabs() {
   }

   /** The screen of the tab used last (what the H key opens). */
   public static Screen openLast() {
      // quiet-ui: toasts say "Press H to resume" (the banner is on Commands) and "See Activity on the H screen".
      if (adris.altoclef.journal.JobJournal.get().canResume()) {
         return Tab.COMMANDS.factory.get();
      }

      if (ActivityScreen.hasUnseenErrors()) {
         return Tab.ACTIVITY.factory.get();
      }

      return last.factory.get();
   }

   /**
    * Add the tab buttons for a screen at (x, y), {@code width} wide; returns the y below them. {@code add} is the screen's
    * addRenderableWidget.
    */
   public static int addRow(Function<AbstractWidget, AbstractWidget> add, Tab current, int x, int y, int width) {
      last = current;
      Tab[] tabs = Tab.values();
      int w = Math.max(36, (width - (tabs.length - 1) * 2) / tabs.length);
      for (int i = 0; i < tabs.length; i++) {
         Tab tab = tabs[i];
         String text = tab == current ? "[" + tab.label + "]" : tab.label;
         if (Minecraft.getInstance().font.width(text) + 8 > w) {
            text = tab == current ? "[" + tab.shortLabel + "]" : tab.shortLabel;
         }

         Button b = Button.builder(Component.literal(text), btn -> {
               if (tab != current) {
                  last = tab;
                  Minecraft.getInstance().gui.setScreen(tab.factory.get());
               }
            })
            .bounds(x + i * (w + 2), y, w, 16)
            .tooltip(Tooltip.create(Component.literal(tab.tooltip)))
            .build();
         b.active = tab != current;
         add.apply(b);
      }

      return y + 20;
   }
}
