package adris.altoclef.autopilot.core.goals;

/** Settings and names the goals need from outside (so goals stay free of Minecraft and of the settings file). */
public final class GoalContext {
   /** What the depot is called in step titles (e.g. "depot" or "furnace bank chests"). */
   public String depotName = "depot";
   /** True while the depot is just the furnace bank's chests (no separate depot set-up step). */
   public boolean depotIsFurnaceBank;
   public int baseFurnaces = 8;
   public int lightRadius = 16;
   public int foodUnits = 20;
   public int farmAfkMinutes = 10;
   /** Inventory slots a gather batch may fill before it is stored in the depot. */
   public int batchSlots = 24;

   public static GoalContext defaults() {
      return new GoalContext();
   }
}
