package adris.altoclef.ui.screen;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.entity.HuntEntitiesTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.notify.ActivityEntry;
import adris.altoclef.ui.notify.ActivityLayout;
import adris.altoclef.ui.notify.ActivityLog;
import adris.altoclef.ui.notify.ActivityRows;
import adris.altoclef.ui.notify.Level;
import adris.altoclef.ui.notify.Notifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The H screen's Activity tab (quiet-ui): everything AltoClef said, newest first, instead of chat. Each entry has its
 * time, a level colour (grey detail, white info, green done, orange warning, yellow "needs you", red error) and its
 * text; long entries and errors (with their stack trace) open with a click, right-click copies one. A search box, a
 * level filter and Clear on top; on the right, what the bot is doing and a legend with counts.
 *
 * <p>Geometry comes from {@link ActivityLayout} and rows from {@link ActivityRows}, which the docs/quiet-ui mock also
 * draws from.</p>
 */
public class ActivityScreen extends Screen {
   private static final Level[] FILTERS = {Level.DETAIL, Level.INFO, Level.WARNING, Level.ERROR};
   private static final String[] FILTER_LABELS = {"All", "No details", "Important", "Errors"};
   private static final String[] FILTER_TIPS = {
      "Showing everything, routine details too (grey). Click: hide details",
      "Showing everything but routine details. Click: only warnings, requests and errors",
      "Showing warnings, things the bot needs from you, and errors. Click: only errors",
      "Showing errors only. Click: show everything"
   };
   private static final long COPIED_MS = 2_000;
   private static String searchText = "";
   private static int filter = 1;
   /** Newest entry id seen in this tab: newer errors make the H key open this tab. */
   private static long seenId;
   private final Set<Long> expanded = new HashSet<>();
   private final Set<Long> collapsible = new HashSet<>();
   private ActivityLayout layout;
   private EditBox searchBox;
   private List<ActivityRows.Row> rows = List.of();
   private int scroll;
   private int builtVersion = -1;
   private int shownEntries;
   private int timeW;
   private long copiedAt;

   public ActivityScreen() {
      super(Component.literal("AltoClef - Activity"));
   }

   /** Errors the player has not looked at yet ("See Activity on the H screen"): the H key opens this tab then. */
   public static boolean hasUnseenErrors() {
      return Notifier.history().countNewerThan(seenId, Level.ERROR) > 0;
   }

   @Override
   protected void init() {
      ActivityLayout l = ActivityLayout.of(this.width, this.height);
      this.layout = l;
      ScreenTabs.addRow(this::addRenderableWidget, ScreenTabs.Tab.ACTIVITY, l.listX, l.tabY, l.leftW);
      this.searchBox = new EditBox(this.font, l.listX, l.toolbarY, l.searchW, ActivityLayout.BOX_H, Component.literal("Search"));
      this.searchBox.setHint(Component.literal("Search the activity..."));
      this.searchBox.setValue(searchText);
      this.searchBox.setResponder(s -> {
         searchText = s;
         this.scroll = 0;
         this.rebuild();
      });
      this.addRenderableWidget(this.searchBox);
      this.addRenderableWidget(Button.builder(Component.literal(FILTER_LABELS[filter]), b -> {
         filter = (filter + 1) % FILTERS.length;
         b.setMessage(Component.literal(FILTER_LABELS[filter]));
         b.setTooltip(Tooltip.create(Component.literal(FILTER_TIPS[filter])));
         this.scroll = 0;
         this.rebuild();
      }).bounds(l.filterX, l.toolbarY - 1, ActivityLayout.FILTER_W, ActivityLayout.BUTTON_H).tooltip(Component.literal(FILTER_TIPS[filter])).build());
      this.addRenderableWidget(Button.builder(Component.literal("Clear"), b -> {
         Notifier.history().clear();
         this.expanded.clear();
         this.scroll = 0;
         this.rebuild();
      }).bounds(l.clearX, l.toolbarY - 1, ActivityLayout.CLEAR_W, ActivityLayout.BUTTON_H)
         .tooltip(Component.literal("Forget every entry here (logs/latest.log keeps them)")).build());
      this.timeW = this.font.width("00:00:00");
      // The whole history is on screen now: toasts would only cover it.
      Notifier.hideToasts();
      this.rebuild();
   }

   /** Rebuild the rows from the history, keeping the entry at the top of the list in place while reading. */
   private void rebuild() {
      ActivityLog log = Notifier.history();
      ActivityEntry anchor = null;
      int offset = 0;
      if (this.scroll > 0 && this.scroll < this.rows.size()) {
         anchor = this.rows.get(this.scroll).entry();
         for (int i = this.scroll - 1; i >= 0 && this.rows.get(i).entry() == anchor; i--) {
            offset++;
         }
      }

      List<ActivityEntry> entries = log.newestFirst(FILTERS[filter], searchText);
      this.shownEntries = entries.size();
      this.rows = ActivityRows.build(entries, this.expanded, this.layout.textWidth(this.timeW), this.font::width, ActivityRows::clock);
      this.collapsible.clear();
      for (ActivityRows.Row row : this.rows) {
         if (row.kind() == ActivityRows.Kind.MORE) {
            this.collapsible.add(row.entry().id());
         }
      }

      if (anchor != null) {
         for (int i = 0; i < this.rows.size(); i++) {
            if (this.rows.get(i).entry() == anchor) {
               this.scroll = i + offset;
               break;
            }
         }
      }

      this.scroll = Math.clamp(this.scroll, 0, this.maxScroll());
      this.builtVersion = log.version();
      ActivityEntry newest = log.newest();
      if (newest != null) {
         seenId = Math.max(seenId, newest.id());
      }
   }

