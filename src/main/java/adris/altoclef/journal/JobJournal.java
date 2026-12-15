package adris.altoclef.journal;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.commandsystem.Command;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.helpers.WorldHelper;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * Remembers the running top-level job so it can be resumed after a disconnect or a game restart.
 *
 * <p>Saved per world in {@code altoclef/jobs.json}: the resumable command that is running (as typed, without prefix),
 * the commands waiting in the queue, and the stage/progress the job last reported. It is written whenever the job,
 * the queue or the stage changes, and at least every 30 s while something runs.</p>
 *
 * <p>Cleared only by a real finish in game, by Stop ({@code @stop}, the Stop key, the Stop button) or by Dismiss.
 * AltoClef cancels the running task when the connection drops; that cancel does not clear the journal.</p>
 *
 * <p>On joining the same world in the same dimension with an unfinished job, a toast says "Unfinished job: ... Press H
 * to resume" and the H screen shows a Resume/Dismiss banner (quiet-ui: no chat line; the old clickable chat line comes
 * back with {@code chatMessages}). {@code autoResumeSeconds} in altoclef_settings.json resumes by itself after that many
 * seconds (0 = ask).</p>
 */
public final class JobJournal {
   public static final String FILE = "jobs.json";
   private static final long SAVE_EVERY_MS = 30_000L;
   private static final int PROMPT_DELAY_TICKS = 60;
   private static final JobJournal INSTANCE = new JobJournal();

   private Root root;
   private boolean subscribed;
   private boolean dirty;
   private long lastSaveMs;
   private int seenQueueVersion = -1;
   // Join detection.
   private String lastWorldKey;
   private Dimension lastDimension;
   private int ticksSinceJoin;
   private boolean promptPending;
   /** The entry the player was asked about (or that is waiting for its dimension), by its start time. */
   private long promptedFor = -1;
   private long autoResumeAtMs;
   /** Set while AltoClef cancels a task for a reason that is not the user's (disconnect, death screen). */
   private int cancelling;
   /** The line (as run, e.g. the queue entry) that started the running job; its updated resume line may differ. */
   private String runningSource;
   /**
    * False for a job loaded from disk that has not been resumed or replaced in this session: the live command queue
    * (empty after a restart) must not overwrite its saved queue.
    */
   private boolean live;
   /** The command {@link #resume()} re-queued, so its stage and start time carry over when it starts again. */
   private String resumedCommand;

   private JobJournal() {
   }

   public static JobJournal get() {
      return INSTANCE;
   }

   // ---------------------------------------------------------------- model

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Root {
      public Map<String, Job> worlds = new LinkedHashMap<>();
   }

   @JsonIgnoreProperties(ignoreUnknown = true)
   public static class Job {
      /** Commands to run on resume, in order (no prefix). The first one is the job that was running, if any. */
      public List<String> lines = new ArrayList<>();
      /** The running resumable command (no prefix), or null when only queued commands are left. */
      public String command;
      public String stage = "";
      public String progress = "";
      public int projectId = -1;
      public String dimension = Dimension.OVERWORLD.name();
      public long startedAt;
      public long updatedAt;

      public String label() {
         String first = this.command != null ? this.command : this.lines.isEmpty() ? "" : this.lines.get(0);
         StringBuilder sb = new StringBuilder(prefix() + first);
         if (!this.stage.isBlank()) {
            sb.append(" - ").append(this.stage);
         }

         if (!this.progress.isBlank()) {
            sb.append(" (").append(this.progress).append(")");
         }

         int more = this.lines.size() - 1;
         if (more > 0) {
            sb.append(", +").append(more).append(" queued");
         }

         return sb.toString();
      }

      public Dimension dimensionEnum() {
         try {
            return Dimension.valueOf(this.dimension);
         } catch (Exception e) {
            return Dimension.OVERWORLD;
         }
      }
   }

   private static String prefix() {
      AltoClef mod = AltoClef.getInstance();
      return mod != null && mod.getModSettings() != null ? mod.getModSettings().getCommandPrefix() : "@";
   }

   private static File file() {
      return Paths.get("altoclef", FILE).toFile();
   }

