package adris.altoclef.smartget.plan;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Plans {@code @get}: for every item it needs, the target and everything below it in the recipe chain, it uses what the
 * inventory has, then what the depot has, then makes it (craft or smelt) from its ingredients, and only gathers what is
 * still missing. Amounts are exact: 3 iron ingots need 3 raw iron and 1 coal (8 smelts per coal), 2 sticks need one
 * craft (2 planks, 4 sticks), and each gathered resource gets at most {@link Options#gatherBuffer} extra.
 *
 * <p>It also plans the pickaxes gathering needs (a stone pickaxe before mining iron, made from a wooden one's cobblestone,
 * or one taken from the depot), and the crafting table or furnace when none is at hand. Plain Java: no Minecraft classes,
 * so it is unit tested.</p>
 */
public final class GetPlanner {
   private static final int MAX_DEPTH = 16;

   private GetPlanner() {
   }

   public static final class Options {
      /** Extra items per gathered resource, on top of the exact amount (0 = exact). */
      public int gatherBuffer;
      /** Best pickaxe carried: 0 none, 1 wood, 2 stone, 3 iron, 4 diamond. */
      public int pickaxeTier;
      /** A crafting table is close enough to use, so none needs to be made. */
      public boolean tableNearby = true;
      /** A furnace (or the furnace bank) is close enough to use, so none needs to be made. */
      public boolean furnaceNearby = true;
      /** Take from the depot (false when there is none in range). */
      public boolean useDepot = true;

      public Options buffer(int buffer) {
         this.gatherBuffer = Math.max(0, buffer);
         return this;
      }

      public Options pickaxe(int tier) {
         this.pickaxeTier = Math.max(0, Math.min(4, tier));
         return this;
      }

      public Options stations(boolean table, boolean furnace) {
         this.tableNearby = table;
         this.furnaceNearby = furnace;
         return this;
      }

      public Options depot(boolean use) {
         this.useDepot = use;
         return this;
      }
   }

   public enum StepKind {
      CRAFT,
      SMELT
   }

   /** Make {@code count} of {@code item} (a craft or a smelt), in an order where ingredients come first. */
   public record Step(StepKind kind, String item, int count) {
   }

   /** A pickaxe the plan provides, taken from the depot or made. */
   public record Tool(String item, int tier, boolean fromDepot) {
   }

   public static final class Plan {
      private final Map<String, Integer> goals;
      private final Map<String, Integer> fromInventory = new LinkedHashMap<>();
      private final Map<String, Integer> take = new LinkedHashMap<>();
      private final Map<String, Integer> gather = new LinkedHashMap<>();
      private final Map<String, Integer> gatherTier = new HashMap<>();
      private final List<Step> make = new ArrayList<>();
      private final List<Tool> tools = new ArrayList<>();
      private final Set<String> involved = new LinkedHashSet<>();
      private int smelts;
      private int buffer;

      private Plan(Map<String, Integer> goals) {
         this.goals = new LinkedHashMap<>(goals);
      }

      public Map<String, Integer> goals() {
         return this.goals;
      }

      /** Name -> count used from what the inventory already holds. */
      public Map<String, Integer> fromInventory() {
         return this.fromInventory;
      }

      /** Name -> count to take out of the depot (one trip, before anything is gathered). */
      public Map<String, Integer> take() {
         return this.take;
      }

      /** Name -> count to gather, the exact amount plus the buffer. */
      public Map<String, Integer> gather() {
         Map<String, Integer> out = new LinkedHashMap<>();
         this.gather.forEach((k, v) -> out.put(k, v + this.buffer));
         return out;
      }

      /** Name -> count to gather, without the buffer. */
      public Map<String, Integer> exactGather() {
         return this.gather;
      }

      public int tierOf(String gathered) {
         return this.gatherTier.getOrDefault(gathered, 0);
      }

      /** What to gather, cheapest tool first (logs before cobblestone before iron), so tools are made before they are needed. */
      public List<String> gatherOrder() {
         List<String> order = new ArrayList<>(this.gather.keySet());
         order.sort(Comparator.comparingInt(this::tierOf));
         return order;
      }

      public List<Step> make() {
         return this.make;
      }

      public List<Tool> tools() {
         return this.tools;
      }

      /** Pickaxes the plan makes (not those taken from the depot), cheapest first. */
      public List<Tool> toolsToMake() {
         return this.tools.stream().filter(t -> !t.fromDepot()).sorted(Comparator.comparingInt(Tool::tier)).collect(Collectors.toList());
      }

      /** Total smelts (one per item out of a furnace). */
      public int smelts() {
         return this.smelts;
      }

      /** Every name this plan touches: never store these in the depot while working on it. */
      public Set<String> involved() {
         return this.involved;
      }

      public boolean takesFromDepot() {
         return !this.take.isEmpty();
      }

      public boolean needsGathering() {
         return !this.gather.isEmpty();
      }

      /** One line for the player, e.g. "take 3 raw iron, 1 coal from the depot; smelt 3 iron ingot; craft 1 iron pickaxe". */
      public String describe() {
         List<String> parts = new ArrayList<>();
         if (!this.take.isEmpty()) {
            parts.add("take " + list(this.take) + " from the depot");
         }

         if (!this.gather.isEmpty()) {
            parts.add("gather " + list(this.gather()));
         }

         Map<String, Integer> smelt = new LinkedHashMap<>();
         Map<String, Integer> craft = new LinkedHashMap<>();
         for (Step s : this.make) {
            (s.kind() == StepKind.SMELT ? smelt : craft).merge(s.item(), s.count(), Integer::sum);
         }

         if (!smelt.isEmpty()) {
            parts.add("smelt " + list(smelt));
         }

         if (!craft.isEmpty()) {
            parts.add("craft " + list(craft));
         }

         return parts.isEmpty() ? "already have it" : String.join("; ", parts);
      }

      private static String list(Map<String, Integer> m) {
         return m.entrySet().stream().map(e -> e.getValue() + " " + e.getKey().replace('_', ' ')).collect(Collectors.joining(", "));
      }

      @Override
      public String toString() {
         return this.describe();
      }
   }

   /** Item id -> count, with group lookups through the book. */
   private static final class Stock {
      private final Map<String, Integer> counts = new HashMap<>();

      Stock(Map<String, Integer> init) {
         if (init != null) {
            init.forEach((k, v) -> {
               if (v != null && v > 0) {
                  this.counts.merge(k, v, Integer::sum);
               }
            });
         }
      }

      int count(List<String> ids) {
         int n = 0;
         for (String id : ids) {
            n += this.counts.getOrDefault(id, 0);
         }

         return n;
      }

      /** Takes up to {@code n} of these ids, biggest pile first; returns how many. */
      int take(List<String> ids, int n) {
         int left = n;
         while (left > 0) {
            String best = null;
            int bestCount = 0;
            for (String id : ids) {
               int c = this.counts.getOrDefault(id, 0);
               if (c > bestCount) {
                  bestCount = c;
                  best = id;
               }
            }

            if (best == null) {
               break;
            }

            int use = Math.min(left, bestCount);
            this.counts.put(best, bestCount - use);
            left -= use;
         }

         return n - left;
      }

      void add(String id, int n) {
         if (n > 0) {
            this.counts.merge(id, n, Integer::sum);
         }
      }

      Map<String, Integer> view() {
         return this.counts;
      }
   }

   private static final class State {
      final RecipeBook book;
      final Options opt;
      final Plan plan;
      final Stock inventory;
      final Stock depot;
      /** What earlier crafts made beyond what they were for (4 sticks made, 2 used): used before anything else. */
      final Stock surplus = new Stock(null);
      boolean tablePlanned;
      boolean furnacePlanned;
      int toolTier;
      int lastAddedTier;
      double fuelPaid;

      State(RecipeBook book, Options opt, Plan plan, Map<String, Integer> inventory, Map<String, Integer> depot) {
         this.book = book;
         this.opt = opt;
         this.plan = plan;
         this.inventory = new Stock(inventory);
         this.depot = new Stock(opt.useDepot ? depot : null);
      }
   }

   /**
    * Plans getting {@code goals} (name -> count wanted in the inventory). {@code inventory} and {@code depot} are item
    * id -> count and are not changed.
    */
   public static Plan plan(Map<String, Integer> goals, Map<String, Integer> inventory, Map<String, Integer> depot, RecipeBook book, Options options) {
      Options opt = options != null ? options : new Options();
      Plan plan = new Plan(goals);
      plan.buffer = Math.max(0, opt.gatherBuffer);
      State s = new State(book, opt, plan, inventory, depot);
      s.toolTier = Math.max(0, opt.pickaxeTier);
      for (Map.Entry<String, Integer> goal : goals.entrySet()) {
         need(s, goal.getKey(), goal.getValue(), new ArrayDeque<>());
      }

      // Fuel and tools feed each other (an iron pickaxe needs smelting, coal needs a pickaxe): settle both.
      for (int round = 0; round < 8; round++) {
         payFuel(s);
         int required = maxGatherTier(s);
         if (required <= s.toolTier) {
            break;
         }

         ensureTool(s, required, 0);
      }

      // Coal that smelts a planned pickaxe's ingots is mined before that pickaxe exists: it needs a pickaxe of its own.
      if (plan.gather.containsKey(RecipeBook.COAL) && opt.pickaxeTier < plan.tierOf(RecipeBook.COAL) && !hasToolWithoutSmelting(plan)) {
         int planned = s.toolTier;
         s.toolTier = opt.pickaxeTier;
         ensureTool(s, plan.tierOf(RecipeBook.COAL), 0);
         s.toolTier = Math.max(planned, s.toolTier);
         payFuel(s);
      }

      return plan;
   }

   /** A pickaxe of tier 1+ that exists before anything is smelted: one from the depot, or a wooden or stone one made. */
   private static boolean hasToolWithoutSmelting(Plan plan) {
      for (Tool t : plan.tools) {
         if (t.tier() >= 1 && (t.fromDepot() || t.item().equals("wooden_pickaxe") || t.item().equals("stone_pickaxe"))) {
            return true;
         }
      }

      return false;
   }

   private static int maxGatherTier(State s) {
      int max = 0;
      for (String leaf : s.plan.gather.keySet()) {
         max = Math.max(max, s.plan.tierOf(leaf));
      }

      return max;
   }

   private static void need(State s, String name, int count, Deque<String> path) {
      if (count <= 0 || name == null) {
         return;
      }

      s.plan.involved.add(name);
      List<String> ids = s.book.membersOf(name);
      int left = count;
      left -= s.surplus.take(ids, left);
      if (left <= 0) {
         return;
      }

      int fromInv = s.inventory.take(ids, left);
      if (fromInv > 0) {
         s.plan.fromInventory.merge(name, fromInv, Integer::sum);
         left -= fromInv;
      }

      if (left <= 0) {
         return;
      }

      int fromDepot = s.depot.take(ids, left);
      if (fromDepot > 0) {
         s.plan.take.merge(name, fromDepot, Integer::sum);
         left -= fromDepot;
      }

      if (left <= 0) {
         return;
      }

      RecipeBook.Recipe recipe = s.book.recipeFor(name);
      if (recipe == null || path.contains(name) || path.size() >= MAX_DEPTH) {
         gatherLeaf(s, name, left);
         return;
      }

      int batches = (left + recipe.outputCount() - 1) / recipe.outputCount();
      path.push(name);
      for (Map.Entry<String, Integer> ingredient : recipe.ingredients().entrySet()) {
         need(s, ingredient.getKey(), ingredient.getValue() * batches, path);
      }

      if (recipe.station() == RecipeBook.Station.TABLE && !s.opt.tableNearby && !s.tablePlanned) {
         s.tablePlanned = true;
         need(s, RecipeBook.CRAFTING_TABLE, 1, path);
      }

      if (recipe.station() == RecipeBook.Station.FURNACE) {
         s.plan.smelts += batches;
         if (!s.opt.furnaceNearby && !s.furnacePlanned) {
            s.furnacePlanned = true;
            need(s, RecipeBook.FURNACE_ITEM, 1, path);
         }
      }

      path.pop();
      int made = batches * recipe.outputCount();
      s.plan.make.add(new Step(recipe.station() == RecipeBook.Station.FURNACE ? StepKind.SMELT : StepKind.CRAFT, name, made));
      s.surplus.add(ids.get(0), made - left);
   }

   private static void gatherLeaf(State s, String name, int count) {
      int tier = s.book.tierFor(name);
      s.plan.gather.merge(name, count, Integer::sum);
      s.plan.gatherTier.put(name, tier);
      s.plan.involved.add(name);
      s.lastAddedTier = Math.max(s.lastAddedTier, tier);
   }

   /** Pays for smelts not paid yet: fuel in the inventory, then the depot, then coal to mine. */
   private static void payFuel(State s) {
      int unpaid = (int)Math.ceil(s.plan.smelts - s.fuelPaid - 1e-9);
      if (unpaid <= 0) {
         return;
      }

      FuelMath.FuelPlan fuel = FuelMath.pay(unpaid, s.inventory.view(), s.depot.view());
      fuel.fromInventory().forEach((id, n) -> {
         s.inventory.take(List.of(id), n);
         s.plan.fromInventory.merge(id, n, Integer::sum);
         s.plan.involved.add(id);
         s.fuelPaid += n * FuelMath.PLAN_FUELS.get(id);
      });
      fuel.fromDepot().forEach((id, n) -> {
         s.depot.take(List.of(id), n);
         s.plan.take.merge(id, n, Integer::sum);
         s.plan.involved.add(id);
         s.fuelPaid += n * FuelMath.PLAN_FUELS.get(id);
      });
      if (fuel.coalToGather() > 0) {
         gatherLeaf(s, RecipeBook.COAL, fuel.coalToGather());
         s.fuelPaid += fuel.coalToGather() * FuelMath.SMELTS_PER_COAL;
      }
   }

   /**
    * Makes sure a pickaxe of at least {@code tier} is there before anything of that tier is gathered: the cheapest one
    * the depot holds, or else one made (whose own materials are gathered with a lower pickaxe, planned the same way).
    */
   private static void ensureTool(State s, int tier, int depth) {
      if (tier <= s.toolTier || tier <= 0 || depth > 4) {
         return;
      }

      for (Map.Entry<String, Integer> pick : RecipeBook.PICKAXE_TIERS.entrySet()) {
         if (pick.getValue() >= tier && s.depot.count(List.of(pick.getKey())) > 0) {
            s.depot.take(List.of(pick.getKey()), 1);
            s.plan.take.merge(pick.getKey(), 1, Integer::sum);
            s.plan.involved.add(pick.getKey());
            s.plan.tools.add(new Tool(pick.getKey(), pick.getValue(), true));
            s.toolTier = Math.max(s.toolTier, pick.getValue());
            return;
         }
      }

      String pickaxe = RecipeBook.PICKAXE_BY_TIER[Math.min(tier, RecipeBook.PICKAXE_BY_TIER.length - 1)];
      int before = s.lastAddedTier;
      s.lastAddedTier = 0;
      need(s, pickaxe, 1, new ArrayDeque<>());
      int ownMaterials = s.lastAddedTier;
      s.lastAddedTier = Math.max(before, ownMaterials);
      s.plan.tools.add(new Tool(pickaxe, tier, false));
      // Its own materials must be gathered before it exists, with a lower pickaxe.
      ensureTool(s, ownMaterials, depth + 1);
      s.toolTier = Math.max(s.toolTier, tier);
   }
}
