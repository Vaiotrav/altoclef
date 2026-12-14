package adris.altoclef.ui.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.autopilot.Autopilot;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.catalog.Catalog;
import adris.altoclef.catalog.GetIt;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.ui.AltoClefClientInit;
import adris.altoclef.ui.CommandDispatch;
import adris.altoclef.ui.autopilot.layout.AutopilotLayout;
import adris.altoclef.ui.autopilot.layout.El;
import adris.altoclef.ui.autopilot.layout.Icon;
import adris.altoclef.ui.autopilot.layout.Measure;
import adris.altoclef.ui.autopilot.layout.Paint;
import adris.altoclef.ui.autopilot.layout.Rect;
import adris.altoclef.ui.autopilot.layout.Scene;
import adris.altoclef.ui.autopilot.layout.Theme;
import adris.altoclef.ui.autopilot.layout.UiModel;
import adris.altoclef.ui.autopilot.layout.ViewState;
import adris.altoclef.ui.screen.CommandScreen;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Autopilot screen (U): Home, Plan, Catalog, Farms, History and the first-run tour. Everything is laid out by
 * {@link AutopilotLayout} (the same code that renders the PNG mockups) and drawn here; clicks run Autopilot's own
 * commands, so the job journal sees every start, pause and stop. It does not pause the game.
 */
public final class AutopilotScreen extends Screen {
   /** What the player picked (tab, filters, scroll), kept while the game runs. */
   private static final ViewState VIEW = new ViewState();
   private static boolean tourOffered;
   private final Measure measure;
   private final Map<String, ItemStack> stacks = new HashMap<>();
   private EditBox search;
   private UiModel model;
   private long modelAt;
   private int seenAutopilot = Integer.MIN_VALUE;
   private int seenCatalog = Integer.MIN_VALUE;
   private int seenQuery = Integer.MIN_VALUE;
   private boolean dirty = true;
   private boolean drawErrorLogged;
   private Scene scene;
   private String dragging;

   public AutopilotScreen() {
      super(Component.literal("Autopilot"));
      this.measure = new Measure() {
         @Override
         public int width(String text) {
            return AutopilotScreen.this.font.width(text == null ? "" : text);
         }

         @Override
         public int boldWidth(String text) {
            return AutopilotScreen.this.font.width(Component.literal(text == null ? "" : text).withStyle(ChatFormatting.BOLD));
         }
      };
   }

   @Override
   protected void init() {
      this.search = new EditBox(this.font, 0, 0, 120, 18, Component.literal("Search the catalog"));
      this.search.setMaxLength(64);
      this.search.setHint(Component.literal("Search farms and builds...").withStyle(ChatFormatting.DARK_GRAY));
      this.search.setValue(VIEW.search);
      this.search.setResponder(text -> {
         VIEW.searchChanged(text);
         this.dirty = true;
      });
      this.search.setVisible(false);
      this.addRenderableWidget(this.search);
      try {
         if (!tourOffered && !Autopilot.get().settings().firstRunDone && VIEW.tutorialPage < 0) {
            VIEW.tutorialPage = 0;
         }
      } catch (RuntimeException ignored) {
      }

      tourOffered = true;
      Catalog.get().ensureFresh();
      this.dirty = true;
   }

   @Override
   public boolean isPauseScreen() {
      // Autopilot keeps working while this screen is open (in singleplayer a pause screen would stop the game).
      return false;
   }

   @Override
   public void tick() {
      super.tick();
      if (VIEW.confirm != null && System.currentTimeMillis() > VIEW.confirmUntil) {
         VIEW.confirm = null;
      }
   }

   // ================================================================ model and layout

   private UiModel model() {
      long now = System.currentTimeMillis();
      int ap = Autopilot.get().version();
      int cat = Catalog.get().version();
      if (this.model == null || this.dirty || now - this.modelAt > 250L || ap != this.seenAutopilot || cat != this.seenCatalog
         || VIEW.queryVersion != this.seenQuery) {
         try {
            this.model = ScreenModel.build(VIEW);
         } catch (RuntimeException e) {
            Debug.logInternal("Autopilot screen: " + e);
            if (this.model == null) {
               this.model = new UiModel();
            }
         }

         this.modelAt = now;
         this.seenAutopilot = ap;
         this.seenCatalog = cat;
         this.seenQuery = VIEW.queryVersion;
         this.dirty = false;
      }

      return this.model;
   }

   private Scene layout() {
      UiModel m = this.model();
      m.now = System.currentTimeMillis();
      return AutopilotLayout.build(m, VIEW, this.measure, this.width, this.height);
   }

