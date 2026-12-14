package adris.altoclef.ui.screen;

import adris.altoclef.ui.AltoClefClientInit;
import adris.altoclef.ui.CommandDispatch;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Popup used by point-to-command: an amount field with presets, optional radius presets and checkboxes, a row of
 * action buttons, Cancel, and a Stop button while the bot is busy.
 *
 * <p>Laid out strictly top to bottom with fixed gaps (icon, title, subtitle, amount, presets, radius, toggles,
 * actions, Cancel/Stop), so nothing overlaps at any GUI scale; long titles and subtitles are cut with "…". If the
 * window is too short the gaps shrink and the icon moves next to the title. Enter runs the first action (or the
 * focused button), Esc cancels.</p>
 */
public class QuantityPromptScreen extends Screen {
   public static final int ALL = -1;
   private static final int PAD = 8;
   private static final int ROW_H = 20;
   private static final int PRESET_GAP = 2;
   private static final int MAX_PANEL_W = 300;
   private static final int MIN_PANEL_W = 200;
   private final String subtitle;
   private final ItemStack icon;
   private final List<Action> actions;
   private final int defaultValue;
   private int[] presets = new int[]{1, 4, 8, 16, 32, 64};
   private boolean allowAll = false;
   private String amountLabel = "Amount";
   private int[] radiusPresets;
   private int radius;
   private final List<Toggle> toggles = new ArrayList<>();
   private final Map<String, Boolean> toggleValues = new LinkedHashMap<>();
   private EditBox amountBox;
   private String amountText;
   private boolean shownBusy;
   // Layout, computed in init() and used for drawing.
   private int panelX;
   private int panelY;
   private int panelW;
   private int panelH;
   private int iconX;
   private int iconY;
   private int titleY;
   private int subtitleY;
   private int amountRowY;
   private int radiusRowY = -1;
   private int labelW;
   private boolean iconInline;
   private String titleShown = "";
   private String subtitleShown = "";

   public QuantityPromptScreen(Component title, String subtitle, ItemStack icon, int defaultValue, List<Action> actions) {
      super(title);
      this.subtitle = subtitle == null ? "" : subtitle;
      this.icon = icon == null ? ItemStack.EMPTY : icon;
      this.defaultValue = defaultValue;
      this.actions = actions;
   }

   // ---- Builder-style options (call before the screen opens) -------------------------------------------------------

   /** Amount presets; {@link #ALL} shows as "All" and also enables typing "all". */
   public QuantityPromptScreen presets(int... presets) {
      this.presets = presets;

      for (int p : presets) {
         if (p == ALL) {
            this.allowAll = true;
         }
      }

      return this;
   }

   public QuantityPromptScreen amountLabel(String label) {
      this.amountLabel = label;
      return this;
   }

   public QuantityPromptScreen radiusPresets(int selected, int... presets) {
      this.radiusPresets = presets;
      this.radius = selected;
      return this;
   }

   public QuantityPromptScreen toggle(String key, String label, boolean value, String tooltip) {
      this.toggles.add(new Toggle(key, label, tooltip));
      this.toggleValues.put(key, value);
      return this;
   }

   // ---- Layout ---------------------------------------------------------------------------------------------------

