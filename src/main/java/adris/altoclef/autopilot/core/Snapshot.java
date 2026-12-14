package adris.altoclef.autopilot.core;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the planner knows about the world at one moment, without Minecraft classes. The game adapter fills it from the
 * player, the depot and the saved state; tests fill it by hand.
 */
public final class Snapshot {
   public long now;
   /** Bare item id -> count in the player inventory (armor slots not included). */
   public Map<String, Integer> inventory = new LinkedHashMap<>();
   /** Bare item id -> count in the depot (best known). */
   public Map<String, Integer> depot = new LinkedHashMap<>();
   /** Armor slot ("head", "chest", "legs", "feet") -> worn bare item id. */
   public Map<String, String> armor = new LinkedHashMap<>();
   /** Bare item id -> lowest remaining durability (0..1) among the player's damageable stacks of it. */
   public Map<String, Double> durability = new LinkedHashMap<>();
   public float health = 20.0F;
   public float maxHealth = 20.0F;
   public int hunger = 20;
   /** Food points the inventory can give (AltoClef's food score). */
   public int foodUnits;
   /** 0..23999, overworld clock. */
   public int timeOfDay = 1000;
   public String dimension = "overworld";
   public boolean depotExists;
   public boolean depotCanSort;
   public boolean furnaceBankExists;
   public int furnaceCount;
   public boolean baseSet;
   public boolean craftingTableNearBase;
   /** Known bed that holds the spawn point. */
   public boolean spawnBedKnown;
   /** Dark spawnable spots near the base; -1 when not scanned yet. */
   public int darkSpotsNearBase = -1;
   public int emptySlots = 36;
   public boolean hostilesNear;
   public boolean projectsAvailable;
   public boolean generatorsAvailable;
   /** Farm id -> state. */
   public Map<String, FarmView> farms = new LinkedHashMap<>();
   /** Project id -> state. */
   public Map<String, ProjectView> projects = new LinkedHashMap<>();
   /** Items AltoClef can't get by itself (the player has to bring them). */
   public Set<String> unobtainable = new LinkedHashSet<>();
   /** Flags the user confirmed (e.g. "farm-site:creeper"). */
   public Set<String> flags = new LinkedHashSet<>();
   public long lastDepotSortMs;

   public int have(String name) {
      return ItemNames.count(this.inventory, name);
   }

   public int haveWithDepot(String name) {
      return ItemNames.count(this.inventory, name) + ItemNames.count(this.depot, name);
   }

   public boolean isNight() {
      return isNight(this.timeOfDay);
   }

   /** Night as far as beds are concerned (players can sleep from 12542 to 23459). */
   public static boolean isNight(int timeOfDay) {
      int t = Math.floorMod(timeOfDay, 24000);
      return t >= 12542 && t <= 23459;
   }

   public int worstToolDurabilityPercent(String kind) {
      double worst = 1.0;
      boolean any = false;
      for (Map.Entry<String, Double> e : this.durability.entrySet()) {
         if (kind.equals(Tiers.toolKind(e.getKey())) && this.have(e.getKey()) > 0) {
            worst = Math.min(worst, e.getValue());
            any = true;
         }
      }

      return any ? (int)Math.round(worst * 100) : 100;
   }

   /** One farm, as the planner sees it. */
   public static final class FarmView {
      public String id;
      public String name;
      public boolean built;
      public boolean registered;
      public long lastCollectedMs;
      public int collectEveryMinutes = 60;
      public int containers;

      public boolean due(long now) {
         return this.registered && this.containers > 0 && now - this.lastCollectedMs >= this.collectEveryMinutes * 60_000L;
      }

      public long minutesOverdue(long now) {
         return Math.max(0L, (now - this.lastCollectedMs) / 60_000L - this.collectEveryMinutes);
      }
   }

   /** One project (schematic to build), as the planner sees it. */
   public static final class ProjectView {
      public String id;
      public String name;
      public Map<String, Integer> materials = new LinkedHashMap<>();
      public boolean built;
      public boolean placed;
      public String category;
      public java.util.List<String> requirements = new java.util.ArrayList<>();
   }
}