   private synchronized Root root() {
      if (this.root == null) {
         this.root = new Root();
         File f = file();
         if (f.exists()) {
            try {
               this.root = new ObjectMapper().readValue(f, Root.class);
               if (this.root.worlds == null) {
                  this.root.worlds = new LinkedHashMap<>();
               }
            } catch (Exception e) {
               Debug.logWarning("Could not read altoclef/" + FILE + " (" + e.getMessage() + "); starting a new job journal.");
               this.root = new Root();
            }
         }
      }

      return this.root;
   }

   /** After two saved worlds were linked: look at this world's job again (as on joining). */
   public synchronized void worldLinked() {
      this.lastWorldKey = null;
   }

   /** The journal file as a per-world store, for linking and forgetting worlds. */
   public adris.altoclef.world.WorldStore worldStore() {
      return new adris.altoclef.world.WorldStore() {
         @Override
         public String name() {
            return "job";
         }

         @Override
         public List<File> files() {
            return List.of(file());
         }

         @Override
         public java.util.Set<String> keys() {
            synchronized (JobJournal.this) {
               return new java.util.LinkedHashSet<>(JobJournal.this.root().worlds.keySet());
            }
         }

         @Override
         public String summary(String key) {
            synchronized (JobJournal.this) {
               Job j = JobJournal.this.root().worlds.get(key);
               return j == null ? null : "unfinished job";
            }
         }

         @Override
         public boolean counts() {
            return false;
         }

         @Override
         public long lastChange(String key) {
            synchronized (JobJournal.this) {
               Job j = JobJournal.this.root().worlds.get(key);
               return j == null ? 0 : Math.max(j.updatedAt, j.startedAt);
            }
         }

         @Override
         public int merge(String from, String to) {
            synchronized (JobJournal.this) {
               var o = adris.altoclef.world.WorldMerge.mergeSingle(JobJournal.this.root().worlds, from, to, j -> false, j -> Math.max(j.updatedAt, j.startedAt));
               if (o == adris.altoclef.world.WorldMerge.Outcome.MOVED || o == adris.altoclef.world.WorldMerge.Outcome.SWAPPED) {
                  JobJournal.this.save();
                  return 1;
               }

               return 0;
            }
         }

         @Override
         public void forget(String key) {
            synchronized (JobJournal.this) {
               if (JobJournal.this.root().worlds.remove(key) != null) {
                  JobJournal.this.save();
               }
            }
         }
      };
   }