   @Override
   protected void init() {
      this.shownBusy = CommandDispatch.isBotBusy();
      this.panelW = Math.max(Math.min(MIN_PANEL_W, this.width - 8), Math.min(MAX_PANEL_W, this.width - 8));
      this.iconInline = false;
      this.panelX = (this.width - this.panelW) / 2;
      int inner = this.panelW - 2 * PAD;
      boolean hasIcon = !this.icon.isEmpty();
      boolean hasSubtitle = !this.subtitle.isEmpty();
      boolean hasRadius = this.radiusPresets != null && this.radiusPresets.length > 0;
      boolean hasToggles = !this.toggles.isEmpty();
      // Height with normal gaps; shrink if it does not fit.
      int gap = 6;
      int bigGap = 10;
      boolean iconInline = false;
      int total = this.contentHeight(hasIcon, false, hasSubtitle, hasRadius, hasToggles, gap, bigGap);
      if (total > this.height - 8) {
         gap = 3;
         bigGap = 5;
         iconInline = true;
         this.iconInline = true;
         total = this.contentHeight(hasIcon, true, hasSubtitle, hasRadius, hasToggles, gap, bigGap);
      }

      this.panelH = total;
      this.panelY = Math.max(4, (this.height - total) / 2);
      int left = this.panelX + PAD;
      int cx = this.panelX + this.panelW / 2;
      int y = this.panelY + PAD;
      // Icon, title, subtitle.
      int titleRoom = inner - (hasIcon && iconInline ? 20 : 0);
      this.titleShown = ellipsize(this.title.getString(), titleRoom);
      this.subtitleShown = ellipsize(this.subtitle, inner);
      if (hasIcon && !iconInline) {
         this.iconX = cx - 8;
         this.iconY = y;
         y += 16 + 4;
      }

      if (hasIcon && iconInline) {
         int titleW = this.font.width(this.titleShown);
         this.iconX = cx - (titleW + 20) / 2;
         this.iconY = y - 4;
      }

      this.titleY = y;
      y += this.font.lineHeight + 3;
      if (hasSubtitle) {
         this.subtitleY = y;
         y += this.font.lineHeight;
      }

      y += bigGap;
      // Amount: label + box (+ hint).
      this.labelW = Math.max(this.font.width(this.amountLabel), hasRadius ? this.font.width("Radius") : 0) + 6;
      int contentX = left + this.labelW;
      int contentW = this.panelX + this.panelW - PAD - contentX;
      this.amountRowY = y;
      this.amountBox = new EditBox(this.font, contentX, y, Math.min(70, contentW), ROW_H, Component.literal(this.amountLabel));
      this.amountBox.setMaxLength(6);
      this.amountBox.setValue(this.amountText != null ? this.amountText : formatAmount(this.defaultValue));
      this.amountBox.setResponder(s -> this.amountText = s);
      this.addRenderableWidget(this.amountBox);
      this.setInitialFocus(this.amountBox);
      y += ROW_H + gap;
      // Amount presets, in the content column.
      int n = this.presets.length;
      int pw = (contentW - (n - 1) * PRESET_GAP) / Math.max(1, n);
      int px = contentX;

      for (int preset : this.presets) {
         String text = formatAmount(preset);
         this.addRenderableWidget(Button.builder(Component.literal(preset == ALL ? "All" : text), b -> this.amountBox.setValue(text)).bounds(px, y, pw, ROW_H).build());
         px += pw + PRESET_GAP;
      }

      y += ROW_H;
      // Radius presets: the selected one is shown pressed (inactive).
      if (hasRadius) {
         y += gap;
         this.radiusRowY = y;
         int rn = this.radiusPresets.length;
         int rw = (contentW - (rn - 1) * PRESET_GAP) / rn;
         int rx = contentX;

         for (int r : this.radiusPresets) {
            Button b = Button.builder(Component.literal(Integer.toString(r)), btn -> {
               this.radius = r;
               this.rebuildWidgets();
            }).bounds(rx, y, rw, ROW_H).tooltip(Component.literal("Hunt within " + r + " blocks")).build();
            b.active = r != this.radius;
            this.addRenderableWidget(b);
            rx += rw + PRESET_GAP;
         }

         y += ROW_H;
      } else {
         this.radiusRowY = -1;
      }

      // Checkboxes, side by side.
      if (hasToggles) {
         y += gap;
         int tn = this.toggles.size();
         int tw = (inner - (tn - 1) * 6) / tn;
         int tx = left;

         for (Toggle t : this.toggles) {
            Checkbox.Builder cb = Checkbox.builder(Component.literal(t.label), this.font)
               .pos(tx, y + (ROW_H - Checkbox.getBoxSize(this.font)) / 2)
               .selected(this.toggleValues.getOrDefault(t.key, false))
               .maxWidth(tw)
               .onValueChange((box, value) -> this.toggleValues.put(t.key, value));
            if (t.tooltip != null) {
               cb.tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t.tooltip)));
            }

