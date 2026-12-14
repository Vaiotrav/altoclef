package adris.altoclef;

import adris.altoclef.control.KillAura;
import adris.altoclef.multiversion.versionedfields.Items;
import adris.altoclef.tasks.movement.DefaultGoToDimensionTask;
import adris.altoclef.util.BlockRange;
import adris.altoclef.util.helpers.ConfigHelper;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.serialization.IFailableConfigFile;
import adris.altoclef.util.serialization.ItemDeserializer;
import adris.altoclef.util.serialization.ItemSerializer;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.google.common.collect.Streams;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonAutoDetect(fieldVisibility = Visibility.ANY)
public class Settings implements IFailableConfigFile {
   public static final String SETTINGS_PATH = "altoclef_settings.json";
   @JsonIgnore
   private transient boolean failedToLoad = false;
   private boolean showDebugTickMs = false;
   private boolean showTaskChains = true;
   private boolean hideAllWarningLogs = false;
   private String commandPrefix = "@";
   private String logLevel = "NORMAL";
   private String chatLogPrefix = "[Alto Clef] ";
   /**
    * quiet-ui: AltoClef shows its messages in toasts and the H screen's Activity tab, never in chat. true = also print
    * them in chat the old way (and let Baritone's lines through). See docs/NO-CHAT.md.
    */
   private boolean chatMessages = false;
   private boolean showTimer = true;
   private boolean showKeyHints = true;
   /** Seconds after joining before an unfinished job (altoclef/jobs.json) resumes by itself; 0 = ask (toast, H screen). */
   private int autoResumeSeconds = 0;
   /**
    * The depot (@depot) is used automatically (@get takes from it first, gathering and smelting store into it, builders
    * refill from it) when it is in the same dimension within this many blocks; 0 = never automatically.
    */
   private int depotRange = 300;
   /** What @depot deposit all leaves in the inventory (see README: tools, sword, food N, scaffold N, item N). */
   private List<String> depotKeep = new java.util.ArrayList<>(adris.altoclef.depot.plan.KeepPlanner.DEFAULT);
   /** When every depot container is full, craft and place another double chest (in a tidy wall next to it). */
   private boolean depotAutoExpand = true;
   /** @depot sort puts a sign on top of each stack of containers saying which section it is. */
   private boolean depotSortSigns = true;
   /** When a @smelt job at the furnace bank finishes, store what it smelted in the depot (when one is in range). */
   private boolean depotStoreSmelted = true;
   private float containerItemMoveDelay = 0.2F;
   private boolean useCraftingBookToCraft = true;
   private float resourcePickupDropRange = -1.0F;
   /**
    * Food (hunger points) to carry: below this the bot takes more food from the depot, but only when it is at the depot
    * anyway (0 = never top up). It leaves a task for food only in an emergency (starving, or hurt and too hungry to heal).
    */
   private int minimumFoodAllowed = 10;
   /** Hunger points of food to bring back when it gets food (from the depot first; hunting only when starving). */
   private int foodUnitsToCollect = 20;
   /** @get gathers exactly what the recipe chain needs; this many extra of each gathered resource on top (0 = exact). */
   private int gatherBuffer = 0;
   /**
    * Gathering for a task prefers sources within this many blocks of where the task started, and goes further only when
    * nothing closer is known (it says so). 0 = no limit.
    */
   private int gatherRadius = 64;
   private float resourceChestLocateRange = 500.0F;
   private float resourceMineRange = 100.0F;
   private boolean avoidSearchingDungeonChests = true;
   private boolean avoidOceanBlocks = false;
   private float entityReachRange = 4.0F;
   private boolean collectPickaxeFirst = true;
   private boolean replantCrops = true;
   private boolean mobDefense = true;
   private KillAura.Strategy forceFieldStrategy = KillAura.Strategy.SMART;
   private boolean dodgeProjectiles = true;
   private boolean killOrAvoidAnnoyingHostiles = true;
   private boolean avoidDrowning = true;
   private boolean autoCloseScreenWhenLookingOrMining = true;
   private boolean extinguishSelfWithWater = true;
   private boolean autoEat = true;
   private boolean autoMLGBucket = true;
   private boolean autoReconnect = true;
   private boolean autoRespawn = true;
   private DefaultGoToDimensionTask.OVERWORLD_TO_NETHER_BEHAVIOUR overworldToNetherBehaviour = DefaultGoToDimensionTask.OVERWORLD_TO_NETHER_BEHAVIOUR.BUILD_PORTAL_VANILLA;
   private int netherFastTravelWalkingRange = 600;
   private String idleCommand = "";
   private String deathCommand = "";
   @JsonSerialize(using = ItemSerializer.class)
   @JsonDeserialize(using = ItemDeserializer.class)
   private List<Item> throwawayItems = Arrays.asList(
      Items.DRIPSTONE_BLOCK,
      Items.ROOTED_DIRT,
      Items.GRAVEL,
      Items.SAND,
      Items.DIORITE,
      Items.ANDESITE,
      Items.GRANITE,
      Items.TUFF,
      Items.COBBLESTONE,
      Items.DIRT,
      Items.COBBLED_DEEPSLATE,
      Items.ACACIA_LEAVES,
      Items.BIRCH_LEAVES,
      Items.DARK_OAK_LEAVES,
      Items.OAK_LEAVES,
      Items.JUNGLE_LEAVES,
      Items.SPRUCE_LEAVES,
      Items.NETHERRACK,
      Items.MAGMA_BLOCK,
      Items.SOUL_SOIL,
      Items.SOUL_SAND,
      Items.NETHER_BRICKS,
      Items.NETHER_BRICK,
      Items.BASALT,
      Items.BLACKSTONE,
      Items.END_STONE,
      Items.SANDSTONE,
      Items.STONE_BRICKS
   );
   private int reservedBuildingBlockCount = 64;
   private boolean dontThrowAwayCustomNameItems = true;
   private boolean dontThrowAwayEnchantedItems = true;
   private boolean throwAwayUnusedItems = true;
   @JsonSerialize(using = ItemSerializer.class)
   @JsonDeserialize(using = ItemDeserializer.class)
   private List<Item> importantItems = Streams.concat(
         new Stream[]{
            Stream.of(
               Items.TOTEM_OF_UNDYING,
               Items.ENCHANTED_GOLDEN_APPLE,
               Items.ENDER_EYE,
               Items.TRIDENT,
               Items.DIAMOND,
               Items.DIAMOND_BLOCK,
               Items.NETHERITE_SCRAP,
               Items.NETHERITE_INGOT,
               Items.NETHERITE_BLOCK
            ),
            Stream.of(ItemHelper.DIAMOND_ARMORS),
            Stream.of(ItemHelper.NETHERITE_ARMORS),
            Stream.of(ItemHelper.DIAMOND_TOOLS),
            Stream.of(ItemHelper.NETHERITE_TOOLS),
            Stream.of(ItemHelper.SHULKER_BOXES)
         }
      )
      .toList();
   private boolean limitFuelsToSupportedFuels = true;
   @JsonSerialize(using = ItemSerializer.class)
   @JsonDeserialize(using = ItemDeserializer.class)
   private List<Item> supportedFuels = Streams.concat(new Stream[]{Stream.of(Items.COAL, Items.CHARCOAL)}).toList();
   private BlockPos homeBasePosition = new BlockPos(0, 64, 0);
   private List<BlockRange> areasToProtect = Collections.emptyList();