   /** Write the journal (atomically: temp file + move, so a crash mid-write never leaves half a file). */
   public synchronized void save() {
      try {
         File f = file();
         f.getParentFile().mkdirs();
         File tmp = new File(f.getParentFile(), FILE + ".tmp");
         new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(tmp, this.root());
         try {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (Exception e) {
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
         }

         this.dirty = false;
         this.lastSaveMs = System.currentTimeMillis();
      } catch (Exception e) {
         Debug.logWarning("Could not write altoclef/" + FILE + ": " + e.getMessage());
      }
   }

   /** The unfinished job saved for this world, if any. */
   public synchronized Job job() {
      return this.root().worlds.get(adris.altoclef.world.WorldKey.current());
   }

   private synchronized Job jobOrNew() {
      Job job = this.root().worlds.get(adris.altoclef.world.WorldKey.current());
      if (job == null) {
         job = new Job();
         job.startedAt = System.currentTimeMillis();
         this.root().worlds.put(adris.altoclef.world.WorldKey.current(), job);
      }

      return job;
   }

   private void removeIfEmpty() {
      Job job = this.root().worlds.get(adris.altoclef.world.WorldKey.current());
      if (job != null && job.command == null && job.lines.isEmpty()) {
         this.root().worlds.remove(adris.altoclef.world.WorldKey.current());
      }
   }

   // ---------------------------------------------------------------- hooks from the command system

   /**
    * Called before a command runs. A resumable command becomes the journal's job; a command that replaces the running
    * task with something that can't be resumed ends it.
    */
   public synchronized void onCommandStart(Command command, String line) {
      if (!AltoClef.inGame() || command == null || this.cancelling > 0) {
         return;
      }

      String resumable = command.journalLine(line);
      if (resumable != null) {
         Job job = this.jobOrNew();
         this.live = true;
         this.runningSource = line;
         boolean same = resumable.equals(job.command) || resumable.equals(this.resumedCommand);
         this.resumedCommand = null;
         job.command = resumable;
         if (!same) {
            job.stage = "";
            job.progress = "";
            job.projectId = -1;
            job.startedAt = System.currentTimeMillis();
         }

         job.dimension = WorldHelper.getCurrentDimension().name();
         this.rebuildLines(job);
         // A new job (or the resumed one) means the prompt is answered.
         this.promptPending = false;
         this.autoResumeAtMs = 0;
         this.promptedFor = job.startedAt;
         this.save();
      } else if (command.endsJob(line)) {
         Job job = this.job();
         this.live = true;
         this.runningSource = null;
         if (job != null && job.command != null) {
            job.command = null;
            job.stage = "";
            job.progress = "";
            this.rebuildLines(job);
            this.removeIfEmpty();
            this.save();
         }
      }
   }

   /** Called when a command reports it is done. Only a real finish in game clears the job. */
   public synchronized void onCommandFinished(Command command, String line) {
      if (command == null || this.cancelling > 0 || !AltoClef.inGame()) {
         return;
      }

      Job job = this.job();
      if (job == null || job.command == null) {
         return;
      }

      boolean same = line.equals(this.runningSource) || line.equals(job.command);
      if (!same) {
         String resumable = command.journalLine(line);
         same = resumable != null && resumable.equals(job.command);
      }

      if (!same) {
         return;
      }

      this.runningSource = null;

      job.command = null;
      job.stage = "";
      job.progress = "";
      job.projectId = -1;
      this.rebuildLines(job);
      this.removeIfEmpty();
      this.save();
   }

   /**
    * Wrap AltoClef-internal cancels (disconnect, death screen) so they don't count as a finish. The saved job keeps its
    * queue; the in-memory queue is dropped so it doesn't skip ahead to the next entry, and the player is asked again
    * (or it auto-resumes) once back in game.
    */
   public void runCancelling(Runnable cancel) {
      synchronized (this) {
         this.cancelling++;
      }

      try {
         cancel.run();
      } finally {
         synchronized (this) {
            this.cancelling--;
            if (this.cancelling == 0) {
               this.live = false;
               this.runningSource = null;
               this.promptPending = true;
               this.ticksSinceJoin = 0;
               this.promptedFor = -1;
               this.autoResumeAtMs = 0;
            }
         }

         CommandQueue.getInstance().clear();
      }
   }

   /** Stop key, {@code @stop}, Stop button, Dismiss: forget the job for this world. */
   public synchronized void clear(String why) {
      if (this.root().worlds.remove(adris.altoclef.world.WorldKey.current()) != null) {
         Debug.logInternal("Job journal cleared (" + why + ")");
         this.save();
      }

      this.promptPending = false;
      this.autoResumeAtMs = 0;
   }

   /** Long jobs report their stage (saved at once when it changes) and progress (saved with the 30 s timer). */
   public synchronized void progress(String stage, String progress) {
      Job job = this.job();
      if (job == null || job.command == null) {
         return;
      }

      boolean stageChanged = !Objects.equals(job.stage, stage == null ? "" : stage);
      job.stage = stage == null ? "" : stage;
      job.progress = progress == null ? "" : progress;
      job.updatedAt = System.currentTimeMillis();
      if (stageChanged) {
         this.save();
      } else {
         this.dirty = true;
      }
   }

   public synchronized void setProjectId(int id) {
      Job job = this.job();
      if (job != null && job.command != null) {
         job.projectId = id;
         this.dirty = true;
      }
   }

   /** A job whose resume line changes as it goes (e.g. {@code smelt iron_ingot 96} after 96 of 192 are done). */
   public synchronized void updateCommand(String oldLine, String newLine) {
      Job job = this.job();
      if (job != null && Objects.equals(job.command, oldLine) && newLine != null && !newLine.equals(oldLine)) {
         job.command = newLine;
         this.rebuildLines(job);
         this.save();
      }
   }

   public synchronized String currentCommand() {
      Job job = this.job();
      return job == null ? null : job.command;
   }

   private void rebuildLines(Job job) {
      List<String> lines = new ArrayList<>();
      if (job.command != null) {
         lines.add(job.command);
      }

      CommandQueue queue = CommandQueue.getInstance();
      String running = queue.getCurrent();
      if (running != null && !running.equals(job.command) && !running.equals(this.runningSource)) {
         lines.add(running);
      }

      lines.addAll(queue.getPending());
      job.lines = lines;
      job.updatedAt = System.currentTimeMillis();
   }

   // ---------------------------------------------------------------- resume

   /** True when there is an unfinished job for this world and nothing is running: what the prompt/banner offers. */
   public synchronized boolean canResume() {
      Job job = this.job();
      if (job == null || job.lines.isEmpty() || !AltoClef.inGame()) {
         return false;
      }

      return !busy(AltoClef.getInstance()) && !CommandQueue.getInstance().isActive() && job.dimensionEnum() == WorldHelper.getCurrentDimension();
   }

   /** Re-queue the saved job and its queue. Returns a message for the player. */
   public synchronized String resume() {
      return this.resume(false);
   }

   /** {@code anyDimension}: start it here even though it was running in another dimension. */
   public synchronized String resume(boolean anyDimension) {
      Job job = this.job();
      if (job == null || job.lines.isEmpty()) {
         return "Nothing to resume.";
      }

      if (!anyDimension && job.dimensionEnum() != WorldHelper.getCurrentDimension()) {
         return "The unfinished job (" + job.label() + ") was running in the " + dimName(job.dimensionEnum()) + ". Go there and "
            + prefix() + "resume, or " + prefix() + "resume anyway to start it here.";
      }

      job.dimension = WorldHelper.getCurrentDimension().name();

      List<String> lines = new ArrayList<>(job.lines);
      String label = job.label();
      // The queue starts the first line; its command start re-registers the job.
      this.resumedCommand = job.command;
      job.command = null;
      this.live = true;
      this.runningSource = null;
      this.promptPending = false;
      this.autoResumeAtMs = 0;
      this.promptedFor = job.startedAt;
      CommandQueue.getInstance().clear();
      CommandQueue.getInstance().addAll(lines);
      this.save();
      return "Resuming " + label;
   }

   public synchronized String dismiss() {
      Job job = this.job();
      if (job == null) {
         return "Nothing to dismiss.";
      }

      String label = job.label();
      this.clear("dismissed");
      return "Dismissed the unfinished job (" + label + ").";
   }

   private static boolean busy(AltoClef mod) {
      return mod != null && mod.getUserTaskChain() != null && mod.getUserTaskChain().isActive() && !mod.getUserTaskChain().isRunningIdleTask();
   }

   private static String dimName(Dimension d) {
      return switch (d) {
         case NETHER -> "Nether";
         case END -> "End";
         default -> "Overworld";
      };
   }

   // ---------------------------------------------------------------- tick: join detection, prompt, periodic save

   public synchronized void init() {
      if (!this.subscribed) {
         this.subscribed = true;
         EventBus.subscribe(ClientTickEvent.class, evt -> this.tick());
      }
   }

   private synchronized void tick() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || mod.getModSettings() == null) {
         return;
      }

