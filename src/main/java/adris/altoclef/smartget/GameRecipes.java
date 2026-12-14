package adris.altoclef.smartget;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.smartget.plan.RecipeBook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The game side of the {@code @get} planner: the recipe book filled from {@link TaskCatalogue} (on top of the basics,
 * which follow AltoClef's own tasks for planks, sticks and ingots), names to item ids, and the inventory as id -> count.
 */
public final class GameRecipes {
   private static RecipeBook book;

   private GameRecipes() {
   }

   public static synchronized RecipeBook book() {
      if (book == null) {
         book = build();
      }

      return book;
   }

   private static RecipeBook build() {
      RecipeBook b = RecipeBook.basics();
      for (RecipeBook.Recipe r : TaskCatalogue.plannerRecipes()) {
         b.recipeIfAbsent(r);
      }

      TaskCatalogue.plannerTiers().forEach(b::gatherIfAbsent);
      // Names that stand for several items ("planks", "log") or for an item with another id.
      Set<String> names = new LinkedHashSet<>(b.names());
      names.addAll(TaskCatalogue.resourceNames());
      for (String name : names) {
         if (!TaskCatalogue.taskExists(name)) {
            continue;
         }

         Item[] matches = TaskCatalogue.getItemMatches(name);
         if (matches == null || matches.length == 0) {
            continue;
         }

         List<String> ids = new ArrayList<>();
         for (Item item : matches) {
            ids.add(Depot.id(item));
         }

         if (ids.size() != 1 || !ids.getFirst().equals(name)) {
            b.group(name, ids);
         }
      }

      return b;
   }

   /** The items a planner name stands for. */
   public static Item[] items(String name) {
      List<Item> out = new ArrayList<>();
      for (String id : book().membersOf(name)) {
         Item item = Depot.item(id);
         if (item != Items.AIR) {
            out.add(item);
         }
      }

      return out.toArray(Item[]::new);
   }

   /** What the player carries, as item id -> count. */
   public static Map<String, Integer> inventory(AltoClef mod) {
      Map<String, Integer> inv = new HashMap<>();
      for (ItemStack stack : mod.getItemStorage().getItemStacksPlayerInventory(true)) {
         if (!stack.isEmpty()) {
            inv.merge(Depot.id(stack.getItem()), stack.getCount(), Integer::sum);
         }
      }

      return inv;
   }
}
