package adris.altoclef.smartget.plan;

/**
 * How many to fetch from the depot. A fetch takes what the depot has and stops; it never gathers.
 *
 * <ul>
 *    <li>Unstackable items (tools, armor, weapons: stack size 1) default to 1.</li>
 *    <li>Everything else defaults to what the depot holds, up to one stack.</li>
 *    <li>Asking for more than the depot holds takes what is there and says so.</li>
 * </ul>
 */
public final class FetchAmounts {
   private FetchAmounts() {
   }

   /**
    * The default amount for an item with this stack size when the depot holds {@code inDepot} (as far as it knows;
    * {@code unknownContainers} were never opened, so there may be more).
    */
   public static int defaultAmount(int maxStackSize, int inDepot, int unknownContainers) {
      int stack = Math.max(1, maxStackSize);
      if (stack == 1) {
         return 1;
      }

      if (inDepot <= 0) {
         // Nothing known: a stack if unopened containers might hold some, else 1 (the fetch will report "none").
         return unknownContainers > 0 ? stack : 1;
      }

      return Math.min(inDepot, stack);
   }

   /** What a fetch of {@code requested} will try to take: all of it, but no more than the depot is known to hold. */
   public record Decision(int take, int requested, int inDepot, boolean shortfall) {
      /** For the player: empty when the depot has enough. */
      public String shortfallText(String itemName) {
         if (!this.shortfall) {
            return "";
         }

         return this.inDepot <= 0
            ? "The depot has no " + itemName + "."
            : "The depot has only " + this.inDepot + " " + itemName + " (you asked for " + this.requested + "): taking " + this.take + ".";
      }
   }

   /**
    * Decides a fetch. When some containers were never opened the depot may hold more than it knows, so the request is
    * kept (the fetch looks in them); otherwise it is cut to what the depot holds.
    */
   public static Decision decide(int requested, int inDepot, int unknownContainers) {
      int want = Math.max(1, requested);
      int have = Math.max(0, inDepot);
      if (have >= want) {
         return new Decision(want, want, have, false);
      }

      if (unknownContainers > 0) {
         return new Decision(want, want, have, false);
      }

      return new Decision(have, want, have, true);
   }
}
