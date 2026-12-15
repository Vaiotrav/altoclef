package adris.altoclef.ui;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.CommandHistory;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.eventbus.events.SendChatEvent;
import adris.altoclef.trackers.PlayerHitTracker;
import adris.altoclef.ui.screen.ScreenTabs;
import adris.altoclef.journal.JobJournal;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Client entrypoint for the quick-command features. Keybinds appear under Options > Controls > Key Binds > "AltoClef":
 * <ul>
 *   <li>Open command screen: H</li>
 *   <li>Point-to-command: J (Shift+J = go to the spot instead of get/hunt)</li>
 *   <li>Stop bot: ` (backtick / grave accent); same as {@code @stop}, also clears the queue</li>
 *   <li>Build nether portal: K; same as {@code @portal} (does nothing while a portal job runs; Stop stops it)</li>
 *   <li>Show key hints (Shoulder Surfing): unbound; see {@link KeyHintsHud}</li>
 * </ul>
 */
public class AltoClefClientInit implements ClientModInitializer {
   /** The Stop keybind, so screens can show its current key. */
   public static KeyMapping stopKey() {
      return stopKey;
   }

   /** quiet-ui: the key that opens the H screen, so toasts can say "Press H". */
   public static KeyMapping openScreenKey() {
      return openScreenKey;
   }

   public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("altoclef", "main"));
   private static KeyMapping openScreenKey;
   private static KeyMapping pointKey;
   private static KeyMapping stopKey;
   private static KeyMapping portalKey;

   @Override
   public void onInitializeClient() {
      openScreenKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.altoclef.command_screen", InputConstants.KEY_H, CATEGORY));
      pointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.altoclef.point_command", InputConstants.KEY_J, CATEGORY));
      stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.altoclef.stop", InputConstants.KEY_GRAVE, CATEGORY));
      portalKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.altoclef.build_portal", InputConstants.KEY_K, CATEGORY));
      PlayerHitTracker.init();
      KeyHintsHud.init();
      CommandQueue.getInstance().init();
      // world-key: tidy keys saved by older versions once, then recognise worlds by their depot.
      adris.altoclef.world.WorldRegistry.get().migrate();
      JobJournal.get().init();
      adris.altoclef.depot.Depot.get().init();
      adris.altoclef.world.WorldRecognizer.get().init();
      // "/altoclef <command>" runs an AltoClef command (the old clickable chat buttons used it; quiet-ui: its reply is a
      // toast). Plain "/altoclef" answers with a toast too, rather than Brigadier's "incomplete command" in chat.
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
         ClientCommands.literal("altoclef").executes(c -> {
            adris.altoclef.ui.notify.Notifier.needsYou("Type a command after /altoclef", "Example: /altoclef get dirt 10");
            return 1;
         }).then(ClientCommands.argument("command", StringArgumentType.greedyString()).executes(c -> {
            CommandDispatch.run(StringArgumentType.getString(c, "command"));
            return 1;
         }))
      ));
      EventBus.subscribe(ClientTickEvent.class, evt -> onTick());
      EventBus.subscribe(SendChatEvent.class, evt -> {
         if (AltoClef.getCommandExecutor() != null && AltoClef.getCommandExecutor().isClientCommand(evt.message)) {
            CommandHistory.record(evt.message);
         }
      });
   }

   private static void onTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || AltoClef.getInstance() == null || AltoClef.getCommandExecutor() == null) {
         return;
      }

      while (stopKey.consumeClick()) {
         CommandDispatch.stopBot();
      }

      while (portalKey.consumeClick()) {
         // portal-key: the same as typing @portal; pressing it again while the portal job runs does nothing.
         if (mc.gui.screen() == null && !adris.altoclef.commands.PortalCommand.isRunning(AltoClef.getInstance())) {
            CommandDispatch.run("portal");
         }
      }

      while (openScreenKey.consumeClick()) {
         if (mc.gui.screen() == null) {
            mc.gui.setScreen(ScreenTabs.openLast());
         }
      }

      while (pointKey.consumeClick()) {
         if (mc.gui.screen() == null) {
            PointCommand.trigger();
         }
      }

      adris.altoclef.project.ProjectPreview.tick();
   }
}
