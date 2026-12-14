package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Draws the quiet-ui toasts and the H screen's Activity tab with Java2D, as Minecraft would on a 2560x1440 screen at GUI
 * scales 2, 3 and 4, into build/quiet-ui-mocks (copied to docs/quiet-ui by hand). It uses the same layout code as the
 * game ({@link ToastLayout}, {@link ActivityLayout}, {@link ActivityRows}) and the game's own font and widget sprites,
 * so a layout change shows up here. Skipped when the Minecraft jar is not in the Gradle cache.
 */
class QuietUiMockTest {
   private static final Path OUT = Paths.get("build", "quiet-ui-mocks");
   private static final int SCREEN_W = 2560;
   private static final int SCREEN_H = 1440;
   private static final long DAY = Instant.parse("2026-12-14T00:00:00Z").toEpochMilli();
   private static final DateTimeFormatter UTC = ActivityRows.TIME.withZone(ZoneOffset.UTC);
   /** Same labels and order as ScreenTabs.Tab (that enum needs Minecraft classes). */
   private static final String[][] TABS = {{"Commands", "Cmds"}, {"Depot", "Depot"}, {"Projects", "Projs"}, {"Generate", "Make"}, {"Activity", "Log"}};
   private static final int CURRENT_TAB = 4;

   private static String clock(long ms) {
      return UTC.format(Instant.ofEpochMilli(ms));
   }

   /** The history the mocks show: a short play session, oldest first. */
   private static final class Sample {
      final long[] now = {DAY};
      final ActivityLog log = new ActivityLog(ActivityLog.CAPACITY, () -> this.now[0]);
      ActivityEntry warning;
      ActivityEntry error;
      ActivityEntry depotStatus;

      Sample() {
         this.at("13:52:14");
         this.depotStatus = this.toasted(this.log.add(Level.INFO, "@depot status",
            "Depot: 6 chests, 162 of 324 slots used\nCobblestone: 1,280 (3 chests)\nOak Log: 214\nIron Ingot: 96\nRedstone Dust: 340\n"
               + "Wheat: 61\n...and 14 more kinds", null));
         this.at("13:53:40");
         this.log.add(Level.DETAIL, "Refreshed inventory...");
         this.at("13:54:02");
         this.log.add(Level.WARNING, "Failed to get to player \"Alex\". We moved to where we last saw them but now have no idea where they are.");
         this.at("13:55:10");
         this.log.add(Level.DETAIL, "User Task Set: Get 1 furnace");
         this.toasted(this.log.add(Level.INFO, "@get furnace 1", "Started", null));
         this.at("13:55:12");
         this.log.add(Level.DETAIL, "Baritone: Calculating path to the nearest stone");
         this.at("13:55:21");
         for (int i = 0; i < 3; i++) {
            this.warning = this.log.add(Level.WARNING, "GetToBlock was finished for 10 seconds yet is still being called, wandering");
            this.now[0] += 2_000;
         }

         this.at("13:55:30");
         this.log.add(Level.DETAIL, "Found better tool in inventory, equipping.");
         this.toasted(this.log.add(Level.SUCCESS, "Done: @get furnace 1", "Finished in 20 s", null));
         this.at("13:57:02");
         this.error = this.toasted(this.log.add(Level.ERROR, null, "Store in depot crashed: IllegalStateException: Chest at 104 63 -20 is gone",
            "java.lang.IllegalStateException: Chest at 104 63 -20 is gone\n"
               + "\tat adris.altoclef.tasks.storage.DepotStoreTask.onTick(DepotStoreTask.java:212)\n"
               + "\tat adris.altoclef.tasksystem.Task.tick(Task.java:48)\n"
               + "\tat adris.altoclef.tasksystem.TaskChain.tick(TaskChain.java:31)\n"
               + "\tat adris.altoclef.chains.UserTaskChain.onTick(UserTaskChain.java:97)\n"
               + "\tat adris.altoclef.tasksystem.TaskRunner.tick(TaskRunner.java:44)\n"
               + "\tat adris.altoclef.AltoClef.onClientTick(AltoClef.java:312)\n"
               + "\t... 12 more"));
         this.at("13:57:30");
         this.toasted(this.log.add(Level.ATTENTION, "Depot full (12 items left)", "Run @depot expand 2", null));
         this.at("13:58:10");
         this.log.add(Level.DETAIL, "Stopped");
         this.toasted(this.log.add(Level.INFO, "@stop", "Bot stopped.", null));
         this.at("13:59:45");
         this.toasted(this.log.add(Level.ATTENTION, "Unfinished job: @build house", "Press H to resume", null));
      }

