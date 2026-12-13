package adris.altoclef.commandsystem;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.chains.UserTaskChain;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

/**
 * Runs AltoClef commands one after another.
 *
 * <p>A queued command counts as finished when its own finish callback fires, when it fails to parse, or when the
 * user task chain goes idle (covers pause/resume and a manual command that replaced it). {@code @stop} clears the
 * queue. Lines are stored without the command prefix.</p>
 *
 * <p>Reusable from code: {@code CommandQueue.getInstance().add("get dirt 64")}.</p>
 */
public final class CommandQueue {
   private static final CommandQueue INSTANCE = new CommandQueue();
   private final LinkedList<String> pending = new LinkedList<>();
   private String current;
   private boolean currentDone;
   private int ticksSinceStart;
   private int generation;
   private int version;
   private boolean subscribed;

   private CommandQueue() {
   }

   public static CommandQueue getInstance() {
      return INSTANCE;
   }

   /** Hook the queue into the client tick. Safe to call more than once. */
   public synchronized void init() {
      if (!this.subscribed) {
         this.subscribed = true;
         EventBus.subscribe(ClientTickEvent.class, evt -> this.tick());
      }
   }

   public static String stripPrefix(String line) {
      String s = line.strip();
      AltoClef mod = AltoClef.getInstance();
      String prefix = mod != null && mod.getModSettings() != null ? mod.getModSettings().getCommandPrefix() : "@";

      while (!prefix.isEmpty() && s.startsWith(prefix)) {
         s = s.substring(prefix.length()).strip();
      }

      return s;
   }

   public synchronized void add(String line) {
      String s = stripPrefix(line);
      if (!s.isEmpty()) {
         this.pending.add(s);
         this.version++;
      }
   }

   public synchronized void addAll(Collection<String> lines) {
      lines.forEach(this::add);
   }

   /** Drop everything, including the running entry (its task is left alone; @stop stops it). */
   public synchronized void clear() {
      if (!this.pending.isEmpty() || this.current != null) {
         this.pending.clear();
         this.current = null;
         this.generation++;
         this.version++;
      }
   }

   /** Stop the running entry's task and move on to the next one. */
   public synchronized void skip() {
      if (this.current != null) {
         this.generation++;
         this.current = null;
         this.version++;
         AltoClef mod = AltoClef.getInstance();
         if (mod != null && mod.getUserTaskChain() != null) {
            mod.getUserTaskChain().cancel(mod);
         }
      }
   }

   public synchronized boolean remove(int index) {
      if (index >= 0 && index < this.pending.size()) {
         this.pending.remove(index);
         this.version++;
         return true;
      }

      return false;
   }

   public synchronized List<String> getPending() {
      return new ArrayList<>(this.pending);
   }

   public synchronized String getCurrent() {
      return this.current;
   }

   public synchronized boolean isActive() {
      return this.current != null || !this.pending.isEmpty();
   }

   /** Bumped on every change, so UIs can refresh cheaply. */
   public synchronized int getVersion() {
      return this.version;
   }

   private synchronized void tick() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || !AltoClef.inGame() || AltoClef.getCommandExecutor() == null || mod.isPaused()) {
         return;
      }

      if (this.current != null) {
         this.ticksSinceStart++;
         UserTaskChain chain = mod.getUserTaskChain();
         boolean chainIdle = chain == null || !chain.isActive() || chain.isRunningIdleTask();
         if (!this.currentDone && !(this.ticksSinceStart > 2 && chainIdle)) {
            return;
         }

         this.current = null;
         this.version++;
      }

      if (this.pending.isEmpty()) {
         return;
      }

      this.current = this.pending.poll();
      this.currentDone = false;
      this.ticksSinceStart = 0;
      this.version++;
      int gen = this.generation;
      String line = this.current;
      String prefix = mod.getModSettings().getCommandPrefix();
      Debug.logMessage("Queue: running " + prefix + line + (this.pending.isEmpty() ? "" : " (" + this.pending.size() + " more queued)"));
      AltoClef.getCommandExecutor().execute(prefix + line, () -> this.onEntryFinished(gen), ex -> {
         Debug.logWarning(ex.getMessage());
         this.onEntryFinished(gen);
      });
   }

   private synchronized void onEntryFinished(int gen) {
      if (gen == this.generation && this.current != null) {
         this.currentDone = true;
      }
   }
}