            this.addRenderableWidget(cb.build());
            tx += tw + 6;
         }

         y += ROW_H;
      }

      // Actions, full width.
      y += bigGap;
      int an = Math.max(1, this.actions.size());
      int aw = (inner - (an - 1) * 4) / an;
      int ax = left;

      for (Action action : this.actions) {
         this.addRenderableWidget(Button.builder(Component.literal(action.label()), b -> this.fire(action)).bounds(ax, y, aw, ROW_H).build());
         ax += aw + 4;
      }

      y += ROW_H + gap;
      // Cancel, plus Stop while the bot is busy.
      if (this.shownBusy) {
         int bw = (inner - 4) / 2;
         this.addRenderableWidget(Button.builder(stopLabel(), b -> {
            CommandDispatch.stopBot();
            this.rebuildWidgets();
         }).bounds(left, y, bw, ROW_H).tooltip(Component.literal("Stop the current task and clear the queue (like @stop)")).build());
         this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose()).bounds(left + bw + 4, y, inner - bw - 4, ROW_H).build());
      } else {
         int bw = Math.min(100, inner);
         this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose()).bounds(cx - bw / 2, y, bw, ROW_H).build());
      }
   }

   private int contentHeight(boolean hasIcon, boolean iconInline, boolean hasSubtitle, boolean hasRadius, boolean hasToggles, int gap, int bigGap) {
      int h = PAD;
      if (hasIcon && !iconInline) {
         h += 16 + 4;
      }

      h += this.font.lineHeight + 3;
      if (hasSubtitle) {
         h += this.font.lineHeight;
      }

      h += bigGap;
      h += ROW_H + gap + ROW_H;
      if (hasRadius) {
         h += gap + ROW_H;
      }

      if (hasToggles) {
         h += gap + ROW_H;
      }

      h += bigGap + ROW_H + gap + ROW_H;
      return h + PAD;
   }

   /** Cuts text to fit, ending with "…". */
   private String ellipsize(String text, int maxWidth) {
      if (this.font.width(text) <= maxWidth) {
         return text;
      }

      String ell = "…";
      return this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - this.font.width(ell))).stripTrailing() + ell;
   }

   private static String formatAmount(int value) {
      return value == ALL ? "all" : Integer.toString(value);
   }

   private static Component stopLabel() {
      KeyMapping key = AltoClefClientInit.stopKey();
      String suffix = key != null && !key.isUnbound() ? " (" + key.getTranslatedKeyMessage().getString() + ")" : "";
      return Component.literal("Stop bot" + suffix).withStyle(ChatFormatting.RED);
   }

   // ---- Behaviour ------------------------------------------------------------------------------------------------

   /** The typed amount: a number of at least 1, {@link #ALL} (if allowed), or the default when unparsable. */
   public int amount() {
      String s = this.amountBox.getValue().strip().toLowerCase(Locale.ROOT);
      if (this.allowAll && (s.equals("all") || s.equals("*") || s.isEmpty())) {
         return ALL;
      }

      try {
         return Math.max(1, Integer.parseInt(s));
      } catch (NumberFormatException e) {
         return this.defaultValue == ALL && this.allowAll ? ALL : Math.max(1, this.defaultValue);
      }
   }

   private void fire(Action action) {
      Result result = new Result(this.amount(), this.radius, Map.copyOf(this.toggleValues));
      this.onClose();
      action.onPress().accept(result);
   }

   @Override
   public void tick() {
      super.tick();
      if (CommandDispatch.isBotBusy() != this.shownBusy) {
         boolean focused = this.getFocused() == this.amountBox;
         this.rebuildWidgets();
         if (focused) {
            this.setFocused(this.amountBox);
         }
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      boolean enter = event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
      if (enter && !this.actions.isEmpty() && !(this.getFocused() instanceof AbstractButton)) {
         this.fire(this.actions.getFirst());
         return true;
      }

      return super.keyPressed(event);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      g.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, 0xC0101010);
      g.outline(this.panelX, this.panelY, this.panelW, this.panelH, 0xFF808080);
      int cx = this.panelX + this.panelW / 2;
      if (!this.icon.isEmpty()) {
         g.item(this.icon, this.iconX, this.iconY);
      }

      if (!this.iconInline || this.icon.isEmpty()) {
         g.centeredText(this.font, this.titleShown, cx, this.titleY, 0xFFFFFFFF);
      } else {
         g.text(this.font, this.titleShown, this.iconX + 20, this.titleY, 0xFFFFFFFF);
      }

      if (!this.subtitleShown.isEmpty()) {
         g.centeredText(this.font, this.subtitleShown, cx, this.subtitleY, 0xFFA0A0A0);
      }

      int labelX = this.panelX + PAD;
      int textOffset = (ROW_H - this.font.lineHeight) / 2 + 1;
      g.text(this.font, this.amountLabel, labelX, this.amountRowY + textOffset, 0xFFA0A0A0);
      if (this.allowAll) {
         int hintX = this.amountBox.getX() + this.amountBox.getWidth() + 6;
         int room = this.panelX + this.panelW - PAD - hintX;
         if (room > 30) {
            g.text(this.font, this.font.plainSubstrByWidth("number or \"all\"", room), hintX, this.amountRowY + textOffset, 0xFF707070);
         }
      }

      if (this.radiusRowY >= 0) {
         g.text(this.font, "Radius", labelX, this.radiusRowY + textOffset, 0xFFA0A0A0);
      }

      super.extractRenderState(g);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   /** What the player chose: amount ({@link #ALL} for "all"), radius (if radius presets were shown) and checkbox values. */
   public record Result(int amount, int radius, Map<String, Boolean> toggles) {
      public boolean toggle(String key) {
         return Boolean.TRUE.equals(this.toggles.get(key));
      }
   }

   public record Action(String label, Consumer<Result> onPress) {
      /** For callers that only need the amount. */
      public static Action ofAmount(String label, IntConsumer onAmount) {
         return new Action(label, r -> onAmount.accept(r.amount()));
      }
   }

   private record Toggle(String key, String label, String tooltip) {
   }
}