      if (!AltoClef.inGame()) {
         this.lastWorldKey = null;
         this.lastDimension = null;
         if (this.dirty) {
            this.save();
         }

         return;
      }

      String key = adris.altoclef.world.WorldKey.current();
      Dimension dim = WorldHelper.getCurrentDimension();
      if (!key.equals(this.lastWorldKey) || dim != this.lastDimension) {
         boolean newWorld = !key.equals(this.lastWorldKey);
         this.lastWorldKey = key;
         this.lastDimension = dim;
         this.ticksSinceJoin = 0;
         this.promptPending = true;
         if (newWorld) {
            this.promptedFor = -1;
            this.seenQueueVersion = -1;
            // Auto reconnect keeps the task running in memory: then memory is the truth. After a restart or an
            // internal cancel nothing runs, and the saved job must not be overwritten by the empty queue.
            this.live = busy(mod) || CommandQueue.getInstance().isActive();
            if (!this.live) {
               this.runningSource = null;
            }
         }

         // A job that travels (e.g. @get blaze_rod) is resumed in the dimension it was last running in.
         Job running = this.job();
         if (this.live && running != null && (busy(mod) || CommandQueue.getInstance().isActive()) && !dim.name().equals(running.dimension)) {
            running.dimension = dim.name();
            this.save();
         }
      }

      this.ticksSinceJoin++;
      // Keep the queue part of the job in step with the command queue.
      int qv = CommandQueue.getInstance().getVersion();
      if (qv != this.seenQueueVersion) {
         this.seenQueueVersion = qv;
         Job job = this.job();
         boolean queueActive = CommandQueue.getInstance().isActive();
         if (job == null && queueActive) {
            job = this.jobOrNew();
            job.dimension = dim.name();
            this.live = true;
         }

         if (job != null && this.live) {
            List<String> before = new ArrayList<>(job.lines);
            this.rebuildLines(job);
            this.removeIfEmpty();
            if (!before.equals(job.lines)) {
               this.save();
            }
         }
      }

