package adris.altoclef.smartget.plan;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Furnace fuel maths. One smelt takes 200 ticks in a furnace, so an item burning for {@code t} ticks smelts {@code t / 200}
 * items: coal and charcoal 8, a block of coal 80, planks 1.5.
 *
 * <p>Minecraft 26.4 no longer stores burn times on the item: every vanilla fuel's {@code COOKING_FUEL} component points
 * at a data-driven value ({@code minecraft:cooking/time_coal} ...). {@link #ticksForKey} holds those vanilla values
 * (from {@code ContextIntProviders.bootstrap}) so the bot can value fuel again.</p>
 */
public final class FuelMath {
   public static final int TICKS_PER_SMELT = 200;
   /** Smelts per coal (or charcoal). */
   public static final int SMELTS_PER_COAL = 8;
   private static final Map<String, Integer> VANILLA_TICKS = vanillaTicks();
   /** Fuels the planner pays with, best first, and the smelts one item gives. Coal before charcoal; a block only when needed. */
   public static final Map<String, Integer> PLAN_FUELS = planFuels();

   private FuelMath() {
   }

   private static Map<String, Integer> vanillaTicks() {
      Map<String, Integer> m = new LinkedHashMap<>();
      m.put("cooking/time_bamboo", 50);
      m.put("cooking/time_wool_slabs", 50);
      m.put("cooking/time_wool_carpets", 67);
      m.put("cooking/time_dry_plants", 100);
      m.put("cooking/time_wood_items_extra_small", 100);
      m.put("cooking/time_wool", 100);
      m.put("cooking/time_wood_slabs", 150);
      m.put("cooking/time_wood_items_large", 200);
      m.put("cooking/time_roots", 300);
      m.put("cooking/time_wood_blocks", 300);
      m.put("cooking/time_wood_items_small", 300);
      m.put("cooking/time_hanging_signs", 800);
      m.put("cooking/time_boats", 1200);
      m.put("cooking/time_coal", 1600);
      m.put("cooking/time_blaze_rod", 2400);
      m.put("cooking/time_dried_kelp_block", 4001);
      m.put("cooking/time_coal_block", 16000);
      m.put("cooking/time_lava_bucket", 20000);
      return m;
   }

   private static Map<String, Integer> planFuels() {
      Map<String, Integer> m = new LinkedHashMap<>();
      m.put("coal", 8);
      m.put("charcoal", 8);
      m.put("coal_block", 80);
      return m;
   }

   /**
    * Burn time in ticks of a vanilla fuel key ({@code "cooking/time_coal"}, with or without the {@code minecraft:}
    * namespace), or -1 when unknown.
    */
   public static int ticksForKey(String key) {
      if (key == null) {
         return -1;
      }

      String k = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
      return VANILLA_TICKS.getOrDefault(k, -1);
   }

   /** Smelts one item of fuel gives for this burn time. */
   public static double smeltsFor(int burnTicks) {
      return burnTicks <= 0 ? 0.0 : burnTicks / (double)TICKS_PER_SMELT;
   }

   /** Coal (or charcoal) needed for this many smelts: 1 per 8, rounded up. */
   public static int coalFor(int smelts) {
      return smelts <= 0 ? 0 : (smelts + SMELTS_PER_COAL - 1) / SMELTS_PER_COAL;
   }

   /** Coal still to get when {@code fuelUnits} smelts' worth is already carried (or in the furnace). */
   public static int coalStillNeeded(int smelts, double fuelUnits) {
      double missing = smelts - fuelUnits;
      return missing <= 1e-6 ? 0 : (int)Math.ceil(missing / SMELTS_PER_COAL - 1e-9);
   }

   /** How a smelt is paid for: fuel used from the inventory, taken from the depot, and coal still to mine. */
   public record FuelPlan(Map<String, Integer> fromInventory, Map<String, Integer> fromDepot, int coalToGather) {
   }

   /**
    * Pays for {@code smelts} with the plan fuels: inventory first, then the depot, then coal to gather. Takes whole items,
    * and only as many as needed (3 smelts cost 1 coal, not a stack). {@code inventory} and {@code depot} are id -> count;
    * they are not changed.
    */
   public static FuelPlan pay(int smelts, Map<String, Integer> inventory, Map<String, Integer> depot) {
      Map<String, Integer> fromInv = new LinkedHashMap<>();
      Map<String, Integer> fromDepot = new LinkedHashMap<>();
      int left = Math.max(0, smelts);
      left = payFrom(left, inventory, fromInv);
      left = payFrom(left, depot, fromDepot);
      return new FuelPlan(fromInv, fromDepot, coalFor(left));
   }

   private static int payFrom(int left, Map<String, Integer> stock, Map<String, Integer> used) {
      if (left <= 0 || stock == null) {
         return left;
      }

      // Small fuels first, so a block of coal (80 smelts) is only burnt when coal and charcoal run short.
      for (Map.Entry<String, Integer> fuel : PLAN_FUELS.entrySet()) {
         int have = stock.getOrDefault(fuel.getKey(), 0);
         if (have <= 0 || left <= 0) {
            continue;
         }

         int per = fuel.getValue();
         int use = Math.min(have, (left + per - 1) / per);
         if (use > 0) {
            used.merge(fuel.getKey(), use, Integer::sum);
            left -= use * per;
         }
      }

      return Math.max(0, left);
   }
}
