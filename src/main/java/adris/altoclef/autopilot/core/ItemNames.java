package adris.altoclef.autopilot.core;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Item names without Minecraft classes.
 *
 * <p>Ids are kept "bare" ({@code iron_pickaxe}); a {@code minecraft:} namespace is stripped. A few AltoClef catalogue
 * group names ({@code bed}, {@code planks}, {@code log}, ...) match every item of that group, so the planner can say
 * "a bed" without picking a colour.</p>
 */
public final class ItemNames {
   private static final Set<String> STACK_1_SUFFIXES = Set.of(
      "_pickaxe", "_axe", "_shovel", "_hoe", "_sword", "_helmet", "_chestplate", "_leggings", "_boots", "_bed", "_boat", "_raft",
      "_shulker_box", "_horse_armor", "_minecart", "_spear"
   );
   private static final Set<String> STACK_1 = Set.of(
      "water_bucket", "lava_bucket", "milk_bucket", "powder_snow_bucket", "minecart", "saddle", "shield", "bow", "crossbow", "trident",
      "fishing_rod", "flint_and_steel", "shears", "totem_of_undying", "elytra", "shulker_box", "potion", "splash_potion", "lingering_potion",
      "mushroom_stew", "rabbit_stew", "beetroot_soup", "suspicious_stew", "cake", "writable_book", "enchanted_book", "carrot_on_a_stick",
      "warped_fungus_on_a_stick", "mace", "brush", "bundle", "turtle_helmet", "spyglass", "goat_horn"
   );
   private static final Set<String> STACK_16 = Set.of(
      "bucket", "egg", "snowball", "ender_pearl", "armor_stand", "honey_bottle", "written_book", "blue_egg", "brown_egg", "wind_charge"
   );

   private ItemNames() {
   }

   /** {@code minecraft:iron_ingot} -> {@code iron_ingot}; other namespaces are kept. */
   public static String bare(String id) {
      if (id == null) {
         return "";
      }

      String s = id.strip().toLowerCase(Locale.ROOT);
      return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
   }

   /** {@code iron_ingot} -> {@code minecraft:iron_ingot}. */
   public static String full(String id) {
      String b = bare(id);
      return b.contains(":") ? b : "minecraft:" + b;
   }

   /** True if {@code name} (an id or a group name) covers the bare item id. */
   public static boolean matches(String name, String bareId) {
      String n = bare(name);
      String id = bare(bareId);
      if (n.equals(id)) {
         return true;
      }

      return switch (n) {
         case "bed" -> id.endsWith("_bed");
         case "planks" -> id.endsWith("_planks");
         case "log" -> id.endsWith("_log") || id.endsWith("_stem");
         case "wool" -> id.endsWith("_wool");
         case "carpet" -> id.endsWith("_carpet") && !id.equals("moss_carpet") && !id.equals("pale_moss_carpet");
         case "trapdoor" -> id.endsWith("_trapdoor") && !id.contains("iron") && !id.contains("copper");
         case "fence" -> id.endsWith("_fence") && !id.equals("nether_brick_fence");
         case "fence_gate" -> id.endsWith("_fence_gate");
         case "door" -> id.endsWith("_door") && !id.contains("iron") && !id.contains("copper");
         case "boat" -> id.endsWith("_boat") || id.endsWith("_raft");
         case "sign" -> id.endsWith("_sign") && !id.endsWith("_hanging_sign");
         case "slab" -> id.endsWith("_slab");
         case "stairs" -> id.endsWith("_stairs");
         case "glass_pane" -> id.endsWith("glass_pane");
         case "coal_or_charcoal", "fuel_coal" -> id.equals("coal") || id.equals("charcoal");
         default -> false;
      };
   }

   /** Sum of all counts whose id matches {@code name}. */
   public static int count(Map<String, Integer> counts, String name) {
      if (counts == null || counts.isEmpty()) {
         return 0;
      }

      String n = bare(name);
      Integer exact = counts.get(n);
      if (isGroup(n)) {
         int total = 0;
         for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (matches(n, e.getKey())) {
               total += Math.max(0, e.getValue());
            }
         }

         return total;
      }

      return exact == null ? 0 : Math.max(0, exact);
   }

   public static boolean isGroup(String name) {
      return switch (bare(name)) {
         case "bed", "planks", "log", "wool", "carpet", "trapdoor", "fence", "fence_gate", "door", "boat", "sign", "slab", "stairs", "glass_pane",
            "coal_or_charcoal", "fuel_coal" -> true;
         default -> false;
      };
   }

   /** {@code iron_pickaxe} -> {@code iron pickaxe} (for use inside a sentence). */
   public static String pretty(String name) {
      String b = bare(name);
      int colon = b.indexOf(':');
      return (colon >= 0 ? b.substring(colon + 1) : b).replace('_', ' ');
   }

   /** {@code iron_pickaxe} -> {@code an iron pickaxe}. */
   public static String withArticle(String name) {
      String p = pretty(name);
      return (!p.isEmpty() && "aeiou".indexOf(p.charAt(0)) >= 0 ? "an " : "a ") + p;
   }

   /** {@code iron_pickaxe} -> {@code Iron Pickaxe} (for labels). */
   public static String title(String name) {
      StringBuilder sb = new StringBuilder();
      for (String w : pretty(name).split(" ")) {
         if (w.isEmpty()) {
            continue;
         }

         if (sb.length() > 0) {
            sb.append(' ');
         }

         sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }

      return sb.toString();
   }

   /** Max stack size, from a small table (64 unless known otherwise). */
   public static int stackSize(String id) {
      String b = bare(id);
      if (STACK_1.contains(b)) {
         return 1;
      }

      if (STACK_16.contains(b) || b.endsWith("_sign") || b.endsWith("_banner") || b.endsWith("_hanging_sign")) {
         return 16;
      }

      for (String suffix : STACK_1_SUFFIXES) {
         if (b.endsWith(suffix)) {
            return 1;
         }
      }

      return 64;
   }

   /** Inventory slots needed for {@code count} items. */
   public static int stacks(String id, int count) {
      int size = stackSize(id);
      return count <= 0 ? 0 : (count + size - 1) / size;
   }
}
