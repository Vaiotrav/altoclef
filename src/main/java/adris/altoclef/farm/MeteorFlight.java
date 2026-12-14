package adris.altoclef.farm;

import adris.altoclef.Debug;
import java.lang.reflect.Method;

/**
 * Optional bridge to Meteor Client's "flight" module, by reflection (no compile-time dependency).
 * Uses {@code Modules.get().get("flight")}, {@code Module.isActive()} and {@code Module.toggle()}.
 * Only {@code @farm build} uses it, to fly up to the farm and land on the access pillar; it is switched off again
 * right after (and on stop). NoFall is never touched.
 */
public final class MeteorFlight {
   private static Object module;
   private static Method isActive;
   private static Method toggle;
   private static boolean looked;
   private static boolean enabledByUs;

   private MeteorFlight() {
   }

   private static synchronized boolean lookup() {
      if (!looked) {
         looked = true;
         try {
            Class<?> modules = Class.forName("meteordevelopment.meteorclient.systems.modules.Modules");
            Object inst = modules.getMethod("get").invoke(null);
            Object flight = modules.getMethod("get", String.class).invoke(inst, "flight");
            if (flight != null) {
               isActive = flight.getClass().getMethod("isActive");
               toggle = flight.getClass().getMethod("toggle");
               module = flight;
            }
         } catch (Throwable t) {
            Debug.logInternal("Meteor flight not available: " + t);
            module = null;
         }
      }

      return module != null;
   }

   public static boolean available() {
      return lookup();
   }

   public static boolean isOn() {
      if (!lookup()) {
         return false;
      }

      try {
         return (Boolean)isActive.invoke(module);
      } catch (Throwable t) {
         return false;
      }
   }

   /** Turn flight on/off. Returns false if Meteor isn't there or the call failed. */
   public static boolean set(boolean on) {
      if (!lookup()) {
         return false;
      }

      try {
         if (isOn() != on) {
            toggle.invoke(module);
         }

         enabledByUs = on;
         return isOn() == on;
      } catch (Throwable t) {
         Debug.logWarning("Could not toggle Meteor flight: " + t);
         return false;
      }
   }

   /** Switch flight off again if we turned it on. */
   public static void releaseIfOurs() {
      if (enabledByUs) {
         set(false);
         enabledByUs = false;
      }
   }
}