      private void at(String hhmmss) {
         this.now[0] = DAY + LocalTime.parse(hhmmss).toSecondOfDay() * 1000L;
      }

      private ActivityEntry toasted(ActivityEntry e) {
         this.log.markToasted(e);
         return e;
      }
   }

   @Test
   void drawMocks() throws IOException {
      MockCanvas.Assets assets = MockCanvas.Assets.load();
      Assumptions.assumeTrue(assets != null, "Minecraft's assets are not in the Gradle cache: run a Loom build first");
      Files.createDirectories(OUT);
      Sample sample = new Sample();
      // Scales 2-4 go to docs/quiet-ui; 5 and 6 ("Auto" on a 1440p screen is 6) are checked too.
      for (int scale = 2; scale <= 6; scale++) {
         int w = Math.ceilDiv(SCREEN_W, scale);
         int h = Math.ceilDiv(SCREEN_H, scale);
         Set<Long> expanded = Set.of(sample.error.id());
         MockCanvas activity = activityScreen(assets, w, h, sample.log, expanded, 1, scale == 3 ? sample.warning : null);
         write(activity.scaled(scale, SCREEN_W, SCREEN_H), "activity-gui" + scale + ".png");
         MockCanvas toasts = toastStack(assets, w, h);
         int cropW = ToastLayout.WIDTH + ToastLayout.EDGE + 40;
         int cropH = ToastLayout.EDGE + ToastLayout.MAX_VISIBLE * ToastLayout.SLOT + 4;
         write(crop(toasts.scaled(scale, SCREEN_W, SCREEN_H), SCREEN_W - cropW * scale, 0, cropW * scale, cropH * scale), "toasts-gui" + scale + ".png");
      }

      MockCanvas all = activityScreen(assets, 640, 360, sample.log, Set.of(), 0, null);
      write(all.scaled(4, SCREEN_W, SCREEN_H), "activity-all-gui4.png");
      write(toastVariants(assets).scaled(3, 3 * 2 * (ToastLayout.WIDTH + 12) + 3 * 12, 3 * 3 * ToastLayout.SLOT + 3 * 12), "toast-variants-gui3.png");
   }

   private static void write(BufferedImage img, String name) throws IOException {
      Path file = OUT.resolve(name);
      assertTrue(ImageIO.write(img, "png", file.toFile()), "no PNG writer");
   }

   private static BufferedImage crop(BufferedImage img, int x, int y, int w, int h) {
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      out.getGraphics().drawImage(img.getSubimage(x, y, w, h), 0, 0, null);
      return out;
   }

   /** A soft, blurred-looking daytime world (the worst case for reading light text: bright sky at the top). */
   private static void world(MockCanvas c) {
      int w = c.width();
      int h = c.height();
      int horizon = h * 55 / 100;
      c.gradient(0, 0, w, horizon, 0xFF6E9EF5, 0xFFC4D8F8);
      for (int x = 0; x < w; x++) {
         double t = x / (double)w;
         int hill = horizon - (int)(h * (0.06 + 0.04 * Math.sin(t * 9.0) + 0.025 * Math.sin(t * 23.0 + 1.3)));
         c.gradient(x, hill, x + 1, horizon, 0xFF6F9A6A, 0xFF5D8A4C);
      }

      c.gradient(0, horizon, w, h, 0xFF5E9A3E, 0xFF3F6E2A);
      // Two blurred trees, so the panels have something to sit on.
      blob(c, w * 30 / 100, horizon - h / 12, h / 9, 0xFF2F6B2A);
      blob(c, w * 72 / 100, horizon - h / 20, h / 12, 0xFF2D5F2B);
   }

