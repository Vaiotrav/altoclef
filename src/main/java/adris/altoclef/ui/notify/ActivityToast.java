package adris.altoclef.ui.notify;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;

/**
 * AltoClef's compact toast: one title line in the level colour (with an optional dim hint on the right) and one short
 * detail line, on a flat dark card with a level-coloured bar on the left. It slides in like every vanilla toast, fades
 * with the slide, and hides by itself after its level's display time (times Minecraft's notification-time setting).
 *
 * <p>One toast per kind ({@link ToastSpec#kind()}): a new message of a kind that is still on screen updates the text
 * and restarts the timer instead of stacking a second toast. Sizes and colours come from {@link ToastLayout}, which
 * the docs/quiet-ui mock draws from as well. Only {@link Notifier} creates these, on the client thread.</p>
 */
public final class ActivityToast implements Toast {
   private final String token;
   private ToastSpec spec;
   private long displayMillis;
   private boolean changed = true;
   private long lastChanged;
   private boolean hide;
   private Toast.Visibility wanted = Toast.Visibility.SHOW;
   /** How much of the toast has slid in (0..1), captured in {@link #xPos} right before each draw: used to fade. */
   private float portion;
   private ToastSpec drawnSpec;
   private ToastLayout.Fitted drawn;

   /** {@code serial} makes the token unique, so the notifier can tell whether this very toast is still showing. */
   ActivityToast(ToastSpec spec, long serial) {
      this.token = "altoclef:" + spec.kind() + ":" + serial;
      this.spec = spec;
      this.displayMillis = spec.level().toastMillis;
   }

   /** Show new text in this toast and restart its timer. */
   void replace(ToastSpec spec) {
      this.spec = spec;
      this.displayMillis = spec.level().toastMillis;
      this.changed = true;
   }

   /** Slide out now (pushed out by a newer toast, or cleared). It does not come back. */
   void hide() {
      this.hide = true;
      this.wanted = Toast.Visibility.HIDE;
   }

   boolean isHiding() {
      return this.hide;
   }

   ToastSpec spec() {
      return this.spec;
   }

   @Override
   public Toast.Visibility getWantedVisibility() {
      return this.wanted;
   }

   @Override
   public void update(ToastManager manager, long fullyVisibleFor) {
      if (this.changed) {
         this.lastChanged = fullyVisibleFor;
         this.changed = false;
      }

      double shown = this.displayMillis * manager.getNotificationDisplayTimeMultiplier();
      this.wanted = !this.hide && fullyVisibleFor - this.lastChanged < shown ? Toast.Visibility.SHOW : Toast.Visibility.HIDE;
   }

   @Override
   public Object getToken() {
      return this.token;
   }

   @Override
   public int width() {
      return ToastLayout.WIDTH;
   }

   @Override
   public int height() {
      return ToastLayout.HEIGHT;
   }

   @Override
   public float xPos(int screenWidth, float visiblePortion) {
      this.portion = visiblePortion;
      return ToastLayout.x(screenWidth, visiblePortion);
   }

   @Override
   public float yPos(int slot) {
      return ToastLayout.y(slot);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, Font font, long fullyVisibleFor) {
      ToastSpec s = this.spec;
      if (s != this.drawnSpec) {
         // Fit the text to the card once per change, not every frame.
         this.drawn = ToastLayout.fit(s, font::width);
         this.drawnSpec = s;
      }

      ToastLayout.Fitted t = this.drawn;
      float a = Math.max(ToastLayout.MIN_ALPHA, Math.min(1F, this.portion));
      int w = ToastLayout.WIDTH;
      int h = ToastLayout.HEIGHT;
      g.fill(0, 0, w, h, ToastLayout.fade(ToastLayout.BACKGROUND, a));
      g.outline(0, 0, w, h, ToastLayout.fade(ToastLayout.BORDER, a));
      g.fill(ToastLayout.ACCENT_X, 1, ToastLayout.ACCENT_X + ToastLayout.ACCENT_W, h - 1, ToastLayout.fade(s.level().accent, a));
      g.text(font, t.title(), ToastLayout.TEXT_X, t.titleY(), ToastLayout.fade(s.level().text, a), false);
      if (t.hint() != null) {
         g.text(font, t.hint(), t.hintX(), t.titleY(), ToastLayout.fade(ToastLayout.HINT_COLOR, a), false);
      }

      if (!t.detail().isEmpty()) {
         g.text(font, t.detail(), ToastLayout.TEXT_X, ToastLayout.DETAIL_Y, ToastLayout.fade(ToastLayout.DETAIL_COLOR, a), false);
      }
   }
}
