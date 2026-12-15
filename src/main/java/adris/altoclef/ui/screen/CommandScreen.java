package adris.altoclef.ui.screen;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.commandsystem.CommandHistory;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasks.entity.HuntEntitiesTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.AltoClefClientInit;
import adris.altoclef.commands.SmeltCommand;
import adris.altoclef.ui.CommandDispatch;
import adris.altoclef.ui.PointCommand;
import adris.altoclef.util.helpers.HuntTargets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * The AltoClef command screen (default key H).
 *
 * <p>Left: searchable grid of catalogued items and huntable mobs, a quantity box, a goto box, the action buttons and a
 * free-form command line. Right: recent commands (click to re-run) and the command queue (x removes an entry).</p>
 *
 * <p>With "Queue: ON", Get/Equip/Hunt/Goto and the command line add to the queue instead of replacing the current task.</p>
 *
 * <p>Hunt uses the quantity box as the count ("all" or empty = every one in the radius) and the hunt row below it:
 * radius, "Any hostile" and "Collect drops", shared with the point-to-command popup.</p>
 */
public class CommandScreen extends Screen {
   private static final int CELL = 18;
   private static final int MARGIN = 6;
   private static final int ROW_H = 16;
   private static List<Entry> allEntries;
   // Remembered between openings.
   private static String searchText = "";
   private static String qtyText = "1";
   private static String gotoText = "";
   private static Filter filter = Filter.ALL;
   private static boolean queueMode = false;
   private static Entry selected;
   private String rawText = "";
   private List<Entry> visible = new ArrayList<>();
   private int scrollRow = 0;
   private int gridX;
   private int gridY;
   private int gridCols;
   private int gridRows;
   private int rightX;
   private int rightW;
   private EditBox searchBox;
   private EditBox qtyBox;
   private EditBox gotoBox;
   private EditBox rawBox;
   private Button getButton;
   private Button smeltButton;
   private Button equipButton;
   private Button huntButton;
   private Button pauseButton;
   private Button stopButton;
   private int seenQueueVersion = -1;
   private int seenHistoryVersion = -1;
   private int queueListY;
   private int recentListY;
   private int leftW;
   /** Whether the "unfinished job" banner (job journal) is shown; the screen rebuilds when that changes. */
   private boolean bannerShown;
   private int bannerY;

   public CommandScreen() {
      super(Component.literal("AltoClef"));
   }

   private static List<Entry> entries() {
      if (allEntries == null) {
         List<Entry> list = new ArrayList<>();

         for (String name : TaskCatalogue.resourceNames().stream().sorted().toList()) {
            Item[] matches = TaskCatalogue.getItemMatches(name);
            ItemStack icon = matches.length > 0 ? new ItemStack(matches[0]) : new ItemStack(Items.BARRIER);
            list.add(new Entry(name, icon, null));
         }

         for (EntityType<?> type : HuntTargets.huntableTypes()) {
            ItemStack icon = SpawnEggItem.byId(type).map(h -> new ItemStack(h)).orElseGet(() -> new ItemStack(Items.SKELETON_SKULL));
            list.add(new Entry(HuntTargets.typeName(type), icon, type));
         }

         allEntries = list;
      }

      return allEntries;
   }