   private void placeSearchBox(Scene s) {
      El input = s.find(El.Kind.INPUT, "search");
      if (input == null) {
         if (this.search.isVisible()) {
            this.search.setVisible(false);
            this.search.setFocused(false);
            if (this.getFocused() == this.search) {
               this.setFocused(null);
            }
         }

         return;
      }

      Rect r = input.rect;
      this.search.setRectangle(r.w(), r.h(), r.x(), r.y());
      this.search.setVisible(true);
   }

   // ================================================================ drawing

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int mx = g.mouseX();
      int my = g.mouseY();
      Scene s;
      try {
         s = this.layout();
      } catch (RuntimeException e) {
         Debug.logInternal("Autopilot screen layout: " + e);
         super.extractRenderState(g);
         return;
      }

      this.scene = s;
      this.placeSearchBox(s);
      El hover = s.hover(mx, my);
      for (El e : s.els) {
         boolean hovered = e.contains(mx, my) && (e == hover || e.kind == El.Kind.ROW && e.action != null && hover != null && hover.kind != El.Kind.BUTTON);
         // One element that can't be drawn (a broken picture, an odd item) is skipped instead of closing the game.
         try {
            if (e.clip != null) {
               Rect c = e.clip;
               g.enableScissor(c.x(), c.y(), c.right(), c.bottom());
               try {
                  this.draw(g, e, hovered);
               } finally {
                  g.disableScissor();
               }
            } else {
               this.draw(g, e, hovered);
            }
         } catch (RuntimeException ex) {
            if (!this.drawErrorLogged) {
               this.drawErrorLogged = true;
               Debug.logInternal("Autopilot screen: could not draw " + e.kind + " " + (e.id == null ? "" : e.id) + ": " + ex);
            }
         }
      }

