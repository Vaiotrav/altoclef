package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.depot.plan.KeepPlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Turns the player's inventory into the plain facts the (Minecraft-free) depot planners work on. */
public final class InventoryFacts {
   private static final Set<Item> JUNK_FOOD = Set.of(
      Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO, Items.PUFFERFISH, Items.CHICKEN, Items.SUSPICIOUS_STEW, Items.CHORUS_FRUIT
   );

   private InventoryFacts() {
   }

   /** Main inventory and hotbar stacks (index 0-8 hotbar, 9-35 main). Armor and offhand are not included. */
   public static List<KeepPlanner.Stack> stacks(AltoClef mod) {
      List<KeepPlanner.Stack> out = new ArrayList<>();
      for (int i = 0; i < 36; i++) {
         ItemStack stack = mod.getPlayer().getInventory().getItem(i);
         if (!stack.isEmpty()) {
            out.add(facts(mod, i, stack));
         }
      }

      return out;
   }

   public static KeepPlanner.Stack facts(AltoClef mod, int slot, ItemStack stack) {
      Item item = stack.getItem();
      String id = Depot.id(item);
      KeepPlanner.ToolKind kind = toolKind(id);
      int tier = kind == null ? 0 : tier(id);
      int durability = stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : 0;
      FoodProperties food = stack.get(DataComponents.FOOD);
      int nutrition = food == null ? 0 : food.nutrition();
      boolean scaffold = mod.getModSettings().isThrowaway(item) && item != Items.SAND && item != Items.GRAVEL;
      return new KeepPlanner.Stack(slot, id, stack.getCount(), kind, tier, durability, nutrition, JUNK_FOOD.contains(item), scaffold);
   }

   static KeepPlanner.ToolKind toolKind(String id) {
      if (id.endsWith("_pickaxe")) {
         return KeepPlanner.ToolKind.PICKAXE;
      } else if (id.endsWith("_axe")) {
         return KeepPlanner.ToolKind.AXE;
      } else if (id.endsWith("_shovel")) {
         return KeepPlanner.ToolKind.SHOVEL;
      } else if (id.endsWith("_hoe")) {
         return KeepPlanner.ToolKind.HOE;
      } else if (id.endsWith("_sword")) {
         return KeepPlanner.ToolKind.SWORD;
      } else {
         return id.equals("shears") ? KeepPlanner.ToolKind.SHEARS : null;
      }
   }

   static int tier(String id) {
      if (id.startsWith("netherite_")) {
         return 6;
      } else if (id.startsWith("diamond_")) {
         return 5;
      } else if (id.startsWith("iron_")) {
         return 4;
      } else if (id.startsWith("copper_")) {
         return 3;
      } else if (id.startsWith("stone_")) {
         return 2;
      } else {
         return 1;
      }
   }
}