   private int maxScroll() {
      return Math.max(0, this.rows.size() - this.layout.visibleRows);
   }

   @Override
   public void tick() {
      super.tick();
      if (Notifier.history().version() != this.builtVersion) {
         this.rebuild();
      }
   }

   private ActivityRows.Row rowAt(double mx, double my) {
      int i = this.layout.rowAt(mx, my);
      return i >= 0 && this.scroll + i < this.rows.size() ? this.rows.get(this.scroll + i) : null;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      ActivityRows.Row row = this.rowAt(event.x(), event.y());
      if (row != null) {
         ActivityEntry e = row.entry();
         if (event.isRightMouse()) {
            this.minecraft.keyboardHandler.setClipboard(copyText(e));
            this.copiedAt = System.currentTimeMillis();
         } else if (this.collapsible.contains(e.id())) {
            if (!this.expanded.remove(e.id())) {
               this.expanded.add(e.id());
            }

            this.rebuild();
         }

         return true;
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      ActivityLayout l = this.layout;
      if (mx >= l.listX && mx < l.listX + l.listW && my >= l.listY && my < l.listY + l.listH) {
         this.scroll = Math.clamp(this.scroll - (int)Math.signum(sy) * 3, 0, this.maxScroll());
         return true;
      }

      return super.mouseScrolled(mx, my, sx, sy);
   }

   /** What right-click copies: time, level, the text and the stack trace (for sharing an error). */
   private static String copyText(ActivityEntry e) {
      StringBuilder sb = new StringBuilder();
      sb.append(ActivityRows.clock(e.time())).append(' ').append(e.level().label).append(": ").append(String.join("\n", e.lines()));
      if (e.count() > 1) {
         sb.append(" (x").append(e.count()).append(')');
      }

      if (e.details() != null) {
         sb.append('\n').append(e.details());
      }

      return sb.toString();
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      ActivityLayout l = this.layout;
      int mx = g.mouseX();
      int my = g.mouseY();
      g.fill(l.listX - 1, l.listY - 1, l.listX + l.listW + 1, l.listY + l.listH + 1, ActivityLayout.LIST_BG);
      ActivityRows.Row hoveredRow = this.rowAt(mx, my);
      ActivityEntry hovered = hoveredRow == null ? null : hoveredRow.entry();
      int textX = l.textX(this.timeW);
      if (this.rows.isEmpty()) {
         int ty = l.listY + 6;
         for (FormattedCharSequence line : this.font.split(Component.literal(this.emptyMessage()), l.listW - 12)) {
            g.text(this.font, line, l.listX + 6, ty, ActivityLayout.EMPTY_COLOR);
            ty += 10;
         }
      } else {
         int right = l.listX + l.listW - 3;
         for (int i = 0; i < l.visibleRows && this.scroll + i < this.rows.size(); i++) {
            ActivityRows.Row row = this.rows.get(this.scroll + i);
            ActivityEntry e = row.entry();
            int y = l.rowY(i);
            if (e == hovered) {
               g.fill(l.listX + 1, y, right, y + ActivityLayout.LINE_H, ActivityLayout.HOVER_BG);
            }

            if (row.kind() == ActivityRows.Kind.HEAD && i > 0) {
               g.fill(l.accentX(), y - 1, right, y, ActivityLayout.SEPARATOR);
            }

            g.fill(l.accentX(), y, l.accentX() + ActivityLayout.ACCENT_W, y + ActivityLayout.LINE_H - 1, e.level().accent);
            if (row.kind() == ActivityRows.Kind.HEAD) {
               g.text(this.font, row.time(), l.timeX(), y + 1, ActivityLayout.TIME_COLOR);
            }

            g.text(this.font, row.text(), textX, y + 1, rowColor(row, row == hoveredRow));
         }

         if (this.rows.size() > l.visibleRows) {
            int barH = Math.max(8, l.listH * l.visibleRows / this.rows.size());
            int barY = l.listY + (l.listH - barH) * this.scroll / Math.max(1, this.rows.size() - l.visibleRows);
            g.fill(l.listX + l.listW - 2, barY, l.listX + l.listW, barY + barH, 0xC0FFFFFF);
         }
      }

      g.text(this.font, this.font.plainSubstrByWidth(this.footer(), l.listW), l.listX, l.footerY, ActivityLayout.MUTED);
      if (l.hasRightPanel()) {
         this.extractRightPanel(g);
      }

      super.extractRenderState(g);
      if (hovered != null) {
         g.setTooltipForNextFrame(this.font, this.tooltip(hovered), mx, my);
      }
   }

   private static int rowColor(ActivityRows.Row row, boolean hovered) {
      ActivityEntry e = row.entry();
      return switch (row.kind()) {
         case HEAD -> e.level().text;
         case BODY -> e.title() == null || e.level() == Level.DETAIL ? e.level().text : ActivityLayout.BODY_COLOR;
         case DETAILS -> ActivityLayout.MUTED;
         case MORE -> hovered ? 0xFFC8DCFF : ActivityLayout.MORE_COLOR;
      };
   }

   private String emptyMessage() {
      ActivityLog log = Notifier.history();
      if (log.size() == 0) {
         return "Nothing yet. AltoClef's messages show up here instead of in chat: replies to your commands, finished tasks, "
            + "warnings and errors.";
      }

      if (!searchText.isBlank()) {
         return "Nothing here matches \"" + searchText.strip() + "\".";
      }

      return "Nothing at this level (" + FILTER_LABELS[filter] + "). The filter button next to Clear shows more.";
   }

   private String footer() {
      if (System.currentTimeMillis() - this.copiedAt < COPIED_MS) {
         return "Copied to the clipboard.";
      }

      int total = Notifier.history().size();
      String count = this.shownEntries == total ? total + (total == 1 ? " entry" : " entries") : this.shownEntries + " of " + total + " entries";
      return count + ", newest first. Click to open, right-click to copy.";
   }

   private List<FormattedCharSequence> tooltip(ActivityEntry e) {
      int maxW = Math.max(150, Math.min(320, this.width / 2));
      List<FormattedCharSequence> out = new ArrayList<>();
      String when = ActivityRows.clock(e.time()) + (e.count() > 1 ? ", " + e.count() + " times, last at " + ActivityRows.clock(e.lastTime()) : "");
      out.addAll(this.font.split(Component.literal(e.level().label + " - " + when).withColor(e.level().accent & 0xFFFFFF), maxW));
      int lines = 0;
      for (String line : e.lines()) {
         if (lines++ >= 12) {
            out.addAll(this.font.split(Component.literal("...").withStyle(ChatFormatting.GRAY), maxW));
            break;
         }

         out.addAll(this.font.split(Component.literal(line), maxW));
      }

      if (e.details() != null) {
         String[] stack = e.details().split("\n");
         for (int i = 0; i < Math.min(6, stack.length); i++) {
            out.addAll(this.font.split(Component.literal(stack[i]).withStyle(ChatFormatting.GRAY), maxW));
         }
      }

      String hint = this.collapsible.contains(e.id()) ? (this.expanded.contains(e.id()) ? "Click to show less. " : "Click to show all. ") : "";
      hint += "Right-click to copy." + (e.toasted() ? " Was shown as a toast." : "");
      out.addAll(this.font.split(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY), maxW));
      return out;
   }

