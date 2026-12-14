package adris.altoclef.chains;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.mixins.DeathScreenAccessor;
import adris.altoclef.multiversion.ConnectScreenVer;
import adris.altoclef.multiversion.entity.PlayerVer;
import adris.altoclef.tasksystem.TaskChain;
import adris.altoclef.tasksystem.TaskRunner;
import adris.altoclef.util.time.TimerGame;
import adris.altoclef.util.time.TimerReal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public class DeathMenuChain extends TaskChain {
   private final TimerReal deathRetryTimer = new TimerReal(8.0);
   private final TimerGame reconnectTimer = new TimerGame(1.0);
   private final TimerGame waitOnDeathScreenBeforeRespawnTimer = new TimerGame(2.0);
   private ServerData prevServerEntry = null;
   private boolean reconnecting = false;
   private int deathCount = 0;
   private Class<? extends Screen> prevScreen = null;

   public DeathMenuChain(TaskRunner runner) {
      super(runner);
   }

   private boolean shouldAutoRespawn() {
      return AltoClef.getInstance().getModSettings().isAutoRespawn();
   }

   private boolean shouldAutoReconnect() {
      return AltoClef.getInstance().getModSettings().isAutoReconnect();
   }

   @Override
   protected void onStop() {
   }

   @Override
   public void onInterrupt(TaskChain other) {
   }

   @Override
   protected void onTick() {
   }

   @Override
   public float getPriority() {
      Screen screen = Minecraft.getInstance().gui.screen();
      if (this.prevScreen == DeathScreen.class) {
         if (this.deathRetryTimer.elapsed()) {
            Debug.logMessage("(RESPAWN RETRY WEIRD FIX...)");
            this.deathRetryTimer.reset();
            this.prevScreen = null;
         }
      } else {
         this.deathRetryTimer.reset();
      }

      if (AltoClef.inGame()) {
         this.prevServerEntry = Minecraft.getInstance().getCurrentServer();
      }

      if (screen instanceof DeathScreen) {
         AltoClef mod = AltoClef.getInstance();
         if (this.waitOnDeathScreenBeforeRespawnTimer.elapsed()) {
            this.waitOnDeathScreenBeforeRespawnTimer.reset();
            if (this.shouldAutoRespawn()) {
               this.deathCount++;
               Debug.logMessage("RESPAWNING... (this is death #" + this.deathCount + ")");
               assert Minecraft.getInstance().player != null;
               Component screenMessage = ((DeathScreenAccessor)screen).getMessage();
               String deathMessage = screenMessage != null ? screenMessage.getString() : "Unknown";
               Minecraft.getInstance().player.respawn();
               Minecraft.getInstance().setScreenAndShow(null);

               for (String i : mod.getModSettings().getDeathCommand().split(" & ")) {
                  String command = i.replace("{deathmessage}", deathMessage);
                  String prefix = mod.getModSettings().getCommandPrefix();

                  while (Minecraft.getInstance().player.isAlive()) {
                  }

                  if (!command.isEmpty()) {
                     if (command.startsWith(prefix)) {
                        AltoClef.getCommandExecutor().execute(command, () -> {}, Throwable::printStackTrace);
                     } else if (command.startsWith("/")) {
                        PlayerVer.sendChatCommand(Minecraft.getInstance().player, command.substring(1)); // chat-ok: the deathCommand setting
                     } else {
                        PlayerVer.sendChatMessage(Minecraft.getInstance().player, command); // chat-ok: the deathCommand setting
                     }
                  }
               }
            } else {
               mod.cancelUserTask();
            }
         }
      } else {
         if (AltoClef.inGame()) {
            this.waitOnDeathScreenBeforeRespawnTimer.reset();
         }

         if (screen instanceof DisconnectedScreen) {
            if (this.shouldAutoReconnect()) {
               Debug.logMessage("RECONNECTING: Going to Multiplayer Screen");
               this.reconnecting = true;
               Minecraft.getInstance().setScreenAndShow(new JoinMultiplayerScreen(new TitleScreen()));
            } else {
               AltoClef.getInstance().cancelUserTask();
            }
         } else if (screen instanceof JoinMultiplayerScreen && this.reconnecting && this.reconnectTimer.elapsed()) {
            this.reconnectTimer.reset();
            Debug.logMessage("RECONNECTING: Going ");
            this.reconnecting = false;
            if (this.prevServerEntry == null) {
               Debug.logWarning("Failed to re-connect to server, no server entry cached.");
            } else {
               Minecraft client = Minecraft.getInstance();
               ConnectScreenVer.connect(screen, client, ServerAddress.parseString(this.prevServerEntry.ip), this.prevServerEntry, false);
            }
         }
      }

      if (screen != null) {
         this.prevScreen = (Class<? extends Screen>)screen.getClass();
      }

      return Float.NEGATIVE_INFINITY;
   }

   @Override
   public boolean isActive() {
      return true;
   }

   @Override
   public String getName() {
      return "Death Menu Respawn Handling";
   }
}
