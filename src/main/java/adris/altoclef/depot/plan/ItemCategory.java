package adris.altoclef.depot.plan;

import java.util.Locale;
import java.util.Set;

/**
 * Depot sort groups. Pure logic (item ids as strings, no Minecraft classes) so it can be unit tested.
 *
 * <p>{@link #of(String, boolean, boolean, boolean)} decides by id first (explicit lists and name patterns), then by
 * what the game says about the item (placeable block, edible, tool/weapon/armor), then falls back to MISC.</p>
 */
public enum ItemCategory {
   ORES("Ores & ingots", "Ores &", "ingots"),
   BUILDING("Building blocks", "Building", "blocks"),
   WOOD("Wood", "Wood", ""),
   FOOD("Food", "Food", ""),
   GEAR("Tools & armor", "Tools &", "armor"),
   MOB_DROPS("Mob drops", "Mob", "drops"),
   REDSTONE("Redstone", "Redstone", ""),
   MISC("Misc", "Misc", "");

   public final String label;
   /** Two short lines for a sign label. */
   public final String line1;
   public final String line2;

   ItemCategory(String label, String line1, String line2) {
      this.label = label;
      this.line1 = line1;
      this.line2 = line2;
   }

   public static ItemCategory parse(String s) {
      if (s == null || s.isBlank()) {
         return null;
      }

      String k = s.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace("&", "").replace("__", "_");
      for (ItemCategory c : values()) {
         if (c.name().equals(k) || c.label.toUpperCase(Locale.ROOT).replace(" & ", "_").replace(' ', '_').equals(k)) {
            return c;
         }
      }

      return switch (k) {
         case "ORES_INGOTS", "ORE", "INGOTS" -> ORES;
         case "BLOCKS", "BUILDING_BLOCKS" -> BUILDING;
         case "TOOLS", "ARMOR", "TOOLS_ARMOR" -> GEAR;
         case "DROPS", "MOB" -> MOB_DROPS;
         default -> null;
      };
   }

   private static final String[] WOOD_TYPES = {
      "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "crimson", "warped", "bamboo"
   };
   private static final Set<String> REDSTONE_IDS = Set.of(
      "redstone", "redstone_block", "redstone_torch", "repeater", "comparator", "piston", "sticky_piston", "observer", "hopper",
      "dropper", "dispenser", "lever", "tripwire_hook", "daylight_detector", "target", "rail", "powered_rail", "detector_rail",
      "activator_rail", "minecart", "chest_minecart", "furnace_minecart", "hopper_minecart", "tnt_minecart", "redstone_lamp",
      "note_block", "tnt", "slime_block", "honey_block", "crafter", "sculk_sensor", "calibrated_sculk_sensor", "trapped_chest",
      "lightning_rod", "jukebox"
   );
   private static final Set<String> ORE_IDS = Set.of(
      "diamond", "emerald", "coal", "charcoal", "lapis_lazuli", "quartz", "netherite_scrap", "ancient_debris", "amethyst_shard",
      "iron_block", "gold_block", "diamond_block", "emerald_block", "lapis_block", "netherite_block", "coal_block", "copper_block",
      "resin_clump"
   );
   private static final Set<String> FOOD_IDS = Set.of(
      "wheat", "wheat_seeds", "beetroot_seeds", "melon_seeds", "pumpkin_seeds", "torchflower_seeds", "pitcher_pod", "sugar_cane",
      "sugar", "cocoa_beans", "egg", "blue_egg", "brown_egg", "milk_bucket", "cake", "pumpkin", "carved_pumpkin", "melon",
      "hay_block", "sweet_berries", "glow_berries", "brown_mushroom", "red_mushroom", "kelp", "dried_kelp_block", "bowl"
   );
   private static final Set<String> MOB_DROP_IDS = Set.of(
      "rotten_flesh", "bone", "bone_meal", "bone_block", "string", "spider_eye", "fermented_spider_eye", "gunpowder", "ender_pearl",
      "ender_eye", "blaze_rod", "blaze_powder", "slime_ball", "leather", "rabbit_hide", "rabbit_foot", "feather", "ink_sac",
      "glow_ink_sac", "phantom_membrane", "ghast_tear", "magma_cream", "prismarine_shard", "prismarine_crystals", "scute",
      "turtle_scute", "armadillo_scute", "shulker_shell", "nautilus_shell", "breeze_rod", "wind_charge", "heart_of_the_sea",
      "dragon_breath", "nether_star", "honeycomb", "goat_horn", "echo_shard", "dried_ghast"
   );
   private static final Set<String> GEAR_IDS = Set.of(
      "shield", "bow", "crossbow", "arrow", "spectral_arrow", "tipped_arrow", "trident", "mace", "fishing_rod", "shears",
      "flint_and_steel", "elytra", "wolf_armor", "turtle_helmet", "carrot_on_a_stick", "warped_fungus_on_a_stick", "brush",
      "spyglass", "compass", "recovery_compass", "clock", "bucket", "water_bucket", "lava_bucket", "powder_snow_bucket",
      "totem_of_undying", "saddle", "lead", "name_tag", "firework_rocket"
   );
   private static final String[] GEAR_SUFFIXES = {
      "_sword", "_pickaxe", "_axe", "_shovel", "_hoe", "_helmet", "_chestplate", "_leggings", "_boots", "_horse_armor", "_spear",
      "_harness"
   };
   /** Placeable, but tools of the trade rather than building material. */
   private static final Set<String> UTILITY_BLOCKS = Set.of(
      "torch", "soul_torch", "copper_torch", "lantern", "soul_lantern", "copper_lantern", "crafting_table", "furnace",
      "blast_furnace", "smoker", "chest", "barrel", "ender_chest", "anvil", "chipped_anvil", "damaged_anvil", "enchanting_table",
      "beacon", "conduit", "brewing_stand", "cauldron", "composter", "lectern", "loom", "stonecutter", "grindstone",
      "cartography_table", "fletching_table", "smithing_table", "campfire", "soul_campfire", "flower_pot", "bell", "respawn_anchor",
      "lodestone", "end_portal_frame", "spawner", "trial_spawner", "vault", "decorated_pot", "copper_chest"
   );
   private static final Set<String> BUILDING_ITEMS = Set.of("brick", "nether_brick", "clay_ball", "resin_brick");

