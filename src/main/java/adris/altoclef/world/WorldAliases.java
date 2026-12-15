package adris.altoclef.world;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "This old key is that world": alias -> key. Lookups follow chains (a -> b -> c) and never loop. Pure, unit-tested.
 */
public final class WorldAliases {
   private final Map<String, String> map;

   public WorldAliases(Map<String, String> backing) {
      this.map = backing == null ? new LinkedHashMap<>() : backing;
   }

   public Map<String, String> map() {
      return this.map;
   }

   /** The key data is filed under for {@code key}: itself, or what its alias chain ends at. */
   public String resolve(String key) {
      String k = key;
      Set<String> seen = new HashSet<>();
      while (k != null && this.map.containsKey(k) && seen.add(k)) {
         k = this.map.get(k);
      }

      return k;
   }

   public boolean isAlias(String key) {
      return this.map.containsKey(key);
   }

   /**
    * Record that {@code from} is the world {@code to}. Returns false (and changes nothing) when that would make a loop or
    * when they are already the same world.
    */
   public boolean link(String from, String to) {
      if (from == null || to == null) {
         return false;
      }

      String target = this.resolve(to);
      if (from.equals(target) || this.resolve(from).equals(target)) {
         return false;
      }

      this.map.put(from, target);
      // Keep chains short: whatever pointed at "from" now points at the target directly.
      for (Map.Entry<String, String> e : this.map.entrySet()) {
         if (e.getValue().equals(from)) {
            e.setValue(target);
         }
      }

      return true;
   }

   /** Remove the alias {@code from} (the key is its own world again). */
   public boolean unlink(String from) {
      return this.map.remove(from) != null;
   }

   /** Remove every alias that leads to {@code key} (when that world is forgotten). */
   public List<String> unlinkAllTo(String key) {
      List<String> removed = new ArrayList<>();
      for (String a : new ArrayList<>(this.map.keySet())) {
         if (key.equals(this.resolve(a))) {
            removed.add(a);
         }
      }

      removed.forEach(this.map::remove);
      return removed;
   }

   /** Aliases that lead to {@code key}. */
   public List<String> aliasesOf(String key) {
      List<String> out = new ArrayList<>();
      for (String a : this.map.keySet()) {
         if (key.equals(this.resolve(a))) {
            out.add(a);
         }
      }

      return out;
   }
}
