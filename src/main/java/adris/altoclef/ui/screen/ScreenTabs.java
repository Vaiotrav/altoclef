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
      AUTOPILOT("Autopilot", "Autopilot: goals, plan, catalog and farms (U)", adris.altoclef.ui.autopilot.AutopilotScreen::new), // autopilot
      COMMANDS("Commands", "Items, mobs, goto and the command queue", CommandScreen::new),
      DEPOT("Depot", "Your storage chests: contents, fetch, deposit, sort", DepotScreen::new),
      PROJECTS("Projects", "Build projects and schematic files: place, gather, build, materials", ProjectsScreen::new);

      final String label;
      final String tooltip;
      final Supplier<Screen> factory;

      Tab(String label, String tooltip, Supplier<Screen> factory) {
         this.label = label;
         this.tooltip = tooltip;
         this.factory = factory;
      }
   }

   private static Tab last = Tab.COMMANDS;

   private ScreenTabs() {
   }

   /** The screen of the tab used last (what the H key opens). */
   public static Screen openLast() {
      return last.factory.get();
   }

   /**
    * Add the tab buttons for a screen at (x, y), {@code width} wide; returns the y below them. {@code add} is the screen's
    * addRenderableWidget.
    */
   public static int addRow(Function<AbstractWidget, AbstractWidget> add, Tab current, int x, int y, int width) {
      last = current;
      Tab[] tabs = Tab.values();
      int w = Math.max(40, (width - (tabs.length - 1) * 2) / tabs.length);
      for (int i = 0; i < tabs.length; i++) {
         Tab tab = tabs[i];
         Button b = Button.builder(Component.literal(tab == current ? "[" + tab.label + "]" : tab.label), btn -> {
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
