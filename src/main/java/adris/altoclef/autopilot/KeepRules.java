package adris.altoclef.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Plan;
import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.Tiers;
import adris.altoclef.multiversion.item.ItemVer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/** What stays in the inventory when Autopilot puts things in the depot: gear, food, torches, and what the plan needs. */
public final class KeepRules {
   private static final Set<String> ALWAYS = Set.of(
      "torch", "bucket", "water_bucket", "lava_bucket", "shield", "bow", "crossbow", "arrow", "crafting_table", "flint_and_steel",
      "shears", "fishing_rod", "ender_pearl", "totem_of_undying", "golden_apple", "enchanted_golden_apple", "elytra", "firework_rocket"
   );
   /** Blocks Baritone uses to pillar and bridge. */
   private static final Map<String, Integer> THROWAWAY = Map.of("cobblestone", 64, "cobbled_deepslate", 64, "dirt", 64, "netherrack", 64);

   private KeepRules() {
   }

   public static Map<String, Integer> keep(Plan plan) {
      Map<String, Integer> keep = new LinkedHashMap<>();
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || mod.getPlayer() == null) {
         return keep;
      }

      for (ItemStack stack : mod.getPlayer().getInventory().getNonEquipmentItems()) {
         if (stack.isEmpty()) {
            continue;
         }

         String id = McItems.id(stack.getItem());
         if (Tiers.toolKind(id) != null || Tiers.armorSlot(id) != null || ALWAYS.contains(id) || id.endsWith("_bed") || ItemVer.isFood(stack)) {
            keep.put(id, Integer.MAX_VALUE);
         }
      }

      THROWAWAY.forEach((k, v) -> keep.merge(k, v, Math::max));
      if (plan != null) {
         for (Step step : plan.steps) {
            if (step.isOpen() && (step.spec.kind == StepKind.GET || step.spec.kind == StepKind.DEPOT_TAKE)) {
               step.spec.items.forEach((k, v) -> keep.merge(ItemNames.bare(k), v, Math::max));
            }
         }
      }

      return keep;
   }
}