   @Override
   protected void init() {
      int leftW = Math.max(200, Math.min((int)(this.width * 0.62), this.width - 170));
      this.leftW = leftW;
      this.rightX = MARGIN * 2 + leftW;
      this.rightW = this.width - this.rightX - MARGIN;
      int y = ScreenTabs.addRow(this::addRenderableWidget, ScreenTabs.Tab.COMMANDS, MARGIN, MARGIN, leftW);
      // Banner: an unfinished job from before a disconnect/restart (altoclef/jobs.json).
      this.bannerShown = JobJournal.get().canResume();
      if (this.bannerShown) {
         this.bannerY = y;
         int bw = 52;
         this.addRenderableWidget(Button.builder(Component.literal("Resume").withStyle(ChatFormatting.GREEN), b -> CommandDispatch.run("resume"))
            .bounds(MARGIN + leftW - bw * 2 - 2, y, bw, 18)
            .tooltip(Component.literal("Continue the unfinished job where it stopped (@resume)"))
            .build());
         this.addRenderableWidget(Button.builder(Component.literal("Dismiss"), b -> CommandDispatch.run("resume dismiss"))
            .bounds(MARGIN + leftW - bw, y, bw, 18)
            .tooltip(Component.literal("Forget the unfinished job (@resume dismiss)"))
            .build());
         y += 22;
      }

      // Row 1: search, filter, queue mode.
      this.searchBox = new EditBox(this.font, MARGIN, y, leftW - 128, 18, Component.literal("Search"));
      this.searchBox.setHint(Component.literal("Search items / mobs..."));
      this.searchBox.setValue(searchText);
      this.searchBox.setResponder(s -> {
         searchText = s;
         this.scrollRow = 0;
         this.refilter();
      });
      this.addRenderableWidget(this.searchBox);
      this.addRenderableWidget(Button.builder(Component.literal(filter.label), b -> {
         filter = filter.next();
         b.setMessage(Component.literal(filter.label));
         this.scrollRow = 0;
         this.refilter();
      }).bounds(MARGIN + leftW - 124, y - 1, 60, 20).tooltip(Component.literal("Show all, only items, or only mobs")).build());
      this.addRenderableWidget(Button.builder(queueLabel(), b -> {
         queueMode = !queueMode;
         b.setMessage(queueLabel());
      }).bounds(MARGIN + leftW - 62, y - 1, 62, 20).tooltip(Component.literal("ON: actions are added to the queue instead of running now")).build());
      // Grid.
      this.gridX = MARGIN;
      this.gridY = y + 24;
      this.gridCols = Math.max(1, leftW / CELL);
      int bottomControls = 120;
      this.gridRows = Math.max(1, (this.height - this.gridY - bottomControls) / CELL);
      int below = this.gridY + this.gridRows * CELL + 14;
      // Quantity + goto row.
      this.qtyBox = new EditBox(this.font, MARGIN + 26, below, 44, 18, Component.literal("Quantity"));
      this.qtyBox.setMaxLength(6);
      this.qtyBox.setValue(qtyText);
      this.qtyBox.setResponder(s -> qtyText = s);
      this.addRenderableWidget(this.qtyBox);
      this.gotoBox = new EditBox(this.font, MARGIN + 110, below, leftW - 110, 18, Component.literal("Goto"));
      this.gotoBox.setHint(Component.literal("x y z | x z | nether"));
      this.gotoBox.setValue(gotoText);
      this.gotoBox.setResponder(s -> gotoText = s);
      this.addRenderableWidget(this.gotoBox);
      // Hunt options row: radius (click to cycle), any hostile, collect drops.
      int hy = below + 22;
      int hx = MARGIN + 30;
      this.addRenderableWidget(Button.builder(radiusLabel(), b -> {
         PointCommand.lastHuntRadius = nextRadius(PointCommand.lastHuntRadius);
         b.setMessage(radiusLabel());
      }).bounds(hx, hy, 70, 20).tooltip(Component.literal("Hunt radius in blocks (click to change: 16 / 32 / 48 / 64)")).build());
      hx += 74;
      int boxY = hy + (20 - Checkbox.getBoxSize(this.font)) / 2;
      int cbW = Math.max(40, (MARGIN + leftW - hx - 4) / 2);
      this.addRenderableWidget(Checkbox.builder(Component.literal("Any hostile"), this.font)
         .pos(hx, boxY)
         .maxWidth(cbW)
         .selected(PointCommand.lastAnyHostile)
         .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
            "Hunt any hostile mob instead of the selected one. Skips endermen, zombified piglins, piglins, the warden and bosses.")))
         .onValueChange((box, v) -> {
            PointCommand.lastAnyHostile = v;
            this.updateButtons();
         })
         .build());
      hx += cbW + 4;
      this.addRenderableWidget(Checkbox.builder(Component.literal("Collect drops"), this.font)
         .pos(hx, boxY)
         .maxWidth(Math.max(40, MARGIN + leftW - hx))
         .selected(PointCommand.lastCollectDrops)
         .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Pick up what each kill drops (within 8 blocks)")))
         .onValueChange((box, v) -> PointCommand.lastCollectDrops = v)
         .build());
      // Action buttons.
      int by = below + 44;
      int bw = (leftW - 7 * 2) / 8;
      int bx = MARGIN;
      this.getButton = this.addRenderableWidget(Button.builder(Component.literal("Get"), b -> this.doGet()).bounds(bx, by, bw, 20).build());
      bx += bw + 2;
      this.smeltButton = this.addRenderableWidget(Button.builder(Component.literal("Smelt"), b -> this.doSmelt()).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Smelt this many at the furnace bank (@smelt)")).build());
      bx += bw + 2;
      this.equipButton = this.addRenderableWidget(Button.builder(Component.literal("Equip"), b -> this.doEquip()).bounds(bx, by, bw, 20).build());
      bx += bw + 2;
      this.huntButton = this.addRenderableWidget(Button.builder(Component.literal("Hunt"), b -> this.doHunt()).bounds(bx, by, bw, 20).build());
      bx += bw + 2;
      this.addRenderableWidget(Button.builder(Component.literal("Goto"), b -> this.doGoto()).bounds(bx, by, bw, 20).build());
      bx += bw + 2;
      // portal-key: build and light a nether portal here (@portal; also the K key).
      String portalLabel = this.font.width("Nether portal") + 8 <= bw ? "Nether portal" : "Portal";
      this.addRenderableWidget(Button.builder(Component.literal(portalLabel), b -> CommandDispatch.runOrQueue("portal", queueMode)).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Nether portal: build one right here with a water and a lava bucket, and light it (@portal, key K)")).build());
      bx += bw + 2;
      this.stopButton = this.addRenderableWidget(Button.builder(stopLabel(), b -> CommandDispatch.stopBot()).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Stop everything and clear the queue (like @stop)")).build());
      bx += bw + 2;
      this.pauseButton = this.addRenderableWidget(Button.builder(pauseLabel(), b -> {
         CommandDispatch.run(isPaused() ? "resume" : "pause");
         b.setMessage(pauseLabel());
      }).bounds(bx, by, leftW + MARGIN - bx, 20).build());
      // Free-form command line.
      this.rawBox = new EditBox(this.font, MARGIN, by + 24, leftW, 18, Component.literal("Command"));
      this.rawBox.setMaxLength(512);
      this.rawBox.setHint(Component.literal("Any command, Enter runs it (e.g. queue get log 8 ; hunt cow 3)"));
      this.rawBox.setValue(this.rawText);
      this.rawBox.setResponder(s -> this.rawText = s);
      this.addRenderableWidget(this.rawBox);
      this.buildRightPanel();
      this.refilter();
      this.updateButtons();
      this.seenQueueVersion = CommandQueue.getInstance().getVersion();
      this.seenHistoryVersion = CommandHistory.getVersion();
      this.setInitialFocus(this.searchBox);
   }

   private void buildRightPanel() {
      if (this.rightW < 60) {
         return;
      }

      int y = MARGIN + 22;
      this.recentListY = y;
      List<String> recent = CommandHistory.get();
      int maxRecent = Math.max(1, (this.height / 2 - y) / (ROW_H + 1));
      String prefix = CommandDispatch.prefix();

      for (int i = 0; i < Math.min(recent.size(), maxRecent); i++) {
         String cmd = recent.get(i);
         this.addRenderableWidget(Button.builder(Component.literal(this.font.plainSubstrByWidth(prefix + cmd, this.rightW - 8)), b -> CommandDispatch.runOrQueue(cmd, queueMode))
            .bounds(this.rightX, y, this.rightW, ROW_H)
            .tooltip(Component.literal("Re-run " + prefix + cmd + (queueMode ? " (adds to queue)" : "")))
            .build());
         y += ROW_H + 1;
      }

      int qy = Math.max(y + 8, this.height / 2) + 12;
      this.addRenderableWidget(Button.builder(Component.literal("Skip"), b -> CommandQueue.getInstance().skip()).bounds(this.rightX + this.rightW - 82, qy - 14, 40, 14)
         .tooltip(Component.literal("Stop the running queue entry and start the next")).build());
      this.addRenderableWidget(Button.builder(Component.literal("Clear"), b -> CommandQueue.getInstance().clear()).bounds(this.rightX + this.rightW - 40, qy - 14, 40, 14)
         .tooltip(Component.literal("Remove all queued commands")).build());
      qy += 12;
      this.queueListY = qy;
      List<String> pending = CommandQueue.getInstance().getPending();
      int maxRows = Math.max(0, (this.height - MARGIN - qy) / (ROW_H + 1));

      for (int i = 0; i < Math.min(pending.size(), maxRows); i++) {
         int index = i;
         this.addRenderableWidget(Button.builder(Component.literal("x"), b -> CommandQueue.getInstance().remove(index)).bounds(this.rightX + this.rightW - ROW_H, qy, ROW_H, ROW_H)
            .tooltip(Component.literal("Remove from queue")).build());
         qy += ROW_H + 1;
      }
   }

   private static Component radiusLabel() {
      return Component.literal("Radius " + PointCommand.lastHuntRadius);
   }

   private static int nextRadius(int current) {
      int[] radii = PointCommand.HUNT_RADII;

      for (int i = 0; i < radii.length; i++) {
         if (radii[i] > current) {
            return radii[i];
         }
      }

      return radii[0];
   }

   private static Component stopLabel() {
      if (!CommandDispatch.isBotBusy()) {
         return Component.literal("Stop");
      }

      KeyMapping key = AltoClefClientInit.stopKey();
      String suffix = key != null && !key.isUnbound() ? " (" + key.getTranslatedKeyMessage().getString() + ")" : "";
      return Component.literal("Stop" + suffix).withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
   }

   private static Component queueLabel() {
      return Component.literal(queueMode ? "Queue: ON" : "Queue: OFF");
   }

   private static boolean isPaused() {
      AltoClef mod = AltoClef.getInstance();
      return mod != null && mod.isPaused();
   }

   private static Component pauseLabel() {
      return Component.literal(isPaused() ? "Resume" : "Pause");
   }

   private void refilter() {
      String q = searchText.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
      this.visible = entries().stream().filter(e -> filter.accepts(e)).filter(e -> q.isEmpty() || e.name.contains(q)).toList();
      if (selected == null && !this.visible.isEmpty() && !q.isEmpty()) {
         selected = this.visible.getFirst();
      }

      this.updateButtons();
   }

   private void updateButtons() {
      if (this.getButton == null) {
         return;
      }

      boolean item = selected != null && !selected.isMob();
      this.getButton.active = item;
      this.smeltButton.active = item && SmeltCommand.resolve(selected.name).isPresent();
      this.huntButton.active = selected != null && selected.isMob() || PointCommand.lastAnyHostile;
      this.huntButton.setMessage(Component.literal(PointCommand.lastAnyHostile ? "Hunt hostile" : "Hunt"));
      this.stopButton.setMessage(stopLabel());
      this.equipButton.active = item && isEquippable(selected);
      this.pauseButton.setMessage(pauseLabel());
   }

   private static boolean isEquippable(Entry e) {
      for (Item item : TaskCatalogue.getItemMatches(e.name)) {
         if (adris.altoclef.multiversion.item.ItemHelper.equipmentOf(item).isPresent()) {
            return true;
         }
      }

      return false;
   }

   private int qty() {
      try {
         return Math.max(1, Integer.parseInt(qtyText.strip()));
      } catch (NumberFormatException e) {
         return 1;
      }
   }

   private void doGet() {
      if (selected != null && !selected.isMob()) {
         CommandDispatch.runOrQueue("get " + selected.name + " " + this.qty(), queueMode);
      }
   }

   private void doSmelt() {
      if (selected != null && !selected.isMob() && SmeltCommand.resolve(selected.name).isPresent()) {
         CommandDispatch.runOrQueue("smelt " + selected.name + " " + this.qty(), queueMode);
      }
   }

   private void doEquip() {
      if (selected != null && !selected.isMob()) {
         CommandDispatch.runOrQueue("equip " + selected.name, queueMode);
      }
   }

   /** Hunt count from the quantity box: a number, or "all" / empty for every one in the radius. */
   private int huntCount() {
      String s = qtyText.strip().toLowerCase(Locale.ROOT);
      if (s.isEmpty() || s.equals("all") || s.equals("*")) {
         return QuantityPromptScreen.ALL;
      }

      try {
         return Math.max(1, Integer.parseInt(s));
      } catch (NumberFormatException e) {
         return 1;
      }
   }

   private void doHunt() {
      String mob = PointCommand.lastAnyHostile ? HuntTargets.HOSTILE : selected != null && selected.isMob() ? selected.name : null;
      if (mob != null) {
         int count = this.huntCount();
         PointCommand.lastHuntCount = count;
         CommandDispatch.runOrQueue(PointCommand.huntLine(mob, count, PointCommand.lastHuntRadius, PointCommand.lastCollectDrops), queueMode);
      }
   }

   private void doGoto() {
      String target = gotoText.strip();
      if (target.isEmpty()) {
         adris.altoclef.ui.notify.Notifier.needsYou("Type a goto target first", "x y z, x z, y, or a dimension"); // quiet-ui
         return;
      }

      CommandDispatch.runOrQueue("goto " + target, queueMode);
   }

   private void doDefaultAction() {
      if (selected == null) {
         return;
      }

      if (selected.isMob()) {
         this.doHunt();
      } else {
         this.doGet();
      }
   }

   @Override
   public void tick() {
      super.tick();
      int qv = CommandQueue.getInstance().getVersion();
      int hv = CommandHistory.getVersion();
      if (qv != this.seenQueueVersion || hv != this.seenHistoryVersion || JobJournal.get().canResume() != this.bannerShown) {
         this.rebuildKeepingFocus();
      }

      this.updateButtons();
   }

   private void rebuildKeepingFocus() {
      GuiEventListener focused = this.getFocused();
      int which = focused == this.searchBox ? 0 : focused == this.qtyBox ? 1 : focused == this.gotoBox ? 2 : focused == this.rawBox ? 3 : -1;
      this.rebuildWidgets();
      EditBox target = switch (which) {
         case 0 -> this.searchBox;
         case 1 -> this.qtyBox;
         case 2 -> this.gotoBox;
         case 3 -> this.rawBox;
         default -> null;
      };
      if (target != null) {
         this.setFocused(target);
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
         GuiEventListener focused = this.getFocused();
         if (focused == this.rawBox) {
            if (!this.rawText.isBlank() && CommandDispatch.runOrQueue(this.rawText, queueMode)) {
               this.rawText = "";
               this.rawBox.setValue("");
            }

            return true;
         }

         if (focused == this.gotoBox) {
            this.doGoto();
            return true;
         }

         if (focused == this.searchBox || focused == this.qtyBox) {
            this.doDefaultAction();
            return true;
         }
      }

      return super.keyPressed(event);
   }

   private int gridIndexAt(double mx, double my) {
      if (mx < this.gridX || my < this.gridY || mx >= this.gridX + this.gridCols * CELL || my >= this.gridY + this.gridRows * CELL) {
         return -1;
      }

      int col = (int)((mx - this.gridX) / CELL);
      int row = (int)((my - this.gridY) / CELL);
      int index = (this.scrollRow + row) * this.gridCols + col;
      return index < this.visible.size() ? index : -1;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      int index = this.gridIndexAt(event.x(), event.y());
      if (index >= 0) {
         selected = this.visible.get(index);
         this.updateButtons();
         if (doubleClick || event.isRightMouse()) {
            this.doDefaultAction();
         }

         return true;
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (mx >= this.gridX && mx < this.gridX + this.gridCols * CELL && my >= this.gridY && my < this.gridY + this.gridRows * CELL) {
         int totalRows = (this.visible.size() + this.gridCols - 1) / this.gridCols;
         int maxScroll = Math.max(0, totalRows - this.gridRows);
         this.scrollRow = Math.clamp(this.scrollRow - (int)Math.signum(sy), 0, maxScroll);
         return true;
      }

      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int mx = g.mouseX();
      int my = g.mouseY();
      if (this.bannerShown) {
         JobJournal.Job job = JobJournal.get().job();
         int textW = this.leftW - 52 * 2 - 10;
         g.fill(MARGIN - 1, this.bannerY - 1, MARGIN + this.leftW + 1, this.bannerY + 19, 0xC0302000);
         g.outline(MARGIN - 1, this.bannerY - 1, this.leftW + 2, 20, 0xFFE0A040);
         String label = "Unfinished job: " + (job == null ? "-" : job.label());
         g.text(this.font, this.font.plainSubstrByWidth(label, textW), MARGIN + 3, this.bannerY + 5, 0xFFFFE080);
         if (job != null && mx >= MARGIN && mx < MARGIN + textW && my >= this.bannerY && my < this.bannerY + 18) {
            g.setTooltipForNextFrame(this.font, Component.literal(label), mx, my);
         }
      }

      // Grid background.
      g.fill(this.gridX - 1, this.gridY - 1, this.gridX + this.gridCols * CELL + 1, this.gridY + this.gridRows * CELL + 1, 0x90000000);
      int first = this.scrollRow * this.gridCols;
      int last = Math.min(this.visible.size(), first + this.gridCols * this.gridRows);
      Entry hovered = null;

      for (int i = first; i < last; i++) {
         Entry e = this.visible.get(i);
         int rel = i - first;
         int x = this.gridX + rel % this.gridCols * CELL;
         int y = this.gridY + rel / this.gridCols * CELL;
         if (e.isMob()) {
            g.fill(x, y, x + CELL, y + CELL, 0x40FF4040);
         }

         if (e == selected) {
            g.fill(x, y, x + CELL, y + CELL, 0x6040A0FF);
            g.outline(x, y, CELL, CELL, 0xFF60C0FF);
         }

         if (mx >= x && mx < x + CELL && my >= y && my < y + CELL) {
            g.fill(x, y, x + CELL, y + CELL, 0x40FFFFFF);
            hovered = e;
         }

         g.item(e.icon, x + 1, y + 1);
      }

      // Scrollbar.
      int totalRows = Math.max(1, (this.visible.size() + this.gridCols - 1) / this.gridCols);
      if (totalRows > this.gridRows) {
         int barH = Math.max(8, this.gridRows * CELL * this.gridRows / totalRows);
         int barY = this.gridY + (this.gridRows * CELL - barH) * this.scrollRow / Math.max(1, totalRows - this.gridRows);
         int barX = this.gridX + this.gridCols * CELL - 2;
         g.fill(barX, barY, barX + 2, barY + barH, 0xC0FFFFFF);
      }

      // Labels.
      int below = this.gridY + this.gridRows * CELL + 3;
      String sel = selected == null
         ? this.visible.size() + " entries - click to select, double/right-click to Get or Hunt"
         : "Selected: " + selected.name + (selected.isMob() ? " (mob)" : "");
      g.text(this.font, this.font.plainSubstrByWidth(sel, this.gridCols * CELL), this.gridX, below, 0xFFE0E0E0);
      g.text(this.font, "Qty", MARGIN, below + 16, 0xFFA0A0A0);
      g.text(this.font, "Hunt", MARGIN, below + 17 + 22, 0xFFA0A0A0);
      g.text(this.font, "Goto", MARGIN + 82, below + 16, 0xFFA0A0A0);
      if (this.rightW >= 60) {
         this.extractRightPanel(g);
      }

      super.extractRenderState(g);
      if (hovered != null) {
         g.setTooltipForNextFrame(this.font, Component.literal(hovered.name + (hovered.isMob() ? "  [mob: Hunt]" : "  [item: Get]")), mx, my);
      }
   }

   private void extractRightPanel(GuiGraphicsExtractor g) {
      g.fill(this.rightX - 3, MARGIN - 2, this.width - MARGIN + 2, this.height - MARGIN + 2, 0x90000000);
      String prefix = CommandDispatch.prefix();
      AltoClef mod = AltoClef.getInstance();
      String status = "Idle";
      if (mod != null && mod.getUserTaskChain() != null) {
         Task task = mod.getUserTaskChain().getCurrentTask();
         if (mod.isPaused()) {
            status = "Paused";
         } else if (task instanceof HuntEntitiesTask hunt) {
            status = hunt.statusLine();
         } else if (task != null) {
            status = task.toString();
         }
      }

      g.text(this.font, this.font.plainSubstrByWidth("Now: " + status, this.rightW), this.rightX, MARGIN, 0xFFFFFF80);
      g.text(this.font, "Recent (click to re-run)", this.rightX, this.recentListY - 10, 0xFFA0A0A0);
      if (CommandHistory.get().isEmpty()) {
         g.text(this.font, "-", this.rightX, this.recentListY + 2, 0xFF707070);
      }

      CommandQueue queue = CommandQueue.getInstance();
      g.text(this.font, "Queue", this.rightX, this.queueListY - 24, 0xFFA0A0A0);
      String current = queue.getCurrent();
      g.text(this.font, this.font.plainSubstrByWidth("> " + (current == null ? "-" : prefix + current), this.rightW), this.rightX, this.queueListY - 11, 0xFF80FF80);
      List<String> pending = queue.getPending();
      int y = this.queueListY;
      int maxRows = Math.max(0, (this.height - MARGIN - this.queueListY) / (ROW_H + 1));

      for (int i = 0; i < Math.min(pending.size(), maxRows); i++) {
         g.text(this.font, this.font.plainSubstrByWidth((i + 1) + ". " + prefix + pending.get(i), this.rightW - ROW_H - 4), this.rightX, y + 4, 0xFFFFFFFF);
         y += ROW_H + 1;
      }

      if (pending.size() > maxRows) {
         g.text(this.font, "+" + (pending.size() - maxRows) + " more", this.rightX, this.height - MARGIN - 8, 0xFFA0A0A0);
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private enum Filter {
      ALL("All"),
      ITEMS("Items"),
      MOBS("Mobs");

      final String label;

      Filter(String label) {
         this.label = label;
      }

      Filter next() {
         return values()[(this.ordinal() + 1) % values().length];
      }

      boolean accepts(Entry e) {
         return switch (this) {
            case ALL -> true;
            case ITEMS -> !e.isMob();
            case MOBS -> e.isMob();
         };
      }
   }

   private record Entry(String name, ItemStack icon, EntityType<?> mob) {
      boolean isMob() {
         return this.mob != null;
      }
   }
}
