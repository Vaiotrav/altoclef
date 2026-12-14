package adris.altoclef.autopilot.core;

/** Hand-made snapshots for tests. */
final class Worlds {
   private Worlds() {
   }

   static Snapshot fresh() {
      Snapshot s = new Snapshot();
      s.now = 1_000_000L;
      return s;
   }

   static Snapshot with(Snapshot s, String item, int count) {
      s.inventory.merge(item, count, Integer::sum);
      return s;
   }

   static Snapshot wearing(Snapshot s, String tier) {
      s.armor.put("head", tier + "_helmet");
      s.armor.put("chest", tier + "_chestplate");
      s.armor.put("legs", tier + "_leggings");
      s.armor.put("feet", tier + "_boots");
      return s;
   }
}
