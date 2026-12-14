package adris.altoclef.autopilot.core;

import java.util.Map;

/** Decides from a {@link Snapshot} whether a step's goal is already met ("done"), and how far along it is. */
public final class StepCheck {
   private StepCheck() {
   }

   /**
    * True when the world already satisfies the step. {@code wasDone}: the step was done before; steps that can come
    * undone (food) then use their lower "reopen" bar, so the bot does not run off for food after every bite.
    */
   public static boolean satisfied(StepSpec spec, Snapshot s, boolean wasDone) {
      if (spec == null || spec.kind == null) {
         return false;
      }

      return switch (spec.kind) {
         case GET -> haveAll(spec.items, s, false);
         case GATHER -> haveAll(spec.items, s, true);
         case DEPOT_TAKE -> haveAll(spec.items, s, false);
         case EQUIP_ARMOR -> Tiers.wornArmorTier(s.armor) >= Tiers.tierByName(spec.arg("tier"));
         case FOOD -> s.foodUnits >= (wasDone ? spec.intArg("reopenBelow", spec.intArg("units", 20) / 2) : spec.intArg("units", 20));
         case PLACE_BED -> s.spawnBedKnown;
         case SLEEP -> !s.isNight() || !"overworld".equals(s.dimension);
         case SET_HOME -> s.baseSet;
         case DEPOT_SETUP -> s.depotExists;
         case FURNACE_BANK -> s.furnaceBankExists;
         case CRAFTING_CORNER -> s.craftingTableNearBase;
         case LIGHT_AREA -> s.darkSpotsNearBase == 0;
         case SMELT -> {
            String out = spec.arg("output");
            yield out != null && s.haveWithDepot(out) >= spec.intArg("target", Integer.MAX_VALUE);
         }
         case BUILD_PROJECT -> {
            Snapshot.ProjectView p = s.projects.get(spec.arg("project"));
            yield p != null && p.built;
         }
         case REGISTER_FARM -> {
            Snapshot.FarmView f = s.farms.get(spec.arg("farm"));
            yield f != null && f.registered;
         }
         case NEEDS_USER -> {
            String flag = spec.arg("flag");
            yield flag != null && s.flags.contains(flag);
         }
         case DEPOT_STORE, DEPOT_SORT, COLLECT_FARM, RUN_FARM, IDLE -> false;
      };
   }

   private static boolean haveAll(Map<String, Integer> items, Snapshot s, boolean withDepot) {
      for (Map.Entry<String, Integer> e : items.entrySet()) {
         if (have(e.getKey(), s, withDepot) < e.getValue()) {
            return false;
         }
      }

      return true;
   }

   /** Count, where a tool or armor piece is also covered by a better one of the same kind. */
   public static int have(String name, Snapshot s, boolean withDepot) {
      String kind = Tiers.toolKind(name);
      if (kind != null && Tiers.toolTier(name) > Tiers.NONE) {
         int n = 0;
         for (Map.Entry<String, Integer> e : s.inventory.entrySet()) {
            if (kind.equals(Tiers.toolKind(e.getKey())) && Tiers.toolTier(e.getKey()) >= Tiers.toolTier(name)) {
               n += Math.max(0, e.getValue());
            }
         }

         return n;
      }

      String slot = Tiers.armorSlot(name);
      if (slot != null) {
         int n = 0;
         String worn = s.armor.get(slot);
         if (worn != null && Tiers.armorTier(worn) >= Tiers.armorTier(name)) {
            n++;
         }

         for (Map.Entry<String, Integer> e : s.inventory.entrySet()) {
            if (slot.equals(Tiers.armorSlot(e.getKey())) && Tiers.armorTier(e.getKey()) >= Tiers.armorTier(name)) {
               n += Math.max(0, e.getValue());
            }
         }

         return n;
      }

      return withDepot ? s.haveWithDepot(name) : s.have(name);
   }

   /** 0..1, how far the world is towards this step (for progress bars). One-shot steps report 0 until done. */
   public static double fraction(StepSpec spec, Snapshot s) {
      if (spec == null || spec.kind == null) {
         return 0.0;
      }

      switch (spec.kind) {
         case GET, GATHER, DEPOT_TAKE: {
            long need = 0;
            long got = 0;
            for (Map.Entry<String, Integer> e : spec.items.entrySet()) {
               need += e.getValue();
               got += Math.min(e.getValue(), have(e.getKey(), s, spec.kind == StepKind.GATHER));
            }

            return need <= 0 ? 1.0 : (double)got / need;
         }
         case EQUIP_ARMOR:
            return Tiers.piecesAtLeast(s.armor, Tiers.tierByName(spec.arg("tier"))) / 4.0;
         case FOOD: {
            int units = Math.max(1, spec.intArg("units", 20));
            return Math.min(1.0, s.foodUnits / (double)units);
         }
         case SMELT: {
            int target = Math.max(1, spec.intArg("target", 1));
            int start = spec.intArg("startCount", 0);
            String out = spec.arg("output");
            int have = out == null ? 0 : s.haveWithDepot(out);
            return Math.max(0.0, Math.min(1.0, (have - start) / (double)Math.max(1, target - start)));
         }
         default:
            return satisfied(spec, s, false) ? 1.0 : 0.0;
      }
   }
}