   private static void blob(MockCanvas c, int cx, int cy, int r, int argb) {
      for (int y = -r; y <= r; y++) {
         for (int x = -r; x <= r; x++) {
            double d = Math.sqrt(x * x + y * y) / r;
            if (d < 1) {
               int a = (int)((argb >>> 24) * Math.min(1, (1 - d) * 3));
               c.blend(cx + x, cy + y, a << 24 | argb & 0xFFFFFF);
            }
         }
      }
   }

   /** The H screen on its Activity tab, drawn like ActivityScreen.extractRenderState (plus the widgets and background). */
   private static MockCanvas activityScreen(MockCanvas.Assets assets, int w, int h, ActivityLog log, Set<Long> expanded, int filter, ActivityEntry hover) {
      MockCanvas c = new MockCanvas(w, h, assets);
      world(c);
      // In-world screens: the blurred world under a 25% black menu background.
      c.fill(0, 0, w, h, 0x40000000);
      ActivityLayout l = ActivityLayout.of(w, h);
      Level[] filters = {Level.DETAIL, Level.INFO, Level.WARNING, Level.ERROR};
      String[] filterLabels = {"All", "No details", "Important", "Errors"};
      int timeW = c.textWidth("00:00:00");
      List<ActivityEntry> entries = log.newestFirst(filters[filter], "");
      List<ActivityRows.Row> rows = ActivityRows.build(entries, expanded, l.textWidth(timeW), c::textWidth, QuietUiMockTest::clock);
      Set<Long> collapsible = new HashSet<>();
      for (ActivityRows.Row row : rows) {
         if (row.kind() == ActivityRows.Kind.MORE) {
            collapsible.add(row.entry().id());
         }
      }

      int mx = -1;
      int my = -1;
      if (hover != null) {
         for (int i = 0; i < Math.min(rows.size(), l.visibleRows); i++) {
            if (rows.get(i).entry() == hover) {
               mx = l.textX(timeW) + 60;
               my = l.rowY(i) + 4;
               break;
            }
         }
      }

      c.fill(l.listX - 1, l.listY - 1, l.listX + l.listW + 1, l.listY + l.listH + 1, ActivityLayout.LIST_BG);
      int hoveredIndex = l.rowAt(mx, my);
      ActivityRows.Row hoveredRow = hoveredIndex >= 0 && hoveredIndex < rows.size() ? rows.get(hoveredIndex) : null;
      ActivityEntry hovered = hoveredRow == null ? null : hoveredRow.entry();
      int textX = l.textX(timeW);
      int right = l.listX + l.listW - 3;
      for (int i = 0; i < l.visibleRows && i < rows.size(); i++) {
         ActivityRows.Row row = rows.get(i);
         ActivityEntry e = row.entry();
         int y = l.rowY(i);
         if (e == hovered) {
            c.fill(l.listX + 1, y, right, y + ActivityLayout.LINE_H, ActivityLayout.HOVER_BG);
         }

         if (row.kind() == ActivityRows.Kind.HEAD && i > 0) {
            c.fill(l.accentX(), y - 1, right, y, ActivityLayout.SEPARATOR);
         }

         c.fill(l.accentX(), y, l.accentX() + ActivityLayout.ACCENT_W, y + ActivityLayout.LINE_H - 1, e.level().accent);
         if (row.kind() == ActivityRows.Kind.HEAD) {
            c.text(row.time(), l.timeX(), y + 1, ActivityLayout.TIME_COLOR);
         }

         c.text(row.text(), textX, y + 1, ActivityRows.color(row, row == hoveredRow));
      }

      if (rows.size() > l.visibleRows) {
         int barH = Math.max(8, l.listH * l.visibleRows / rows.size());
         c.fill(l.listX + l.listW - 2, l.listY, l.listX + l.listW, l.listY + barH, 0xC0FFFFFF);
      }

      c.text(cut(c, ActivityRows.footer(entries.size(), log.size(), l.listW, c::textWidth), l.listW), l.listX, l.footerY, ActivityLayout.MUTED);
      if (l.hasRightPanel()) {
         rightPanel(c, l, log);
      }

      // Widgets (super.extractRenderState): the tab row, the search box, the filter and Clear buttons.
      int tabW = Math.max(36, (l.leftW - (TABS.length - 1) * 2) / TABS.length);
      for (int i = 0; i < TABS.length; i++) {
         String text = i == CURRENT_TAB ? "[" + TABS[i][0] + "]" : TABS[i][0];
         if (c.textWidth(text) + 8 > tabW) {
            text = i == CURRENT_TAB ? "[" + TABS[i][1] + "]" : TABS[i][1];
         }

         c.button(text, l.listX + i * (tabW + 2), l.tabY, tabW, 16, i != CURRENT_TAB, false);
      }

      c.editBox("", "Search the activity...", l.listX, l.toolbarY, l.searchW, ActivityLayout.BOX_H, false);
      c.button(filterLabels[filter], l.filterX, l.toolbarY - 1, ActivityLayout.FILTER_W, ActivityLayout.BUTTON_H, true, false);
      c.button("Clear", l.clearX, l.toolbarY - 1, ActivityLayout.CLEAR_W, ActivityLayout.BUTTON_H, true, false);
      if (hovered != null) {
         List<String[]> tip = new ArrayList<>();
         for (ActivityRows.Tip t : ActivityRows.tooltip(hovered, collapsible.contains(hovered.id()), expanded.contains(hovered.id()), QuietUiMockTest::clock)) {
            for (String line : ToastText.wrap(t.text(), l.tooltipWidth(), c::textWidth)) {
               tip.add(new String[]{line, Integer.toHexString(t.color())});
            }
         }

         c.tooltip(tip, mx, my);
      }

      return c;
   }

