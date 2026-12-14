package adris.altoclef.ui.notify;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Keeps AltoClef's toasts to at most {@code max} on screen, one per kind. A toast of a kind that is still showing is
 * updated in place (the caller does that); a new kind pushes out the oldest when the stack is full. Generic and pure
 * Java so the rule can be unit tested.
 */
public final class ToastSlots<T> {
   private final int max;
   /** Oldest first. */
   private final LinkedHashMap<String, T> live = new LinkedHashMap<>();

   public ToastSlots(int max) {
      if (max < 1) {
         throw new IllegalArgumentException("max must be at least 1");
      }

      this.max = max;
   }

   public synchronized T get(String key) {
      return this.live.get(key);
   }

   /**
    * Register {@code toast} as the newest under {@code key}. Returns the toasts to hide (oldest first): a previous toast
    * under the same key, and the oldest ones while more than {@code max} would be showing.
    */
   public synchronized List<T> admit(String key, T toast) {
      List<T> evicted = new ArrayList<>();
      T previous = this.live.remove(key);
      if (previous != null && previous != toast) {
         evicted.add(previous);
      }

      while (this.live.size() >= this.max) {
         Iterator<Map.Entry<String, T>> it = this.live.entrySet().iterator();
         evicted.add(it.next().getValue());
         it.remove();
      }

      this.live.put(key, toast);
      return evicted;
   }

   /** An updated toast counts as the newest again. */
   public synchronized void touch(String key) {
      T toast = this.live.remove(key);
      if (toast != null) {
         this.live.put(key, toast);
      }
   }

   /** Forget toasts that are gone (hidden, finished, or cleared by Minecraft). */
   public synchronized void prune(Predicate<T> gone) {
      this.live.values().removeIf(gone);
   }

   /** Forget every toast and return them (oldest first), e.g. to hide them all. */
   public synchronized List<T> drain() {
      List<T> all = new ArrayList<>(this.live.values());
      this.live.clear();
      return all;
   }

   public synchronized void remove(String key, T toast) {
      this.live.remove(key, toast);
   }

   public synchronized int size() {
      return this.live.size();
   }

   /** Keys, oldest first. */
   public synchronized List<String> keys() {
      return new ArrayList<>(this.live.keySet());
   }

   public int max() {
      return this.max;
   }
}
