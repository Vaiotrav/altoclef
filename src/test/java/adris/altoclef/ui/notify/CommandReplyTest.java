package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CommandReplyTest {
   @Test
   void userCommandThatStartsATaskSaysStarted() {
      CommandReply reply = new CommandReply("@get furnace 1", true);
      reply.markStartedTask();
      assertTrue(reply.reports());
      assertEquals("Started", reply.historyText());
      ToastSpec toast = reply.toast();
      assertEquals(ToastSpec.COMMAND, toast.kind());
      assertEquals(Level.INFO, toast.level());
      assertEquals("@get furnace 1", toast.title());
      assertEquals("Started", toast.detail());
      assertNull(toast.hint());
   }

   @Test
   void silentUserCommandSaysDone() {
      CommandReply reply = new CommandReply("@pause", true);
      assertEquals("Done", reply.historyText());
      assertEquals("Done", reply.toast().detail());
   }

   @Test
   void replyLinesBecomeOneToast() {
      CommandReply reply = new CommandReply("§a@depot status", true);
      reply.add(Level.INFO, "Depot: 4 double chests at 10 64 -3\n\n  §712 free slots");
      reply.add(Level.WARNING, "2 chests are not reachable");
      assertEquals("@depot status", reply.label());
      assertEquals(List.of("Depot: 4 double chests at 10 64 -3", "  12 free slots", "2 chests are not reachable"), reply.lines());
      assertEquals(Level.WARNING, reply.level());
      assertEquals("Depot: 4 double chests at 10 64 -3\n  12 free slots\n2 chests are not reachable", reply.historyText());
      ToastSpec toast = reply.toast();
      assertEquals(Level.WARNING, toast.level());
      assertEquals("Depot: 4 double chests at 10 64 -3", toast.detail());
      assertEquals("+2 more", toast.hint());
   }

   @Test
   void botCommandsOnlyToastWarnings() {
      CommandReply quiet = new CommandReply("@get dirt 10", false);
      quiet.markStartedTask();
      assertFalse(quiet.reports(), "a queued command that only starts its task says nothing");
      assertNull(quiet.historyText());
      assertNull(quiet.toast());

      CommandReply info = new CommandReply("@depot store", false);
      info.add(Level.INFO, "Storing 64 items");
      assertEquals("Storing 64 items", info.historyText());
      assertNull(info.toast(), "info from a command the bot ran stays in the history");

      CommandReply warn = new CommandReply("@goto 1 2 3", false);
      warn.add(Level.WARNING, "Invalid goal");
      assertEquals(Level.WARNING, warn.toast().level());
   }

   @Test
   void outerCommandStaysQuietWhenAToastAlreadyAnswered() {
      CommandReply reply = new CommandReply("@goto", true);
      reply.markChildReported();
      assertFalse(reply.reports());
      reply.add(Level.INFO, "but this line still counts");
      assertTrue(reply.reports());
      assertEquals("but this line still counts", reply.toast().detail());
   }

   @Test
   void blankRepliesAreDropped() {
      CommandReply reply = new CommandReply("@coords", true);
      reply.add(Level.INFO, "   ");
      reply.add(Level.INFO, null);
      assertTrue(reply.isEmpty());
      assertEquals(Level.INFO, reply.level());
   }

   @Test
   void noLabelNoReport() {
      CommandReply reply = new CommandReply(null, true);
      reply.add(Level.INFO, "text");
      assertFalse(reply.reports());
      assertNull(reply.toast());
   }

   @Test
   void toastSpecDefaults() {
      ToastSpec spec = ToastSpec.of(Level.ERROR, "§cBoom", null);
      assertEquals(ToastSpec.ERROR, spec.kind());
      assertEquals("Boom", spec.title());
      assertEquals("", spec.detail());
      assertEquals(ToastSpec.ATTENTION, ToastSpec.of(Level.ATTENTION, "a", "b").kind());
      assertEquals(ToastSpec.TASK, ToastSpec.of(Level.SUCCESS, "a", "b").kind());
      assertEquals(ToastSpec.INFO, ToastSpec.of(Level.WARNING, "a", "b").kind());
      assertEquals(Level.INFO, new ToastSpec(null, null, "a", "b", null).level());
   }
}