   private int panelText(GuiGraphicsExtractor g, String text, int y, int color) {
      ActivityLayout l = this.layout;
      for (FormattedCharSequence line : this.font.split(Component.literal(text), l.rightW)) {
         if (y > this.height - ActivityLayout.MARGIN - 9) {
            return y;
         }

         g.text(this.font, line, l.rightX, y, color);
         y += 10;
      }

      return y;
   }

   private void extractRightPanel(GuiGraphicsExtractor g) {
      ActivityLayout l = this.layout;
      g.fill(l.rightX - 3, ActivityLayout.MARGIN - 2, this.width - ActivityLayout.MARGIN + 2, this.height - ActivityLayout.MARGIN + 2, ActivityLayout.PANEL_BG);
      int y = this.panelText(g, "Now: " + status(), ActivityLayout.MARGIN, ActivityLayout.STATUS_COLOR) + 6;
      ActivityLog log = Notifier.history();
      Level[] levels = Level.values();
      for (int i = levels.length - 1; i >= 0; i--) {
         Level level = levels[i];
         int n = log.count(level);
         g.fill(l.rightX, y + 1, l.rightX + 6, y + 8, level.accent);
         g.text(this.font, level.label + ": " + n, l.rightX + 10, y, n > 0 ? level.text : ActivityLayout.MUTED);
         y += 10;
      }

      y += 6;
      y = this.panelText(g, "Toasts (top right) show replies to your commands, finished tasks, what the bot needs from you, and errors. "
         + "Everything else waits here.", y, ActivityLayout.MUTED) + 4;
      y = this.panelText(g, "The game log (logs/latest.log) has all of it too.", y, ActivityLayout.MUTED) + 4;
      this.panelText(g, "Old chat lines back: chatMessages true in altoclef_settings.json.", y, ActivityLayout.MUTED);
   }

   /** What the bot is doing (same line as the other tabs). */
   private static String status() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || mod.getUserTaskChain() == null) {
         return "Idle";
      }

      Task task = mod.getUserTaskChain().getCurrentTask();
      if (mod.isPaused()) {
         return "Paused";
      }

      if (task instanceof HuntEntitiesTask hunt) {
         return hunt.statusLine();
      }

      return task != null ? task.toString() : "Idle";
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
