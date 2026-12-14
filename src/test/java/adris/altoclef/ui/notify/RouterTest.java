package adris.altoclef.ui.notify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RouterTest {
   private final AtomicLong now = new AtomicLong(100_000);
   private final Recorder out = new Recorder();
   private final Router router = new Router(new ActivityLog(200, this.now::get), this.out, this.now::get);

   /** Records what the router decided. */
   static final class Recorder implements Router.Output {
      boolean clientThread = true;
      final List<ToastSpec> toasts = new ArrayList<>();
      final List<String> chat = new ArrayList<>();
      final List<String> log = new ArrayList<>();

      @Override
      public boolean onClientThread() {
         return this.clientThread;
      }

      @Override
      public void toast(ToastSpec spec) {
         this.toasts.add(spec);
      }

      @Override
      public void chat(Level level, String text) {
         this.chat.add(level + ": " + text);
      }

      @Override
      public void gameLog(ActivityEntry entry, Throwable error, String where) {
         this.log.add(entry.level() + " " + entry.flat() + (entry.count() > 1 ? " x" + entry.count() : ""));
      }

      @Override
      public int width(String text) {
         return text.length() * 6;
      }

      @Override
      public String screenKey() {
         return "H";
      }
   }

   private List<ActivityEntry> history() {
      return this.router.history().newestFirst();
   }

   private ActivityEntry newest() {
      return this.router.history().newest();
   }

   @Test
   void routineMessagesStayInTheHistory() {
      this.router.post(Level.DETAIL, "§2Refreshed inventory...", true);
      this.router.post(Level.INFO, "User Task Set: get furnace", true);
      this.router.post(Level.WARNING, "No path found", true);
      assertTrue(this.out.toasts.isEmpty(), "no toast for chatter");
      assertEquals(3, this.history().size());
      assertEquals("Refreshed inventory...", this.history().get(2).text());
      assertEquals(List.of("DETAIL Refreshed inventory...", "INFO User Task Set: get furnace", "WARNING No path found"), this.out.log);
      assertEquals(3, this.out.chat.size(), "the old chat line is offered (printed only with chatMessages)");
   }

   @Test
   void baritoneLinesSkipTheAltoClefChatLine() {
      this.router.post(Level.DETAIL, "Baritone: Pathing complete", false);
      assertTrue(this.out.chat.isEmpty());
      assertEquals(1, this.history().size());
   }

   @Test
   void aUserCommandAlwaysAnswersWithAToast() {
      this.router.userCall("@get furnace 1", () -> {
         Object inner = this.router.beginCommand("@get furnace 1");
         this.router.taskStarted(new Object(), "GetFurnaceTask");
         this.router.post(Level.DETAIL, "User Task Set: GetFurnaceTask", true);
         this.router.endCommand(inner);
      });
      assertEquals(1, this.out.toasts.size());
      ToastSpec toast = this.out.toasts.get(0);
      assertEquals(ToastSpec.COMMAND, toast.kind());
      assertEquals("@get furnace 1", toast.title());
      assertEquals("Started", toast.detail());
      assertEquals("@get furnace 1", this.newest().title());
      assertEquals("Started", this.newest().text());
      assertEquals("@get furnace 1", this.router.taskLabel());
      assertTrue(this.newest().toasted());
   }

   @Test
   void typosAreAnswered() {
      this.router.userCall("@gte dirt", () -> this.router.post(Level.WARNING, "Command gte does not exist.", true));
      ToastSpec toast = this.out.toasts.get(0);
      assertEquals(Level.WARNING, toast.level());
      assertEquals("@gte dirt", toast.title());
      assertEquals("Command gte does not exist.", toast.detail());
   }

   @Test
   void aReplyIsOneEntryAndOneToast() {
      this.router.userCall("@depot status", () -> {
         Object inner = this.router.beginCommand("@depot status");
         this.router.post(Level.INFO, "Depot: 4 double chests", true);
         this.router.post(Level.INFO, "120 free slots", true);
         this.router.endCommand(inner);
      });
      assertEquals(1, this.history().size());
      assertEquals("Depot: 4 double chests\n120 free slots", this.newest().text());
      assertEquals(1, this.out.toasts.size());
      assertEquals("+1 more", this.out.toasts.get(0).hint());
   }

   @Test
   void commandsTheBotRunsOnlyToastWarnings() {
      Object scope = this.router.beginCommand("@get dirt 10");
      this.router.post(Level.INFO, "Using the depot first", true);
      this.router.endCommand(scope);
      assertTrue(this.out.toasts.isEmpty());
      assertEquals("@get dirt 10", this.newest().title());

      scope = this.router.beginCommand("@goto nowhere");
      this.router.post(Level.WARNING, "Invalid goal", true);
      this.router.endCommand(scope);
      assertEquals(1, this.out.toasts.size());
      assertEquals(Level.WARNING, this.out.toasts.get(0).level());
   }

   @Test
   void anExplicitToastReplacesTheQuietReply() {
      this.router.userCall("@goto", () -> this.router.toast(new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, "Type a goto target first", "x y z", null), "Type a goto target first: x y z"));
      assertEquals(1, this.out.toasts.size(), "no extra 'Done' toast for @goto");
      assertEquals(Level.ATTENTION, this.out.toasts.get(0).level());
      assertEquals(List.of("ATTENTION: Type a goto target first: x y z"), this.out.chat);
   }

   @Test
   void errorsAreShortToastsWithTheFullTextInTheHistory() {
      Exception boom = new IllegalStateException("boom");
      this.router.error("Farm build crashed", boom, null);
      assertEquals(1, this.out.toasts.size());
      ToastSpec toast = this.out.toasts.get(0);
      assertEquals("Something went wrong", toast.title());
      assertEquals("See Activity on the H screen", toast.detail());
      ActivityEntry entry = this.newest();
      assertEquals(Level.ERROR, entry.level());
      assertTrue(entry.details().startsWith("java.lang.IllegalStateException: boom"), entry.details());
      assertEquals(List.of("ERROR: Farm build crashed"), this.out.chat, "chat gets one line, no stack trace");

      this.now.addAndGet(5_000);
      this.router.error("Farm build crashed", boom, null);
      assertEquals(1, this.out.toasts.size(), "the same error is not toasted again within a minute");
      assertEquals(2, entry.count());

      this.now.addAndGet(Router.ERROR_TOAST_QUIET_MS + 1);
      this.router.error("Farm build crashed", boom, null);
      assertEquals(2, this.out.toasts.size());
      assertEquals("x3", this.out.toasts.get(1).hint());

      this.router.error("Another error", null, "at somewhere");
      assertEquals(3, this.out.toasts.size(), "a different error gets its toast");
      assertEquals("at somewhere", this.newest().details());
   }

   @Test
   void errorsInsideACommandAreNotSwallowed() {
      this.router.userCall("@farm build", () -> this.router.post(Level.ERROR, "NullPointerException in FarmBuildTask", true));
      assertEquals("Something went wrong", this.out.toasts.get(0).title());
      assertEquals(1, this.out.toasts.size(), "the error answers for the command");
      assertEquals(1, this.history().size());
      assertEquals(Level.ERROR, this.history().get(0).level());
   }

   @Test
   void aTaskThatFinishesSaysDone() {
      Object scope = this.router.beginCommand("@get furnace 1");
      this.router.taskStarted("task", "GetFurnaceTask");
      this.router.endCommand(scope);
      this.now.addAndGet(5_000);
      this.router.post(Level.INFO, "Crafting furnace", true);
      this.now.addAndGet(15_419);
      this.router.taskEnding();
      this.router.taskEnded(false, "User task FINISHED. Took 20.419 seconds.");
      ToastSpec toast = this.out.toasts.get(this.out.toasts.size() - 1);
      assertEquals(ToastSpec.TASK, toast.kind());
      assertEquals(Level.SUCCESS, toast.level());
      assertEquals("Done: @get furnace 1", toast.title());
      assertEquals("Finished in 20 s", toast.detail());
      assertEquals("Done: @get furnace 1", this.newest().title());
      assertTrue(this.out.chat.contains("INFO: User task FINISHED. Took 20.419 seconds."));
      assertNull(this.router.taskLabel());
   }

   @Test
   void theLastWordIsTheOutcome() {
      this.router.taskStarted("task", "DepotStoreTask");
      this.now.addAndGet(30_000);
      this.router.taskEnding();
      this.router.post(Level.INFO, "Stored 120 items in the depot (40 free slots left).", true);
      this.router.taskEnded(false, null);
      ToastSpec toast = this.out.toasts.get(0);
      assertEquals("Done: DepotStoreTask", toast.title(), "no command: named after the task");
      assertEquals("Stored 120 items in the depot (40 free slots left).", toast.detail());

      this.router.taskStarted("farm", "@farm build");
      this.router.post(Level.WARNING, "Farm build: out of trapdoors. Run @farm gather", true);
      this.now.addAndGet(100);
      this.router.taskEnding();
      this.router.taskEnded(false, null);
      ToastSpec stopped = this.out.toasts.get(1);
      assertEquals(Level.WARNING, stopped.level());
      assertEquals("Stopped: @farm build", stopped.title());
   }

   @Test
   void aConfirmationWhileFinishingBecomesTheOutcome() {
      this.router.taskStarted("hunt", "@hunt cow 3");
      this.now.addAndGet(9_000);
      this.router.taskEnding();
      this.router.notice(Level.INFO, "Hunted 3 cows.");
      assertTrue(this.out.toasts.isEmpty(), "no separate toast");
      this.router.taskEnded(false, null);
      assertEquals(1, this.out.toasts.size());
      assertEquals("Hunted 3 cows.", this.out.toasts.get(0).detail());
   }

   @Test
   void aToastJustBeforeTheEndTakesItsPlace() {
      this.router.taskStarted("store", "@depot store");
      this.router.toast(new ToastSpec(ToastSpec.ATTENTION, Level.ATTENTION, "Depot full (12 items left)", "Run @depot expand 2", null), "x");
      this.router.post(Level.WARNING, "The depot is full (12 items left to store).", true);
      this.now.addAndGet(200);
      this.router.taskEnding();
      this.router.taskEnded(false, null);
      assertEquals(1, this.out.toasts.size(), "the 'Depot full' toast says it all");
      assertEquals("Stopped: @depot store", this.newest().title(), "the end is still in the history");
   }

   @Test
   void stoppedTasksStayQuiet() {
      this.router.taskStarted("t", "@get dirt 64");
      this.now.addAndGet(3_000);
      this.router.taskEnding();
      this.router.taskEnded(true, null);
      assertTrue(this.out.toasts.isEmpty());
      assertEquals("Stopped @get dirt 64 after 3 s", this.newest().text());
      assertEquals(Level.DETAIL, this.newest().level());
      this.router.taskEnded(true, null);
      assertEquals(1, this.history().size(), "ending twice records once");
   }

   @Test
   void chainsReportEachTask() {
      this.router.taskStarted("a", "@get dirt 10");
      this.now.addAndGet(10_000);
      this.router.taskEnding();
      Object next = this.router.beginCommand("@goto 0 0");
      this.router.taskStarted("b", "GotoTask");
      this.router.endCommand(next);
      assertEquals("Done: @get dirt 10", this.out.toasts.get(0).title());
      assertEquals("@goto 0 0", this.router.taskLabel());
   }

   @Test
   void replacedAndResumedTasks() {
      this.router.taskStarted("a", "@get dirt 10");
      this.router.taskStarted("b", "@goto 0 0");
      assertEquals("Stopped @get dirt 10 (replaced by @goto 0 0)", this.newest().text());
      assertTrue(this.out.toasts.isEmpty());
      int size = this.history().size();
      this.router.taskStarted("b", "@unpause");
      assertEquals(size, this.history().size(), "the same task again (unpause) is not a new task");
      assertEquals("@goto 0 0", this.router.taskLabel());
      this.router.taskIdle();
      assertNull(this.router.taskLabel());
   }

   @Test
   void noticesOutsideCommandsAreToastsOfTheirOwn() {
      this.router.notice(Level.INFO, "Type a goto target first: x y z, x z, y, or a dimension");
      ToastSpec toast = this.out.toasts.get(0);
      assertEquals("Type a goto target first", toast.title());
      assertEquals("x y z, x z, y, or a dimension", toast.detail());
      assertEquals("Type a goto target first: x y z, x z, y, or a dimension", this.newest().text());
   }

   @Test
   void offTheClientThreadThereAreNoScopes() {
      this.out.clientThread = false;
      assertNull(this.router.beginCommand("@x"));
      this.router.userCall("@y", () -> this.router.post(Level.INFO, "from a worker thread", true));
      assertTrue(this.out.toasts.isEmpty());
      assertEquals("from a worker thread", this.newest().text());
      assertNull(this.router.currentCommandLabel());
   }

   @Test
   void unbalancedScopesRecover() {
      Object outer = this.router.beginCommand("@outer");
      this.router.beginCommand("@inner");
      this.router.endCommand(outer);
      assertNull(this.router.currentCommandLabel(), "ending the outer scope closes what was left open");
      this.router.endCommand("not a scope");
      this.router.endCommand(null);
      this.router.post(Level.INFO, "after", true);
      assertEquals("after", this.newest().text());
   }

   @Test
   void repeatsAreLoggedSparingly() {
      for (int i = 0; i < 12; i++) {
         this.router.post(Level.WARNING, "Stuck", true);
      }

      assertEquals(List.of("WARNING Stuck", "WARNING Stuck x10"), this.out.log);
      assertTrue(Router.shouldLog(1) && Router.shouldLog(10) && Router.shouldLog(1000));
      assertFalse(Router.shouldLog(2) || Router.shouldLog(11) || Router.shouldLog(20) || Router.shouldLog(0));
   }

   @Test
   void anErrorAnswersForTheCommandItHappenedIn() {
      this.router.userCall("@unpause", () -> this.router.error("Stored task is null!", null, "at X"));
      assertEquals(1, this.out.toasts.size(), "only the error toast, no \"@unpause / Done\" after it");
      assertEquals(ToastSpec.ERROR, this.out.toasts.get(0).kind());
      this.router.userCall("@depot status", () -> {
         this.router.post(Level.INFO, "Depot: 2 chests", true);
         this.router.error("Could not read a chest", null, "at Y");
      });
      assertEquals(3, this.out.toasts.size(), "a command that said something still gets its reply toast");
      assertEquals("Depot: 2 chests", this.out.toasts.get(2).detail());
   }
}
