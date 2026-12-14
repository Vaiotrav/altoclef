package adris.altoclef.smartget.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FetchAmountsTest {
   @Test
   void unstackablesDefaultToOne() {
      assertEquals(1, FetchAmounts.defaultAmount(1, 1, 0), "one wooden pickaxe");
      assertEquals(1, FetchAmounts.defaultAmount(1, 7, 0), "seven swords: still one");
      assertEquals(1, FetchAmounts.defaultAmount(1, 0, 3));
   }

   @Test
   void stackablesDefaultToWhatIsThereUpToAStack() {
      assertEquals(10, FetchAmounts.defaultAmount(64, 10, 0));
      assertEquals(64, FetchAmounts.defaultAmount(64, 72, 0), "72 coal: one stack");
      assertEquals(16, FetchAmounts.defaultAmount(16, 40, 0), "ender pearls stack to 16");
      assertEquals(3, FetchAmounts.defaultAmount(16, 3, 0));
   }

   @Test
   void unknownContainersMayHoldMore() {
      assertEquals(64, FetchAmounts.defaultAmount(64, 0, 2), "never opened: ask for a stack, the fetch looks");
      assertEquals(1, FetchAmounts.defaultAmount(64, 0, 0), "known empty: the fetch reports none");
   }

   @Test
   void askingForMoreThanThereTakesWhatIsThereAndSaysSo() {
      FetchAmounts.Decision d = FetchAmounts.decide(64, 1, 0);
      assertEquals(1, d.take());
      assertTrue(d.shortfall());
      assertEquals("The depot has only 1 wooden pickaxe (you asked for 64): taking 1.", d.shortfallText("wooden pickaxe"));
   }

   @Test
   void enoughInTheDepot() {
      FetchAmounts.Decision d = FetchAmounts.decide(5, 72, 0);
      assertEquals(5, d.take());
      assertFalse(d.shortfall());
      assertEquals("", d.shortfallText("coal"));
   }

   @Test
   void noneInTheDepot() {
      FetchAmounts.Decision d = FetchAmounts.decide(3, 0, 0);
      assertEquals(0, d.take());
      assertEquals("The depot has no diamond.", d.shortfallText("diamond"));
   }

   @Test
   void unopenedContainersKeepTheRequest() {
      FetchAmounts.Decision d = FetchAmounts.decide(10, 2, 1);
      assertEquals(10, d.take());
      assertFalse(d.shortfall());
   }
}