   public static void load(Consumer<Settings> onReload) {
      ConfigHelper.loadConfig("altoclef_settings.json", Settings::new, Settings.class, onReload);
   }

   public boolean shouldShowTaskChain() {
      return this.showTaskChains;
   }

   public boolean shouldShowDebugTickMs() {
      return this.showDebugTickMs;
   }

   public boolean shouldHideAllWarningLogs() {
      return this.hideAllWarningLogs;
   }

   /** quiet-ui: true = also print AltoClef's messages in chat the old way (default false: toasts and Activity tab only). */
   public boolean shouldShowChatMessages() {
      return this.chatMessages;
   }

   public String getLogLevel() {
      return this.logLevel;
   }

   public int getDepotRange() {
      return Math.max(0, this.depotRange);
   }

   public List<String> getDepotKeep() {
      return this.depotKeep == null ? adris.altoclef.depot.plan.KeepPlanner.DEFAULT : this.depotKeep;
   }

   public boolean isDepotAutoExpand() {
      return this.depotAutoExpand;
   }

   public boolean isDepotSortSigns() {
      return this.depotSortSigns;
   }

   public boolean isDepotStoreSmelted() {
      return this.depotStoreSmelted;
   }

   public int getAutoResumeSeconds() {
      return Math.max(0, this.autoResumeSeconds);
   }

   public String getCommandPrefix() {
      return this.commandPrefix;
   }

   public String getChatLogPrefix() {
      return this.chatLogPrefix;
   }

   public boolean shouldShowTimer() {
      return this.showTimer;
   }

   public boolean shouldShowKeyHints() {
      return this.showKeyHints;
   }

   public float getResourcePickupRange() {
      return this.resourcePickupDropRange;
   }

   public float getResourceChestLocateRange() {
      return this.resourceChestLocateRange;
   }

   public float getResourceMineRange() {
      return this.resourceMineRange;
   }

   public float getContainerItemMoveDelay() {
      return this.containerItemMoveDelay;
   }

