package adris.altoclef.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.bridge.DepotAccess;
import adris.altoclef.autopilot.bridge.AltoClefDepot;
import adris.altoclef.autopilot.bridge.SharedProjects;
import adris.altoclef.autopilot.core.AutopilotSettings;
import adris.altoclef.autopilot.core.Eta;
import adris.altoclef.autopilot.core.Plan;
import adris.altoclef.autopilot.core.Planner;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.StepCheck;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import adris.altoclef.autopilot.core.StepStatus;
import adris.altoclef.autopilot.core.Survival;
import adris.altoclef.autopilot.core.Tiers;
import adris.altoclef.autopilot.core.Upkeep;
import adris.altoclef.autopilot.core.Watchdog;
import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.goals.Goals;
import adris.altoclef.autopilot.core.state.AutopilotFile;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.History;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.autopilot.core.state.JsonStore;
import adris.altoclef.autopilot.core.state.LogFile;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.autopilot.tasks.AtHomeTask;
import adris.altoclef.autopilot.tasks.CollectFarmTask;
import adris.altoclef.autopilot.tasks.FreeSlotsTask;
import adris.altoclef.autopilot.tasks.GatherTask;
import adris.altoclef.autopilot.tasks.WaitTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasks.misc.PlaceBedAndSetSpawnTask;
import adris.altoclef.tasks.misc.SleepThroughNightTask;
import adris.altoclef.tasks.movement.RunAwayFromHostilesTask;
import adris.altoclef.tasks.movement.TimeoutWanderTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.CommandDispatch;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.BedBlock;

/**
 * Autopilot: picks the next step of the goal, runs it as a sub-task of one user task ({@link AutopilotTask}), watches
 * it ({@link Watchdog}), keeps the player alive ({@link Survival}), and saves everything per world so it continues
 * after a disconnect (through AltoClef's job journal, as {@code @autopilot resume}).
 *
 * <p>All decisions are in Minecraft-free classes under {@code autopilot.core}; this class wires them to the game.</p>
 */
public final class Autopilot {
   public static final String JOURNAL_LINE = "autopilot resume";
   private static final Autopilot INSTANCE = new Autopilot();
   private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(4000L);
   private static final long DETOUR_COOLDOWN_MS = 10 * 60_000L;

   private final JsonStore<AutopilotFile> store = new JsonStore<>(new File("altoclef", "autopilot.json"), AutopilotFile.class, AutopilotFile::new);
   private final JsonStore<AutopilotSettings> settingsStore = new JsonStore<>(
      new File("altoclef", "autopilot_settings.json"), AutopilotSettings.class, AutopilotSettings::new
   );
   private final LogFile log = new LogFile(new File("altoclef", "autopilot.log"));
   private AutopilotFile file;
   private AutopilotSettings settings = new AutopilotSettings();
   private boolean initialized;

   private final DepotAccess depot = new AltoClefDepot();
   private final SharedProjects projects = new SharedProjects(this::world, this::markDirty);
   private final Snapshots snapshots = new Snapshots();

   private String worldKey;
   private WorldState ws = new WorldState();
   /** The world the running task belongs to (a task left in memory must not run on in another world). */
   private String taskWorld;

   private AutopilotTask task;
   private Step step;
   private StepSpec detour;
   private Task stepTask;
   private Task fixTask;
   private String fixWords;
   private long fixStartedAt;
   private int restartTicks;
   private Survival.Action survival = Survival.Action.NONE;
   private Task survivalTask;
   private long survivalSince;
   private long sleepBlockedUntil;
   private long healBlockedUntil;
   private Watchdog watchdog = new Watchdog(new Watchdog.Limits());
   private final Eta eta = new Eta();
   private Snapshot snap;
   private long snapAt;
   private long lastRefreshAt;
   private long lastSaveAt;
   private boolean dirty;
   private final Map<String, Long> detourCooldown = new HashMap<>();
   private String waitingFor;
   private boolean goalComplete;
   private boolean userStopped;
   private boolean pausing;
   private boolean switchingWorld;
   private long resumeAt;
   private boolean countdownJournalHadUs;
   private String status = "";
   private String statusWhy = "";
   private long lastOverlayAt;
   private long lastJournalAt;
   private int ticks;
   private int version;
   private long lastTaskTickAt;
   private long lastRunnerErrorAt;
   private long runnerErrorWindowStart;
   private int runnerErrors;

   private Autopilot() {
   }

   public static Autopilot get() {
      return INSTANCE;
   }

   // ================================================================ setup

   public synchronized void init() {
      if (this.initialized) {
         return;
      }

      this.initialized = true;
      this.reloadSettings();
      this.file = this.store.load();
      if (this.store.lastError() != null) {
         Debug.logWarning("Autopilot: " + this.store.lastError() + " (a copy was kept as autopilot.json.broken)");
      }

      EventBus.subscribe(ClientTickEvent.class, evt -> this.onClientTick());
   }

   public void reloadSettings() {
      this.settings = this.settingsStore.load().clamp();
      // Write it back so the file exists with every option and its default.
      this.settingsStore.save(this.settings);
      this.watchdog = new Watchdog(this.settings.limits());
   }

   public AutopilotSettings settings() {
      return this.settings;
   }

   public void saveSettings() {
      this.settingsStore.save(this.settings);
   }

   public WorldState world() {
      return this.ws;
   }

   public DepotAccess depot() {
      return this.depot;
   }

   public SharedProjects projects() {
      return this.projects;
   }

   /** Bumped on every visible change, so screens can refresh cheaply. */
   public int version() {
      return this.version + (this.ws.plan == null ? 0 : this.ws.plan.version);
   }

   GoalContext goalContext() {
      GoalContext c = this.settings.goalContext();
      c.depotName = this.depot.name();
      c.depotIsFurnaceBank = this.depot.isFurnaceBank();
      return c;
   }

   private void markDirty() {
      this.dirty = true;
      this.version++;
   }

   private void saveNow() {
      if (this.file == null) {
         return;
      }

      this.ws.updatedAt = System.currentTimeMillis();
      if (!this.store.save(this.file)) {
         Debug.logWarning("Autopilot: " + this.store.lastError());
      }

      this.dirty = false;
      this.lastSaveAt = System.currentTimeMillis();
   }

   // ================================================================ history and messages

   /** A plain line for the history (and the log). */
   public void history(HistoryEntry.Kind kind, String text) {
      History.add(this.ws.history, System.currentTimeMillis(), kind, text);
      this.log.write(System.currentTimeMillis(), kind.name(), "[" + (this.worldKey == null ? "-" : this.worldKey) + "] " + text);
      this.markDirty();
   }

   /** An info line for the history that the player also sees in chat. */
   public void note(String text) {
      this.history(HistoryEntry.Kind.INFO, text);
      Debug.logMessage("Autopilot: " + text);
   }

