package adris.altoclef.ui.screen;

import adris.altoclef.AltoClef;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.plan.ItemCategory;
import adris.altoclef.smartget.plan.FetchAmounts;
import adris.altoclef.tasks.entity.HuntEntitiesTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.CommandDispatch;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * H screen, Depot tab: what the depot holds (searchable, with counts) and buttons for the depot commands. Everything here
 * runs a {@code @depot} command, so it works the same as typing it.
 */
public class DepotScreen extends Screen {
   private static final int MARGIN = 6;
   private static final int ROW_H = 18;
   // Remembered between openings.
   private static String searchText = "";
   // Empty = the selected item's own default. A new selection starts at its default (1 for a tool, else what the
   // depot has up to a stack): one remembered "64" for everything asked for 64 pickaxes.
   private static String qtyText = "";
   private static String qtyFor;
   private static String selectedId;
   private static boolean byName;
   private EditBox searchBox;
   private EditBox qtyBox;
   private Button fetchButton;
   private final List<Button> needDepot = new ArrayList<>();
   private List<Row> rows = new ArrayList<>();
   private int leftW;
   private int rightX;
   private int rightW;
   private int headerY;
   private int listY;
   private int listRows;
   private int cols;
   private int scroll;
   private int seenVersion = -1;
   private long lastClickMs;
   private String lastClickId;

   private record Row(String id, ItemStack icon, String name, int count, int boxes) {
   }

   public DepotScreen() {
      super(Component.literal("AltoClef - Depot"));
   }

