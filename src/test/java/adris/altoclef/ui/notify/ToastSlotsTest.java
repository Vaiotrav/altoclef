package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ToastSlotsTest {
   @Test
   void atMostThreeAndTheOldestGoes() {
      ToastSlots<String> slots = new ToastSlots<>(ToastLayout.MAX_VISIBLE);
      assertEquals(3, slots.max());
      assertTrue(slots.admit("command", "c1").isEmpty());
      assertTrue(slots.admit("task", "t1").isEmpty());
      assertTrue(slots.admit("error", "e1").isEmpty());
      assertEquals(List.of("c1"), slots.admit("attention", "a1"));
      assertEquals(List.of("task", "error", "attention"), slots.keys());
      assertNull(slots.get("command"));
   }

   @Test
   void sameKindReplacesItsToast() {
      ToastSlots<String> slots = new ToastSlots<>(3);
      slots.admit("command", "c1");
      slots.admit("task", "t1");
      assertEquals(List.of("c1"), slots.admit("command", "c2"));
      assertEquals(List.of("task", "command"), slots.keys());
      assertEquals("c2", slots.get("command"));
      assertTrue(slots.admit("command", "c2").isEmpty(), "admitting the same toast again evicts nothing");
   }

   @Test
   void touchMakesItTheNewest() {
      ToastSlots<String> slots = new ToastSlots<>(3);
      slots.admit("a", "1");
      slots.admit("b", "2");
      slots.admit("c", "3");
      slots.touch("a");
      assertEquals(List.of("2"), slots.admit("d", "4"));
      assertEquals(List.of("c", "a", "d"), slots.keys());
   }

   @Test
   void pruneRemoveAndDrain() {
      ToastSlots<String> slots = new ToastSlots<>(3);
      slots.admit("a", "gone");
      slots.admit("b", "live");
      slots.prune(t -> t.equals("gone"));
      assertEquals(List.of("b"), slots.keys());
      slots.remove("b", "other");
      assertEquals(1, slots.size());
      slots.remove("b", "live");
      assertEquals(0, slots.size());
      slots.admit("x", "1");
      slots.admit("y", "2");
      assertEquals(List.of("1", "2"), slots.drain());
      assertEquals(0, slots.size());
      assertThrows(IllegalArgumentException.class, () -> new ToastSlots<String>(0));
   }
}
