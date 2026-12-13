package adris.altoclef.ui;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.Settings;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * Bottom-right key hints for Shoulder Surfing Reloaded. Self-contained: registers its own keybind, tick listener and
 * HUD element. Shoulder Surfing is a soft dependency, reached only through reflection, so AltoClef still loads without
 * it (the HUD then never draws).
 *
 * <p>Shows when the player enters Shoulder Surfing view, or presses one of the listed keys while in it; stays for
 * {@link #HOLD_MS}, then fades over {@link #FADE_MS}. Hidden while F1 hides the GUI, a screen is open, or F3 is showing.
 * Off switch: {@code "showKeyHints": false} in altoclef_settings.json.
 */
public final class KeyHintsHud {
   private static final String SS_MOD_ID = "shouldersurfing";
   /** Current API first; the second name is the older/alternate one, tried only if the first is missing. */
   private static final String[] SS_API_CLASSES = {
      "com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing",
      "com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing"
   };

   private static final long HOLD_MS = 6000L;
   private static final long FADE_MS = 1000L;

   private static final int EDGE = 4;
   private static final int PAD = 3;
   private static final int ROW_GAP = 2;
   private static final int CAP_PAD_X = 3;
   private static final int CAP_LABEL_GAP = 4;

   private static final int CAP_FILL = 0x2B2B2B;
   private static final int CAP_BORDER = 0xA0A0A0;
   private static final int CAP_TEXT = 0xFFFFFF;
   private static final int LABEL_TEXT = 0xAAAAAA;
   private static final int BACKDROP = 0x100010;
   private static final int BACKDROP_ALPHA = 0x60;
   private static final int BACKDROP_BORDER = 0x5000FF;
   private static final int BACKDROP_BORDER_ALPHA = 0x30;

   private record Hint(String keyName, String label) {
   }

   private static final Hint[] HINTS = {
      new Hint("key.togglePerspective", "Camera"),
      new Hint("key.shouldersurfing.swap_shoulder", "Swap shoulder"),
      new Hint("key.shouldersurfing.free_look", "Free look"),
      new Hint("key.shouldersurfing.toggle_z_offset_presets", "Zoom"),
      new Hint("key.shouldersurfing.toggle_camera_coupling", "Camera lock")
   };

   private static KeyMapping showKey;
   private static boolean ssInstalled;

   // Shoulder Surfing API, resolved lazily on the first tick.
   private static boolean apiResolved;
   private static Object ssInstance;
   private static Method isShoulderSurfingMethod;

   private static boolean wasInView;
   private static CameraType lastCameraType;
   private static final boolean[] wasDown = new boolean[HINTS.length];
   /** Util.getMillis() when the hints were last (re)shown; Long.MIN_VALUE = hidden. */
   private static long shownAt = Long.MIN_VALUE;

   private KeyHintsHud() {
   }

   public static void init() {
      ssInstalled = FabricLoader.getInstance().isModLoaded(SS_MOD_ID);
      showKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.altoclef.show_key_hints", InputConstants.UNKNOWN.getValue(), AltoClefClientInit.CATEGORY)
      );
      ClientTickEvents.END_CLIENT_TICK.register(mc -> poll(mc));
      HudElementRegistry.attachElementBefore(
         VanillaHudElements.SUBTITLES, Identifier.fromNamespaceAndPath("altoclef", "key_hints"), KeyHintsHud::extract
      );
   }

   private static void show() {
      shownAt = Util.getMillis();
   }

   private static boolean enabled() {
      if (!ssInstalled) {
         return false;
      }
      AltoClef alto = AltoClef.getInstance();
      Settings settings = alto == null ? null : alto.getModSettings();
      return settings == null || settings.shouldShowKeyHints();
   }

   private static void resolveApi() {
      apiResolved = true;
      for (String name : SS_API_CLASSES) {
         try {
            Class<?> api = Class.forName(name, true, KeyHintsHud.class.getClassLoader());
            Object instance = api.getMethod("getInstance").invoke(null);
            Method isSs = api.getMethod("isShoulderSurfing");
            isSs.invoke(instance);
            ssInstance = instance;
            isShoulderSurfingMethod = isSs;
            return;
         } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
         }
      }
      Debug.logWarning("Key hints: Shoulder Surfing API not reachable; showing hints on perspective changes instead.");
   }

   /** True while in Shoulder Surfing view; without the API, true while in any third-person view. */
   private static boolean inView(Minecraft mc) {
      if (isShoulderSurfingMethod != null) {
         try {
            return (Boolean) isShoulderSurfingMethod.invoke(ssInstance);
         } catch (ReflectiveOperationException | RuntimeException e) {
            isShoulderSurfingMethod = null;
            Debug.logWarning("Key hints: Shoulder Surfing API call failed; falling back to perspective changes.");
         }
      }
      return !mc.options.getCameraType().isFirstPerson();
   }

   /** Edge detection, run every client tick and every rendered frame so short taps are not missed. */
   private static void poll(Minecraft mc) {
      if (!ssInstalled) {
         return;
      }
      if (mc.player == null) {
         wasInView = false;
         lastCameraType = null;
         shownAt = Long.MIN_VALUE;
         return;
      }
      if (!apiResolved) {
         resolveApi();
      }

      while (showKey.consumeClick()) {
         show();
      }

      boolean apiMode = isShoulderSurfingMethod != null;
      boolean inView = inView(mc);
      CameraType cameraType = mc.options.getCameraType();
      if (apiMode) {
         if (inView && !wasInView) {
            show();
         } else if (!inView && wasInView) {
            shownAt = Long.MIN_VALUE; // left Shoulder Surfing view: hints are for it only
         }
      } else if (lastCameraType != null && cameraType != lastCameraType) {
         show();
      }
      wasInView = inView;
      lastCameraType = cameraType;

      boolean screenOpen = mc.gui.screen() != null;
      for (int i = 0; i < HINTS.length; i++) {
         KeyMapping key = KeyMapping.get(HINTS[i].keyName());
         boolean down = key != null && key.isDown();
         if (down && !wasDown[i] && inView && !screenOpen) {
            show();
         }
         wasDown[i] = down;
      }
   }

   private static float alpha() {
      if (shownAt == Long.MIN_VALUE) {
         return 0.0F;
      }
      long elapsed = Util.getMillis() - shownAt;
      if (elapsed < HOLD_MS) {
         return 1.0F;
      }
      if (elapsed >= HOLD_MS + FADE_MS) {
         shownAt = Long.MIN_VALUE;
         return 0.0F;
      }
      return 1.0F - (float) (elapsed - HOLD_MS) / FADE_MS;
   }

   private static int argb(int rgb, int alpha) {
      return (Math.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
   }

   private static void extract(GuiGraphicsExtractor g) {
      Minecraft mc = Minecraft.getInstance();
      if (!enabled() || mc.player == null) {
         return;
      }
      poll(mc);
      if (mc.gui.hud.isHidden() || mc.gui.screen() != null || mc.getDebugOverlay().showDebugScreen()) {
         return;
      }
      float a = alpha();
      // Text with alpha <= 3 is drawn fully opaque by vanilla font rendering, so stop slightly early.
      if (a * 255.0F < 8.0F) {
         return;
      }

      Font font = mc.font;
      List<String[]> rows = new ArrayList<>();
      int capTextW = 0;
      int labelW = 0;
      for (Hint hint : HINTS) {
         KeyMapping key = KeyMapping.get(hint.keyName());
         if (key == null || key.isUnbound()) {
            continue;
         }
         String keyText = key.getTranslatedKeyMessage().getString();
         rows.add(new String[]{keyText, hint.label()});
         capTextW = Math.max(capTextW, font.width(keyText));
         labelW = Math.max(labelW, font.width(hint.label()));
      }
      if (rows.isEmpty()) {
         return;
      }

      int capW = capTextW + CAP_PAD_X * 2;
      int capH = font.lineHeight + 3;
      int contentW = capW + CAP_LABEL_GAP + labelW;
      int contentH = rows.size() * capH + (rows.size() - 1) * ROW_GAP;
      int boxW = contentW + PAD * 2;
      int boxH = contentH + PAD * 2;

      int screenW = g.guiWidth();
      int screenH = g.guiHeight();
      int boxRight = screenW - EDGE;
      int boxLeft = boxRight - boxW;
      // Stay clear of the hotbar (182 wide, centred), the offhand slot / attack indicator just right of it
      // (up to ~29 px further, 23 tall) and the status bars above the hotbar.
      int center = screenW / 2;
      int boxBottom;
      if (boxLeft >= center + 91 + 31) {
         boxBottom = screenH - EDGE;
      } else if (boxLeft >= center + 91 + 2) {
         boxBottom = screenH - 24 - EDGE;
      } else {
         boxBottom = screenH - 62 - EDGE;
      }
      int boxTop = boxBottom - boxH;

      int alpha = Math.round(a * 255.0F);
      g.fill(boxLeft, boxTop, boxRight, boxBottom, argb(BACKDROP, BACKDROP_ALPHA * alpha / 255));
      g.outline(boxLeft, boxTop, boxW, boxH, argb(BACKDROP_BORDER, BACKDROP_BORDER_ALPHA * alpha / 255));

      int y = boxTop + PAD;
      int capX = boxLeft + PAD;
      int labelX = capX + capW + CAP_LABEL_GAP;
      for (String[] row : rows) {
         g.fill(capX, y, capX + capW, y + capH, argb(CAP_FILL, alpha));
         g.outline(capX, y, capW, capH, argb(CAP_BORDER, alpha));
         int textY = y + 2;
         int keyTextX = capX + (capW - font.width(row[0]) + 1) / 2;
         g.text(font, row[0], keyTextX, textY, argb(CAP_TEXT, alpha), true);
         g.text(font, row[1], labelX, textY, argb(LABEL_TEXT, alpha), true);
         y += capH + ROW_GAP;
      }
   }
}
