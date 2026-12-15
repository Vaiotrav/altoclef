package adris.altoclef.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The one-time clean-up of keys saved by older versions. Pure, unit-tested.
 *
 * <ol>
 *    <li>Old server keys were the address as typed ("mp:Play.Example.com:25565"): each is linked to today's form.</li>
 *    <li>Old versions keyed a Realm by its current IP address, which changes on every join, so one Realm left several
 *    {@code mp:<ip>} keys. When there are two or more such keys they are one world: they are merged into the key with
 *    the newest depot (or the newest data when no key has a depot). That key is the "old Realm" group, linked to the Realm
 *    the first time the player joins one.</li>
 * </ol>
 */
public final class LegacyMigration {
   private LegacyMigration() {
   }

   public record Link(String from, String to) {
   }

   /** Links to make, and the key holding the merged old-address data (null when there was nothing to group). */
   public record Plan(List<Link> links, String legacyGroup) {
   }

   /**
    * @param keys      every key that has data in any store
    * @param depotTime key -> newest depot setAt (only keys with a depot)
    * @param anyTime   key -> newest change of any kind (may be 0)
    */
   public static Plan plan(Iterable<String> keys, Map<String, Long> depotTime, Map<String, Long> anyTime) {
      List<Link> links = new ArrayList<>();
      TreeSet<String> ipKeys = new TreeSet<>();
      for (String k : new TreeSet<>(toList(keys))) {
         String n = WorldKeys.normalize(k);
         if (!n.equals(k)) {
            links.add(new Link(k, n));
         }

         if (WorldKeys.isIpKey(n)) {
            ipKeys.add(n);
         }
      }

      if (ipKeys.size() < 2) {
         return new Plan(links, null);
      }

      String best = null;
      boolean anyDepot = ipKeys.stream().anyMatch(k -> newest(k, depotTime) != null);
      long bestTime = Long.MIN_VALUE;
      for (String k : ipKeys) {
         Long t = newest(k, anyDepot ? depotTime : anyTime);
         long time = t == null ? Long.MIN_VALUE + 1 : t;
         if (best == null || time > bestTime) {
            best = k;
            bestTime = time;
         }
      }

      for (String k : ipKeys) {
         if (!k.equals(best)) {
            links.add(new Link(k, best));
         }
      }

      return new Plan(links, best);
   }

   private static List<String> toList(Iterable<String> keys) {
      List<String> out = new ArrayList<>();
      keys.forEach(out::add);
      return out;
   }

   /** The newest time among raw keys that normalize to {@code key}. */
   private static Long newest(String key, Map<String, Long> times) {
      Long best = null;
      for (Map.Entry<String, Long> e : times.entrySet()) {
         if (WorldKeys.normalize(e.getKey()).equals(key) && e.getValue() != null && (best == null || e.getValue() > best)) {
            best = e.getValue();
         }
      }

      return best;
   }
}
