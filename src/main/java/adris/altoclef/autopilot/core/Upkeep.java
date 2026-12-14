package adris.altoclef.autopilot.core;

import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.KeepBusyGoal;
import java.util.Map;
import java.util.Optional;

/**
 * Between two steps of any goal: urgent upkeep that comes first (no food left, no pickaxe, a worn-out tool, a missing
 * armor piece). Returned as a short detour step; the plan itself does not change.
 */
public final class Upkeep {
   /** Chores at least this urgent interrupt other goals (see {@link KeepBusyGoal#chores}). */
   public static final int URGENT = 60;

   private Upkeep() {
   }

   public static Optional<StepSpec> detour(Snapshot s, GoalContext ctx, StepSpec next, java.util.Set<String> coolingDown) {
      for (KeepBusyGoal.Chore chore : KeepBusyGoal.chores(s, ctx)) {
         if (chore.score() < URGENT) {
            break;
         }

         StepSpec spec = chore.spec();
         if (spec.kind == StepKind.DEPOT_STORE || spec.kind == StepKind.COLLECT_FARM || spec.kind == StepKind.IDLE) {
            // Not urgent enough to interrupt another goal; the goals handle these themselves.
            continue;
         }

         String id = "upkeep." + spec.id;
         if (coolingDown != null && coolingDown.contains(id)) {
            continue;
         }

         if (next != null && covers(next, spec)) {
            continue;
         }

         StepSpec detour = new StepSpec(id, spec.kind, spec.title, spec.why + " (" + chore.reason() + ")");
         detour.items.putAll(spec.items);
         detour.args.putAll(spec.args);
         detour.icon = spec.icon;
         return Optional.of(detour);
      }

      return Optional.empty();
   }

   /** The next step already does this (same kind of step, or it makes the same kind of tool or armor). */
   static boolean covers(StepSpec next, StepSpec chore) {
      if (next.kind == chore.kind && next.kind != StepKind.GET) {
         return true;
      }

      for (String item : chore.items.keySet()) {
         String kind = Tiers.toolKind(item);
         String slot = Tiers.armorSlot(item);
         for (Map.Entry<String, Integer> e : next.items.entrySet()) {
            if (e.getKey().equals(item)) {
               return true;
            }

            if (kind != null && kind.equals(Tiers.toolKind(e.getKey()))) {
               return true;
            }

            if (slot != null && slot.equals(Tiers.armorSlot(e.getKey()))) {
               return true;
            }
         }

         if (slot != null && next.kind == StepKind.EQUIP_ARMOR) {
            return true;
         }
      }

      return false;
   }
}