   /**
    * @param id      item id without namespace, e.g. {@code iron_ingot}
    * @param isBlock the item places a block
    * @param isFood  the item can be eaten
    * @param isGear  the item is a tool, weapon or wearable
    */
   public static ItemCategory of(String id, boolean isBlock, boolean isFood, boolean isGear) {
      String s = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
      if (s.endsWith("_ore") || s.startsWith("raw_") || s.endsWith("_ingot") || s.endsWith("_nugget") || ORE_IDS.contains(s)) {
         return ORES;
      }

      if (MOB_DROP_IDS.contains(s) || s.endsWith("_skull") || s.endsWith("_head") && !s.equals("piston_head")) {
         return MOB_DROPS;
      }

      if (REDSTONE_IDS.contains(s) || s.endsWith("_button") || s.endsWith("_pressure_plate") || s.endsWith("copper_bulb")
         || s.endsWith("_lightning_rod")) {
         return REDSTONE;
      }

      if (GEAR_IDS.contains(s)) {
         return GEAR;
      }

      for (String suffix : GEAR_SUFFIXES) {
         if (s.endsWith(suffix)) {
            return GEAR;
         }
      }

      if (isFood || FOOD_IDS.contains(s)) {
         return FOOD;
      }

      if (isWood(s)) {
         return WOOD;
      }

      if (s.endsWith("_bed") || s.endsWith("shulker_box") || s.endsWith("_banner") || UTILITY_BLOCKS.contains(s)) {
         return MISC;
      }

      if (isGear) {
         return GEAR;
      }

      if (isBlock || BUILDING_ITEMS.contains(s)) {
         return BUILDING;
      }

      return MISC;
   }

   private static boolean isWood(String s) {
      if (s.endsWith("_log") || s.endsWith("_wood") || s.endsWith("_planks") || s.endsWith("_stem") || s.endsWith("_hyphae")
         || s.startsWith("stripped_") || s.endsWith("_sapling") || s.endsWith("_leaves") || s.endsWith("_boat") || s.endsWith("_raft")
         || s.equals("stick") || s.equals("ladder") || s.equals("bamboo") || s.equals("bamboo_block") || s.equals("bamboo_mosaic")
         || s.startsWith("bamboo_mosaic") || s.equals("mangrove_roots") || s.equals("muddy_mangrove_roots") || s.endsWith("_propagule")
         || s.equals("azalea") || s.equals("flowering_azalea")) {
         return true;
      }

      for (String w : WOOD_TYPES) {
         if (s.startsWith(w + "_")) {
            String rest = s.substring(w.length() + 1);
            if (rest.equals("stairs") || rest.equals("slab") || rest.equals("fence") || rest.equals("fence_gate") || rest.equals("door")
               || rest.equals("trapdoor") || rest.equals("sign") || rest.equals("hanging_sign") || rest.equals("shelf")) {
               return true;
            }
         }
      }

      return false;
   }
}
