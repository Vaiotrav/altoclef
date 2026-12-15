package adris.altoclef.ui.screen;

import adris.altoclef.ui.CommandDispatch;
import adris.altoclef.world.WorldKey;
import adris.altoclef.world.WorldKeys;
import adris.altoclef.world.WorldRecognizer;
import adris.altoclef.world.WorldRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * H screen, Depot tab, "World" button: which saved world this is, the other saved worlds, and Link / Forget for when
 * AltoClef did not recognise the world by itself ({@code @world list | link | forget}).
 */
public class WorldScreen extends Screen {
   private static final int MARGIN = 8;
   private static final int ROW_H = 22;
   private List<WorldRegistry.Entry> entries = new ArrayList<>();
   private String selected;
   private int listY;
   private int listRows;
   private int scroll;
   private Button linkButton;
   private Button forgetButton;
   private long linkArmedUntil;
   private long forgetArmedUntil;
   private int ticks;

   public WorldScreen() {
      super(Component.literal("AltoClef - World"));
   }

   @Override
   protected void init() {
      this.listY = MARGIN + 46;
      this.listRows = Math.max(2, (this.height - this.listY - 36) / ROW_H);
      int by = this.listY + this.listRows * ROW_H + 8;
      int w = this.width - 2 * MARGIN;
      int bw = (w - 4) / 3;
      this.linkButton = this.addRenderableWidget(Button.builder(Component.literal("Link to this world"), b -> this.link()).bounds(MARGIN, by, bw, 20)
         .tooltip(Tooltip.create(Component.literal("The selected saved world is this world: its depot, projects and the rest move here "
            + "(newest depot wins; files are backed up first). Click twice. (@world link)"))).build());
      this.forgetButton = this.addRenderableWidget(Button.builder(Component.literal("Forget"), b -> this.forget()).bounds(MARGIN + bw + 2, by, bw, 20)
         .tooltip(Tooltip.create(Component.literal("Delete the selected world's saved depot, projects and the rest (backed up first). Click twice. "
            + "(@world forget)"))).build());
      this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> Minecraft.getInstance().gui.setScreen(new DepotScreen()))
         .bounds(MARGIN + 2 * (bw + 2), by, w - 2 * (bw + 2), 20).build());
      this.refresh();
   }

   private void refresh() {
      List<WorldRegistry.Entry> out = new ArrayList<>();
      for (WorldRegistry.Entry e : WorldRegistry.get().entries()) {
         if (!e.current() && e.aliasOf() == null) {
            out.add(e);
         }
      }

      this.entries = out;
      if (this.selected != null && out.stream().noneMatch(e -> e.key().equals(this.selected))) {
         this.selected = null;
      }

      this.updateButtons();
   }

   private void updateButtons() {
      long now = System.currentTimeMillis();
      boolean has = this.selected != null;
      this.linkButton.active = has && !WorldKeys.UNKNOWN.equals(WorldKey.current());
      this.forgetButton.active = has;
      this.linkButton.setMessage(now < this.linkArmedUntil ? Component.literal("Sure? Click").withStyle(ChatFormatting.YELLOW)
         : Component.literal("Link to this world"));
      this.forgetButton.setMessage(now < this.forgetArmedUntil ? Component.literal("Sure? Click").withStyle(ChatFormatting.RED) : Component.literal("Forget"));
   }

   private void link() {
      long now = System.currentTimeMillis();
      if (this.selected == null) {
         return;
      }

      if (now < this.linkArmedUntil) {
         this.linkArmedUntil = 0;
         CommandDispatch.run("world link " + this.selected);
         this.selected = null;
         this.refresh();
      } else {
         this.linkArmedUntil = now + 3000;
         this.forgetArmedUntil = 0;
      }
   }

   private void forget() {
      long now = System.currentTimeMillis();
      if (this.selected == null) {
         return;
      }

      if (now < this.forgetArmedUntil) {
         this.forgetArmedUntil = 0;
         CommandDispatch.run("world forget " + this.selected);
         this.selected = null;
         this.refresh();
      } else {
         this.forgetArmedUntil = now + 3000;
         this.linkArmedUntil = 0;
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (++this.ticks % 40 == 0) {
         this.refresh();
      }

      this.updateButtons();
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      double mx = event.x();
      double my = event.y();
      if (mx >= MARGIN && mx < this.width - MARGIN && my >= this.listY && my < this.listY + this.listRows * ROW_H) {
         int i = this.scroll + (int)((my - this.listY) / ROW_H);
         if (i < this.entries.size()) {
            this.selected = this.entries.get(i).key();
            this.linkArmedUntil = 0;
            this.forgetArmedUntil = 0;
            this.updateButtons();
            return true;
         }
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      int max = Math.max(0, this.entries.size() - this.listRows);
      this.scroll = Math.clamp(this.scroll - (int)Math.signum(sy), 0, max);
      return true;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int mx = g.mouseX();
      int my = g.mouseY();
      int w = this.width - 2 * MARGIN;
      String k = WorldKey.current();
      String label = WorldRegistry.get().label(k);
      g.text(this.font, this.font.plainSubstrByWidth("This world: " + (label != null ? label : WorldKeys.describe(k)) + "  (" + k + ")", w), MARGIN, MARGIN,
         0xFFFFFF80);
      String here = "nothing saved yet";
      for (WorldRegistry.Entry e : WorldRegistry.get().entries()) {
         if (e.current() && !e.summary().isEmpty()) {
            here = e.summary();
         }
      }

      g.text(this.font, this.font.plainSubstrByWidth("Saved here: " + here, w), MARGIN, MARGIN + 12, 0xFFE0E0E0);
      String status = WorldRecognizer.get().status();
      String hint = status.isEmpty() ? "Other saved worlds. If one of them is this world (its depot and projects are missing here), select it and Link."
         : status + ". If you know which one it is, select it and Link.";
      int ty = MARGIN + 24;
      for (FormattedCharSequence line : this.font.split(Component.literal(hint), w)) {
         if (ty > this.listY - 10) {
            break;
         }

         g.text(this.font, line, MARGIN, ty, 0xFFA0A0A0);
         ty += 10;
      }

      g.fill(MARGIN - 1, this.listY - 1, this.width - MARGIN + 1, this.listY + this.listRows * ROW_H + 1, 0x90000000);
      if (this.entries.isEmpty()) {
         g.text(this.font, "No other saved worlds.", MARGIN + 6, this.listY + 6, 0xFFC0C0C0);
      }

      int last = Math.min(this.entries.size(), this.scroll + this.listRows);
      for (int i = this.scroll; i < last; i++) {
         WorldRegistry.Entry e = this.entries.get(i);
         int y = this.listY + (i - this.scroll) * ROW_H;
         if (e.key().equals(this.selected)) {
            g.fill(MARGIN, y, this.width - MARGIN, y + ROW_H, 0x6040A0FF);
         } else if (mx >= MARGIN && mx < this.width - MARGIN && my >= y && my < y + ROW_H) {
            g.fill(MARGIN, y, this.width - MARGIN, y + ROW_H, 0x30FFFFFF);
         }

         String name = e.label() != null ? e.label() : WorldKeys.describe(e.key());
         g.text(this.font, this.font.plainSubstrByWidth(name + "  (" + e.key() + ")", w - 8), MARGIN + 4, y + 2, 0xFFFFFFFF);
         g.text(this.font, this.font.plainSubstrByWidth(e.summary(), w - 8), MARGIN + 4, y + 12, 0xFFA0C0FF);
      }

      super.extractRenderState(g);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