   @Override
   protected void init() {
      this.needDepot.clear();
      this.leftW = Math.max(200, Math.min((int)(this.width * 0.62), this.width - 170));
      this.rightX = MARGIN * 2 + this.leftW;
      this.rightW = this.width - this.rightX - MARGIN;
      int y = ScreenTabs.addRow(this::addRenderableWidget, ScreenTabs.Tab.DEPOT, MARGIN, MARGIN, this.leftW);
      this.headerY = y;
      y += 12;
      this.searchBox = new EditBox(this.font, MARGIN, y, this.leftW - 66, 18, Component.literal("Search"));
      this.searchBox.setHint(Component.literal("Search the depot..."));
      this.searchBox.setValue(searchText);
      this.searchBox.setResponder(s -> {
         searchText = s;
         this.scroll = 0;
         this.refresh();
      });
      this.addRenderableWidget(this.searchBox);
      this.addRenderableWidget(Button.builder(Component.literal(byName ? "A to Z" : "Most first"), b -> {
         byName = !byName;
         b.setMessage(Component.literal(byName ? "A to Z" : "Most first"));
         this.refresh();
      }).bounds(MARGIN + this.leftW - 62, y - 1, 62, 20).tooltip(Component.literal("Order: largest count first, or by name")).build());
      y += 22;
      this.listY = y;
      this.cols = this.leftW >= 380 ? 2 : 1;
      this.listRows = Math.max(2, (this.height - this.listY - 58) / ROW_H);
      int by = this.listY + this.listRows * ROW_H + 6;
      // Row 1: quantity, Fetch, Deposit all, Scan.
      this.qtyBox = new EditBox(this.font, MARGIN + 24, by + 1, 40, 18, Component.literal("Quantity"));
      this.qtyBox.setMaxLength(6);
      this.qtyBox.setValue(qtyText);
      this.qtyBox.setHint(Component.literal("auto"));
      this.qtyBox.setResponder(s -> qtyText = s);
      this.addRenderableWidget(this.qtyBox);
      int bx = MARGIN + 68;
      int bw = (MARGIN + this.leftW - bx - 4) / 3;
      this.fetchButton = this.addRenderableWidget(Button.builder(Component.literal("Fetch"), b -> this.doFetch()).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Take this many of the selected item out of the depot (@depot fetch). It takes what the depot has and stops: "
            + "it never gathers more. Double-click an item does the same."))
         .build());
      this.needDepot.add(this.fetchButton);
      bx += bw + 2;
      this.needDepot.add(this.addRenderableWidget(Button.builder(Component.literal("Deposit all"), b -> CommandDispatch.run("depot deposit")).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Store your inventory, except what the keep-list keeps (best tools, a sword, food, torches, scaffold blocks)"))
         .build()));
      bx += bw + 2;
      this.needDepot.add(this.addRenderableWidget(Button.builder(Component.literal("Scan"), b -> CommandDispatch.run("depot scan")).bounds(bx, by, MARGIN + this.leftW - bx, 20)
         .tooltip(Component.literal("Open every container once to read what it holds (also finds chests added nearby)"))
         .build()));
      // Row 2: Sort, Expand, Set depot here.
      by += 24;
      bx = MARGIN;
      bw = (this.leftW - 4) / 3;
      this.needDepot.add(this.addRenderableWidget(Button.builder(Component.literal("Sort"), b -> CommandDispatch.run("depot sort")).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Give each container a section (ores, building blocks, wood, food, tools, mob drops, redstone, misc), "
            + "move items there and put a sign on top of each stack. Stores your inventory first (keep-list stays)."))
         .build()));
      bx += bw + 2;
      this.needDepot.add(this.addRenderableWidget(Button.builder(Component.literal("Expand +1"), b -> CommandDispatch.run("depot expand 1")).bounds(bx, by, bw, 20)
         .tooltip(Component.literal("Craft a double chest and place it in a tidy wall next to the depot (@depot expand 1)"))
         .build()));
      bx += bw + 2;
      this.addRenderableWidget(Button.builder(Component.literal("Set depot here").withStyle(ChatFormatting.YELLOW), b -> CommandDispatch.run("depot set"))
         .bounds(bx, by, MARGIN + this.leftW - bx, 20)
         .tooltip(Component.literal("Use every chest and barrel within " + Depot.DEFAULT_RADIUS + " blocks of you as the depot (@depot set)"))
         .build());
      if (this.rightW >= 60) {
         // world-key: which saved world this is (link or forget saved worlds).
         this.addRenderableWidget(Button.builder(Component.literal("World..."), b -> this.minecraft.gui.setScreen(new WorldScreen()))
            .bounds(this.rightX, this.height - MARGIN - 20, this.rightW, 20)
            .tooltip(Component.literal("Which saved world this is. If your depot or projects are missing, link the saved world here (@world)"))
            .build());
      }

      this.refresh();
      if (selectedId != null && !selectedId.equals(qtyFor)) {
         this.select(selectedId);
      }

      this.setInitialFocus(this.searchBox);
   }

   private void refresh() {
      Depot depot = Depot.get();
      this.seenVersion = depot.version();
      Map<String, Integer> boxesWith = new HashMap<>();
      for (Depot.Box b : depot.boxes()) {
         for (Map.Entry<String, Integer> e : b.items.entrySet()) {
            if (e.getValue() > 0) {
               boxesWith.merge(e.getKey(), 1, Integer::sum);
            }
         }
      }

      String q = searchText.strip().toLowerCase(Locale.ROOT);
      String qid = q.replace(' ', '_');
      List<Row> out = new ArrayList<>();
      for (Map.Entry<String, Integer> e : depot.totals().entrySet()) {
         if (e.getValue() <= 0) {
            continue;
         }

         Item item = Depot.item(e.getKey());
         ItemStack icon = new ItemStack(item == Items.AIR ? Items.BARRIER : item);
         String name = icon.getHoverName().getString();
         if (!q.isEmpty() && !e.getKey().contains(qid) && !name.toLowerCase(Locale.ROOT).contains(q)) {
            continue;
         }

         out.add(new Row(e.getKey(), icon, name, e.getValue(), boxesWith.getOrDefault(e.getKey(), 0)));
      }

      out.sort(byName ? Comparator.comparing(Row::name) : Comparator.comparingInt(Row::count).reversed().thenComparing(Row::name));
      this.rows = out;
      this.scroll = Math.min(this.scroll, this.maxScroll());
      this.updateButtons();
   }

   private int maxScroll() {
      int totalRows = (this.rows.size() + this.cols - 1) / this.cols;
      return Math.max(0, totalRows - this.listRows);
   }

   private void updateButtons() {
      boolean exists = Depot.get().exists();
      for (Button b : this.needDepot) {
         b.active = exists;
      }

      if (this.fetchButton != null) {
         this.fetchButton.active = exists && selectedId != null && Depot.get().totals().getOrDefault(selectedId, 0) > 0;
      }
   }

   /** What a fetch suggests for this item: 1 for tools, armor and weapons, otherwise what the depot has, up to a stack. */
   private static int defaultQty(String id) {
      Item item = Depot.item(id);
      int inDepot = Depot.get().totals().getOrDefault(id, 0);
      return FetchAmounts.defaultAmount(item.getDefaultMaxStackSize(), inDepot, Depot.get().unknownCount());
   }

   /** Selects an item; a newly selected item starts at its own default amount. */
   private void select(String id) {
      selectedId = id;
      if (id != null && !id.equals(qtyFor)) {
         qtyFor = id;
         qtyText = String.valueOf(defaultQty(id));
         if (this.qtyBox != null) {
            this.qtyBox.setValue(qtyText);
         }
      }

      this.updateButtons();
   }

   private int qty() {
      String s = qtyText.strip().toLowerCase(Locale.ROOT);
      if (s.equals("all") && selectedId != null) {
         return Math.max(1, Depot.get().totals().getOrDefault(selectedId, 1));
      }

      if (s.isEmpty() && selectedId != null) {
         return defaultQty(selectedId);
      }

      try {
         return Math.max(1, Integer.parseInt(s));
      } catch (NumberFormatException e) {
         return 1;
      }
   }

   private void doFetch() {
      if (selectedId != null && Depot.get().exists()) {
         CommandDispatch.run("depot fetch " + selectedId + " " + this.qty());
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (Depot.get().version() != this.seenVersion) {
         this.refresh();
      }

      this.updateButtons();
   }

   private int colW() {
      return this.leftW / this.cols;
   }

   private int rowIndexAt(double mx, double my) {
      if (mx < MARGIN || mx >= MARGIN + this.leftW || my < this.listY || my >= this.listY + this.listRows * ROW_H) {
         return -1;
      }

      int col = (int)((mx - MARGIN) / this.colW());
      int row = (int)((my - this.listY) / ROW_H);
      int index = (this.scroll + row) * this.cols + col;
      return col < this.cols && index < this.rows.size() ? index : -1;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      int index = this.rowIndexAt(event.x(), event.y());
      if (index >= 0) {
         Row row = this.rows.get(index);
         long now = System.currentTimeMillis();
         boolean twice = doubleClick || row.id.equals(this.lastClickId) && now - this.lastClickMs < 350;
         this.select(row.id);
         this.lastClickId = row.id;
         this.lastClickMs = now;
         if (twice || event.isRightMouse()) {
            this.doFetch();
         }

         return true;
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (mx >= MARGIN && mx < MARGIN + this.leftW && my >= this.listY && my < this.listY + this.listRows * ROW_H) {
         this.scroll = Math.clamp(this.scroll - (int)Math.signum(sy), 0, this.maxScroll());
         return true;
      }

      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
         GuiEventListener focused = this.getFocused();
         if (focused == this.qtyBox) {
            this.doFetch();
            return true;
         }

         if (focused == this.searchBox && !this.rows.isEmpty()) {
            this.select(this.rows.getFirst().id);
            return true;
         }
      }

      return super.keyPressed(event);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int mx = g.mouseX();
      int my = g.mouseY();
      Depot depot = Depot.get();
      boolean exists = depot.exists();
      String header;
      if (!exists) {
         header = "No depot in this dimension";
      } else {
         header = depot.boxes().size() + " containers, " + depot.freeSlots() + "/" + depot.capacity() + " slots free"
            + (depot.unknownCount() > 0 ? ", " + depot.unknownCount() + " never opened" : "") + ", " + (int)depot.distance() + " blocks away";
      }

      g.text(this.font, this.font.plainSubstrByWidth(header, this.leftW), MARGIN, this.headerY, exists ? 0xFFE0E0E0 : 0xFFFFC080);
      // Orange when the quantity asks for more than the depot holds (the fetch takes what is there).
      boolean short_ = exists && selectedId != null && depot.unknownCount() == 0 && this.qty() > depot.totals().getOrDefault(selectedId, 0);
      g.text(this.font, "Qty", MARGIN, this.listY + this.listRows * ROW_H + 12, short_ ? 0xFFFFC040 : 0xFFA0A0A0);
      // List.
      int listH = this.listRows * ROW_H;
      g.fill(MARGIN - 1, this.listY - 1, MARGIN + this.leftW + 1, this.listY + listH + 1, 0x90000000);
      Row hovered = null;
      if (!exists) {
         int ty = this.listY + 6;
         for (FormattedCharSequence line : this.font.split(Component.literal(Depot.missingMessage()), this.leftW - 12)) {
            g.text(this.font, line, MARGIN + 6, ty, 0xFFFFE080);
            ty += 10;
         }
      } else if (this.rows.isEmpty()) {
         String msg = searchText.isBlank()
            ? "The depot looks empty. Deposit all stores your inventory; Scan reads every container."
            : "Nothing in the depot matches \"" + searchText.strip() + "\".";
         int ty = this.listY + 6;
         for (FormattedCharSequence line : this.font.split(Component.literal(msg), this.leftW - 12)) {
            g.text(this.font, line, MARGIN + 6, ty, 0xFFC0C0C0);
            ty += 10;
         }
      } else {
         int colW = this.colW();
         int first = this.scroll * this.cols;
         int last = Math.min(this.rows.size(), first + this.listRows * this.cols);
         for (int i = first; i < last; i++) {
            Row row = this.rows.get(i);
            int rel = i - first;
            int x = MARGIN + rel % this.cols * colW;
            int y = this.listY + rel / this.cols * ROW_H;
            if (row.id.equals(selectedId)) {
               g.fill(x, y, x + colW - 1, y + ROW_H, 0x6040A0FF);
               g.outline(x, y, colW - 1, ROW_H, 0xFF60C0FF);
            }

            if (mx >= x && mx < x + colW && my >= y && my < y + ROW_H) {
               g.fill(x, y, x + colW - 1, y + ROW_H, 0x30FFFFFF);
               hovered = row;
            }

            g.item(row.icon, x + 1, y + 1);
            String count = String.valueOf(row.count);
            int countW = this.font.width(count);
            g.text(this.font, this.font.plainSubstrByWidth(row.name, colW - 26 - countW - 6), x + 20, y + 5, 0xFFFFFFFF);
            g.text(this.font, count, x + colW - countW - 5, y + 5, 0xFFFFFF80);
         }

         int totalRows = Math.max(1, (this.rows.size() + this.cols - 1) / this.cols);
         if (totalRows > this.listRows) {
            int barH = Math.max(8, listH * this.listRows / totalRows);
            int barY = this.listY + (listH - barH) * this.scroll / Math.max(1, totalRows - this.listRows);
            g.fill(MARGIN + this.leftW - 2, barY, MARGIN + this.leftW, barY + barH, 0xC0FFFFFF);
         }
      }

      if (this.rightW >= 60) {
         this.extractRightPanel(g);
      }

      super.extractRenderState(g);
      if (hovered != null) {
         AltoClef mod = AltoClef.getInstance();
         int inv = mod != null && mod.getPlayer() != null ? mod.getItemStorage().getItemCountInventoryOnly(Depot.item(hovered.id)) : 0;
         int ask = hovered.id.equals(selectedId) ? this.qty() : defaultQty(hovered.id);
         String fetch = ask > hovered.count && depot.unknownCount() == 0 ? hovered.count + " (only " + hovered.count + " there)" : String.valueOf(ask);
         g.setTooltipForNextFrame(this.font, Component.literal(hovered.name + ": " + hovered.count + " in " + hovered.boxes + " container"
            + (hovered.boxes == 1 ? "" : "s") + ", " + inv + " on you. Double-click: fetch " + fetch), mx, my);
      }
   }

   private int panelText(GuiGraphicsExtractor g, String text, int y, int color) {
      for (FormattedCharSequence line : this.font.split(Component.literal(text), this.rightW)) {
         if (y > this.height - MARGIN - 31) {
            return y;
         }

         g.text(this.font, line, this.rightX, y, color);
         y += 10;
      }

      return y;
   }

   private void extractRightPanel(GuiGraphicsExtractor g) {
      g.fill(this.rightX - 3, MARGIN - 2, this.width - MARGIN + 2, this.height - MARGIN + 2, 0x90000000);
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

      int y = this.panelText(g, "Now: " + status, MARGIN, 0xFFFFFF80) + 6;
      Depot depot = Depot.get();
      if (!depot.exists()) {
         y = this.panelText(g, "A depot is a group of chests and barrels the bot stores into and takes from. @get takes from it first, "
            + "builders refill from it and sorting keeps it tidy.", y, 0xFFC0C0C0);
         this.panelText(g, "Had a depot here before? World... links the saved world to this one.", y + 4, 0xFFFFE080);
         return;
      }

      Depot.DepotData d = depot.data().get();
      y = this.panelText(g, "At " + d.centerPos().toShortString() + " (radius " + d.radius + ")", y, 0xFFE0E0E0);
      if (!depot.usable() && mod != null) {
         y = this.panelText(g, "Too far to be used automatically (depotRange " + mod.getModSettings().getDepotRange() + ")", y, 0xFFFFC080);
      }

      y += 4;
      Map<ItemCategory, int[]> sections = new EnumMap<>(ItemCategory.class);
      int[] spare = new int[2];
      for (Depot.Box b : d.containers) {
         int[] s = b.label() == null ? spare : sections.computeIfAbsent(b.label(), k -> new int[2]);
         s[0]++;
         s[1] += b.freeOrGuess();
      }

      if (sections.isEmpty()) {
         y = this.panelText(g, "Not sorted yet: Sort gives each container a section.", y, 0xFFA0A0A0);
      } else {
         y = this.panelText(g, "Sections (containers, free slots):", y, 0xFFA0A0A0);
         for (Map.Entry<ItemCategory, int[]> e : sections.entrySet()) {
            y = this.panelText(g, " " + e.getKey().label + ": " + e.getValue()[0] + ", " + e.getValue()[1] + " free", y, 0xFFE0E0E0);
         }

         if (spare[0] > 0) {
            y = this.panelText(g, " Spare: " + spare[0] + ", " + spare[1] + " free", y, 0xFFE0E0E0);
         }
      }

      y += 4;
      if (selectedId != null) {
         int inDepot = depot.totals().getOrDefault(selectedId, 0);
         int inv = mod != null && mod.getPlayer() != null ? mod.getItemStorage().getItemCountInventoryOnly(Depot.item(selectedId)) : 0;
         y = this.panelText(g, "Selected: " + selectedId + " - " + inDepot + " in the depot, " + inv + " on you", y, 0xFF80C0FF);
         if (this.qty() > inDepot && depot.unknownCount() == 0) {
            y = this.panelText(g, "Only " + inDepot + " in the depot: Fetch takes " + inDepot + " and stops (it never gathers more).", y, 0xFFFFC040);
         }
      }

      if (mod != null) {
         y += 4;
         this.panelText(g, "Deposit keeps: " + String.join(", ", mod.getModSettings().getDepotKeep()) + " (depotKeep setting)", y, 0xFFA0A0A0);
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