   public boolean shouldUseCraftingBookToCraft() {
      return this.useCraftingBookToCraft;
   }

   public int getFoodUnitsToCollect() {
      return this.foodUnitsToCollect;
   }

   public int getMinimumFoodAllowed() {
      return this.minimumFoodAllowed;
   }

   public int getGatherBuffer() {
      return Math.max(0, this.gatherBuffer);
   }

   public int getGatherRadius() {
      return Math.max(0, this.gatherRadius);
   }

   public boolean isMobDefense() {
      return this.mobDefense;
   }

   public boolean isDodgeProjectiles() {
      return this.dodgeProjectiles;
   }

   public boolean isAutoEat() {
      return this.autoEat;
   }

   public boolean isAutoReconnect() {
      return this.autoReconnect;
   }

   public boolean isAutoRespawn() {
      return this.autoRespawn;
   }

   public boolean shouldReplantCrops() {
      return this.replantCrops;
   }

   public boolean shouldDealWithAnnoyingHostiles() {
      return this.killOrAvoidAnnoyingHostiles;
   }

   public KillAura.Strategy getForceFieldStrategy() {
      return this.forceFieldStrategy;
   }

   public String getIdleCommand() {
      return this.idleCommand;
   }

   public String getDeathCommand() {
      return this.deathCommand;
   }

   public boolean shouldRunIdleCommandWhenNotActive() {
      return this.idleCommand != null && !this.idleCommand.isBlank();
   }

   public boolean shouldAutoMLGBucket() {
      return this.autoMLGBucket;
   }

   public boolean shouldCollectPickaxeFirst() {
      return this.collectPickaxeFirst;
   }

   public boolean shouldAvoidDrowning() {
      return this.avoidDrowning;
   }

   public boolean shouldCloseScreenWhenLookingOrMining() {
      return this.autoCloseScreenWhenLookingOrMining;
   }

   public boolean shouldExtinguishSelfWithWater() {
      return this.extinguishSelfWithWater;
   }

   public boolean shouldAvoidSearchingForDungeonChests() {
      return this.avoidSearchingDungeonChests;
   }

   public boolean shouldAvoidOcean() {
      return this.avoidOceanBlocks;
   }

   public boolean isThrowaway(Item item) {
      return this.throwawayItems.contains(item);
   }

   public boolean isImportant(Item item) {
      return this.importantItems.contains(item);
   }

   public boolean shouldThrowawayUnusedItems() {
      return this.throwAwayUnusedItems;
   }

   public int getReservedBuildingBlockCount() {
      return this.reservedBuildingBlockCount;
   }

   public boolean getDontThrowAwayCustomNameItems() {
      return this.dontThrowAwayCustomNameItems;
   }

   public boolean getDontThrowAwayEnchantedItems() {
      return this.dontThrowAwayEnchantedItems;
   }

   public float getEntityReachRange() {
      return this.entityReachRange;
   }

   public Item[] getThrowawayItems(boolean includeProtected) {
      return this.throwawayItems.stream().filter(item -> includeProtected || !AltoClef.getInstance().getBehaviour().isProtected(item)).toArray(Item[]::new);
   }

   public Item[] getThrowawayItems(AltoClef mod) {
      return this.getThrowawayItems(false);
   }

   public boolean shouldLimitFuelsToSupportedFuels() {
      return this.limitFuelsToSupportedFuels;
   }

   public boolean isSupportedFuel(Item item) {
      return !this.limitFuelsToSupportedFuels || this.supportedFuels.contains(item);
   }

   @JsonIgnore
   public Item[] getSupportedFuelItems() {
      return this.supportedFuels.toArray(Item[]::new);
   }

   public boolean isPositionExplicitlyProtected(BlockPos pos) {
      if (adris.altoclef.bank.FurnaceBank.get().isProtected(pos) || adris.altoclef.depot.Depot.get().isProtected(pos)) {
         return true;
      }

      if (!this.areasToProtect.isEmpty()) {
         for (BlockRange protection : this.areasToProtect) {
            if (protection.contains(pos)) {
               return true;
            }
         }
      }

      return false;
   }

   public DefaultGoToDimensionTask.OVERWORLD_TO_NETHER_BEHAVIOUR getOverworldToNetherBehaviour() {
      return this.overworldToNetherBehaviour;
   }

   public int getNetherFastTravelWalkingRange() {
      return this.netherFastTravelWalkingRange;
   }

   public BlockPos getHomeBasePosition() {
      return this.homeBasePosition;
   }

   @Override
   public void onFailLoad() {
      this.failedToLoad = true;
   }

   @Override
   public boolean failedToLoad() {
      return this.failedToLoad;
   }
}
