package adris.altoclef.autopilot.core;

import java.util.List;
import java.util.Map;

/** Tool and armor tiers by item id (no Minecraft classes). Higher is better. */
public final class Tiers {
   public static final int NONE = 0;
   public static final int WOOD = 1;
   public static final int STONE = 2;
   public static final int IRON = 3;
   public static final int DIAMOND = 4;
   public static final int NETHERITE = 5;
   public static final List<String> TOOL_KINDS = List.of("pickaxe", "axe", "shovel", "hoe", "sword");
   public static final List<String> ARMOR_SLOTS = List.of("head", "chest", "legs", "feet");
   public static final List<String> TIER_NAMES = List.of("none", "wooden", "stone", "iron", "diamond", "netherite");

   private Tiers() {
   }

   /** Tool kind of an item id ("pickaxe", "sword", ...) or null. */
   public static String toolKind(String id) {
      String b = ItemNames.bare(id);
      for (String kind : TOOL_KINDS) {
         if (b.endsWith("_" + kind) && !(kind.equals("axe") && b.endsWith("_pickaxe"))) {
            return kind;
         }
      }

      return null;
   }

   /** Mining/fighting tier of a tool id. Gold counts as wood, copper as stone. */
   public static int toolTier(String id) {
      String b = ItemNames.bare(id);
      if (toolKind(b) == null) {
         return NONE;
      }

      if (b.startsWith("wooden_") || b.startsWith("golden_")) {
         return WOOD;
      }

      if (b.startsWith("stone_") || b.startsWith("copper_")) {
         return STONE;
      }

      if (b.startsWith("iron_")) {
         return IRON;
      }

      if (b.startsWith("diamond_")) {
         return DIAMOND;
      }

      return b.startsWith("netherite_") ? NETHERITE : NONE;
   }

   /** Armor slot of an item id ("head", "chest", "legs", "feet") or null. */
   public static String armorSlot(String id) {
      String b = ItemNames.bare(id);
      if (b.endsWith("_helmet") || b.equals("turtle_helmet")) {
         return "head";
      }

      if (b.endsWith("_chestplate")) {
         return "chest";
      }

      if (b.endsWith("_leggings")) {
         return "legs";
      }

      return b.endsWith("_boots") ? "feet" : null;
   }

   /** Protection tier of an armor piece: leather 1, chain/copper/gold 2, iron/turtle 3, diamond 4, netherite 5. */
   public static int armorTier(String id) {
      String b = ItemNames.bare(id);
      if (armorSlot(b) == null) {
         return NONE;
      }

      if (b.startsWith("leather_")) {
         return WOOD;
      }

      if (b.startsWith("chainmail_") || b.startsWith("copper_") || b.startsWith("golden_")) {
         return STONE;
      }

      if (b.startsWith("iron_") || b.equals("turtle_helmet")) {
         return IRON;
      }

      if (b.startsWith("diamond_")) {
         return DIAMOND;
      }

      return b.startsWith("netherite_") ? NETHERITE : NONE;
   }

   /** Tier by name: "iron" -> 3. Unknown -> NONE. */
   public static int tierByName(String name) {
      String n = name == null ? "" : name.strip().toLowerCase(java.util.Locale.ROOT);
      return switch (n) {
         case "wood", "wooden", "leather", "gold", "golden" -> WOOD;
         case "stone", "chain", "chainmail", "copper" -> STONE;
         case "iron" -> IRON;
         case "diamond" -> DIAMOND;
         case "netherite" -> NETHERITE;
         default -> NONE;
      };
   }

   /** Best tier of a tool kind among the counted items (count > 0). */
   public static int bestToolTier(Map<String, Integer> inventory, String kind) {
      int best = NONE;
      if (inventory == null) {
         return best;
      }

      for (Map.Entry<String, Integer> e : inventory.entrySet()) {
         if (e.getValue() != null && e.getValue() > 0 && kind.equals(toolKind(e.getKey()))) {
            best = Math.max(best, toolTier(e.getKey()));
         }
      }

      return best;
   }

   /** Lowest armor tier over the four slots (0 if any slot is empty). */
   public static int wornArmorTier(Map<String, String> worn) {
      int lowest = Integer.MAX_VALUE;
      for (String slot : ARMOR_SLOTS) {
         String id = worn == null ? null : worn.get(slot);
         int tier = id == null ? NONE : armorTier(id);
         lowest = Math.min(lowest, tier);
      }

      return lowest == Integer.MAX_VALUE ? NONE : lowest;
   }

   /** Number of worn pieces at or above the tier. */
   public static int piecesAtLeast(Map<String, String> worn, int tier) {
      int n = 0;
      for (String slot : ARMOR_SLOTS) {
         String id = worn == null ? null : worn.get(slot);
         if (id != null && armorTier(id) >= tier) {
            n++;
         }
      }

      return n;
   }

   /** "iron_pickaxe" is satisfied by an iron, diamond or netherite pickaxe. */
   public static boolean toolSatisfied(Map<String, Integer> inventory, String toolId) {
      String kind = toolKind(toolId);
      return kind != null && bestToolTier(inventory, kind) >= toolTier(toolId);
   }

   public static String tierName(int tier) {
      return tier >= 0 && tier < TIER_NAMES.size() ? TIER_NAMES.get(tier) : "none";
   }
}
