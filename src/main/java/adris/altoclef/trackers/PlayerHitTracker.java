package adris.altoclef.trackers;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Remembers which entities the local player attacked recently, so a task can tell "the player killed this" apart
 * from "it died to lava / another mob / despawned".
 *
 * <p>Two sources, either is enough:</p>
 * <ul>
 *   <li>Fabric's {@link AttackEntityCallback}, which fires client-side from {@code MultiPlayerGameMode.attack}: covers
 *       AltoClef's own swings, the player's manual hits and Meteor KillAura (it attacks through the same method).</li>
 *   <li>{@link LivingEntity#getLastDamageSource()}, which the client sets from the server's damage event and whose
 *       causing entity is the player for melee, arrows, sweeps and thorns. {@link #wasDamagedByPlayer} checks it.</li>
 * </ul>
 *
 * <p>No mixin. Reusable by any task that needs kill credit (hunting, a mob-farm builder, ...).</p>
 */
public final class PlayerHitTracker {
   /** How long (ms) a hit keeps an entity "engaged". Mobs on fire from Fire Aspect can take a while to die. */
   public static final long MEMORY_MS = 30_000L;
   private static final Map<Integer, Long> LAST_HIT = new HashMap<>();
   private static boolean registered;

   private PlayerHitTracker() {
   }

   public static synchronized void init() {
      if (registered) {
         return;
      }

      registered = true;
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
         Minecraft mc = Minecraft.getInstance();
         if (level.isClientSide() && player == mc.player && entity != null) {
            noteHit(entity);
         }

         return InteractionResult.PASS;
      });
   }

   public static synchronized void noteHit(Entity entity) {
      long now = System.currentTimeMillis();
      LAST_HIT.put(entity.getId(), now);
      if (LAST_HIT.size() > 256) {
         LAST_HIT.values().removeIf(t -> now - t > MEMORY_MS || now < t);
      }
   }

   /** True if the local player attacked this entity within {@link #MEMORY_MS}, or the client saw it take damage from the player. */
   public static synchronized boolean wasDamagedByPlayer(Entity entity) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null || entity == null) {
         return false;
      }

      Long t = LAST_HIT.get(entity.getId());
      long now = System.currentTimeMillis();
      if (t != null && now - t <= MEMORY_MS && now >= t) {
         return true;
      }

      if (entity instanceof LivingEntity living) {
         DamageSource source = living.getLastDamageSource();
         return source != null && (source.getEntity() == mc.player || source.getDirectEntity() == mc.player);
      }

      return false;
   }

   /** Milliseconds since the player last attacked this entity, or {@link Long#MAX_VALUE} if never (or forgotten). */
   public static synchronized long msSinceHit(Entity entity) {
      Long t = entity == null ? null : LAST_HIT.get(entity.getId());
      return t == null ? Long.MAX_VALUE : Math.max(0L, System.currentTimeMillis() - t);
   }

   public static synchronized void clear() {
      LAST_HIT.clear();
   }
}
