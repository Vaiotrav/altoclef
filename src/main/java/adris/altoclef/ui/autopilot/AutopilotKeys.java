package adris.altoclef.ui.autopilot;

import adris.altoclef.catalog.GetIt;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.ui.AltoClefClientInit;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The Autopilot key (default U, rebindable under Options > Controls > Key Binds > AltoClef) and, while a Get it box is
 * waiting outside the screen, a reminder above the hotbar.
 */
public final class AutopilotKeys {
   private static KeyMapping openKey;
   private static long lastHintAt;

   private AutopilotKeys() {
   }

   /** From the client entrypoint (through {@code AutopilotHooks}). */
   public static void init() {
      openKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.altoclef.autopilot", InputConstants.KEY_U, AltoClefClientInit.CATEGORY)
      );
      EventBus.subscribe(ClientTickEvent.class, evt -> tick());
   }

   public static KeyMapping openKey() {
      return openKey;
   }

   /** AltoClef's own command screen key (H), found by its name so AltoClef's class needs no change. */
   static KeyMapping commandScreenKey() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.options == null) {
         return null;
      }

      for (KeyMapping k : mc.options.keyMappings) {
         if ("key.altoclef.command_screen".equals(k.getName())) {
            return k;
         }
      }

      return null;
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (openKey == null) {
         return;
      }

      while (openKey.consumeClick()) {
         if (mc.player != null && mc.gui.screen() == null) {
            mc.gui.setScreen(new AutopilotScreen());
         }
      }

      GetIt getIt = GetIt.get();
      long now = System.currentTimeMillis();
      if (mc.player != null && mc.gui.screen() == null && getIt.stage() == GetIt.Stage.READY && getIt.entry() != null && now - lastHintAt > 4_000L) {
         lastHintAt = now;
         mc.player.sendOverlayMessage(Component.literal("The yellow outline shows where " + getIt.entry().name + " goes. Press "
            + ScreenModel.keyName(openKey, "U") + " to build it there, move it or cancel."));
      }
   }
}
