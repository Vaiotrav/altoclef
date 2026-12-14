package adris.altoclef.autopilot;

import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.util.ItemTarget;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Between Autopilot's plain item names and Minecraft items. */
public final class McItems {
   private McItems() {
   }

   /** Bare id: {@code iron_ingot} (other namespaces keep theirs). */
   public static String id(Item item) {
      return ItemNames.bare(BuiltInRegistries.ITEM.getKey(item).toString());
   }

   public static Item item(String name) {
      try {
         Identifier key = Identifier.parse(ItemNames.full(name));
         return BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.getValue(key) : Items.AIR;
      } catch (Exception e) {
         return Items.AIR;
      }
   }

   /** All items a name covers: an item id, or an AltoClef group name ("planks", "bed", "log", ...). */
   public static Item[] matches(String name) {
      Item direct = item(name);
      if (direct != Items.AIR) {
         return new Item[]{direct};
      }

      Item[] catalogue = TaskCatalogue.getItemMatches(ItemNames.bare(name));
      if (catalogue != null && catalogue.length > 0) {
         return catalogue;
      }

      List<Item> found = new ArrayList<>();
      for (Item item : BuiltInRegistries.ITEM) {
         if (ItemNames.matches(name, id(item))) {
            found.add(item);
         }
      }

      return found.toArray(Item[]::new);
   }

   public static ItemTarget target(String name, int count) {
      if (TaskCatalogue.taskExists(ItemNames.bare(name))) {
         return new ItemTarget(ItemNames.bare(name), count);
      }

      return new ItemTarget(matches(name), count);
   }

   /** Main inventory (36 slots, not armor or offhand): bare id -> count. */
   public static Map<String, Integer> inventory(Player player) {
      Map<String, Integer> counts = new LinkedHashMap<>();
      if (player == null) {
         return counts;
      }

      for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
         if (!stack.isEmpty()) {
            counts.merge(id(stack.getItem()), stack.getCount(), Integer::sum);
         }
      }

      ItemStack off = player.getItemBySlot(EquipmentSlot.OFFHAND);
      if (!off.isEmpty()) {
         counts.merge(id(off.getItem()), off.getCount(), Integer::sum);
      }

      return counts;
   }

   public static int emptySlots(Player player) {
      int n = 0;
      if (player != null) {
         for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.isEmpty()) {
               n++;
            }
         }
      }

      return n;
   }

   /** Worn armor: "head"/"chest"/"legs"/"feet" -> bare id. */
   public static Map<String, String> armor(Player player) {
      Map<String, String> worn = new LinkedHashMap<>();
      if (player == null) {
         return worn;
      }

      put(worn, "head", player.getItemBySlot(EquipmentSlot.HEAD));
      put(worn, "chest", player.getItemBySlot(EquipmentSlot.CHEST));
      put(worn, "legs", player.getItemBySlot(EquipmentSlot.LEGS));
      put(worn, "feet", player.getItemBySlot(EquipmentSlot.FEET));
      return worn;
   }

   private static void put(Map<String, String> worn, String slot, ItemStack stack) {
      if (!stack.isEmpty()) {
         worn.put(slot, id(stack.getItem()));
      }
   }

   /** Lowest remaining durability (0..1) per damageable item id in the inventory and armor. */
   public static Map<String, Double> durability(Player player) {
      Map<String, Double> out = new LinkedHashMap<>();
      if (player == null) {
         return out;
      }

      List<ItemStack> stacks = new ArrayList<>(player.getInventory().getNonEquipmentItems());
      for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
         stacks.add(player.getItemBySlot(slot));
      }

      for (ItemStack stack : stacks) {
         if (!stack.isEmpty() && stack.isDamageableItem() && stack.getMaxDamage() > 0) {
            double left = 1.0 - (double)stack.getDamageValue() / stack.getMaxDamage();
            out.merge(id(stack.getItem()), left, Math::min);
         }
      }

      return out;
   }

   /** Order-independent fingerprint of the inventory, for the watchdog. */
   public static long signature(Map<String, Integer> counts) {
      long h = 0;
      for (Map.Entry<String, Integer> e : counts.entrySet()) {
         h += (long)e.getKey().hashCode() * 31L + e.getValue() * 1_000_003L;
      }

      return h;
   }
}
