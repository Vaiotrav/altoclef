package adris.altoclef.util.helpers;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

/**
 * Shared rules for "which mobs may the bot attack on purpose" and entity type name parsing.
 * Used by @hunt, the command screen and point-to-command. Kept free of UI code so other
 * features (e.g. a future farm builder) can reuse it.
 */
public final class HuntTargets {
   /** Pseudo mob type for "any hostile mob": {@code @hunt hostile}. */
   public static final String HOSTILE = "hostile";

   private HuntTargets() {
   }

   /**
    * Hostile types that "hostile" mode leaves alone unless asked for by name: neutral mobs that turn a whole group
    * against the player (endermen, zombified piglins, piglins) and bosses / the warden.
    */
   public static boolean isSkippedInHostileMode(EntityType<?> type) {
      return type == EntityTypes.ENDERMAN
         || type == EntityTypes.ZOMBIFIED_PIGLIN
         || type == EntityTypes.PIGLIN
         || type == EntityTypes.WARDEN
         || type == EntityTypes.WITHER
         || type == EntityTypes.ENDER_DRAGON;
   }

   /** Matcher for "hostile" mode: any {@link Enemy} that is not protected and not {@link #isSkippedInHostileMode skipped}. */
   public static boolean isHuntableHostile(Entity entity) {
      return entity instanceof Enemy && !isSkippedInHostileMode(entity.getType()) && !isProtected(entity);
   }

   public static boolean isHostileKeyword(String raw) {
      if (raw == null) {
         return false;
      }

      String s = raw.strip().toLowerCase(Locale.ROOT);
      return s.equals(HOSTILE) || s.equals("hostiles") || s.equals("monster") || s.equals("monsters");
   }

   /** Entity types that can never be hunted, whatever the instance. */
   public static boolean isProtectedType(EntityType<?> type) {
      return type == EntityTypes.PLAYER
         || type == EntityTypes.VILLAGER
         || type == EntityTypes.WANDERING_TRADER
         || type == EntityTypes.IRON_GOLEM
         || type == EntityTypes.SNOW_GOLEM
         || type == EntityTypes.COPPER_GOLEM;
   }

   /** True if this specific entity must never be targeted: players, villagers, golems, tamed/owned pets, name-tagged mobs. */
   public static boolean isProtected(Entity entity) {
      if (entity == null) {
         return true;
      }

      if (entity instanceof Player || entity instanceof AbstractVillager) {
         return true;
      }

      if (entity instanceof IronGolem || entity instanceof SnowGolem || entity instanceof CopperGolem) {
         return true;
      }

      if (entity instanceof OwnableEntity ownable && ownable.getOwnerReference() != null) {
         return true;
      }

      // Name-tagged mobs are almost always someone's pet or a farm fixture.
      return entity.hasCustomName() || isProtectedType(entity.getType());
   }

   /** Accepts "zombie", "minecraft:zombie", "Zombie", "zombies". Empty if unknown, not a mob, or protected. */
   public static Optional<EntityType<?>> parseHuntableType(String raw) {
      Optional<EntityType<?>> type = parseType(raw);
      if (type.isEmpty() && raw.toLowerCase(Locale.ROOT).endsWith("s")) {
         type = parseType(raw.substring(0, raw.length() - 1));
      }

      return type.filter(HuntTargets::isHuntableType);
   }

   public static Optional<EntityType<?>> parseType(String raw) {
      if (raw == null || raw.isBlank()) {
         return Optional.empty();
      }

      String s = raw.strip().toLowerCase(Locale.ROOT);
      Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
      if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
         return Optional.empty();
      }

      return Optional.of(BuiltInRegistries.ENTITY_TYPE.getValue(id));
   }

   /** Living mob types (not items, projectiles, boats...) that are not protected. */
   public static boolean isHuntableType(EntityType<?> type) {
      return type.getCategory() != MobCategory.MISC && !isProtectedType(type);
   }

   public static String typeName(EntityType<?> type) {
      Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
      return "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
   }

   /** All huntable type names, sorted. Used for tab completion and the command screen. */
   public static List<EntityType<?>> huntableTypes() {
      return BuiltInRegistries.ENTITY_TYPE.stream()
         .filter(HuntTargets::isHuntableType)
         .sorted(Comparator.comparing(HuntTargets::typeName))
         .<EntityType<?>>map(t -> t)
         .toList();
   }
}