   /** Font.plainSubstrByWidth: the longest start of {@code s} that fits. */
   private static String cut(MockCanvas c, String s, int width) {
      int end = s.length();
      while (end > 0 && c.textWidth(s.substring(0, end)) > width) {
         end--;
      }

      return s.substring(0, end);
   }

   private static void rightPanel(MockCanvas c, ActivityLayout l, ActivityLog log) {
      c.fill(l.rightX - 3, ActivityLayout.MARGIN - 2, l.width - ActivityLayout.MARGIN + 2, l.height - ActivityLayout.MARGIN + 2, ActivityLayout.PANEL_BG);
      int y = panelText(c, l, "Now: Idle", ActivityLayout.MARGIN, ActivityLayout.STATUS_COLOR) + 6;
      Level[] levels = Level.values();
      for (int i = levels.length - 1; i >= 0; i--) {
         Level level = levels[i];
         int n = log.count(level);
         c.fill(l.rightX, y + 1, l.rightX + 6, y + 8, level.accent);
         c.text(level.label + ": " + n, l.rightX + 10, y, n > 0 ? level.text : ActivityLayout.MUTED);
         y += 10;
      }

      y += 6;
      for (String note : ActivityLayout.PANEL_NOTES) {
         y = panelText(c, l, note, y, ActivityLayout.MUTED) + 4;
      }
   }

   private static int panelText(MockCanvas c, ActivityLayout l, String text, int y, int color) {
      for (String line : ToastText.wrap(text, l.rightW, c::textWidth)) {
         if (y > l.height - ActivityLayout.MARGIN - 9) {
            return y;
         }

         c.text(line, l.rightX, y, color);
         y += 10;
      }

      return y;
   }

