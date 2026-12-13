package adris.altoclef.mixins;

import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.SendChatEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// priority < 1000 so this HEAD hook runs before Meteor Client's (default priority) sendChat hook:
// otherwise Meteor's BetterChat (coords-protection, fancy text, prefix/suffix) can cancel or rewrite
// "@" commands before AltoClef sees them. Only "@"-prefixed lines are cancelled; others pass through.
@Mixin(value = ClientPacketListener.class, priority = 900)
public final class ChatInputMixin {
   @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
   private void sendChatMessage(String content, CallbackInfo ci) {
      SendChatEvent event = new SendChatEvent(content);
      EventBus.publish(event);
      if (event.isCancelled()) {
         ci.cancel();
      }
   }
}
