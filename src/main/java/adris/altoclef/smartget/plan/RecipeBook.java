package adris.altoclef.smartget.plan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the planner knows about making things, by catalogue name ("iron_ingot", "planks", "log"): recipes (craft in the
 * 2x2 grid, at a crafting table, or smelt), the pickaxe tier a raw resource needs to be gathered, and which item ids a
 * name stands for (a group such as "planks" stands for every kind of plank). Plain data, no Minecraft classes: the game
 * side fills it from {@code TaskCatalogue}, tests fill it by hand.
 */
public final class RecipeBook {
   public enum Station {
      /** The 2x2 grid in the inventory. */
      HAND,
      /** A crafting table. */
      TABLE,
      /** A furnace: one input per output, plus fuel. */
      FURNACE
   }

   /** One batch makes {@code outputCount} of {@code output} from {@code ingredients} (name -> count per batch). */
   public record Recipe(String output, int outputCount, Map<String, Integer> ingredients, Station station) {
   }

   /** Pickaxe tiers, as in {@code MiningRequirement}: 0 hand, 1 wood, 2 stone, 3 iron, 4 diamond. */
   public static final String[] PICKAXE_BY_TIER = {null, "wooden_pickaxe", "stone_pickaxe", "iron_pickaxe", "diamond_pickaxe"};
   /** Pickaxes a stored one can stand in for, with their tier, cheapest first. */
   public static final Map<String, Integer> PICKAXE_TIERS = orderedTiers();
   public static final String CRAFTING_TABLE = "crafting_table";
   public static final String FURNACE_ITEM = "furnace";
   public static final String COAL = "coal";

   private final Map<String, Recipe> recipes = new HashMap<>();
   private final Map<String, Integer> gatherTier = new HashMap<>();
   private final Map<String, List<String>> members = new HashMap<>();

   private static Map<String, Integer> orderedTiers() {
      Map<String, Integer> m = new LinkedHashMap<>();
      m.put("wooden_pickaxe", 1);
      m.put("stone_pickaxe", 2);
      m.put("iron_pickaxe", 3);
      m.put("diamond_pickaxe", 4);
      m.put("netherite_pickaxe", 4);
      return Collections.unmodifiableMap(m);
   }

   /**
    * The chain AltoClef's own (non-recipe) tasks follow for the basics: planks from logs, sticks from planks, ingots from
    * raw ore, the crafting table, the furnace, pickaxes, and the tiers needed to mine common resources. The game side adds
    * every catalogue recipe on top.
    */
   public static RecipeBook basics() {
      RecipeBook b = new RecipeBook();
      b.craft("planks", 4, Station.HAND, "log", 1);
      b.craft("stick", 4, Station.HAND, "planks", 2);
      b.craft(CRAFTING_TABLE, 1, Station.HAND, "planks", 4);
      b.craft(FURNACE_ITEM, 1, Station.TABLE, "cobblestone", 8);
      b.craft("wooden_pickaxe", 1, Station.TABLE, "planks", 3, "stick", 2);
      b.craft("stone_pickaxe", 1, Station.TABLE, "cobblestone", 3, "stick", 2);
      b.craft("iron_pickaxe", 1, Station.TABLE, "iron_ingot", 3, "stick", 2);
      b.craft("diamond_pickaxe", 1, Station.TABLE, "diamond", 3, "stick", 2);
      b.smelt("iron_ingot", "raw_iron");
      b.smelt("gold_ingot", "raw_gold");
      b.smelt("copper_ingot", "raw_copper");
      b.gather("log", 0);
      b.gather("cobblestone", 1);
      b.gather(COAL, 1);
      b.gather("raw_iron", 2);
      b.gather("raw_copper", 2);
      b.gather("raw_gold", 3);
      b.gather("diamond", 3);
      return b;
   }

   /** Adds a recipe; {@code ingredients} alternates name and count per batch. Replaces an earlier one for the same output. */
   public RecipeBook craft(String output, int outputCount, Station station, Object... ingredients) {
      Map<String, Integer> in = new LinkedHashMap<>();
      for (int i = 0; i + 1 < ingredients.length; i += 2) {
         in.merge((String)ingredients[i], (Integer)ingredients[i + 1], Integer::sum);
      }

      return this.recipe(new Recipe(output, Math.max(1, outputCount), in, station));
   }

   public RecipeBook recipe(Recipe recipe) {
      this.recipes.put(recipe.output(), recipe);
      return this;
   }

   /** Adds a recipe only when the book has none for that output (so the basics win over generic catalogue entries). */
   public RecipeBook recipeIfAbsent(Recipe recipe) {
      this.recipes.putIfAbsent(recipe.output(), recipe);
      return this;
   }

   public RecipeBook smelt(String output, String input) {
      return this.craft(output, 1, Station.FURNACE, input, 1);
   }

   public RecipeBook gather(String name, int pickaxeTier) {
      this.gatherTier.put(name, Math.max(0, Math.min(4, pickaxeTier)));
      return this;
   }

   public RecipeBook gatherIfAbsent(String name, int pickaxeTier) {
      if (!this.gatherTier.containsKey(name)) {
         this.gather(name, pickaxeTier);
      }

      return this;
   }

   /** Says which item ids a name stands for ("planks" -> oak_planks, spruce_planks ...). A plain item id needs none. */
   public RecipeBook group(String name, List<String> ids) {
      this.members.put(name, List.copyOf(ids));
      return this;
   }

   public RecipeBook group(String name, String... ids) {
      return this.group(name, List.of(ids));
   }

   public Recipe recipeFor(String name) {
      return this.recipes.get(name);
   }

   /** Pickaxe tier needed to gather this (0 when not known: the gathering task finds its own tool). */
   public int tierFor(String name) {
      return this.gatherTier.getOrDefault(name, 0);
   }

   public List<String> membersOf(String name) {
      List<String> m = this.members.get(name);
      return m != null ? m : List.of(name);
   }

   public boolean hasRecipe(String name) {
      return this.recipes.containsKey(name);
   }

   /** Every name the book mentions: recipe outputs and ingredients, and gathered resources. */
   public java.util.Set<String> names() {
      java.util.Set<String> out = new java.util.LinkedHashSet<>();
      for (Recipe r : this.recipes.values()) {
         out.add(r.output());
         out.addAll(r.ingredients().keySet());
      }

      out.addAll(this.gatherTier.keySet());
      return out;
   }

   /** Every name a recipe (directly) uses. */
   public List<String> ingredientsOf(String name) {
      Recipe r = this.recipes.get(name);
      return r == null ? List.of() : new ArrayList<>(r.ingredients().keySet());
   }
}