   /** One toast, drawn like ActivityToast.extractRenderState at the manager's position for {@code slot}. */
   private static void toast(MockCanvas c, ToastSpec s, int x, int y, float portion) {
      ToastLayout.Fitted t = ToastLayout.fit(s, c::textWidth);
      float a = Math.max(ToastLayout.MIN_ALPHA, Math.min(1F, portion));
      int w = ToastLayout.WIDTH;
      int h = ToastLayout.HEIGHT;
      c.translate(x, y);
      c.fill(0, 0, w, h, ToastLayout.fade(ToastLayout.BACKGROUND, a));
      c.outline(0, 0, w, h, ToastLayout.fade(ToastLayout.BORDER, a));
      c.fill(ToastLayout.ACCENT_X, 1, ToastLayout.ACCENT_X + ToastLayout.ACCENT_W, h - 1, ToastLayout.fade(s.level().accent, a));
      c.text(t.title(), ToastLayout.TEXT_X, t.titleY(), ToastLayout.fade(s.level().text, a), false);
      if (t.hint() != null) {
         c.text(t.hint(), t.hintX(), t.titleY(), ToastLayout.fade(ToastLayout.HINT_COLOR, a), false);
      }

      if (!t.detail().isEmpty()) {
         c.text(t.detail(), ToastLayout.TEXT_X, ToastLayout.DETAIL_Y, ToastLayout.fade(ToastLayout.DETAIL_COLOR, a), false);
      }

      c.translate(0, 0);
   }

   private static void slotToast(MockCanvas c, ToastSpec s, int slot, float portion) {
      toast(c, s, Math.round(ToastLayout.x(c.width(), portion)), Math.round(ToastLayout.y(slot)), portion);
   }

   /** In game, no screen open: the three toasts AltoClef allows at once, top right. */
   private static MockCanvas toastStack(MockCanvas.Assets assets, int w, int h) {
      MockCanvas c = new MockCanvas(w, h, assets);
      world(c);
      slotToast(c, new ToastSpec(ToastSpec.TASK, Level.SUCCESS, "Done: @get furnace 1", "Finished in 20 s", null), 0, 1F);
      slotToast(c, new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, "Unfinished job: @build house", "Press H to resume", null), 1, 1F);
      slotToast(c, new ToastSpec(ToastSpec.ERROR, Level.ERROR, "Something went wrong", "See Activity on the H screen", "x3"), 2, 1F);
      return c;
   }

   /** The other shapes a toast takes: title only, a hint, text too long, a warning, and one half slid in (fading). */
   private static MockCanvas toastVariants(MockCanvas.Assets assets) {
      int cellW = ToastLayout.WIDTH + 12;
      int w = 2 * cellW + 12;
      int h = 3 * ToastLayout.SLOT + 12;
      MockCanvas c = new MockCanvas(w, h, assets);
      world(c);
      ToastSpec[] specs = {
         new ToastSpec(ToastSpec.COMMAND, Level.INFO, "Bot stopped", "", null),
         new ToastSpec(ToastSpec.COMMAND, Level.INFO, "@help", "@get <item> [count]: collect items", "+31 more"),
         new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, "Unfinished job: @build castle-with-a-long-name",
            "Go to the Nether to resume it\nOr @resume anyway to start it here, @resume dismiss to forget it.", null),
         new ToastSpec(ToastSpec.COMMAND, Level.WARNING, "Won't hunt Alex", "Players, villagers, golems, pets and named mobs are protected", null),
         new ToastSpec(ToastSpec.INFO, Level.ATTENTION, "Depot full (12 items left)", "Run @depot expand 2", null),
      };
      for (int i = 0; i < specs.length; i++) {
         toast(c, specs[i], 8 + i % 2 * cellW, 8 + i / 2 * ToastLayout.SLOT, 1F);
      }

      // Sliding in or out, half way: Minecraft moves it right, AltoClef fades it with the slide.
      float portion = 0.5F;
      int x = 8 + cellW + Math.round((ToastLayout.WIDTH + ToastLayout.EDGE) * (1 - portion));
      toast(c, new ToastSpec(ToastSpec.TASK, Level.SUCCESS, "Done: @get furnace 1", "Finished in 20 s", null), x, 8 + 2 * ToastLayout.SLOT, portion);
      return c;
   }
}