      if (this.promptPending && this.ticksSinceJoin >= PROMPT_DELAY_TICKS) {
         if (Minecraft.getInstance().player == null || !Minecraft.getInstance().player.isAlive()) {
            this.ticksSinceJoin = 0;
         } else {
            this.promptPending = false;
            this.maybePrompt(mod);
         }
      }

      if (this.autoResumeAtMs > 0 && System.currentTimeMillis() >= this.autoResumeAtMs) {
         this.autoResumeAtMs = 0;
         if (this.canResume()) {
            // quiet-ui: a toast instead of a chat line.
            adris.altoclef.ui.notify.Notifier.toast(adris.altoclef.ui.notify.Level.INFO, this.resume(), "Resumed by itself (autoResumeSeconds)");
         }
      }

      if (this.dirty && System.currentTimeMillis() - this.lastSaveMs >= SAVE_EVERY_MS) {
         this.save();
      }
   }

   private void maybePrompt(AltoClef mod) {
      Job job = this.job();
      if (job == null || job.lines.isEmpty() || job.startedAt == this.promptedFor) {
         return;
      }

      if (busy(mod) || CommandQueue.getInstance().isActive()) {
         // Still running in memory (reconnected without restarting the game): nothing to ask.
         return;
      }

      if (job.dimensionEnum() != WorldHelper.getCurrentDimension()) {
         this.promptedFor = job.startedAt;
         MutableComponent other = Component.literal("§2§l§o" + mod.getModSettings().getChatLogPrefix() + "§r")
            .append(Component.literal("Unfinished job in the " + dimName(job.dimensionEnum()) + ": " + job.label()
               + ". Go there and it will offer to resume, or "));
         other.append(button("[Resume here]", "/altoclef resume anyway", "Start it in this dimension (" + prefix() + "resume anyway)", ChatFormatting.YELLOW));
         other.append(Component.literal(" "));
         other.append(button("[Dismiss]", "/altoclef resume dismiss", "Forget this job (" + prefix() + "resume dismiss)", ChatFormatting.RED));
         // quiet-ui: a toast (and an Activity entry); the clickable chat line only with chatMessages.
         // The toast shows the first detail line; the Activity entry keeps both.
         adris.altoclef.ui.notify.Notifier.needsYou("Unfinished job: " + job.label(), "Go to the " + dimName(job.dimensionEnum())
            + " to resume it\nOr " + prefix() + "resume anyway to start it here, " + prefix() + "resume dismiss to forget it.", other);
         return;
      }

      this.promptedFor = job.startedAt;
      int auto = mod.getModSettings().getAutoResumeSeconds();
      MutableComponent line = Component.literal("§2§l§o" + mod.getModSettings().getChatLogPrefix() + "§r")
         .append(Component.literal("Unfinished job: " + job.label() + " "));
      line.append(button("[Resume]", "/altoclef resume", "Continue where it stopped (" + prefix() + "resume)", ChatFormatting.GREEN));
      line.append(Component.literal(" "));
      line.append(button("[Dismiss]", "/altoclef resume dismiss", "Forget this job (" + prefix() + "resume dismiss)", ChatFormatting.RED));
      if (auto > 0) {
         line.append(Component.literal(" - resumes by itself in " + auto + " s").withStyle(ChatFormatting.GRAY));
         this.autoResumeAtMs = System.currentTimeMillis() + auto * 1000L;
      }

      // quiet-ui: a toast plus the H screen's Resume/Dismiss banner; the clickable chat line only with chatMessages.
      String key = adris.altoclef.ui.notify.Notifier.screenKey();
      adris.altoclef.ui.notify.Notifier.needsYou("Unfinished job: " + job.label(),
         auto > 0 ? "Press " + key + " to resume, or wait " + auto + " s" : "Press " + key + " to resume", line);
   }

   private static MutableComponent button(String text, String command, String hover, ChatFormatting color) {
      return Component.literal(text)
         .withStyle(s -> s.withColor(color).withBold(true)
            .withClickEvent(new ClickEvent.RunCommand(command))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
   }
}
