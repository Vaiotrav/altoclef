package adris.altoclef.ui.screen;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;

/** Small popup: a number field with quick presets and a row of action buttons. Enter runs the first action. */
public class QuantityPromptScreen extends Screen {
   private static final int[] PRESETS = new int[]{1, 4, 8, 16, 32, 64};
   private final String subtitle;
   private final ItemStack icon;
   private final List<Action> actions;
   private final int defaultValue;
   private EditBox amountBox;
   private String amountText;

   public QuantityPromptScreen(Component title, String subtitle, ItemStack icon, int defaultValue, List<Action> actions) {
      super(title);
      this.subtitle = subtitle;
      this.icon = icon == null ? ItemStack.EMPTY : icon;
      this.defaultValue = defaultValue;
      this.actions = actions;
   }

   @Override
   protected void init() {
      int cx = this.width / 2;
      int y = this.height / 2 - 30;
      this.amountBox = new EditBox(this.font, cx - 40, y, 80, 20, Component.literal("Amount"));
      this.amountBox.setMaxLength(6);
      this.amountBox.setValue(this.amountText != null ? this.amountText : Integer.toString(this.defaultValue));
      this.amountBox.setResponder(s -> this.amountText = s);
      this.addRenderableWidget(this.amountBox);
      this.setInitialFocus(this.amountBox);
      int presetW = 30;
      int px = cx - PRESETS.length * (presetW + 2) / 2;

      for (int preset : PRESETS) {
         this.addRenderableWidget(Button.builder(Component.literal(Integer.toString(preset)), b -> this.amountBox.setValue(Integer.toString(preset)))
            .bounds(px, y + 24, presetW, 20)
            .build());
         px += presetW + 2;
      }

      int actionW = 90;
      int ax = cx - this.actions.size() * (actionW + 4) / 2;

      for (Action action : this.actions) {
         this.addRenderableWidget(Button.builder(Component.literal(action.label()), b -> this.fire(action)).bounds(ax, y + 50, actionW, 20).build());
         ax += actionW + 4;
      }

      this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> this.onClose()).bounds(cx - 40, y + 76, 80, 20).build());
   }

   public int amount() {
      try {
         return Math.max(1, Integer.parseInt(this.amountBox.getValue().strip()));
      } catch (NumberFormatException e) {
         return Math.max(1, this.defaultValue);
      }
   }

   private void fire(Action action) {
      int amount = this.amount();
      this.onClose();
      action.onPress().accept(amount);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) && !this.actions.isEmpty()) {
         this.fire(this.actions.getFirst());
         return true;
      }

      return super.keyPressed(event);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int cx = this.width / 2;
      int top = this.height / 2 - 62;
      g.fill(cx - 160, top - 4, cx + 160, this.height / 2 + 70, 0xC0101010);
      g.outline(cx - 160, top - 4, 320, this.height / 2 + 74 - top, 0xFF808080);
      if (!this.icon.isEmpty()) {
         g.item(this.icon, cx - 8, top);
      }

      g.centeredText(this.font, this.title, cx, top + 18, 0xFFFFFFFF);
      if (this.subtitle != null && !this.subtitle.isEmpty()) {
         g.centeredText(this.font, this.subtitle, cx, top + 29, 0xFFA0A0A0);
      }

      super.extractRenderState(g);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   public record Action(String label, IntConsumer onPress) {
   }
}
