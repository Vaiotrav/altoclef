package adris.altoclef.mixins;

import adris.altoclef.world.WorldKey;
import com.mojang.realmsclient.dto.RealmsServer;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.realms.RealmsConnect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notes which Realm is being joined (id, world slot, name): a Realm's address changes on every join, so per-world data is
 * keyed by the Realm instead. Optional (require = 0): without it the Realm is keyed by its name.
 */
@Mixin(RealmsConnect.class)
public final class RealmsConnectMixin {
   @Inject(method = "connect", at = @At("HEAD"), require = 0)
   private void altoclef$noteRealm(RealmsServer server, ServerAddress address, CallbackInfo ci) {
      if (server != null) {
         WorldKey.noteRealm(server.id, server.activeSlot, server.name);
      }
   }
}
