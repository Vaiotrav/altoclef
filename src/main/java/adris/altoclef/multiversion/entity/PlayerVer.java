package adris.altoclef.multiversion.entity;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class PlayerVer {
   public static void sendChatMessage(LocalPlayer player, String content) {
      player.connection.sendChat(content); // chat-ok: what the player says to the server (butler replies, deathCommand), not a message to the player
   }

   public static void sendChatCommand(LocalPlayer player, String content) {
      player.connection.sendCommand(content); // chat-ok: a command sent to the server (butler /msg replies, deathCommand)
   }

   private static ItemStack getCursorStack(Player player) {
      return player.containerMenu.getCarried();
   }

   private static Container getInventory(Player player) {
      return player.getInventory();
   }

   public static boolean inPowderedSnow(Player player) {
      return player.isInPowderSnow;
   }
}
