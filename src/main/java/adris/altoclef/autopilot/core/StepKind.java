package adris.altoclef.autopilot.core;

/** What kind of work a plan step is. The game adapter knows how to run each kind with AltoClef's own tasks. */
public enum StepKind {
   /** Get items into the inventory (AltoClef {@code @get}). Tools/armor count when a better tier is held. */
   GET(false, true),
   /** Gather build materials: inventory + depot must reach the counts; stores batches in the depot as it goes. */
   GATHER(false, false),
   /** Get (if needed) and wear a full armor set of a tier ({@code @armor}). */
   EQUIP_ARMOR(false, true),
   /** Collect food until the inventory holds this many food points ({@code @food}). */
   FOOD(false, true),
   /** Place a bed (or use one nearby) and set the spawn point there. */
   PLACE_BED(false, true),
   /** Sleep until morning. */
   SLEEP(false, false),
   /** Remember the current spot (or the depot) as home. */
   SET_HOME(false, false),
   /** Create the depot (storage). */
   DEPOT_SETUP(false, true),
   /** Build the furnace bank ({@code @furnaces build}). */
   FURNACE_BANK(false, true),
   /** Put a crafting table next to the depot. */
   CRAFTING_CORNER(false, true),
   /** Put torches on dark ground around home so mobs can't spawn there. */
   LIGHT_AREA(false, false),
   /** Put spare items into the depot. */
   DEPOT_STORE(true, false),
   /** Take items from the depot into the inventory. */
   DEPOT_TAKE(false, false),
   /** Sort the depot (when the depot supports it). */
   DEPOT_SORT(true, false),
   /** Smelt at the furnace bank ({@code @smelt}). */
   SMELT(false, false),
   /** Build a project (schematic) at its saved spot. */
   BUILD_PROJECT(false, false),
   /** After building a farm: find its output chests and add it to the farm list. */
   REGISTER_FARM(false, false),
   /** Empty a farm's output chests into the depot. */
   COLLECT_FARM(true, false),
   /** Stay near a farm so it keeps working. */
   RUN_FARM(true, false),
   /** Something only the player can do (pick a site, bring villagers). Waits until the player confirms. */
   NEEDS_USER(false, false),
   /** Wait at home a little before looking for work again. */
   IDLE(true, false);

   /** One-shot steps are done when their task finishes; the others are done when the world says so. */
   public final boolean oneShot;
   /** Done steps of this kind open again when the world no longer satisfies them (a tool broke, food ran out). */
   public final boolean reopens;

   StepKind(boolean oneShot, boolean reopens) {
      this.oneShot = oneShot;
      this.reopens = reopens;
   }
}
