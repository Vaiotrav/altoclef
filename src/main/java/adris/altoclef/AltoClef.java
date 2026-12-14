package adris.altoclef;

import adris.altoclef.butler.Butler;
import adris.altoclef.chains.DeathMenuChain;
import adris.altoclef.chains.FoodChain;
import adris.altoclef.chains.MLGBucketFallChain;
import adris.altoclef.chains.MobDefenseChain;
import adris.altoclef.chains.PlayerInteractionFixChain;
import adris.altoclef.chains.PreEquipItemChain;
import adris.altoclef.chains.UnstuckChain;
import adris.altoclef.chains.UserTaskChain;
import adris.altoclef.chains.WorldSurvivalChain;
import adris.altoclef.commandsystem.CommandExecutor;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.commandsystem.TabCompleter;
import adris.altoclef.control.InputControls;
import adris.altoclef.control.PlayerExtraController;
import adris.altoclef.control.SlotHandler;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientRenderEvent;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.eventbus.events.SendChatEvent;
import adris.altoclef.eventbus.events.TitleScreenEntryEvent;
import adris.altoclef.multiversion.DrawContextWrapper;
import adris.altoclef.multiversion.versionedfields.Blocks;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.tasksystem.TaskRunner;
import adris.altoclef.trackers.BlockScanner;
import adris.altoclef.trackers.CraftingRecipeTracker;
import adris.altoclef.trackers.EntityTracker;
import adris.altoclef.trackers.MiscBlockTracker;
import adris.altoclef.trackers.SimpleChunkTracker;
import adris.altoclef.trackers.TrackerManager;
import adris.altoclef.trackers.storage.ContainerSubTracker;
import adris.altoclef.trackers.storage.ItemStorageTracker;
import adris.altoclef.ui.AltoClefTickChart;
import adris.altoclef.ui.CommandStatusOverlay;
import adris.altoclef.ui.MessagePriority;
import adris.altoclef.ui.MessageSender;
import adris.altoclef.util.helpers.StorageHelper;
import baritone.Baritone;
import baritone.altoclef.AltoClefSettings;
import baritone.api.BaritoneAPI;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public class AltoClef implements ModInitializer {
   private static final Queue<Consumer<AltoClef>> _postInitQueue = new ArrayDeque<>();
   private static CommandExecutor commandExecutor;
   private TaskRunner taskRunner;
   private TrackerManager trackerManager;
   private BotBehaviour botBehaviour;
   private PlayerExtraController extraController;
   private UserTaskChain userTaskChain;
   private FoodChain foodChain;
   private MobDefenseChain mobDefenseChain;
   private MLGBucketFallChain mlgBucketChain;
   private ItemStorageTracker storageTracker;
   private ContainerSubTracker containerSubTracker;
   private EntityTracker entityTracker;
   private BlockScanner blockScanner;
   private SimpleChunkTracker chunkTracker;
   private MiscBlockTracker miscBlockTracker;
   private CraftingRecipeTracker craftingRecipeTracker;
   private CommandStatusOverlay commandStatusOverlay;
   private AltoClefTickChart altoClefTickChart;
   private Settings settings;
   private MessageSender messageSender;
   private InputControls inputControls;
   private SlotHandler slotHandler;
   private Butler butler;
   private boolean paused = false;
   private Task storedTask;
   private static AltoClef instance;

   public static boolean inGame() {
      return Minecraft.getInstance().player != null && Minecraft.getInstance().getConnection() != null;
   }

   public static CommandExecutor getCommandExecutor() {
      return commandExecutor;
   }

   public void onInitialize() {
      EventBus.subscribe(TitleScreenEntryEvent.class, evt -> this.onInitializeLoad());
      if (instance != null) {
         throw new IllegalStateException("AltoClef already loaded!");
      }

      instance = this;
   }

   public void onInitializeLoad() {
      this.initializeBaritoneSettings();
      commandExecutor = new CommandExecutor(this);
      this.taskRunner = new TaskRunner(this);
      this.trackerManager = new TrackerManager(this);
      this.botBehaviour = new BotBehaviour(this);
      this.extraController = new PlayerExtraController(this);
      this.userTaskChain = new UserTaskChain(this.taskRunner);
      this.mobDefenseChain = new MobDefenseChain(this.taskRunner);
      new DeathMenuChain(this.taskRunner);
      new PlayerInteractionFixChain(this.taskRunner);
      this.mlgBucketChain = new MLGBucketFallChain(this.taskRunner);
      new UnstuckChain(this.taskRunner);
      new PreEquipItemChain(this.taskRunner);
      new WorldSurvivalChain(this.taskRunner);
      this.foodChain = new FoodChain(this.taskRunner);
      this.storageTracker = new ItemStorageTracker(this, this.trackerManager, container -> this.containerSubTracker = container);
      this.entityTracker = new EntityTracker(this.trackerManager);
      this.blockScanner = new BlockScanner(this);
      this.chunkTracker = new SimpleChunkTracker(this);
      this.miscBlockTracker = new MiscBlockTracker(this);
      this.craftingRecipeTracker = new CraftingRecipeTracker(this.trackerManager);
      this.commandStatusOverlay = new CommandStatusOverlay();
      this.altoClefTickChart = new AltoClefTickChart(Minecraft.getInstance().font);
      this.messageSender = new MessageSender();
      this.inputControls = new InputControls();
      this.slotHandler = new SlotHandler(this);
      this.butler = new Butler(this);
      this.initializeCommands();
      Settings.load(
         newSettings -> {
            this.settings = newSettings;
            List<Item> baritoneCanPlace = Arrays.stream(this.settings.getThrowawayItems(true))
               .filter(item -> item != Items.SOUL_SAND && item != Items.MAGMA_BLOCK && item != Items.SAND && item != Items.GRAVEL)
               .toList();
            ((List)this.getClientBaritoneSettings().acceptableThrowawayItems.value).addAll(baritoneCanPlace);
            if ((!this.getUserTaskChain().isActive() || this.getUserTaskChain().isRunningIdleTask())
               && this.getModSettings().shouldRunIdleCommandWhenNotActive()) {
               this.getUserTaskChain().signalNextTaskToBeIdleTask();
               getCommandExecutor().executeWithPrefix(this.getModSettings().getIdleCommand());
            }

            this.getExtraBaritoneSettings().avoidBlockBreak(blockPos -> this.settings.isPositionExplicitlyProtected(blockPos));
            this.getExtraBaritoneSettings().avoidBlockPlace(blockPos -> this.settings.isPositionExplicitlyProtected(blockPos));
            this.getExtraBaritoneSettings().getForceSaveToolPredicates().add((state, item) -> StorageHelper.shouldSaveStack(this, state.getBlock(), item));
         }
      );
      EventBus.subscribe(SendChatEvent.class, evt -> {
         String line = evt.message;
         if (getCommandExecutor().isClientCommand(line)) {
            evt.cancel();
            // quiet-ui: typed in chat, answered in a toast and the Activity tab (never in chat).
            adris.altoclef.ui.notify.Notifier.userCall(line.strip(), () -> getCommandExecutor().execute(line));
         }
      });
      EventBus.subscribe(ClientTickEvent.class, evt -> {
         long nanos = System.nanoTime();
         this.onClientTick();
         this.altoClefTickChart.pushTickNanos(System.nanoTime() - nanos);
      });
      EventBus.subscribe(ClientRenderEvent.class, evt -> this.onClientRenderOverlay(evt.context));
      Playground.IDLE_TEST_INIT_FUNCTION(this);
      TaskCatalogue.init();
      this.getClientBaritone().getGameEventHandler().registerEventListener(new TabCompleter());
      this.runEnqueuedPostInits();
   }

   private void onClientTick() {
      adris.altoclef.ui.notify.Notifier.tick(); // quiet-ui: keeps Baritone's logger pointed at the Activity tab
      this.runEnqueuedPostInits();
      this.inputControls.onTickPre();

      this.storageTracker.setDirty();
      this.containerSubTracker.onServerTick();
      this.miscBlockTracker.tick();
      this.trackerManager.tick();
      this.blockScanner.tick();
      this.taskRunner.tick();
      this.messageSender.tick();
      this.inputControls.onTickPost();
   }

   public void stopTasks() {
      CommandQueue.getInstance().clear();
      if (this.userTaskChain != null) {
         this.userTaskChain.cancel(this);
      }

      if (this.taskRunner.getCurrentTaskChain() != null) {
         this.taskRunner.getCurrentTaskChain().stop();
      }

      this.commandStatusOverlay.resetTimer();
   }

   private void onClientRenderOverlay(DrawContextWrapper context) {
      if (this.settings.shouldShowTaskChain()) {
         this.commandStatusOverlay.render(this, context);
      }

      if (this.settings.shouldShowDebugTickMs()) {
         this.altoClefTickChart.render(this, context, 1, context.getScaledWindowWidth() / 2 - 124);
      }
   }

   private void initializeBaritoneSettings() {
      adris.altoclef.ui.notify.BaritoneOutput.install(); // quiet-ui: Baritone's output goes to the Activity tab, not chat
      this.getExtraBaritoneSettings().canWalkOnEndPortal(false);
      this.getClientBaritoneSettings().freeLook.value = false;
      this.getClientBaritoneSettings().overshootTraverse.value = false;
      this.getClientBaritoneSettings().allowOvershootDiagonalDescend.value = true;
      this.getClientBaritoneSettings().allowInventory.value = true;
      this.getClientBaritoneSettings().allowParkour.value = false;
      this.getClientBaritoneSettings().allowParkourAscend.value = false;
      this.getClientBaritoneSettings().allowParkourPlace.value = false;
      this.getClientBaritoneSettings().allowDiagonalDescend.value = false;
      this.getClientBaritoneSettings().allowDiagonalAscend.value = false;
      this.getClientBaritoneSettings().blocksToAvoid.value = new LinkedList<>(
         List.of(
            Blocks.FLOWERING_AZALEA,
            Blocks.AZALEA,
            Blocks.POWDER_SNOW,
            Blocks.BIG_DRIPLEAF,
            Blocks.BIG_DRIPLEAF_STEM,
            Blocks.CAVE_VINES,
            Blocks.CAVE_VINES_PLANT,
            Blocks.TWISTING_VINES,
            Blocks.TWISTING_VINES_PLANT,
            Blocks.SWEET_BERRY_BUSH,
            Blocks.WARPED_ROOTS,
            Blocks.VINE,
            Blocks.SHORT_GRASS,
            Blocks.FERN,
            Blocks.TALL_GRASS,
            Blocks.LARGE_FERN,
            Blocks.SMALL_AMETHYST_BUD,
            Blocks.MEDIUM_AMETHYST_BUD,
            Blocks.LARGE_AMETHYST_BUD,
            Blocks.AMETHYST_CLUSTER,
            Blocks.SCULK,
            Blocks.SCULK_VEIN
         )
      );
      ((List)this.getClientBaritoneSettings().blocksToAvoidBreaking.value).add(Blocks.NETHER_PORTAL);
      ((List)this.getClientBaritoneSettings().blocksToDisallowBreaking.value).add(Blocks.NETHER_PORTAL);
      this.getClientBaritoneSettings().fadePath.value = true;
      this.getClientBaritoneSettings().mineScanDroppedItems.value = false;
      this.getClientBaritoneSettings().mineDropLoiterDurationMSThanksLouca.value = 0L;
      this.getExtraBaritoneSettings().configurePlaceBucketButDontFall(true);
      this.getClientBaritoneSettings().randomLooking.value = 0.0;
      this.getClientBaritoneSettings().randomLooking113.value = 0.0;
      this.getClientBaritoneSettings().failureTimeoutMS.reset();
      this.getClientBaritoneSettings().planAheadFailureTimeoutMS.reset();
      this.getClientBaritoneSettings().movementTimeoutTicks.reset();
   }

   private void initializeCommands() {
      try {
         AltoClefCommands.init();
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   public static AltoClef getInstance() {
      return instance;
   }

   public TaskRunner getTaskRunner() {
      return this.taskRunner;
   }

   public UserTaskChain getUserTaskChain() {
      return this.userTaskChain;
   }

   public BotBehaviour getBehaviour() {
      return this.botBehaviour;
   }

   public boolean isPaused() {
      return this.paused;
   }

   public void setPaused(boolean pausing) {
      this.paused = pausing;
   }

   public void setStoredTask(Task currentTask) {
      this.storedTask = currentTask;
   }

   public Task getStoredTask() {
      return this.storedTask;
   }

   public ItemStorageTracker getItemStorage() {
      return this.storageTracker;
   }

   public EntityTracker getEntityTracker() {
      return this.entityTracker;
   }

   public CraftingRecipeTracker getCraftingRecipeTracker() {
      return this.craftingRecipeTracker;
   }

   public BlockScanner getBlockScanner() {
      return this.blockScanner;
   }

   public SimpleChunkTracker getChunkTracker() {
      return this.chunkTracker;
   }

   public MiscBlockTracker getMiscBlockTracker() {
      return this.miscBlockTracker;
   }

   public Baritone getClientBaritone() {
      return this.getPlayer() == null
         ? (Baritone)BaritoneAPI.getProvider().getPrimaryBaritone()
         : (Baritone)BaritoneAPI.getProvider().getBaritoneForPlayer(this.getPlayer());
   }

   public baritone.api.Settings getClientBaritoneSettings() {
      return Baritone.settings();
   }

   public AltoClefSettings getExtraBaritoneSettings() {
      return AltoClefSettings.getInstance();
   }

   public Settings getModSettings() {
      return this.settings;
   }

   public Butler getButler() {
      return this.butler;
   }

   public MessageSender getMessageSender() {
      return this.messageSender;
   }

   public SlotHandler getSlotHandler() {
      return this.slotHandler;
   }

   public LocalPlayer getPlayer() {
      return Minecraft.getInstance().player;
   }

   public ClientLevel getWorld() {
      return Minecraft.getInstance().level;
   }

   public MultiPlayerGameMode getController() {
      return Minecraft.getInstance().gameMode;
   }

   public PlayerExtraController getControllerExtras() {
      return this.extraController;
   }

   public InputControls getInputControls() {
      return this.inputControls;
   }

   public void runUserTask(Task task) {
      this.runUserTask(task, () -> {});
   }

   public void runUserTask(Task task, Runnable onFinish) {
      this.userTaskChain.runTask(this, task, onFinish);
   }

   /** AltoClef-internal cancel (disconnect, death screen): the job journal keeps the job so it can be resumed. */
   public void cancelUserTask() {
      adris.altoclef.journal.JobJournal.get().runCancelling(() -> this.userTaskChain.cancel(this));
   }

   public FoodChain getFoodChain() {
      return this.foodChain;
   }

   public MobDefenseChain getMobDefenseChain() {
      return this.mobDefenseChain;
   }

   public MLGBucketFallChain getMLGBucketChain() {
      return this.mlgBucketChain;
   }

   public void log(String message) {
      this.log(message, MessagePriority.TIMELY);
   }

   public void log(String message, MessagePriority priority) {
      Debug.logMessage(message);
   }

   public void logWarning(String message) {
      this.logWarning(message, MessagePriority.TIMELY);
   }

   public void logWarning(String message, MessagePriority priority) {
      Debug.logWarning(message);
   }

   private void runEnqueuedPostInits() {
      synchronized (_postInitQueue) {
         while (!_postInitQueue.isEmpty()) {
            _postInitQueue.poll().accept(this);
         }
      }
   }
}