      super.extractRenderState(g);
      if (hover != null) {
         if (hover.tooltip != null && !hover.tooltip.isBlank()) {
            g.setTooltipForNextFrame(this.font.split(Component.literal(hover.tooltip), 170), mx, my);
         }

         if (hover.clickable()) {
            g.requestCursor(CursorTypes.POINTING_HAND);
         }
      }
   }

   private void draw(GuiGraphicsExtractor g, El e, boolean hovered) {
      Rect r = e.rect;
      switch (e.kind) {
         case FILL -> fill(g, r, e.color);
         case GRADIENT -> g.fillGradient(r.x(), r.y(), r.right(), r.bottom(), e.color, e.color2);
         case OUTLINE -> g.outline(r.x(), r.y(), r.w(), r.h(), e.color);
         case TEXT -> this.text(g, e.text, r.x(), r.y(), e.color, e.shadow, e.bold);
         case BUTTON -> this.button(g, e, hovered);
         case ROW -> {
            if (e.selected) {
               fill(g, r, Theme.ROW_SELECTED);
            } else if (hovered) {
               fill(g, r, Theme.ROW_HOVER);
            }
         }
         case PROGRESS -> {
            fill(g, r, e.color2);
            int w = (int)Math.round(r.w() * e.value);
            if (w > 0) {
               fill(g, new Rect(r.x(), r.y(), w, r.h()), e.color);
               fill(g, new Rect(r.x(), r.y(), w, 1), Theme.alpha(0xFFFFFF, 0x50));
            }
         }
         case ITEM -> this.item(g, e.item, r.x(), r.y(), e.scale);
         case ICON -> icon(g, e.icon, r.x(), r.y(), e.scale, e.color);
         case IMAGE -> this.image(g, e);
         case INPUT -> {
         }
         case SCROLLBAR -> {
            fill(g, r, 0x30FFFFFF);
            int thumbH = Math.max(12, r.h() * e.color2 / 1000);
            int ty = r.y() + (int)Math.round((r.h() - thumbH) * e.value);
            fill(g, new Rect(r.x(), ty, r.w(), thumbH), hovered || e.id != null && e.id.equals(this.dragging) ? Theme.TEXT_DIM : e.color);
         }
         case KEY -> {
            fill(g, r, 0xFF2A3440);
            g.outline(r.x(), r.y(), r.w(), r.h(), 0xFF5A6B80);
            fill(g, new Rect(r.x() + 1, r.bottom() - 2, r.w() - 2, 1), 0xFF1A222B);
            int tw = this.font.width(e.text);
            this.text(g, e.text, r.x() + (r.w() - tw) / 2 + (r.w() - tw) % 2, r.y() + 2, Theme.TEXT, false, false);
         }
      }
   }

   private void button(GuiGraphicsExtractor g, El e, boolean hovered) {
      Paint.Colors c = Paint.of(e.style, hovered, e.enabled, e.selected);
      Rect r = e.rect;
      fill(g, r, c.background());
      if ((c.border() >>> 24) != 0) {
         g.outline(r.x(), r.y(), r.w(), r.h(), c.border());
      }

      int tw = e.text.isEmpty() ? 0 : this.font.width(e.text);
      int iw = e.icon == null ? 0 : Icon.SIZE + (tw > 0 ? 4 : 0);
      int x = r.x() + (r.w() - tw - iw) / 2;
      if (e.icon != null) {
         icon(g, e.icon, x, r.y() + (r.h() - Icon.SIZE) / 2, 1, c.text());
         x += iw;
      }

      if (tw > 0) {
         this.text(g, e.text, x, r.y() + (r.h() - 8) / 2, c.text(), e.style == Paint.Style.PRIMARY && e.enabled, false);
      }
   }

   private void text(GuiGraphicsExtractor g, String s, int x, int y, int color, boolean shadow, boolean bold) {
      if (s == null || s.isEmpty()) {
         return;
      }

      if (bold) {
         g.text(this.font, Component.literal(s).withStyle(ChatFormatting.BOLD), x, y, color, shadow);
      } else {
         g.text(this.font, s, x, y, color, shadow);
      }
   }

   private static void fill(GuiGraphicsExtractor g, Rect r, int color) {
      if ((color >>> 24) != 0 && r.w() > 0 && r.h() > 0) {
         g.fill(r.x(), r.y(), r.right(), r.bottom(), color);
      }
   }

   private static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int scale, int color) {
      for (int py = 0; py < Icon.SIZE; py++) {
         for (int[] run : icon.runs(py)) {
            g.fill(x + run[0] * scale, y + py * scale, x + (run[0] + run[1]) * scale, y + (py + 1) * scale, color);
         }
      }
   }

   private void item(GuiGraphicsExtractor g, String id, int x, int y, int scale) {
      if (id == null) {
         return;
      }

      ItemStack stack = this.stacks.computeIfAbsent(id, name -> {
         Item item = McItems.item(name);
         if (item == Items.AIR) {
            Item[] any = McItems.matches(name);
            item = any.length > 0 ? any[0] : Items.PAPER;
         }

         return new ItemStack(item);
      });
      if (scale <= 1) {
         g.item(stack, x, y);
         return;
      }

      g.pose().pushMatrix();
      g.pose().translate(x, y);
      g.pose().scale(scale, scale);
      g.item(stack, 0, 0);
      g.pose().popMatrix();
   }

   private void image(GuiGraphicsExtractor g, El e) {
      Rect r = e.rect;
      PreviewTextures.Picture p = e.image == null ? null : PreviewTextures.get().picture(e.image);
      if (p == null || p.state != PreviewTextures.State.READY || p.id == null) {
         String text = p != null && p.state == PreviewTextures.State.FAILED ? p.error : e.text;
         if (text == null) {
            return;
         }

         String shown = this.font.plainSubstrByWidth(text, r.w() - 8);
         this.text(g, shown, r.x() + (r.w() - this.font.width(shown)) / 2, r.centerY() - 4, Theme.TEXT_FAINT, false, false);
         return;
      }

      double s = Math.min((double)r.w() / p.width, (double)r.h() / p.height);
      int w = Math.max(1, (int)(p.width * s));
      int h = Math.max(1, (int)(p.height * s));
      int x = r.x() + (r.w() - w) / 2;
      int y = r.y() + (r.h() - h) / 2;
      g.blit(p.id, x, y, x + w, y + h, 0.0F, 1.0F, 0.0F, 1.0F);
   }

   // ================================================================ input

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      Scene s = this.scene;
      if (s != null) {
         El e = s.hit(event.x(), event.y());
         if (e != null) {
            if (this.getFocused() == this.search && e.kind != El.Kind.INPUT) {
               this.search.setFocused(false);
               this.setFocused(null);
            }

            if (e.kind == El.Kind.SCROLLBAR) {
               this.dragging = e.id;
               this.scrollTo(e.id, event.y());
               return true;
            }

            this.click();
            this.perform(e.action);
            return true;
         }
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.dragging != null) {
         this.scrollTo(this.dragging, event.y());
         return true;
      }

      return super.mouseDragged(event, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      this.dragging = null;
      return super.mouseReleased(event);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      Scene s = this.scene;
      Scene.ScrollArea a = s == null ? null : s.scrollAt(mx, my);
      if (a != null) {
         VIEW.scrollBy(a.id(), (int)Math.round(-sy * 24));
         return true;
      }

      return super.mouseScrolled(mx, my, sx, sy);
   }

   private void scrollTo(String id, double mouseY) {
      Scene.ScrollArea a = this.scene == null ? null : this.scene.scroll(id);
      if (a == null || a.maxScroll() <= 0) {
         return;
      }

      double f = (mouseY - a.viewport().y()) / Math.max(1, a.viewport().h());
      VIEW.scroll.put(id, (int)Math.round(Math.max(0, Math.min(1, f)) * a.maxScroll()));
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      boolean typing = this.search != null && this.search.isVisible() && this.search.isFocused();
      if (!typing) {
         KeyMapping stop = AltoClefClientInit.stopKey();
         if (stop != null && stop.matches(event)) {
            CommandDispatch.stopBot();
            this.dirty = true;
            return true;
         }

         KeyMapping open = AutopilotKeys.openKey();
         if (open != null && open.matches(event)) {
            this.onClose();
            return true;
         }

         KeyMapping commands = AutopilotKeys.commandScreenKey();
         if (commands != null && commands.matches(event)) {
            this.minecraft.gui.setScreen(new CommandScreen());
            return true;
         }
      } else if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) && !this.model().results.isEmpty()) {
         VIEW.apply("cat:select:" + this.model().results.getFirst().key());
         this.dirty = true;
         return true;
      }

      return super.keyPressed(event);
   }

   private void click() {
      try {
         this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
      } catch (RuntimeException ignored) {
      }
   }

   // ================================================================ actions

   private boolean needsTwoClicks(String action) {
      if (action.equals("ap:stop") || action.startsWith("farm:remove:")) {
         return true;
      }

      return action.startsWith("goal:") && this.model != null && this.model.active() && !action.substring(5).equals(this.model.goalId);
   }

   void perform(String action) {
      if (action == null) {
         return;
      }

      this.dirty = true;
      long now = System.currentTimeMillis();
      try {
         if (this.needsTwoClicks(action) && !VIEW.confirmed(action, now)) {
            return;
         }

         if (VIEW.apply(action)) {
            return;
         }

         String[] p = action.split(":", 3);
         String verb = p[0];
         String what = p.length > 1 ? p[1] : "";
         String arg = p.length > 2 ? p[2] : "";
         switch (verb) {
            case "close" -> this.onClose();
            case "altoclef" -> this.minecraft.gui.setScreen(new CommandScreen());
            case "goal" -> command("autopilot start " + what);
            case "ap" -> command("autopilot " + what);
            case "step" -> command("autopilot " + what + " " + arg);
            case "farm" -> this.farmAction(what, arg);
            case "cat" -> this.catalogAction(what, arg);
            case "getit" -> this.getItAction(what, arg);
            case "tut" -> {
               VIEW.tutorialPage = -1;
               Autopilot.get().settings().firstRunDone = true;
               Autopilot.get().saveSettings();
            }
            default -> Debug.logInternal("Autopilot screen: unknown action " + action);
         }
      } catch (RuntimeException e) {
         Debug.logWarning("Autopilot screen: " + action + " failed: " + e);
      }
   }

   /** An Autopilot command, as if typed (the job journal sees starts, pauses and stops). */
   private static void command(String line) {
      if (AltoClef.getCommandExecutor() != null && AltoClef.inGame()) {
         AltoClef.getCommandExecutor().executeWithPrefix(line);
      }
   }

   private void farmAction(String what, String id) {
      Autopilot ap = Autopilot.get();
      switch (what) {
         case "collect" -> say(ap.collectNow(id.equals("all") ? null : id));
         case "remove" -> say(ap.removeFarm(id) ? "Farm removed (its blocks stay)." : "No such farm.");
         case "add" -> say(ap.addFarmHere("Farm " + (ap.world().farms.size() + 1), 8));
         default -> {
         }
      }
   }

   private void catalogAction(String what, String arg) {
      switch (what) {
         case "refresh" -> Catalog.get().refresh();
         case "page" -> {
            CatalogEntry e = this.model == null ? null : this.model.selected;
            if (e != null) {
               this.openLink(e.sourceUrl);
            }
         }
         case "link" -> this.openLink(arg);
         default -> {
         }
      }
   }

   private void getItAction(String what, String arg) {
      GetIt getIt = GetIt.get();
      switch (what) {
         case "start" -> {
            CatalogEntry e = this.model == null ? null : this.model.selected;
            if (e != null) {
               getIt.start(e);
            }
         }
         case "build" -> {
            say(getIt.confirm());
            VIEW.tab = ViewState.Tab.HOME;
         }
         case "show" -> this.onClose();
         case "cancel" -> getIt.cancel();
         case "move" -> getIt.move(arg);
         case "turn" -> getIt.turn();
         case "here" -> getIt.placeInFront();
         default -> {
         }
      }
   }

   /** Chat line plus toast, for answers worth seeing after the screen is closed. */
   private static void say(String message) {
      if (message != null && !message.isBlank()) {
         CommandDispatch.confirm(message);
      }
   }

   private void openLink(String url) {
      if (url == null || !url.toLowerCase(Locale.ROOT).startsWith("https://")) {
         return;
      }

      try {
         ConfirmLinkScreen.confirmLinkNow(this, URI.create(url));
      } catch (IllegalArgumentException e) {
         Debug.logInternal("Autopilot screen: bad link " + url);
      }
   }
}
