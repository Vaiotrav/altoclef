package adris.altoclef.autopilot.core;

/**
 * Staying alive comes before the plan. Decides, every second, whether the step must wait while the player runs from
 * monsters, heals, or sleeps through the night.
 */
public final class Survival {
   public enum Action {
      NONE(""),
      RETREAT("Low health and monsters close: running away"),
      HEAL("Waiting to heal"),
      SLEEP("Night: sleeping in your bed");

      public final String words;

      Action(String words) {
         this.words = words;
      }
   }

   private Survival() {
   }

   /**
    * @param current what is happening now (so healing goes on until {@code healTo}, not just above the retreat line)
    * @param running the kind of step that runs (sleeping is not started while the step itself is about beds or sleep)
    * @param bedDistance blocks to the known bed, or -1 when no bed is known
    */
   public static Action decide(Snapshot s, AutopilotSettings settings, Action current, StepKind running, double bedDistance) {
      boolean low = s.health <= settings.retreatHealth;
      boolean healed = s.health >= Math.min(settings.healTo, s.maxHealth);
      if (current == Action.RETREAT) {
         if (s.hostilesNear && !healed) {
            return Action.RETREAT;
         }

         return healed ? Action.NONE : Action.HEAL;
      }

      if (current == Action.HEAL) {
         if (low && s.hostilesNear) {
            return Action.RETREAT;
         }

         if (!healed && canHeal(s)) {
            return Action.HEAL;
         }
      }

      if (low) {
         if (s.hostilesNear) {
            return Action.RETREAT;
         }

         if (canHeal(s)) {
            return Action.HEAL;
         }
      }

      if (current == Action.SLEEP && s.isNight() && "overworld".equals(s.dimension)) {
         return Action.SLEEP;
      }

      if (settings.sleepAtNight && s.isNight() && "overworld".equals(s.dimension) && !s.hostilesNear
         && bedDistance >= 0 && bedDistance <= settings.maxBedDistance && running != StepKind.PLACE_BED && running != StepKind.SLEEP
         && running != StepKind.NEEDS_USER) {
         return Action.SLEEP;
      }

      return Action.NONE;
   }

   /** Health comes back only with a full-ish hunger bar; with no food at all waiting does not help. */
   private static boolean canHeal(Snapshot s) {
      return s.hunger >= 18 || s.foodUnits > 0;
   }
}