   private void toast(String text) {
      try {
         SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), TOAST, Component.literal("Autopilot"), Component.literal(text));
      } catch (Exception e) {
         Debug.logInternal("Autopilot toast failed: " + e.getMessage());
      }
   }

   private void logError(String where, Throwable t) {
      String msg = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
      StackTraceElement[] st = t.getStackTrace();
      this.log.write(System.currentTimeMillis(), "ERROR", where + ": " + msg + (st.length > 0 ? " at " + st[0] : ""));
      Debug.logWarning("Autopilot: " + where + ": " + msg);
   }

   // ================================================================ state for screens

   public boolean isRunning() {
      return this.isOurTaskRunning();
   }

   public WorldState.Mode mode() {
      return this.ws.mode;
   }

   public Optional<GoalDefinition> goal() {
      return this.ws.plan == null ? Optional.empty() : Goals.byId(this.ws.plan.goalId);
   }

   /** "What I'm doing now". */
   public String status() {
      return this.status;
   }

   public String statusWhy() {
      return this.statusWhy;
   }

   /** 0..1 progress of the running step, or -1. */
   public double progress() {
      return this.step == null && this.detour == null ? -1.0 : this.eta.fraction();
   }

   /** "about 4 min", or "". */
   public String etaText() {
      return this.step == null && this.detour == null ? "" : Eta.text(this.eta.remainingMs(System.currentTimeMillis()));
   }

   public Step currentStep() {
      return this.step;
   }

   public StepSpec currentDetour() {
      return this.detour;
   }

   public String waitingFor() {
      return this.waitingFor;
   }

   public long resumeCountdownMs() {
      return this.resumeAt <= 0 ? -1L : Math.max(0L, this.resumeAt - System.currentTimeMillis());
   }

   public Snapshot lastSnapshot() {
      return this.snap;
   }

   // ================================================================ tick (always, also while not running)

   private void onClientTick() {
      try {
         this.tick();
      } catch (Throwable t) {
         this.logError("tick", t);
      }
   }

   private void tick() {
      AltoClef mod = AltoClef.getInstance();
      if (mod == null || this.file == null) {
         return;
      }

      long now = System.currentTimeMillis();
      this.userStopped = false;
      if (!AltoClef.inGame()) {
         if (this.worldKey != null) {
            this.saveNow();
            this.worldKey = null;
         }

         this.resumeAt = 0;
         return;
      }

      String key = FurnaceBank.worldKey();
      if (!key.equals(this.worldKey)) {
         this.onJoinWorld(mod, key);
      }

      if (this.isOurTaskRunning()) {
         this.resumeAt = 0;
         if (this.ws.mode != WorldState.Mode.RUNNING) {
            // Running again through @unpause (AltoClef's pause keeps the task) or the journal's [Resume].
            this.ws.mode = WorldState.Mode.RUNNING;
            this.ws.pauseReason = null;
            this.markDirty();
         }
      } else if (this.ws.mode == WorldState.Mode.RUNNING && this.ws.plan != null && !this.goalComplete) {
         this.autoResumeTick(mod, now);
      }

      if (this.dirty && now - this.lastSaveAt > 10_000L) {
         this.saveNow();
      }
   }

   private static AutopilotTask runningTask() {
      AltoClef mod = AltoClef.getInstance();
      return mod != null && mod.getUserTaskChain() != null && mod.getUserTaskChain().getCurrentTask() instanceof AutopilotTask t && !t.stopped()
         ? t
         : null;
   }

   private boolean isOurTaskRunning() {
      return runningTask() != null;
   }

   private void onJoinWorld(AltoClef mod, String key) {
      if (this.worldKey != null) {
         this.saveNow();
      }

      if (this.taskWorld != null && !this.taskWorld.equals(key) && this.isOurTaskRunning()) {
         // Still in memory from another world: stop it without ending that world's journaled job.
         this.switchingWorld = true;
         try {
            JobJournal.get().runCancelling(() -> mod.getUserTaskChain().cancel(mod));
         } finally {
            this.switchingWorld = false;
         }
      }

      this.worldKey = key;
      this.ws = this.file.world(key);
      try {
         int moved = this.projects.moveOldRecords();
         if (moved > 0) {
            this.history(HistoryEntry.Kind.INFO, "Moved " + moved + (moved == 1 ? " project" : " projects") + " to AltoClef's project list ("
               + CommandDispatch.prefix() + "projects).");
         }
      } catch (RuntimeException e) {
         Debug.logInternal("Autopilot: moving old projects failed: " + e);
      }

      this.snapshots.reset();
      this.resetRun();
      this.resumeAt = 0;
      this.userStopped = false;
      this.version++;
      if (this.ws.mode == WorldState.Mode.RUNNING && this.ws.plan != null && !this.isOurTaskRunning()) {
         this.status = "Continuing soon";
      }
   }

   private void resetRun() {
      this.step = null;
      this.detour = null;
      this.stepTask = null;
      this.fixTask = null;
      this.survival = Survival.Action.NONE;
      this.survivalTask = null;
      this.restartTicks = 0;
      this.snap = null;
      this.snapAt = 0;
      this.waitingFor = null;
      this.goalComplete = false;
      this.status = "";
      this.statusWhy = "";
   }

   private boolean journalHasUs() {
      JobJournal.Job job = JobJournal.get().job();
      if (job == null) {
         return false;
      }

      for (String line : job.lines) {
         if (isAutopilotLine(line)) {
            return true;
         }
      }

      return job.command != null && isAutopilotLine(job.command);
   }

   static boolean isAutopilotLine(String line) {
      String l = line == null ? "" : line.strip().toLowerCase();
      return l.startsWith("autopilot") || l.equals("ap") || l.startsWith("ap ");
   }

   /** Mode is RUNNING but nothing runs: after a disconnect, a death or a restart. Continue after a short countdown. */
   private void autoResumeTick(AltoClef mod, long now) {
      LocalPlayer player = mod.getPlayer();
      if (player == null || !player.isAlive() || Minecraft.getInstance().gui.screen() instanceof DeathScreen) {
         this.resumeAt = 0;
         return;
      }

      if (!this.settings.autoResume) {
         this.pauseState("Interrupted (disconnect or death) and auto resume is off. Press Resume to continue.");
         return;
      }

      if (this.resumeAt <= 0) {
         int delay = Math.max(3, this.settings.autoResumeDelaySeconds);
         this.resumeAt = now + delay * 1000L;
         this.countdownJournalHadUs = this.journalHasUs();
         this.toast("Continuing in " + delay + " s. Press the Stop key to stay paused.");
         this.status = "Continuing in " + delay + " s";
         return;
      }

      if (this.countdownJournalHadUs && !this.journalHasUs() && !CommandDispatch.isBotBusy()) {
         // The player pressed [Dismiss] on the journal's prompt.
         this.pauseState("You dismissed the unfinished job.");
         return;
      }

      long left = this.resumeAt - now;
      if (left > 0) {
         this.status = "Continuing in " + (left + 999L) / 1000L + " s";
         if (now - this.lastOverlayAt > 1000L) {
            this.lastOverlayAt = now;
            this.overlay("Autopilot continues in " + (left + 999L) / 1000L + " s (Stop key: stay paused)");
         }

         return;
      }

      this.resumeAt = 0;
      if (CommandDispatch.isBotBusy()) {
         this.pauseState("Something else was running when you came back.");
         return;
      }

      JobJournal journal = JobJournal.get();
      JobJournal.Job job = journal.job();
      if (this.journalHasUs()) {
         this.note("Continuing after the disconnect.");
         Debug.logMessage(journal.resume(true));
      } else if (job == null || job.lines.isEmpty()) {
         this.note("Continuing where I stopped.");
         CommandDispatch.run(JOURNAL_LINE);
      } else {
         this.pauseState("Another unfinished job is waiting (" + job.label() + "). Resume Autopilot when it's done.");
      }
   }

   // ================================================================ start, pause, resume, stop

   /** {@code @autopilot start <goal>}: a new plan. Returns a message; {@code finish} runs when the goal ends. */
   public synchronized String start(String goalId, Map<String, String> args, Runnable finish) {
      AltoClef mod = AltoClef.getInstance();
      Optional<GoalDefinition> goal = Goals.byId(goalId);
      if (goal.isEmpty()) {
         runFinish(finish);
         return "No goal called '" + goalId + "'. Goals: " + String.join(", ", Goals.all().stream().map(GoalDefinition::id).toList());
      }

      if (goal.get().id().equals("build")) {
         // "build", "build 3" and "build #3": the project's number in the project list; none named: the one picked last.
         Map<String, String> a = new LinkedHashMap<>(args == null ? Map.of() : args);
         int n = SharedProjects.number(a.get("project"));
         if (n >= 0) {
            a.put("project", String.valueOf(n));
         } else if (a.get("project") == null) {
            this.projects.defaultId().ifPresent(id -> a.put("project", id));
         }

         args = a;
      }

      Snapshot s = this.snapshots.build(this);
      // A running Autopilot task keeps running (same task, new plan), so the journal's job is not ended.
      this.resetRun();
      this.ws.plan = Planner.create(goal.get(), args, s, this.goalContext());
      this.ws.mode = WorldState.Mode.RUNNING;
      this.ws.pauseReason = null;
      this.history(HistoryEntry.Kind.INFO, "Started: " + goal.get().title() + " (" + this.ws.plan.steps.size() + " steps).");
      this.saveNow();
      this.runTask(mod, finish);
      return "Autopilot: " + goal.get().title() + ". " + this.describeNext();
   }

   /**
    * {@code @autopilot resume}. Returns a message for the player, or null. {@code finish} is either given to the running
    * task (it runs when the goal ends) or run before this returns.
    */
   public synchronized String resume(Runnable finish) {
      AltoClef mod = AltoClef.getInstance();
      if (this.ws.plan == null) {
         runFinish(finish);
         return "Nothing to resume. Pick a goal first (" + CommandDispatch.prefix() + "autopilot start progress).";
      }

      if (this.isOurTaskRunning()) {
         // E.g. the journal's [Resume] after the countdown already resumed: the running task takes this finish.
         this.runTask(mod, finish);
         return "Autopilot is already running.";
      }

      Optional<GoalDefinition> goal = this.goal();
      if (goal.isEmpty()) {
         runFinish(finish);
         return "The saved goal '" + this.ws.plan.goalId + "' is unknown.";
      }

      if (this.ws.mode == WorldState.Mode.OFF && this.ws.plan.isComplete() && !goal.get().continuous()) {
         runFinish(finish);
         return "That goal is already complete. Start a new one.";
      }

      this.resetRun();
      this.resumeAt = 0;
      this.ws.mode = WorldState.Mode.RUNNING;
      this.ws.pauseReason = null;
      this.history(HistoryEntry.Kind.INFO, "Continuing: " + goal.get().title() + ".");
      this.saveNow();
      this.runTask(mod, finish);
      return null;
   }

   private static void runFinish(Runnable finish) {
      if (finish != null) {
         finish.run();
      }
   }

   /** True when {@code @autopilot resume} has something to continue (used for the job journal). */
   public boolean canResume() {
      return this.ws.plan != null && (this.ws.mode != WorldState.Mode.OFF || !this.ws.plan.isComplete());
   }

   private void runTask(AltoClef mod, Runnable finish) {
      // A running Autopilot task is kept by the chain (equal task); it then gets this finish callback.
      AutopilotTask running = runningTask();
      this.task = running != null ? running : new AutopilotTask();
      this.taskWorld = this.worldKey;
      mod.runUserTask(this.task, finish == null ? () -> {} : finish);
   }

   /** Pause (keeps the plan). */
   public synchronized String pause(String reason) {
      if (this.ws.plan == null || this.ws.mode == WorldState.Mode.OFF) {
         return "Autopilot is not running.";
      }

      this.stopOurTask();
      this.pauseState(reason);
      return "Autopilot paused. Press Resume (or " + CommandDispatch.prefix() + "autopilot resume) to continue.";
   }

   private void pauseState(String reason) {
      this.resumeAt = 0;
      this.ws.mode = WorldState.Mode.PAUSED;
      this.ws.pauseReason = reason;
      this.status = "Paused";
      this.statusWhy = reason;
      this.history(HistoryEntry.Kind.INFO, "Paused: " + reason);
      this.saveNow();
   }

   /** End the goal (the plan stays visible until a new goal starts). */
   public synchronized String stop() {
      if (this.ws.plan == null) {
         return "Autopilot has no goal.";
      }

      this.stopOurTask();
      this.ws.mode = WorldState.Mode.OFF;
      this.ws.pauseReason = null;
      this.resumeAt = 0;
      this.resetRun();
      this.history(HistoryEntry.Kind.INFO, "Goal ended by you.");
      this.saveNow();
      return "Autopilot stopped. The goal was ended.";
   }

   private void stopOurTask() {
      AltoClef mod = AltoClef.getInstance();
      if (this.isOurTaskRunning()) {
         this.pausing = true;
         try {
            mod.getUserTaskChain().cancel(mod);
         } finally {
            this.pausing = false;
         }
      }
   }

   /** From AltoClef's stopTasks (Stop key, @stop, Stop button). */
   void onStopTasks() {
      if (this.isOurTaskRunning()) {
         this.userStopped = true;
      } else if (this.ws.mode == WorldState.Mode.RUNNING && this.ws.plan != null) {
         // Stop during the "continuing in N s" countdown: stay paused.
         this.pauseState("Stopped with the Stop key.");
      }
   }

   /** Our task was stopped (not interrupted for a moment by eating or a fight). Decide what that means. */
   synchronized void onTaskStopped(AutopilotTask t, Task interruptTask) {
      if (t != this.task || this.switchingWorld || this.pausing) {
         return;
      }

      this.stopStepTask();
      this.resumeAt = 0;
      AltoClef mod = AltoClef.getInstance();
      boolean userStop = this.userStopped;
      this.userStopped = false;
      boolean gone = !AltoClef.inGame() || mod.getPlayer() == null || !mod.getPlayer().isAlive()
         || Minecraft.getInstance().gui.screen() instanceof DeathScreen;
      if (userStop) {
         this.pauseState("Stopped with the Stop key (or " + CommandDispatch.prefix() + "stop).");
      } else if (interruptTask != null) {
         this.pauseState("Another command took over (" + interruptTask.toString().strip() + ").");
      } else if (mod.isPaused()) {
         this.pauseState("Paused with " + CommandDispatch.prefix() + "pause (" + CommandDispatch.prefix() + "unpause continues).");
      } else if (gone) {
         this.history(HistoryEntry.Kind.WARN, "Interrupted (disconnect or death). I continue when you're back.");
         this.saveNow();
      } else if (this.goalComplete) {
         this.ws.mode = WorldState.Mode.OFF;
         this.markDirty();
      } else {
         this.pauseState("Stopped.");
      }
   }

   // ================================================================ player actions on the plan

   public synchronized String skip(String stepId) {
      Plan plan = this.ws.plan;
      if (plan == null) {
         return "No plan.";
      }

      String id = stepId == null || stepId.isBlank() || stepId.equals("current") ? (this.step != null ? this.step.id() : plan.current().map(Step::id).orElse(null)) : stepId;
      if (id == null || !plan.skip(id, "Skipped by you.")) {
         return "No open step '" + stepId + "'.";
      }

      if (this.step != null && this.step.id().equals(id)) {
         this.stopStepTask();
         this.step = null;
      }

      this.history(HistoryEntry.Kind.INFO, "You skipped: " + plan.byId(id).map(s -> s.spec.title).orElse(id) + ".");
      this.saveNow();
      return "Skipped.";
   }

   public synchronized String unskip(String stepId) {
      Plan plan = this.ws.plan;
      if (plan == null || !plan.unskip(stepId)) {
         return "No skipped step '" + stepId + "'.";
      }

      this.history(HistoryEntry.Kind.INFO, "You brought back: " + plan.byId(stepId).map(s -> s.spec.title).orElse(stepId) + ".");
      this.saveNow();
      return "OK, I'll do it again.";
   }

   public synchronized String moveUp(String stepId) {
      Plan plan = this.ws.plan;
      if (plan == null || !plan.moveUp(stepId)) {
         return "Can't move that step.";
      }

      if (this.step != null && !this.step.id().equals(stepId) && plan.current().map(s -> s.id().equals(stepId)).orElse(false)) {
         // The moved step is now first: switch to it.
         this.stopStepTask();
         this.step.status = StepStatus.PENDING;
         this.step = null;
      }

      this.markDirty();
      return "Moved up.";
   }

   /** The player did what a waiting step asked (or confirms the flag directly). */
   public synchronized String done(String stepIdOrFlag) {
      Plan plan = this.ws.plan;
      String flag = stepIdOrFlag;
      if (plan != null) {
         Optional<Step> s = stepIdOrFlag == null || stepIdOrFlag.isBlank() || stepIdOrFlag.equals("current")
            ? plan.currentOrBlocked().filter(x -> x.status == StepStatus.BLOCKED)
            : plan.byId(stepIdOrFlag);
         if (s.isPresent()) {
            if (s.get().spec.arg("flag") != null) {
               flag = s.get().spec.arg("flag");
            } else if ("true".equals(s.get().spec.arg("manual"))) {
               s.get().spec.args.remove("manual");
               s.get().status = StepStatus.PENDING;
               this.markDirty();
               return "OK, I'll check " + s.get().spec.title + " again.";
            }
         }
      }

      if (flag == null || flag.isBlank()) {
         return "Nothing is waiting for you.";
      }

      this.ws.flags.add(flag);
      this.waitingFor = null;
      this.history(HistoryEntry.Kind.GOOD, "You confirmed: " + flag + ".");
      this.saveNow();
      return "Thanks, continuing.";
   }

   public synchronized String setHomeHere() {
      LocalPlayer p = AltoClef.getInstance().getPlayer();
      if (p == null) {
         return "Not in a world.";
      }

      BlockPos b = p.blockPosition();
      this.ws.home = new Pos(b.getX(), b.getY(), b.getZ());
      this.snapshots.reset();
      this.history(HistoryEntry.Kind.GOOD, "Home set at " + this.ws.home + ".");
      this.saveNow();
      return "Home set here (" + this.ws.home + ").";
   }

   /** Collect one farm (or all) now: runs as a quick job at the front of Keep busy / Farms, or starts Farms. */
   public synchronized String collectNow(String farmId) {
      List<String> ids = new ArrayList<>();
      for (FarmRecord f : this.ws.farms.values()) {
         if (f.registered && (farmId == null || farmId.isBlank() || farmId.equals("all") || f.id.equals(farmId))) {
            f.lastCollectedMs = 0;
            ids.add(f.name);
         }
      }

      if (ids.isEmpty()) {
         return "No such farm.";
      }

      this.markDirty();
      if (!this.isOurTaskRunning()) {
         return "Marked " + String.join(", ", ids) + " as due. Start Farms or Keep busy to collect.";
      }

      this.lastRefreshAt = 0;
      return "Collecting " + String.join(", ", ids) + " next.";
   }

   // ================================================================ the task's tick

   /** Called by {@link AutopilotTask} every tick: the task to run now (null = stand by). */
   synchronized Task nextTask(AutopilotTask t) {
      if (t != this.task) {
         this.task = t;
         this.taskWorld = this.worldKey;
      }

      if (this.ws.plan == null) {
         this.goalComplete = true;
         return null;
      }

      long now = System.currentTimeMillis();
      this.ticks++;
      if (this.lastTaskTickAt > 0 && now - this.lastTaskTickAt > 3_000L && this.watchdog.stepId() != null) {
         // AltoClef paused us for a while (eating, a fight, a fall): that time does not count against the step.
         this.watchdog.begin(this.watchdog.stepId(), this.runningKind(), now);
      }

      this.lastTaskTickAt = now;
      boolean second = now - this.snapAt >= 1000L;
      if (second || this.snap == null) {
         this.snap = this.snapshots.build(this);
         this.snapAt = now;
      }

      // 1. Staying alive comes first.
      Survival.Action want = Survival.decide(this.snap, this.settings, this.survival, this.runningKind(), this.bedDistance());
      if (want == Survival.Action.SLEEP && now < this.sleepBlockedUntil || want == Survival.Action.HEAL && now < this.healBlockedUntil) {
         want = Survival.Action.NONE;
      }

      if (want != this.survival) {
         this.switchSurvival(want, now);
      }

      if (this.survival != Survival.Action.NONE) {
         long ran = now - this.survivalSince;
         boolean timedOut = this.survival == Survival.Action.SLEEP && ran > 60_000L && !AltoClef.getInstance().getPlayer().isSleeping()
            || this.survival == Survival.Action.HEAL && ran > 90_000L
            || this.survival == Survival.Action.RETREAT && ran > 60_000L
            || this.survivalTask != null && this.survivalTask.isFinished();
         if (timedOut) {
            if (this.survival == Survival.Action.SLEEP) {
               this.sleepBlockedUntil = now + 10 * 60_000L;
            } else if (this.survival == Survival.Action.HEAL) {
               this.healBlockedUntil = now + 60_000L;
            }

            this.switchSurvival(Survival.Action.NONE, now);
         } else {
            this.setStatus(this.survival.words, "Staying alive comes before the plan.");
            return this.survivalTask;
         }
      }

      // 2. A fix in progress.
      if (this.fixTask != null) {
         if (this.fixTask.isFinished() || now - this.fixStartedAt > 90_000L) {
            this.fixTask = null;
            this.restartTicks = 2;
         } else {
            this.setStatus("Fixing a problem: " + this.fixWords, this.step == null ? "" : this.step.spec.title);
            return this.fixTask;
         }
      }

      if (this.restartTicks > 0) {
         this.restartTicks--;
         if (this.restartTicks == 0 && (this.step != null || this.detour != null)) {
            this.startTaskFor(this.detour != null ? this.detour : this.step.spec, now);
         }

         return null;
      }

      // 3. Keep the plan in step with the world.
      if (second) {
         Planner.updateStatuses(this.ws.plan, this.snap);
         if (now - this.lastRefreshAt > 30_000L) {
            this.refreshPlan(now);
         }
      }

      // 4. The running step.
      if (this.step != null || this.detour != null) {
         Task r = this.continueStep(now, second);
         if (this.step != null || this.detour != null) {
            return r;
         }
      }

      // 5. The next step.
      return this.pickNext(now);
   }

   boolean goalComplete() {
      return this.goalComplete;
   }

   private StepKind runningKind() {
      return this.detour != null ? this.detour.kind : this.step != null ? this.step.spec.kind : StepKind.IDLE;
   }

   private double bedDistance() {
      Pos bed = this.ws.bed;
      LocalPlayer p = AltoClef.getInstance().getPlayer();
      if (bed == null || p == null || !this.snap.spawnBedKnown) {
         return -1.0;
      }

      return bed.distanceTo(p.getX(), p.getY(), p.getZ());
   }

   private void switchSurvival(Survival.Action want, long now) {
      Survival.Action was = this.survival;
      this.survival = want;
      this.survivalSince = now;
      this.survivalTask = switch (want) {
         case RETREAT -> new RunAwayFromHostilesTask(24.0, true);
         case HEAL -> new WaitTask(90_000L, "Healing");
         case SLEEP -> new SleepThroughNightTask();
         case NONE -> null;
      };
      if (want != Survival.Action.NONE) {
         this.history(want == Survival.Action.SLEEP ? HistoryEntry.Kind.INFO : HistoryEntry.Kind.WARN, want.words + ".");
         if (this.watchdog.stepId() != null) {
            // Time spent staying alive does not count against the step.
            this.watchdog.begin(this.watchdog.stepId(), this.runningKind(), now);
         }
      } else if (was != Survival.Action.NONE) {
         this.history(HistoryEntry.Kind.INFO, "Back to work.");
         if (this.step != null || this.detour != null) {
            this.restartTicks = 2;
         }
      }
   }

   private void refreshPlan(long now) {
      Optional<GoalDefinition> goal = this.goal();
      if (goal.isPresent() && this.snap != null) {
         Planner.refresh(this.ws.plan, goal.get(), this.snap, this.goalContext());
         this.markDirty();
      }

      this.lastRefreshAt = now;
   }

   private Task continueStep(long now, boolean second) {
      StepSpec spec = this.detour != null ? this.detour : this.step.spec;
      if (this.detour == null && this.step.status != StepStatus.RUNNING) {
         // The world finished it, or the player skipped or moved it.
         if (this.step.status == StepStatus.DONE) {
            this.onStepDone(this.step, null);
         } else {
            this.stopStepTask();
            this.step = null;
         }

         return null;
      }

      if (this.stepTask == null) {
         this.startTaskFor(spec, now);
         if (this.stepTask == null) {
            return null;
         }
      }

      if (this.stepTask.isFinished()) {
         this.onTaskFinished(spec, now);
         return null;
      }

      if (second) {
         double fraction = this.fraction(spec);
         this.eta.sample(now, fraction);
         Watchdog.Observation o = this.observe(spec, fraction, now);
         Optional<Watchdog.Detection> d = this.watchdog.observe(o);
         if (d.isPresent()) {
            this.onProblem(d.get(), now);
            return this.fixTask;
         }

         this.reportProgress(spec, fraction, now);
      }

      return this.stepTask;
   }

   private double fraction(StepSpec spec) {
      if (this.stepTask instanceof adris.altoclef.project.ProjectBuildTask) {
         return this.projects.builtFraction(spec.arg("project"));
      }

      return StepCheck.fraction(spec, this.snap);
   }

   private Watchdog.Observation observe(StepSpec spec, double fraction, long now) {
      LocalPlayer p = AltoClef.getInstance().getPlayer();
      Watchdog.Observation o = new Watchdog.Observation(now, p.getX(), p.getY(), p.getZ(), McItems.signature(this.snap.inventory));
      o.progressSignature = Math.round(fraction * 10_000);
      o.emptySlots = this.snap.emptySlots;
      o.frozen = !p.isAlive() || p.isSleeping() || Minecraft.getInstance().gui.screen() != null && !(Minecraft.getInstance().gui.screen()
         instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>);
      if ((spec.kind == StepKind.BUILD_PROJECT || spec.kind == StepKind.LIGHT_AREA) && Tiers.bestToolTier(this.snap.inventory, "pickaxe") == Tiers.NONE) {
         o.missingTool = "pickaxe";
      }

      return o;
   }

   private void reportProgress(StepSpec spec, double fraction, long now) {
      String eta = Eta.text(this.eta.remainingMs(now));
      int pct = (int)Math.round(fraction * 100);
      if (now - this.lastJournalAt > 15_000L) {
         this.lastJournalAt = now;
         JobJournal.get().progress(this.stepLabel(spec), pct + "%");
      }

      if (this.settings.showActionBar && now - this.lastOverlayAt > 2_000L) {
         this.lastOverlayAt = now;
         this.overlay("Autopilot: " + spec.title + " (" + pct + "%" + (eta.isEmpty() ? "" : ", " + eta) + ")");
      }
   }

   private String stepLabel(StepSpec spec) {
      if (this.detour != null || this.ws.plan == null) {
         return spec.title;
      }

      int i = this.ws.plan.steps.indexOf(this.step);
      return "step " + (i + 1) + "/" + this.ws.plan.steps.size() + ": " + spec.title;
   }

   private void overlay(String text) {
      try {
         LocalPlayer p = AltoClef.getInstance().getPlayer();
         if (p != null) {
            p.sendOverlayMessage(Component.literal(text));
         }
      } catch (Exception e) {
         Debug.logInternal("Autopilot overlay: " + e.getMessage());
      }
   }

   private void setStatus(String what, String why) {
      if (!what.equals(this.status) || !why.equals(this.statusWhy)) {
         this.status = what;
         this.statusWhy = why;
         this.version++;
      }
   }

   private Task pickNext(long now) {
      Plan plan = this.ws.plan;
      Optional<GoalDefinition> goalOpt = this.goal();
      if (goalOpt.isEmpty()) {
         this.goalComplete = true;
         return null;
      }

      GoalDefinition goal = goalOpt.get();
      Optional<Step> next = this.nextRunnable(plan);
      if (next.isEmpty() && goal.continuous()) {
         this.refreshPlan(now);
         next = this.nextRunnable(plan);
      }

      // Urgent upkeep first (no pickaxe, no food, worn tools), except in Keep busy which does that itself.
      if (!"busy".equals(plan.goalId) && this.snap != null) {
         Set<String> cooling = new HashSet<>();
         this.detourCooldown.forEach((k, v) -> {
            if (v > now) {
               cooling.add(k);
            }
         });
         Optional<StepSpec> d = Upkeep.detour(this.snap, this.goalContext(), next.map(s -> s.spec).orElse(null), cooling);
         if (d.isPresent()) {
            this.detour = d.get();
            this.history(HistoryEntry.Kind.INFO, "Quick job first: " + this.detour.title + ".");
            this.startTaskFor(this.detour, now);
            return this.stepTask;
         }
      }

      if (next.isEmpty()) {
         Optional<Step> blocked = plan.currentOrBlocked();
         if (blocked.isPresent() && blocked.get().status == StepStatus.BLOCKED) {
            this.waitForPlayer(blocked.get());
            return null;
         }

         if (goal.continuous()) {
            this.setStatus("Looking for work", "Nothing needs doing right now.");
            return null;
         }

         this.completeGoal(goal);
         return null;
      }

      this.waitingFor = null;
      this.startStep(next.get(), now);
      return this.stepTask;
   }

   /** The first open step, except a build that waits for materials only the player can bring. */
   private Optional<Step> nextRunnable(Plan plan) {
      for (Step s : plan.steps) {
         if (!s.isOpen()) {
            continue;
         }

         String project = s.spec.arg("project");
         if (s.spec.kind == StepKind.BUILD_PROJECT && project != null) {
            for (Step other : plan.steps) {
               if (other.status == StepStatus.BLOCKED && project.equals(other.spec.arg("project"))) {
                  return Optional.empty();
               }
            }
         }

         return Optional.of(s);
      }

      return Optional.empty();
   }

   private void waitForPlayer(Step blocked) {
      String what = blocked.spec.title;
      if (!what.equals(this.waitingFor)) {
         this.waitingFor = what;
         this.history(HistoryEntry.Kind.WARN, "Waiting for you: " + what + ". " + blocked.spec.why);
         this.toast("Waiting for you: " + what);
         Debug.logMessage("Autopilot is waiting for you: " + what + ". " + blocked.spec.why + " Then: " + CommandDispatch.prefix() + "autopilot done");
         this.saveNow();
      }

      this.setStatus("Waiting for you: " + what, blocked.spec.why);
   }

   private void completeGoal(GoalDefinition goal) {
      if (!this.goalComplete) {
         this.goalComplete = true;
         this.ws.mode = WorldState.Mode.OFF;
         this.history(HistoryEntry.Kind.GOOD, "Goal complete: " + goal.title() + "!");
         this.toast("Goal complete: " + goal.title());
         this.setStatus("Goal complete", goal.title());
         this.saveNow();
      }
   }

   private void startStep(Step s, long now) {
      this.step = s;
      s.status = StepStatus.RUNNING;
      if (s.startedAt == 0) {
         s.startedAt = now;
      }

      this.history(HistoryEntry.Kind.INFO, "Now: " + s.spec.title + ".");
      if (s.spec.kind == StepKind.SET_HOME) {
         this.setHomeHere();
         this.onStepDone(s, "Home is here.");
         return;
      }

      if (s.spec.kind == StepKind.REGISTER_FARM) {
         this.onStepDone(s, this.registerFarm(s.spec));
         return;
      }

      this.startTaskFor(s.spec, now);
   }

   private void startTaskFor(StepSpec spec, long now) {
      this.stopStepTask();
      StepRunner.Prepared p;
      try {
         p = StepRunner.prepare(this, spec, this.snap);
      } catch (Throwable t) {
         this.logError("prepare " + spec.id, t);
         p = StepRunner.Prepared.cannot("It failed to start (" + t.getClass().getSimpleName() + ").");
      }

      if (p.nothingToDo()) {
         if (this.detour != null) {
            this.detour = null;
         } else if (this.step != null) {
            this.onStepDone(this.step, null);
         }

         return;
      }

      if (p.cannot() != null) {
         if (this.detour != null) {
            this.detourCooldown.put(this.detour.id, now + DETOUR_COOLDOWN_MS);
            this.history(HistoryEntry.Kind.WARN, "Quick job '" + this.detour.title + "' can't run: " + p.cannot());
            this.detour = null;
         } else if (this.step != null) {
            this.skipStep(this.step, p.cannot());
         }

         return;
      }

      this.stepTask = p.task();
      String id = this.detour != null ? this.detour.id : this.step.id();
      this.watchdog.begin(id, spec.kind, now);
      if (!id.equals(this.eta.stepId())) {
         this.eta.begin(spec, now, this.snap == null ? 0.0 : StepCheck.fraction(spec, this.snap));
      }

      this.setStatus(spec.title, spec.why);
      JobJournal.get().progress(this.stepLabel(spec), "");
   }

   private void stopStepTask() {
      // The AutopilotTask stops whatever it ran when the returned task changes.
      this.stepTask = null;
   }

   private void onTaskFinished(StepSpec spec, long now) {
      Task finished = this.stepTask;
      String problem = null;
      if (finished instanceof adris.altoclef.project.ProjectBuildTask) {
         Optional<ProjectRecord> p = this.projects.get(spec.arg("project"));
         if (p.isPresent() && p.get().built) {
            this.projects.markBuilt(p.get().id, now);
         } else {
            problem = p.isEmpty() ? "The project is gone from the project list." : "Building stopped at " + p.get().percent + "% (the chat says why).";
         }
      } else if (finished instanceof GatherTask g) {
         problem = g.problem();
      } else if (finished instanceof CollectFarmTask c) {
         this.recordHaul(spec.arg("farm"), c.haul(), now);
      } else if (finished instanceof AtHomeTask home && home.inner() instanceof PlaceBedAndSetSpawnTask bed || finished instanceof PlaceBedAndSetSpawnTask) {
         PlaceBedAndSetSpawnTask bedTask = finished instanceof PlaceBedAndSetSpawnTask b2 ? b2 : (PlaceBedAndSetSpawnTask)((AtHomeTask)finished).inner();
         this.recordBed(bedTask.getBedSleptPos());
      }

      this.snap = this.snapshots.build(this);
      this.snapAt = now;
      if (this.detour != null) {
         StepSpec d = this.detour;
         this.detour = null;
         this.stepTask = null;
         this.history(HistoryEntry.Kind.GOOD, "Done: " + d.title + ".");
         return;
      }

      if (spec.kind.oneShot || StepCheck.satisfied(spec, this.snap, this.step.wasDone)) {
         this.onStepDone(this.step, null);
      } else {
         this.onProblem(new Watchdog.Detection(Watchdog.Problem.TASK_GAVE_UP, problem), now);
      }
   }

   private void onStepDone(Step s, String note) {
      long now = System.currentTimeMillis();
      s.status = StepStatus.DONE;
      s.finishedAt = now;
      s.problems = 0;
      s.wasDone = true;
      if (note != null) {
         s.note = note;
      }

      this.ws.stepsDone++;
      this.history(HistoryEntry.Kind.GOOD, "Done: " + s.spec.title + "." + (note == null || note.equals("Already done.") ? "" : " " + note));
      if (s.spec.kind == StepKind.DEPOT_SORT) {
         this.ws.lastDepotSortMs = now;
      }

      if (s.spec.kind == StepKind.LIGHT_AREA || s.spec.kind == StepKind.CRAFTING_CORNER) {
         this.snapshots.rescanSoon();
      }

      if (s == this.step) {
         this.stopStepTask();
         this.step = null;
      }

      this.lastRefreshAt = 0;
      this.saveNow();
   }

   private void skipStep(Step s, String reason) {
      s.status = StepStatus.SKIPPED;
      s.note = reason;
      this.ws.stepsSkipped++;
      this.history(HistoryEntry.Kind.BAD, "Skipped '" + s.spec.title + "': " + reason);
      this.toast("Skipped: " + s.spec.title);
      if (s == this.step) {
         this.stopStepTask();
         this.step = null;
      }

      this.saveNow();
   }

   private void onProblem(Watchdog.Detection d, long now) {
      if (this.detour != null) {
         this.history(HistoryEntry.Kind.WARN, "Quick job '" + this.detour.title + "' did not work: " + d.sentence());
         this.detourCooldown.put(this.detour.id, now + DETOUR_COOLDOWN_MS);
         this.detour = null;
         this.stopStepTask();
         return;
      }

      Step s = this.step;
      s.problems++;
      Watchdog.Fix fix = Watchdog.fixFor(d.problem(), s.problems, this.depot.exists(), this.settings.maxFixAttempts);
      if (fix == Watchdog.Fix.SKIP) {
         this.skipStep(s, Watchdog.skipReason(d.problem(), s.problems - 1) + (d.detail() == null ? "" : " (" + d.detail() + ")"));
         return;
      }

      s.note = d.sentence();
      this.history(HistoryEntry.Kind.WARN, d.sentence() + " Trying: " + fix.words + " (" + s.problems + "/" + this.settings.maxFixAttempts + ").");
      this.stopStepTask();
      switch (fix) {
         case RESTART -> this.restartTicks = 3;
         case WANDER_THEN_RESTART -> this.startFix(new TimeoutWanderTask(12.0F), fix.words, now);
         case STORE_THEN_RETRY -> {
            Task store = this.depot.storeAllExcept(KeepRules.keep(this.ws.plan));
            this.startFix(store != null ? store : new FreeSlotsTask(4), fix.words, now);
         }
         case FREE_SLOTS_THEN_RETRY -> this.startFix(new FreeSlotsTask(4), fix.words, now);
         case GET_TOOL_THEN_RETRY -> {
            String tool = this.snap != null && this.snap.haveWithDepot("iron_ingot") >= 3 ? "iron_pickaxe" : "stone_pickaxe";
            this.startFix(TaskCatalogue.getItemTask(tool, 1), fix.words, now);
         }
         case SKIP -> {
         }
      }

      this.saveNow();
   }

   private void startFix(Task t, String words, long now) {
      this.fixTask = t;
      this.fixWords = words;
      this.fixStartedAt = now;
      if (t == null) {
         this.restartTicks = 3;
      }
   }

   /** Called by {@link AutopilotTask} when a step's task threw. The game goes on; the step gets a fix. */
   synchronized void onTaskError(Task failed, Throwable t) {
      this.logError("task " + (failed == null ? "?" : failed.toString()), t);
      if (failed != null && failed == this.survivalTask) {
         this.switchSurvival(Survival.Action.NONE, System.currentTimeMillis());
         return;
      }

      if (failed != null && failed == this.fixTask) {
         this.fixTask = null;
         this.restartTicks = 3;
         return;
      }

      if (this.step != null || this.detour != null) {
         this.onProblem(new Watchdog.Detection(Watchdog.Problem.TASK_ERROR, t.getClass().getSimpleName()), System.currentTimeMillis());
      }
   }

   /**
    * From the guarded task-runner tick: an error in AltoClef (outside the step's own task) while Autopilot runs. The
    * game keeps going; the step gets a fix, and if the error keeps coming back Autopilot pauses. True if handled.
    */
   synchronized boolean onRunnerError(Throwable t) {
      if (!this.isOurTaskRunning()) {
         return false;
      }

      long now = System.currentTimeMillis();
      if (now - this.runnerErrorWindowStart > 60_000L) {
         this.runnerErrorWindowStart = now;
         this.runnerErrors = 0;
      }

      this.runnerErrors++;
      if (this.runnerErrors > 30) {
         this.logError("task runner (repeating)", t);
         this.pause("AltoClef kept running into an error (" + t.getClass().getSimpleName() + "). Paused to be safe; see autopilot.log.");
         return true;
      }

      if (now - this.lastRunnerErrorAt < 10_000L) {
         return true;
      }

      this.lastRunnerErrorAt = now;
      this.logError("task runner", t);
      if (this.step != null || this.detour != null) {
         this.onProblem(new Watchdog.Detection(Watchdog.Problem.TASK_ERROR, t.getClass().getSimpleName()), now);
      }

      return true;
   }

   // ================================================================ farms and beds

   private String registerFarm(StepSpec spec) {
      String id = spec.arg("farm");
      Optional<ProjectRecord> p = this.projects.get(spec.arg("project"));
      FarmRecord f = this.ws.farms.computeIfAbsent(id, k -> new FarmRecord());
      f.id = id;
      f.projectId = spec.arg("project");
      f.name = p.map(x -> x.name).orElse(id);
      f.collectEveryMinutes = this.settings.farmCollectMinutes;
      f.containers.clear();
      if (p.isPresent() && p.get().origin != null) {
         ProjectRecord r = p.get();
         f.min = r.origin;
         f.max = new Pos(r.origin.x + Math.max(0, r.size[0] - 1), r.origin.y + Math.max(0, r.size[1] - 1), r.origin.z + Math.max(0, r.size[2] - 1));
         f.outputPerHour = new LinkedHashMap<>(r.outputPerHour);
         AltoClef mod = AltoClef.getInstance();
         for (BlockPos b : BlockPos.betweenClosed(new BlockPos(f.min.x, f.min.y, f.min.z), new BlockPos(f.max.x, f.max.y, f.max.z))) {
            if (mod.getWorld().isLoaded(b) && CollectFarmTask.isOutputContainer(mod.getWorld().getBlockState(b).getBlock())) {
               f.containers.add(new Pos(b.getX(), b.getY(), b.getZ()));
            }
         }
      }

      f.registered = true;
      f.registeredAt = System.currentTimeMillis();
      f.lastCollectedMs = System.currentTimeMillis();
      this.markDirty();
      return f.containers.isEmpty()
         ? "No output chest found yet; add one and run it again."
         : "Found " + f.containers.size() + (f.containers.size() == 1 ? " output container." : " output containers.");
   }

   /** Add a farm Autopilot did not build: every chest and barrel within {@code radius} of the player. */
   public synchronized String addFarmHere(String name, int radius) {
      AltoClef mod = AltoClef.getInstance();
      LocalPlayer p = mod.getPlayer();
      if (p == null) {
         return "Not in a world.";
      }

      String id = name.toLowerCase().replaceAll("[^a-z0-9]+", "_");
      FarmRecord f = new FarmRecord();
      f.id = id;
      f.name = name;
      BlockPos c = p.blockPosition();
      f.min = new Pos(c.getX() - radius, c.getY() - radius, c.getZ() - radius);
      f.max = new Pos(c.getX() + radius, c.getY() + radius, c.getZ() + radius);
      for (BlockPos b : BlockPos.betweenClosed(c.offset(-radius, -radius, -radius), c.offset(radius, radius, radius))) {
         if (mod.getWorld().isLoaded(b) && CollectFarmTask.isOutputContainer(mod.getWorld().getBlockState(b).getBlock())
            && !FurnaceBank.get().isProtected(b) && !adris.altoclef.depot.Depot.get().isProtected(b)) {
            f.containers.add(new Pos(b.getX(), b.getY(), b.getZ()));
         }
      }

      if (f.containers.isEmpty()) {
         return "No chests or barrels within " + radius + " blocks.";
      }

      f.registered = true;
      f.registeredAt = System.currentTimeMillis();
      f.lastCollectedMs = System.currentTimeMillis();
      f.collectEveryMinutes = this.settings.farmCollectMinutes;
      this.ws.farms.put(id, f);
      this.history(HistoryEntry.Kind.GOOD, "Added farm " + name + " (" + f.containers.size() + " containers).");
      this.saveNow();
      return "Farm '" + name + "' added with " + f.containers.size() + " containers. Farms and Keep busy now collect it.";
   }

   public synchronized boolean removeFarm(String id) {
      boolean removed = this.ws.farms.remove(id) != null;
      if (removed) {
         this.history(HistoryEntry.Kind.INFO, "Removed farm " + id + ".");
         this.saveNow();
      }

      return removed;
   }

   private void recordHaul(String farmId, Map<String, Integer> haul, long now) {
      FarmRecord f = this.ws.farms.get(farmId);
      if (f == null) {
         return;
      }

      f.lastCollectedMs = now;
      f.lastHaul = new LinkedHashMap<>(haul);
      int total = 0;
      for (Map.Entry<String, Integer> e : haul.entrySet()) {
         f.collected.merge(e.getKey(), (long)e.getValue(), Long::sum);
         total += e.getValue();
      }

      this.history(HistoryEntry.Kind.GOOD, "Collected " + total + " items from " + f.name + ".");
   }

   private void recordBed(BlockPos pos) {
      BlockPos bed = pos;
      AltoClef mod = AltoClef.getInstance();
      if (bed == null && mod.getPlayer() != null) {
         BlockPos c = mod.getPlayer().blockPosition();
         for (BlockPos b : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 2, 5))) {
            if (mod.getWorld().getBlockState(b).getBlock() instanceof BedBlock) {
               bed = b.immutable();
               break;
            }
         }
      }

      if (bed != null) {
         this.ws.bed = new Pos(bed.getX(), bed.getY(), bed.getZ());
         this.history(HistoryEntry.Kind.GOOD, "Your bed is at " + this.ws.bed + ".");
      }
   }

   // ================================================================ text for commands

   public String describeNext() {
      Plan plan = this.ws.plan;
      if (plan == null) {
         return "";
      }

      Optional<Step> next = plan.currentOrBlocked();
      return next.map(s -> "First: " + s.spec.title + " - " + s.spec.why).orElse("Everything is done already.");
   }

   public String statusLine() {
      if (this.ws.plan == null) {
         return "Autopilot is off. Start a goal: " + CommandDispatch.prefix() + "autopilot start <" + String.join("|",
            Goals.all().stream().map(GoalDefinition::id).toList()) + ">";
      }

      String goal = this.goal().map(GoalDefinition::title).orElse(this.ws.plan.goalId);
      int done = this.ws.plan.countWith(StepStatus.DONE);
      int total = this.ws.plan.steps.size();
      return switch (this.ws.mode) {
         case OFF -> "Autopilot is off (last goal: " + goal + ", " + done + "/" + total + " steps done).";
         case PAUSED -> "Autopilot paused (" + goal + ", " + done + "/" + total + "): " + (this.ws.pauseReason == null ? "" : this.ws.pauseReason);
         case RUNNING -> "Autopilot: " + goal + ", " + done + "/" + total + " steps done. Now: " + (this.status.isEmpty() ? "-" : this.status)
            + (this.etaText().isEmpty() ? "" : " (" + this.etaText() + ")");
      };
   }

   public List<String> planLines() {
      List<String> out = new ArrayList<>();
      if (this.ws.plan == null) {
         out.add("No plan.");
         return out;
      }

      int i = 1;
      for (Step s : this.ws.plan.steps) {
         String mark = switch (s.status) {
            case DONE -> "[done]";
            case SKIPPED -> "[skipped]";
            case BLOCKED -> "[waiting for you]";
            case RUNNING -> "[now]";
            case PENDING -> "[ ]";
         };
         out.add(i++ + ". " + mark + " " + s.spec.title + "  (" + s.id() + ")" + (s.note == null ? "" : " - " + s.note));
      }

      return out;
   }
}
