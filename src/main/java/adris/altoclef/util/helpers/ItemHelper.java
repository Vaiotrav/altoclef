package adris.altoclef.util.helpers;

import adris.altoclef.AltoClef;
import adris.altoclef.multiversion.BlockTagVer;
import adris.altoclef.multiversion.item.ItemVer;
import adris.altoclef.multiversion.versionedfields.Blocks;
import adris.altoclef.multiversion.versionedfields.Items;
import adris.altoclef.smartget.plan.FuelMath;
import adris.altoclef.util.WoodType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.level.material.MapColor;

public class ItemHelper {
   public static final Item[] SAPLINGS = new Item[]{
      Items.OAK_SAPLING,
      Items.SPRUCE_SAPLING,
      Items.BIRCH_SAPLING,
      Items.JUNGLE_SAPLING,
      Items.ACACIA_SAPLING,
      Items.DARK_OAK_SAPLING,
      Items.MANGROVE_PROPAGULE,
      Items.CHERRY_SAPLING
   };
   public static final Block[] SAPLING_SOURCES = new Block[]{
      Blocks.OAK_LEAVES,
      Blocks.SPRUCE_LEAVES,
      Blocks.BIRCH_LEAVES,
      Blocks.JUNGLE_LEAVES,
      Blocks.ACACIA_LEAVES,
      Blocks.DARK_OAK_LEAVES,
      Blocks.MANGROVE_PROPAGULE,
      Blocks.CHERRY_LEAVES
   };
   public static final Item[] HOSTILE_MOB_DROPS = new Item[]{
      Items.BLAZE_ROD,
      Items.FEATHER,
      Items.CHICKEN,
      Items.COOKED_CHICKEN,
      Items.ROTTEN_FLESH,
      Items.ZOMBIE_HEAD,
      Items.GUNPOWDER,
      Items.CREEPER_HEAD,
      Items.TOTEM_OF_UNDYING,
      Items.EMERALD,
      Items.PORKCHOP,
      Items.COOKED_PORKCHOP,
      Items.LEATHER,
      Items.MAGMA_CREAM,
      Items.PHANTOM_MEMBRANE,
      Items.ARROW,
      Items.SADDLE,
      Items.SHULKER_SHELL,
      Items.BONE,
      Items.SKELETON_SKULL,
      Items.SLIME_BALL,
      Items.STRING,
      Items.SPIDER_EYE,
      Items.SCULK_CATALYST,
      Items.GLASS_BOTTLE,
      Items.GLOWSTONE_DUST,
      Items.REDSTONE,
      Items.STICK,
      Items.SUGAR,
      Items.POTION,
      Items.NETHER_STAR,
      Items.COAL,
      Items.WITHER_SKELETON_SKULL,
      Items.GHAST_TEAR,
      Items.IRON_INGOT,
      Items.CARROT,
      Items.POTATO,
      Items.BAKED_POTATO,
      Items.COPPER_INGOT
   };
   public static final Item[] DIRTS = new Item[]{Items.DIRT, Items.DIRT_PATH, Items.COARSE_DIRT, Items.ROOTED_DIRT};
   public static final Item[] PLANKS = new Item[]{
      Items.ACACIA_PLANKS,
      Items.BIRCH_PLANKS,
      Items.CRIMSON_PLANKS,
      Items.DARK_OAK_PLANKS,
      Items.OAK_PLANKS,
      Items.JUNGLE_PLANKS,
      Items.SPRUCE_PLANKS,
      Items.WARPED_PLANKS,
      Items.MANGROVE_PLANKS,
      Items.CHERRY_PLANKS,
      Items.BAMBOO_PLANKS
   };
   public static final Item[] LEAVES = new Item[]{
      Items.ACACIA_LEAVES,
      Items.BIRCH_LEAVES,
      Items.DARK_OAK_LEAVES,
      Items.OAK_LEAVES,
      Items.JUNGLE_LEAVES,
      Items.SPRUCE_LEAVES,
      Items.MANGROVE_LEAVES,
      Items.CHERRY_LEAVES
   };
   public static final Item[] WOOD = new Item[]{
      Items.ACACIA_WOOD,
      Items.BIRCH_WOOD,
      Items.CRIMSON_HYPHAE,
      Items.DARK_OAK_WOOD,
      Items.OAK_WOOD,
      Items.JUNGLE_WOOD,
      Items.SPRUCE_WOOD,
      Items.WARPED_HYPHAE,
      Items.MANGROVE_WOOD
   };
   public static final Item[] WOOD_BUTTON = new Item[]{
      Items.ACACIA_BUTTON,
      Items.BIRCH_BUTTON,
      Items.CRIMSON_BUTTON,
      Items.DARK_OAK_BUTTON,
      Items.OAK_BUTTON,
      Items.JUNGLE_BUTTON,
      Items.SPRUCE_BUTTON,
      Items.WARPED_BUTTON,
      Items.MANGROVE_BUTTON,
      Items.BAMBOO_BUTTON,
      Items.CHERRY_BUTTON
   };
   public static final Item[] WOOD_SIGN = new Item[]{
      Items.ACACIA_SIGN,
      Items.BIRCH_SIGN,
      Items.CRIMSON_SIGN,
      Items.DARK_OAK_SIGN,
      Items.OAK_SIGN,
      Items.JUNGLE_SIGN,
      Items.SPRUCE_SIGN,
      Items.WARPED_SIGN,
      Items.MANGROVE_SIGN,
      Items.BAMBOO_SIGN,
      Items.CHERRY_SIGN
   };
   public static final Item[] WOOD_HANGING_SIGN = new Item[]{
      Items.ACACIA_HANGING_SIGN,
      Items.BIRCH_HANGING_SIGN,
      Items.CRIMSON_HANGING_SIGN,
      Items.DARK_OAK_HANGING_SIGN,
      Items.OAK_HANGING_SIGN,
      Items.JUNGLE_HANGING_SIGN,
      Items.SPRUCE_HANGING_SIGN,
      Items.WARPED_HANGING_SIGN,
      Items.MANGROVE_HANGING_SIGN,
      Items.BAMBOO_HANGING_SIGN,
      Items.CHERRY_HANGING_SIGN
   };
   public static final Item[] WOOD_PRESSURE_PLATE = new Item[]{
      Items.ACACIA_PRESSURE_PLATE,
      Items.BIRCH_PRESSURE_PLATE,
      Items.CRIMSON_PRESSURE_PLATE,
      Items.DARK_OAK_PRESSURE_PLATE,
      Items.OAK_PRESSURE_PLATE,
      Items.JUNGLE_PRESSURE_PLATE,
      Items.SPRUCE_PRESSURE_PLATE,
      Items.WARPED_PRESSURE_PLATE,
      Items.MANGROVE_PRESSURE_PLATE,
      Items.BAMBOO_PRESSURE_PLATE,
      Items.CHERRY_PRESSURE_PLATE
   };
   public static final Item[] WOOD_FENCE = new Item[]{
      Items.ACACIA_FENCE,
      Items.BIRCH_FENCE,
      Items.DARK_OAK_FENCE,
      Items.OAK_FENCE,
      Items.JUNGLE_FENCE,
      Items.SPRUCE_FENCE,
      Items.CRIMSON_FENCE,
      Items.WARPED_FENCE,
      Items.MANGROVE_FENCE,
      Items.BAMBOO_FENCE,
      Items.CHERRY_FENCE
   };
   public static final Item[] WOOD_FENCE_GATE = new Item[]{
      Items.ACACIA_FENCE_GATE,
      Items.BIRCH_FENCE_GATE,
      Items.DARK_OAK_FENCE_GATE,
      Items.OAK_FENCE_GATE,
      Items.JUNGLE_FENCE_GATE,
      Items.SPRUCE_FENCE_GATE,
      Items.CRIMSON_FENCE_GATE,
      Items.WARPED_FENCE_GATE,
      Items.MANGROVE_FENCE_GATE,
      Items.BAMBOO_FENCE_GATE,
      Items.CHERRY_FENCE_GATE
   };
   public static final Item[] WOOD_BOAT = new Item[]{
      Items.ACACIA_BOAT, Items.BIRCH_BOAT, Items.DARK_OAK_BOAT, Items.OAK_BOAT, Items.JUNGLE_BOAT, Items.SPRUCE_BOAT, Items.MANGROVE_BOAT, Items.CHERRY_BOAT
   };
   public static final Item[] WOOD_DOOR = new Item[]{
      Items.ACACIA_DOOR,
      Items.BIRCH_DOOR,
      Items.CRIMSON_DOOR,
      Items.DARK_OAK_DOOR,
      Items.OAK_DOOR,
      Items.JUNGLE_DOOR,
      Items.SPRUCE_DOOR,
      Items.WARPED_DOOR,
      Items.MANGROVE_DOOR,
      Items.BAMBOO_DOOR,
      Items.CHERRY_DOOR
   };
   public static final Item[] WOOD_SLAB = new Item[]{
      Items.ACACIA_SLAB,
      Items.BIRCH_SLAB,
      Items.CRIMSON_SLAB,
      Items.DARK_OAK_SLAB,
      Items.OAK_SLAB,
      Items.JUNGLE_SLAB,
      Items.SPRUCE_SLAB,
      Items.WARPED_SLAB,
      Items.MANGROVE_SLAB,
      Items.BAMBOO_SLAB,
      Items.CHERRY_SLAB
   };
   public static final Item[] WOOD_STAIRS = new Item[]{
      Items.ACACIA_STAIRS,
      Items.BIRCH_STAIRS,
      Items.CRIMSON_STAIRS,
      Items.DARK_OAK_STAIRS,
      Items.OAK_STAIRS,
      Items.JUNGLE_STAIRS,
      Items.SPRUCE_STAIRS,
      Items.WARPED_STAIRS,
      Items.MANGROVE_STAIRS,
      Items.BAMBOO_STAIRS,
      Items.CHERRY_STAIRS
   };
   public static final Item[] WOOD_TRAPDOOR = new Item[]{
      Items.ACACIA_TRAPDOOR,
      Items.BIRCH_TRAPDOOR,
      Items.CRIMSON_TRAPDOOR,
      Items.DARK_OAK_TRAPDOOR,
      Items.OAK_TRAPDOOR,
      Items.JUNGLE_TRAPDOOR,
      Items.SPRUCE_TRAPDOOR,
      Items.WARPED_TRAPDOOR,
      Items.MANGROVE_TRAPDOOR,
      Items.BAMBOO_TRAPDOOR,
      Items.CHERRY_TRAPDOOR
   };
   public static final Item[] LOG = new Item[]{
      Items.ACACIA_LOG,
      Items.BIRCH_LOG,
      Items.DARK_OAK_LOG,
      Items.OAK_LOG,
      Items.JUNGLE_LOG,
      Items.SPRUCE_LOG,
      Items.ACACIA_WOOD,
      Items.BIRCH_WOOD,
      Items.DARK_OAK_WOOD,
      Items.OAK_WOOD,
      Items.JUNGLE_WOOD,
      Items.SPRUCE_WOOD,
      Items.STRIPPED_ACACIA_LOG,
      Items.STRIPPED_BIRCH_LOG,
      Items.STRIPPED_DARK_OAK_LOG,
      Items.STRIPPED_OAK_LOG,
      Items.STRIPPED_JUNGLE_LOG,
      Items.STRIPPED_SPRUCE_LOG,
      Items.STRIPPED_ACACIA_WOOD,
      Items.STRIPPED_BIRCH_WOOD,
      Items.STRIPPED_DARK_OAK_WOOD,
      Items.STRIPPED_OAK_WOOD,
      Items.STRIPPED_JUNGLE_WOOD,
      Items.STRIPPED_SPRUCE_WOOD,
      Items.CRIMSON_STEM,
      Items.WARPED_STEM,
      Items.CRIMSON_HYPHAE,
      Items.WARPED_HYPHAE,
      Items.STRIPPED_CRIMSON_STEM,
      Items.STRIPPED_WARPED_STEM,
      Items.STRIPPED_CRIMSON_HYPHAE,
      Items.STRIPPED_WARPED_HYPHAE,
      Items.MANGROVE_LOG,
      Items.MANGROVE_WOOD,
      Items.STRIPPED_MANGROVE_LOG,
      Items.STRIPPED_MANGROVE_WOOD,
      Items.CHERRY_LOG,
      Items.CHERRY_WOOD,
      Items.STRIPPED_CHERRY_LOG,
      Items.STRIPPED_CHERRY_WOOD
   };
   public static final Item[] STRIPPED_LOGS = new Item[]{
      Items.STRIPPED_ACACIA_LOG,
      Items.STRIPPED_BIRCH_LOG,
      Items.STRIPPED_DARK_OAK_LOG,
      Items.STRIPPED_OAK_LOG,
      Items.STRIPPED_JUNGLE_LOG,
      Items.STRIPPED_SPRUCE_LOG,
      Items.STRIPPED_CRIMSON_STEM,
      Items.STRIPPED_WARPED_STEM,
      Items.STRIPPED_MANGROVE_LOG,
      Items.STRIPPED_CHERRY_LOG
   };
   public static final Item[] STRIPPABLE_LOGS = new Item[]{
      Items.ACACIA_LOG,
      Items.BIRCH_LOG,
      Items.DARK_OAK_LOG,
      Items.OAK_LOG,
      Items.JUNGLE_LOG,
      Items.SPRUCE_LOG,
      Items.CRIMSON_STEM,
      Items.WARPED_STEM,
      Items.MANGROVE_LOG,
      Items.CHERRY_LOG
   };
   public static final Item[] DYE = new Item[]{
      Items.DYE.white(),
      Items.DYE.black(),
      Items.DYE.blue(),
      Items.DYE.brown(),
      Items.DYE.cyan(),
      Items.DYE.gray(),
      Items.DYE.green(),
      Items.DYE.lightBlue(),
      Items.DYE.lightGray(),
      Items.DYE.lime(),
      Items.DYE.magenta(),
      Items.DYE.orange(),
      Items.DYE.pink(),
      Items.DYE.purple(),
      Items.DYE.red(),
      Items.DYE.yellow()
   };
   public static final Item[] WOOL = new Item[]{
      Items.WOOL.white(),
      Items.WOOL.black(),
      Items.WOOL.blue(),
      Items.WOOL.brown(),
      Items.WOOL.cyan(),
      Items.WOOL.gray(),
      Items.WOOL.green(),
      Items.WOOL.lightBlue(),
      Items.WOOL.lightGray(),
      Items.WOOL.lime(),
      Items.WOOL.magenta(),
      Items.WOOL.orange(),
      Items.WOOL.pink(),
      Items.WOOL.purple(),
      Items.WOOL.red(),
      Items.WOOL.yellow()
   };
   public static final Item[] BED = new Item[]{
      Items.BED.white(),
      Items.BED.black(),
      Items.BED.blue(),
      Items.BED.brown(),
      Items.BED.cyan(),
      Items.BED.gray(),
      Items.BED.green(),
      Items.BED.lightBlue(),
      Items.BED.lightGray(),
      Items.BED.lime(),
      Items.BED.magenta(),
      Items.BED.orange(),
      Items.BED.pink(),
      Items.BED.purple(),
      Items.BED.red(),
      Items.BED.yellow()
   };
   public static final Item[] CARPET = new Item[]{
      Items.CARPET.white(),
      Items.CARPET.black(),
      Items.CARPET.blue(),
      Items.CARPET.brown(),
      Items.CARPET.cyan(),
      Items.CARPET.gray(),
      Items.CARPET.green(),
      Items.CARPET.lightBlue(),
      Items.CARPET.lightGray(),
      Items.CARPET.lime(),
      Items.CARPET.magenta(),
      Items.CARPET.orange(),
      Items.CARPET.pink(),
      Items.CARPET.purple(),
      Items.CARPET.red(),
      Items.CARPET.yellow()
   };
   public static final Item[] SHULKER_BOXES = new Item[]{
      Items.DYED_SHULKER_BOX.white(),
      Items.DYED_SHULKER_BOX.black(),
      Items.DYED_SHULKER_BOX.blue(),
      Items.DYED_SHULKER_BOX.brown(),
      Items.DYED_SHULKER_BOX.cyan(),
      Items.DYED_SHULKER_BOX.gray(),
      Items.DYED_SHULKER_BOX.green(),
      Items.DYED_SHULKER_BOX.lightBlue(),
      Items.DYED_SHULKER_BOX.lightGray(),
      Items.DYED_SHULKER_BOX.lime(),
      Items.DYED_SHULKER_BOX.magenta(),
      Items.DYED_SHULKER_BOX.orange(),
      Items.DYED_SHULKER_BOX.pink(),
      Items.DYED_SHULKER_BOX.purple(),
      Items.DYED_SHULKER_BOX.red(),
      Items.DYED_SHULKER_BOX.yellow()
   };
   public static final Item[] FLOWER = new Item[]{
      Items.ALLIUM,
      Items.AZURE_BLUET,
      Items.BLUE_ORCHID,
      Items.CORNFLOWER,
      Items.DANDELION,
      Items.LILAC,
      Items.LILY_OF_THE_VALLEY,
      Items.ORANGE_TULIP,
      Items.OXEYE_DAISY,
      Items.PINK_TULIP,
      Items.POPPY,
      Items.PEONY,
      Items.RED_TULIP,
      Items.ROSE_BUSH,
      Items.SUNFLOWER,
      Items.WHITE_TULIP
   };
   public static final Item[] LEATHER_ARMORS = new Item[]{Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_HELMET, Items.LEATHER_BOOTS};
   public static final Item[] GOLDEN_ARMORS = new Item[]{Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_HELMET, Items.GOLDEN_BOOTS};
   public static final Item[] IRON_ARMORS = new Item[]{Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_HELMET, Items.IRON_BOOTS};
   public static final Item[] DIAMOND_ARMORS = new Item[]{Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET, Items.DIAMOND_BOOTS};
   public static final Item[] NETHERITE_ARMORS = new Item[]{
      Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_HELMET, Items.NETHERITE_BOOTS
   };
   public static final Item[] WOODEN_TOOLS = new Item[]{Items.WOODEN_PICKAXE, Items.WOODEN_SHOVEL, Items.WOODEN_SWORD, Items.WOODEN_AXE, Items.WOODEN_HOE};
   public static final Item[] STONE_TOOLS = new Item[]{Items.STONE_PICKAXE, Items.STONE_SHOVEL, Items.STONE_SWORD, Items.STONE_AXE, Items.STONE_HOE};
   public static final Item[] IRON_TOOLS = new Item[]{Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_HOE};
   public static final Item[] GOLDEN_TOOLS = new Item[]{Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_SWORD, Items.GOLDEN_AXE, Items.GOLDEN_HOE};
   public static final Item[] DIAMOND_TOOLS = new Item[]{
      Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_HOE
   };
   public static final Item[] NETHERITE_TOOLS = new Item[]{
      Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_SWORD, Items.NETHERITE_AXE, Items.NETHERITE_HOE
   };
   public static final Block[] WOOD_SIGNS_ALL = new Block[]{
      Blocks.ACACIA_SIGN,
      Blocks.BIRCH_SIGN,
      Blocks.DARK_OAK_SIGN,
      Blocks.OAK_SIGN,
      Blocks.JUNGLE_SIGN,
      Blocks.SPRUCE_SIGN,
      Blocks.ACACIA_WALL_SIGN,
      Blocks.BIRCH_WALL_SIGN,
      Blocks.DARK_OAK_WALL_SIGN,
      Blocks.OAK_WALL_SIGN,
      Blocks.JUNGLE_WALL_SIGN,
      Blocks.SPRUCE_WALL_SIGN,
      Blocks.MANGROVE_SIGN,
      Blocks.MANGROVE_WALL_SIGN,
      Blocks.BAMBOO_SIGN,
      Blocks.BAMBOO_WALL_SIGN,
      Blocks.CHERRY_SIGN,
      Blocks.CHERRY_WALL_SIGN
   };
   private static final Map<Item, Item> logToPlanks = new HashMap<Item, Item>() {
      {
         this.put(Items.CHERRY_LOG, Items.CHERRY_PLANKS);
         this.put(Items.CHERRY_WOOD, Items.CHERRY_PLANKS);
         this.put(Items.STRIPPED_CHERRY_LOG, Items.CHERRY_PLANKS);
         this.put(Items.STRIPPED_CHERRY_WOOD, Items.CHERRY_PLANKS);
         this.put(Items.MANGROVE_LOG, Items.MANGROVE_PLANKS);
         this.put(Items.MANGROVE_WOOD, Items.MANGROVE_PLANKS);
         this.put(Items.STRIPPED_MANGROVE_LOG, Items.MANGROVE_PLANKS);
         this.put(Items.STRIPPED_MANGROVE_WOOD, Items.MANGROVE_PLANKS);
         this.put(Items.ACACIA_LOG, Items.ACACIA_PLANKS);
         this.put(Items.BIRCH_LOG, Items.BIRCH_PLANKS);
         this.put(Items.CRIMSON_STEM, Items.CRIMSON_PLANKS);
         this.put(Items.DARK_OAK_LOG, Items.DARK_OAK_PLANKS);
         this.put(Items.OAK_LOG, Items.OAK_PLANKS);
         this.put(Items.JUNGLE_LOG, Items.JUNGLE_PLANKS);
         this.put(Items.SPRUCE_LOG, Items.SPRUCE_PLANKS);
         this.put(Items.WARPED_STEM, Items.WARPED_PLANKS);
         this.put(Items.STRIPPED_ACACIA_LOG, Items.ACACIA_PLANKS);
         this.put(Items.STRIPPED_BIRCH_LOG, Items.BIRCH_PLANKS);
         this.put(Items.STRIPPED_CRIMSON_STEM, Items.CRIMSON_PLANKS);
         this.put(Items.STRIPPED_DARK_OAK_LOG, Items.DARK_OAK_PLANKS);
         this.put(Items.STRIPPED_OAK_LOG, Items.OAK_PLANKS);
         this.put(Items.STRIPPED_JUNGLE_LOG, Items.JUNGLE_PLANKS);
         this.put(Items.STRIPPED_SPRUCE_LOG, Items.SPRUCE_PLANKS);
         this.put(Items.STRIPPED_WARPED_STEM, Items.WARPED_PLANKS);
         this.put(Items.ACACIA_WOOD, Items.ACACIA_PLANKS);
         this.put(Items.BIRCH_WOOD, Items.BIRCH_PLANKS);
         this.put(Items.CRIMSON_HYPHAE, Items.CRIMSON_PLANKS);
         this.put(Items.DARK_OAK_WOOD, Items.DARK_OAK_PLANKS);
         this.put(Items.OAK_WOOD, Items.OAK_PLANKS);
         this.put(Items.JUNGLE_WOOD, Items.JUNGLE_PLANKS);
         this.put(Items.SPRUCE_WOOD, Items.SPRUCE_PLANKS);
         this.put(Items.WARPED_HYPHAE, Items.WARPED_PLANKS);
         this.put(Items.STRIPPED_ACACIA_WOOD, Items.ACACIA_PLANKS);
         this.put(Items.STRIPPED_BIRCH_WOOD, Items.BIRCH_PLANKS);
         this.put(Items.STRIPPED_CRIMSON_HYPHAE, Items.CRIMSON_PLANKS);
         this.put(Items.STRIPPED_DARK_OAK_WOOD, Items.DARK_OAK_PLANKS);
         this.put(Items.STRIPPED_OAK_WOOD, Items.OAK_PLANKS);
         this.put(Items.STRIPPED_JUNGLE_WOOD, Items.JUNGLE_PLANKS);
         this.put(Items.STRIPPED_SPRUCE_WOOD, Items.SPRUCE_PLANKS);
         this.put(Items.STRIPPED_WARPED_HYPHAE, Items.WARPED_PLANKS);
      }
   };
   private static final Map<Item, Item> planksToLogs = new HashMap<Item, Item>() {
      {
         this.put(Items.CHERRY_PLANKS, Items.CHERRY_LOG);
         this.put(Items.MANGROVE_PLANKS, Items.MANGROVE_LOG);
         this.put(Items.ACACIA_PLANKS, Items.ACACIA_LOG);
         this.put(Items.BIRCH_PLANKS, Items.BIRCH_LOG);
         this.put(Items.CRIMSON_PLANKS, Items.CRIMSON_STEM);
         this.put(Items.DARK_OAK_PLANKS, Items.DARK_OAK_LOG);
         this.put(Items.OAK_PLANKS, Items.OAK_LOG);
         this.put(Items.JUNGLE_PLANKS, Items.JUNGLE_LOG);
         this.put(Items.SPRUCE_PLANKS, Items.SPRUCE_LOG);
         this.put(Items.WARPED_PLANKS, Items.WARPED_STEM);
      }
   };
   private static final Map<Item, Item> strippedToLogs = new HashMap<Item, Item>() {
      {
         this.put(Items.STRIPPED_CHERRY_LOG, Items.CHERRY_LOG);
         this.put(Items.STRIPPED_MANGROVE_LOG, Items.MANGROVE_LOG);
         this.put(Items.STRIPPED_ACACIA_LOG, Items.ACACIA_LOG);
         this.put(Items.STRIPPED_BIRCH_LOG, Items.BIRCH_LOG);
         this.put(Items.STRIPPED_CRIMSON_STEM, Items.CRIMSON_STEM);
         this.put(Items.STRIPPED_DARK_OAK_LOG, Items.DARK_OAK_LOG);
         this.put(Items.STRIPPED_OAK_LOG, Items.OAK_LOG);
         this.put(Items.STRIPPED_JUNGLE_LOG, Items.JUNGLE_LOG);
         this.put(Items.STRIPPED_SPRUCE_LOG, Items.SPRUCE_LOG);
         this.put(Items.STRIPPED_WARPED_STEM, Items.WARPED_STEM);
      }
   };
   private static final Map<MapColor, ItemHelper.ColorfulItems> colorMap = new HashMap<MapColor, ItemHelper.ColorfulItems>() {
      {
         this.p(
            DyeColor.RED,
            "red",
            Items.DYE.red(),
            Items.WOOL.red(),
            Items.BED.red(),
            Items.CARPET.red(),
            Items.STAINED_GLASS.red(),
            Items.STAINED_GLASS_PANE.red(),
            Items.DYED_TERRACOTTA.red(),
            Items.GLAZED_TERRACOTTA.red(),
            Items.CONCRETE.red(),
            Items.CONCRETE_POWDER.red(),
            Items.BANNER.red(),
            Items.DYED_SHULKER_BOX.red(),
            Blocks.WALL_BANNER.red()
         );
         this.p(
            DyeColor.WHITE,
            "white",
            Items.DYE.white(),
            Items.WOOL.white(),
            Items.BED.white(),
            Items.CARPET.white(),
            Items.STAINED_GLASS.white(),
            Items.STAINED_GLASS_PANE.white(),
            Items.DYED_TERRACOTTA.white(),
            Items.GLAZED_TERRACOTTA.white(),
            Items.CONCRETE.white(),
            Items.CONCRETE_POWDER.white(),
            Items.BANNER.white(),
            Items.DYED_SHULKER_BOX.white(),
            Blocks.WALL_BANNER.white()
         );
         this.p(
            DyeColor.BLACK,
            "black",
            Items.DYE.black(),
            Items.WOOL.black(),
            Items.BED.black(),
            Items.CARPET.black(),
            Items.STAINED_GLASS.black(),
            Items.STAINED_GLASS_PANE.black(),
            Items.DYED_TERRACOTTA.black(),
            Items.GLAZED_TERRACOTTA.black(),
            Items.CONCRETE.black(),
            Items.CONCRETE_POWDER.black(),
            Items.BANNER.black(),
            Items.DYED_SHULKER_BOX.black(),
            Blocks.WALL_BANNER.black()
         );
         this.p(
            DyeColor.BLUE,
            "blue",
            Items.DYE.blue(),
            Items.WOOL.blue(),
            Items.BED.blue(),
            Items.CARPET.blue(),
            Items.STAINED_GLASS.blue(),
            Items.STAINED_GLASS_PANE.blue(),
            Items.DYED_TERRACOTTA.blue(),
            Items.GLAZED_TERRACOTTA.blue(),
            Items.CONCRETE.blue(),
            Items.CONCRETE_POWDER.blue(),
            Items.BANNER.blue(),
            Items.DYED_SHULKER_BOX.blue(),
            Blocks.WALL_BANNER.blue()
         );
         this.p(
            DyeColor.BROWN,
            "brown",
            Items.DYE.brown(),
            Items.WOOL.brown(),
            Items.BED.brown(),
            Items.CARPET.brown(),
            Items.STAINED_GLASS.brown(),
            Items.STAINED_GLASS_PANE.brown(),
            Items.DYED_TERRACOTTA.brown(),
            Items.GLAZED_TERRACOTTA.brown(),
            Items.CONCRETE.brown(),
            Items.CONCRETE_POWDER.brown(),
            Items.BANNER.brown(),
            Items.DYED_SHULKER_BOX.brown(),
            Blocks.WALL_BANNER.brown()
         );
         this.p(
            DyeColor.CYAN,
            "cyan",
            Items.DYE.cyan(),
            Items.WOOL.cyan(),
            Items.BED.cyan(),
            Items.CARPET.cyan(),
            Items.STAINED_GLASS.cyan(),
            Items.STAINED_GLASS_PANE.cyan(),
            Items.DYED_TERRACOTTA.cyan(),
            Items.GLAZED_TERRACOTTA.cyan(),
            Items.CONCRETE.cyan(),
            Items.CONCRETE_POWDER.cyan(),
            Items.BANNER.cyan(),
            Items.DYED_SHULKER_BOX.cyan(),
            Blocks.WALL_BANNER.cyan()
         );
         this.p(
            DyeColor.GRAY,
            "gray",
            Items.DYE.gray(),
            Items.WOOL.gray(),
            Items.BED.gray(),
            Items.CARPET.gray(),
            Items.STAINED_GLASS.gray(),
            Items.STAINED_GLASS_PANE.gray(),
            Items.DYED_TERRACOTTA.gray(),
            Items.GLAZED_TERRACOTTA.gray(),
            Items.CONCRETE.gray(),
            Items.CONCRETE_POWDER.gray(),
            Items.BANNER.gray(),
            Items.DYED_SHULKER_BOX.gray(),
            Blocks.WALL_BANNER.gray()
         );
         this.p(
            DyeColor.GREEN,
            "green",
            Items.DYE.green(),
            Items.WOOL.green(),
            Items.BED.green(),
            Items.CARPET.green(),
            Items.STAINED_GLASS.green(),
            Items.STAINED_GLASS_PANE.green(),
            Items.DYED_TERRACOTTA.green(),
            Items.GLAZED_TERRACOTTA.green(),
            Items.CONCRETE.green(),
            Items.CONCRETE_POWDER.green(),
            Items.BANNER.green(),
            Items.DYED_SHULKER_BOX.green(),
            Blocks.WALL_BANNER.green()
         );
         this.p(
            DyeColor.LIGHT_BLUE,
            "light_blue",
            Items.DYE.lightBlue(),
            Items.WOOL.lightBlue(),
            Items.BED.lightBlue(),
            Items.CARPET.lightBlue(),
            Items.STAINED_GLASS.lightBlue(),
            Items.STAINED_GLASS_PANE.lightBlue(),
            Items.DYED_TERRACOTTA.lightBlue(),
            Items.GLAZED_TERRACOTTA.lightBlue(),
            Items.CONCRETE.lightBlue(),
            Items.CONCRETE_POWDER.lightBlue(),
            Items.BANNER.lightBlue(),
            Items.DYED_SHULKER_BOX.lightBlue(),
            Blocks.WALL_BANNER.lightBlue()
         );
         this.p(
            DyeColor.LIGHT_GRAY,
            "light_gray",
            Items.DYE.lightGray(),
            Items.WOOL.lightGray(),
            Items.BED.lightGray(),
            Items.CARPET.lightGray(),
            Items.STAINED_GLASS.lightGray(),
            Items.STAINED_GLASS_PANE.lightGray(),
            Items.DYED_TERRACOTTA.lightGray(),
            Items.GLAZED_TERRACOTTA.lightGray(),
            Items.CONCRETE.lightGray(),
            Items.CONCRETE_POWDER.lightGray(),
            Items.BANNER.lightGray(),
            Items.DYED_SHULKER_BOX.lightGray(),
            Blocks.WALL_BANNER.lightGray()
         );
         this.p(
            DyeColor.LIME,
            "lime",
            Items.DYE.lime(),
            Items.WOOL.lime(),
            Items.BED.lime(),
            Items.CARPET.lime(),
            Items.STAINED_GLASS.lime(),
            Items.STAINED_GLASS_PANE.lime(),
            Items.DYED_TERRACOTTA.lime(),
            Items.GLAZED_TERRACOTTA.lime(),
            Items.CONCRETE.lime(),
            Items.CONCRETE_POWDER.lime(),
            Items.BANNER.lime(),
            Items.DYED_SHULKER_BOX.lime(),
            Blocks.WALL_BANNER.lime()
         );
         this.p(
            DyeColor.MAGENTA,
            "magenta",
            Items.DYE.magenta(),
            Items.WOOL.magenta(),
            Items.BED.magenta(),
            Items.CARPET.magenta(),
            Items.STAINED_GLASS.magenta(),
            Items.STAINED_GLASS_PANE.magenta(),
            Items.DYED_TERRACOTTA.magenta(),
            Items.GLAZED_TERRACOTTA.magenta(),
            Items.CONCRETE.magenta(),
            Items.CONCRETE_POWDER.magenta(),
            Items.BANNER.magenta(),
            Items.DYED_SHULKER_BOX.magenta(),
            Blocks.WALL_BANNER.magenta()
         );
         this.p(
            DyeColor.ORANGE,
            "orange",
            Items.DYE.orange(),
            Items.WOOL.orange(),
            Items.BED.orange(),
            Items.CARPET.orange(),
            Items.STAINED_GLASS.orange(),
            Items.STAINED_GLASS_PANE.orange(),
            Items.DYED_TERRACOTTA.orange(),
            Items.GLAZED_TERRACOTTA.orange(),
            Items.CONCRETE.orange(),
            Items.CONCRETE_POWDER.orange(),
            Items.BANNER.orange(),
            Items.DYED_SHULKER_BOX.orange(),
            Blocks.WALL_BANNER.orange()
         );
         this.p(
            DyeColor.PINK,
            "pink",
            Items.DYE.pink(),
            Items.WOOL.pink(),
            Items.BED.pink(),
            Items.CARPET.pink(),
            Items.STAINED_GLASS.pink(),
            Items.STAINED_GLASS_PANE.pink(),
            Items.DYED_TERRACOTTA.pink(),
            Items.GLAZED_TERRACOTTA.pink(),
            Items.CONCRETE.pink(),
            Items.CONCRETE_POWDER.pink(),
            Items.BANNER.pink(),
            Items.DYED_SHULKER_BOX.pink(),
            Blocks.WALL_BANNER.pink()
         );
         this.p(
            DyeColor.PURPLE,
            "purple",
            Items.DYE.purple(),
            Items.WOOL.purple(),
            Items.BED.purple(),
            Items.CARPET.purple(),
            Items.STAINED_GLASS.purple(),
            Items.STAINED_GLASS_PANE.purple(),
            Items.DYED_TERRACOTTA.purple(),
            Items.GLAZED_TERRACOTTA.purple(),
            Items.CONCRETE.purple(),
            Items.CONCRETE_POWDER.purple(),
            Items.BANNER.purple(),
            Items.DYED_SHULKER_BOX.purple(),
            Blocks.WALL_BANNER.purple()
         );
         this.p(
            DyeColor.RED,
            "red",
            Items.DYE.red(),
            Items.WOOL.red(),
            Items.BED.red(),
            Items.CARPET.red(),
            Items.STAINED_GLASS.red(),
            Items.STAINED_GLASS_PANE.red(),
            Items.DYED_TERRACOTTA.red(),
            Items.GLAZED_TERRACOTTA.red(),
            Items.CONCRETE.red(),
            Items.CONCRETE_POWDER.red(),
            Items.BANNER.red(),
            Items.DYED_SHULKER_BOX.red(),
            Blocks.WALL_BANNER.red()
         );
         this.p(
            DyeColor.YELLOW,
            "yellow",
            Items.DYE.yellow(),
            Items.WOOL.yellow(),
            Items.BED.yellow(),
            Items.CARPET.yellow(),
            Items.STAINED_GLASS.yellow(),
            Items.STAINED_GLASS_PANE.yellow(),
            Items.DYED_TERRACOTTA.yellow(),
            Items.GLAZED_TERRACOTTA.yellow(),
            Items.CONCRETE.yellow(),
            Items.CONCRETE_POWDER.yellow(),
            Items.BANNER.yellow(),
            Items.DYED_SHULKER_BOX.yellow(),
            Blocks.WALL_BANNER.yellow()
         );
      }

      void p(
         DyeColor color,
         String colorName,
         Item dye,
         Item wool,
         Item bed,
         Item carpet,
         Item stainedGlass,
         Item stainedGlassPane,
         Item terracotta,
         Item glazedTerracotta,
         Item concrete,
         Item concretePowder,
         Item banner,
         Item shulker,
         Block wallBanner
      ) {
         this.put(
            MapColor.DYE_TO_DEFAULT_COLOR.pick(color),
            new ItemHelper.ColorfulItems(
               color,
               colorName,
               dye,
               wool,
               bed,
               carpet,
               stainedGlass,
               stainedGlassPane,
               terracotta,
               glazedTerracotta,
               concrete,
               concretePowder,
               banner,
               shulker,
               wallBanner
            )
         );
      }
   };
   private static final Map<WoodType, ItemHelper.WoodItems> woodMap = new HashMap<WoodType, ItemHelper.WoodItems>() {
      {
         this.p(
            WoodType.CHERRY,
            "cherry",
            Items.CHERRY_PLANKS,
            Items.CHERRY_LOG,
            Items.STRIPPED_CHERRY_LOG,
            Items.STRIPPED_CHERRY_WOOD,
            Items.CHERRY_WOOD,
            Items.CHERRY_SIGN,
            Items.CHERRY_HANGING_SIGN,
            Items.CHERRY_DOOR,
            Items.CHERRY_BUTTON,
            Items.CHERRY_STAIRS,
            Items.CHERRY_SLAB,
            Items.CHERRY_FENCE,
            Items.CHERRY_FENCE_GATE,
            Items.CHERRY_BOAT,
            Items.CHERRY_SAPLING,
            Items.CHERRY_LEAVES,
            Items.CHERRY_PRESSURE_PLATE,
            Items.CHERRY_TRAPDOOR
         );
         this.p(
            WoodType.BAMBOO,
            "bamboo",
            null,
            null,
            Items.STRIPPED_BAMBOO_BLOCK,
            null,
            null,
            Items.BAMBOO_SIGN,
            Items.BAMBOO_HANGING_SIGN,
            Items.BAMBOO_DOOR,
            Items.BAMBOO_BUTTON,
            Items.BAMBOO_STAIRS,
            Items.BAMBOO_SLAB,
            Items.BAMBOO_FENCE,
            Items.BAMBOO_FENCE_GATE,
            Items.BAMBOO_RAFT,
            Items.BAMBOO,
            null,
            Items.BAMBOO_PRESSURE_PLATE,
            Items.BAMBOO_TRAPDOOR
         );
         this.p(
            WoodType.MANGROVE,
            "mangrove",
            Items.MANGROVE_PLANKS,
            Items.MANGROVE_LOG,
            Items.STRIPPED_MANGROVE_LOG,
            Items.STRIPPED_MANGROVE_WOOD,
            Items.MANGROVE_WOOD,
            Items.MANGROVE_SIGN,
            Items.MANGROVE_HANGING_SIGN,
            Items.MANGROVE_DOOR,
            Items.MANGROVE_BUTTON,
            Items.MANGROVE_STAIRS,
            Items.MANGROVE_SLAB,
            Items.MANGROVE_FENCE,
            Items.MANGROVE_FENCE_GATE,
            Items.MANGROVE_BOAT,
            Items.MANGROVE_PROPAGULE,
            Items.MANGROVE_LEAVES,
            Items.MANGROVE_PRESSURE_PLATE,
            Items.MANGROVE_TRAPDOOR
         );
         this.p(
            WoodType.ACACIA,
            "acacia",
            Items.ACACIA_PLANKS,
            Items.ACACIA_LOG,
            Items.STRIPPED_ACACIA_LOG,
            Items.STRIPPED_ACACIA_WOOD,
            Items.ACACIA_WOOD,
            Items.ACACIA_SIGN,
            Items.ACACIA_HANGING_SIGN,
            Items.ACACIA_DOOR,
            Items.ACACIA_BUTTON,
            Items.ACACIA_STAIRS,
            Items.ACACIA_SLAB,
            Items.ACACIA_FENCE,
            Items.ACACIA_FENCE_GATE,
            Items.ACACIA_BOAT,
            Items.ACACIA_SAPLING,
            Items.ACACIA_LEAVES,
            Items.ACACIA_PRESSURE_PLATE,
            Items.ACACIA_TRAPDOOR
         );
         this.p(
            WoodType.BIRCH,
            "birch",
            Items.BIRCH_PLANKS,
            Items.BIRCH_LOG,
            Items.STRIPPED_BIRCH_LOG,
            Items.STRIPPED_BIRCH_WOOD,
            Items.BIRCH_WOOD,
            Items.BIRCH_SIGN,
            Items.BIRCH_HANGING_SIGN,
            Items.BIRCH_DOOR,
            Items.BIRCH_BUTTON,
            Items.BIRCH_STAIRS,
            Items.BIRCH_SLAB,
            Items.BIRCH_FENCE,
            Items.BIRCH_FENCE_GATE,
            Items.BIRCH_BOAT,
            Items.BIRCH_SAPLING,
            Items.BIRCH_LEAVES,
            Items.BIRCH_PRESSURE_PLATE,
            Items.BIRCH_TRAPDOOR
         );
         this.p(
            WoodType.CRIMSON,
            "crimson",
            Items.CRIMSON_PLANKS,
            Items.CRIMSON_STEM,
            Items.STRIPPED_CRIMSON_STEM,
            Items.STRIPPED_CRIMSON_HYPHAE,
            Items.CRIMSON_HYPHAE,
            Items.CRIMSON_SIGN,
            Items.CRIMSON_HANGING_SIGN,
            Items.CRIMSON_DOOR,
            Items.CRIMSON_BUTTON,
            Items.CRIMSON_STAIRS,
            Items.CRIMSON_SLAB,
            Items.CRIMSON_FENCE,
            Items.CRIMSON_FENCE_GATE,
            null,
            Items.CRIMSON_FUNGUS,
            null,
            Items.CRIMSON_PRESSURE_PLATE,
            Items.CRIMSON_TRAPDOOR
         );
         this.p(
            WoodType.DARK_OAK,
            "dark_oak",
            Items.DARK_OAK_PLANKS,
            Items.DARK_OAK_LOG,
            Items.STRIPPED_DARK_OAK_LOG,
            Items.STRIPPED_DARK_OAK_WOOD,
            Items.DARK_OAK_WOOD,
            Items.DARK_OAK_SIGN,
            Items.DARK_OAK_HANGING_SIGN,
            Items.DARK_OAK_DOOR,
            Items.DARK_OAK_BUTTON,
            Items.DARK_OAK_STAIRS,
            Items.DARK_OAK_SLAB,
            Items.DARK_OAK_FENCE,
            Items.DARK_OAK_FENCE_GATE,
            Items.DARK_OAK_BOAT,
            Items.DARK_OAK_SAPLING,
            Items.DARK_OAK_LEAVES,
            Items.DARK_OAK_PRESSURE_PLATE,
            Items.DARK_OAK_TRAPDOOR
         );
         this.p(
            WoodType.OAK,
            "oak",
            Items.OAK_PLANKS,
            Items.OAK_LOG,
            Items.STRIPPED_OAK_LOG,
            Items.STRIPPED_OAK_WOOD,
            Items.OAK_WOOD,
            Items.OAK_SIGN,
            Items.OAK_HANGING_SIGN,
            Items.OAK_DOOR,
            Items.OAK_BUTTON,
            Items.OAK_STAIRS,
            Items.OAK_SLAB,
            Items.OAK_FENCE,
            Items.OAK_FENCE_GATE,
            Items.OAK_BOAT,
            Items.OAK_SAPLING,
            Items.OAK_LEAVES,
            Items.OAK_PRESSURE_PLATE,
            Items.OAK_TRAPDOOR
         );
         this.p(
            WoodType.JUNGLE,
            "jungle",
            Items.JUNGLE_PLANKS,
            Items.JUNGLE_LOG,
            Items.STRIPPED_JUNGLE_LOG,
            Items.STRIPPED_JUNGLE_WOOD,
            Items.JUNGLE_WOOD,
            Items.JUNGLE_SIGN,
            Items.JUNGLE_HANGING_SIGN,
            Items.JUNGLE_DOOR,
            Items.JUNGLE_BUTTON,
            Items.JUNGLE_STAIRS,
            Items.JUNGLE_SLAB,
            Items.JUNGLE_FENCE,
            Items.JUNGLE_FENCE_GATE,
            Items.JUNGLE_BOAT,
            Items.JUNGLE_SAPLING,
            Items.JUNGLE_LEAVES,
            Items.JUNGLE_PRESSURE_PLATE,
            Items.JUNGLE_TRAPDOOR
         );
         this.p(
            WoodType.SPRUCE,
            "spruce",
            Items.SPRUCE_PLANKS,
            Items.SPRUCE_LOG,
            Items.STRIPPED_SPRUCE_LOG,
            Items.STRIPPED_SPRUCE_WOOD,
            Items.SPRUCE_WOOD,
            Items.SPRUCE_SIGN,
            Items.SPRUCE_HANGING_SIGN,
            Items.SPRUCE_DOOR,
            Items.SPRUCE_BUTTON,
            Items.SPRUCE_STAIRS,
            Items.SPRUCE_SLAB,
            Items.SPRUCE_FENCE,
            Items.SPRUCE_FENCE_GATE,
            Items.SPRUCE_BOAT,
            Items.SPRUCE_SAPLING,
            Items.SPRUCE_LEAVES,
            Items.SPRUCE_PRESSURE_PLATE,
            Items.SPRUCE_TRAPDOOR
         );
         this.p(
            WoodType.WARPED,
            "warped",
            Items.WARPED_PLANKS,
            Items.WARPED_STEM,
            Items.STRIPPED_WARPED_STEM,
            Items.STRIPPED_WARPED_HYPHAE,
            Items.WARPED_HYPHAE,
            Items.WARPED_SIGN,
            Items.WARPED_HANGING_SIGN,
            Items.WARPED_DOOR,
            Items.WARPED_BUTTON,
            Items.WARPED_STAIRS,
            Items.WARPED_SLAB,
            Items.WARPED_FENCE,
            Items.WARPED_FENCE_GATE,
            null,
            Items.WARPED_FUNGUS,
            null,
            Items.WARPED_PRESSURE_PLATE,
            Items.WARPED_TRAPDOOR
         );
      }

      void p(
         WoodType type,
         String prefix,
         Item planks,
         Item log,
         Item strippedLog,
         Item strippedWood,
         Item wood,
         Item sign,
         Item hangingSign,
         Item door,
         Item button,
         Item stairs,
         Item slab,
         Item fence,
         Item fenceGate,
         Item boat,
         Item sapling,
         Item leaves,
         Item pressurePlate,
         Item trapdoor
      ) {
         this.put(
            type,
            new ItemHelper.WoodItems(
               prefix,
               planks,
               log,
               strippedLog,
               strippedWood,
               wood,
               sign,
               hangingSign,
               door,
               button,
               stairs,
               slab,
               fence,
               fenceGate,
               boat,
               sapling,
               leaves,
               pressurePlate,
               trapdoor
            )
         );
      }
   };
   public static final HashMap<Item, Item> cookableFoodMap = new HashMap<Item, Item>() {
      {
         this.put(Items.PORKCHOP, Items.COOKED_PORKCHOP);
         this.put(Items.BEEF, Items.COOKED_BEEF);
         this.put(Items.CHICKEN, Items.COOKED_CHICKEN);
         this.put(Items.MUTTON, Items.COOKED_MUTTON);
         this.put(Items.RABBIT, Items.COOKED_RABBIT);
         this.put(Items.SALMON, Items.COOKED_SALMON);
         this.put(Items.COD, Items.COOKED_COD);
         this.put(Items.POTATO, Items.BAKED_POTATO);
      }
   };
   public static final Item[] RAW_FOODS = cookableFoodMap.keySet().toArray(Item[]::new);
   public static final Item[] COOKED_FOODS = cookableFoodMap.values().toArray(Item[]::new);
   private static Map<Item, Integer> fuelTimeMap = null;

   public static String stripItemName(Item item) {
      String[] possibilities = new String[]{"item.minecraft.", "block.minecraft."};

      for (String possible : possibilities) {
         if (item.getDescriptionId().startsWith(possible)) {
            return item.getDescriptionId().substring(possible.length());
         }
      }

      return item.getDescriptionId();
   }

   public static Item[] blocksToItems(Block[] blocks) {
      Item[] result = new Item[blocks.length];

      for (int i = 0; i < blocks.length; i++) {
         result[i] = blocks[i].asItem();
      }

      return result;
   }

   public static Block[] itemsToBlocks(Item[] items) {
      ArrayList<Block> result = new ArrayList<>();

      for (Item item : items) {
         if (item instanceof BlockItem) {
            Block b = Block.byItem(item);
            if (b != null && b != Blocks.AIR) {
               result.add(b);
            }
         }
      }

      return result.toArray(Block[]::new);
   }

   public static Item logToPlanks(Item logItem) {
      return logToPlanks.getOrDefault(logItem, null);
   }

   public static Item planksToLog(Item plankItem) {
      return planksToLogs.getOrDefault(plankItem, null);
   }

   public static Item strippedToLogs(Item logItem) {
      return strippedToLogs.getOrDefault(logItem, null);
   }

   public static ItemHelper.ColorfulItems getColorfulItems(MapColor color) {
      return colorMap.get(color);
   }

   public static ItemHelper.ColorfulItems getColorfulItems(DyeColor color) {
      return getColorfulItems(MapColor.DYE_TO_DEFAULT_COLOR.pick(color));
   }

   public static Collection<ItemHelper.ColorfulItems> getColorfulItems() {
      return colorMap.values();
   }

   public static ItemHelper.WoodItems getWoodItems(WoodType type) {
      return woodMap.get(type);
   }

   public static Collection<ItemHelper.WoodItems> getWoodItems() {
      return woodMap.values();
   }

   public static Optional<Item> getCookedFood(Item rawFood) {
      return Optional.ofNullable(cookableFoodMap.getOrDefault(rawFood, null));
   }

   public static String trimItemName(String name) {
      if (name.startsWith("block.minecraft.")) {
         name = name.substring("block.minecraft.".length());
      } else if (name.startsWith("item.minecraft.")) {
         name = name.substring("item.minecraft.".length());
      }

      return name;
   }

   public static boolean areShearsEffective(Block b) {
      return b instanceof LeavesBlock
         || b == Blocks.COBWEB
         || b == Blocks.SHORT_GRASS
         || b == Blocks.TALL_GRASS
         || b == Blocks.LILY_PAD
         || b == Blocks.FERN
         || b == Blocks.DEAD_BUSH
         || b == Blocks.VINE
         || b == Blocks.TRIPWIRE
         || BlockTagVer.isWool(b)
         || b == Blocks.NETHER_SPROUTS;
   }

   private static boolean isStackProtected(AltoClef mod, ItemStack stack) {
      if (!stack.getEnchantments().isEmpty() && mod.getModSettings().getDontThrowAwayEnchantedItems()) {
         return true;
      } else {
         return ItemVer.hasCustomName(stack) && mod.getModSettings().getDontThrowAwayCustomNameItems()
            ? true
            : mod.getBehaviour().isProtected(stack.getItem()) || mod.getModSettings().isImportant(stack.getItem());
      }
   }

   public static boolean canThrowAwayStack(AltoClef mod, ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      } else {
         return isStackProtected(mod, stack) ? false : mod.getModSettings().isThrowaway(stack.getItem()) || mod.getModSettings().shouldThrowawayUnusedItems();
      }
   }

   public static boolean canStackTogether(ItemStack from, ItemStack to) {
      return to.isEmpty() && from.getCount() <= from.get(DataComponents.MAX_STACK_SIZE)
         ? true
         : to.getItem().equals(from.getItem()) && from.getCount() + to.getCount() < to.get(DataComponents.MAX_STACK_SIZE);
   }

   private static Map<Item, Integer> getFuelTimeMap() {
      if (fuelTimeMap == null) {
         fuelTimeMap = new HashMap<>();
         for (Item item : BuiltInRegistries.ITEM) {
            CookingFuel fuel = item.getDefaultInstance().get(DataComponents.COOKING_FUEL);
            int ticks = fuel == null ? -1 : burnTicks(fuel.burnTime());
            if (ticks > 0) {
               fuelTimeMap.put(item, ticks);
            }
         }
      }

      return fuelTimeMap;
   }

   /**
    * Burn time of a fuel in ticks, or -1. In 26.4 every vanilla fuel points at a data-driven value
    * ({@code minecraft:cooking/time_coal} ...) instead of holding a number, so those are read from the vanilla table.
    * Before this, only constant burn times counted and every vanilla fuel was worth 0, so the bot never thought it had
    * fuel and kept mining coal.
    */
   private static int burnTicks(ResolvableInt burnTime) {
      if (burnTime instanceof ResolvableInt.Constant constant) {
         return constant.value();
      } else if (burnTime instanceof ResolvableInt.Reference reference) {
         return FuelMath.ticksForKey(reference.key().identifier().toString());
      } else {
         return -1;
      }
   }

   public static double getFuelAmount(Item... items) {
      double total = 0.0;

      for (Item item : items) {
         if (getFuelTimeMap().containsKey(item)) {
            int timeTicks = getFuelTimeMap().get(item);
            total += timeTicks / 200.0;
         }
      }

      return total;
   }

   public static double getFuelAmount(ItemStack stack) {
      return getFuelAmount(stack.getItem()) * stack.getCount();
   }

   public static boolean isFuel(Item item) {
      return getFuelTimeMap().containsKey(item);
   }

   public boolean isRawFood(Item item) {
      return cookableFoodMap.containsKey(item);
   }

   public static class ColorfulItems {
      public DyeColor color;
      public String colorName;
      public Item dye;
      public Item wool;
      public Item bed;
      public Item carpet;
      public Item stainedGlass;
      public Item stainedGlassPane;
      public Item terracotta;
      public Item glazedTerracotta;
      public Item concrete;
      public Item concretePowder;
      public Item banner;
      public Item shulker;
      public Block wallBanner;

      public ColorfulItems(
         DyeColor color,
         String colorName,
         Item dye,
         Item wool,
         Item bed,
         Item carpet,
         Item stainedGlass,
         Item stainedGlassPane,
         Item terracotta,
         Item glazedTerracotta,
         Item concrete,
         Item concretePowder,
         Item banner,
         Item shulker,
         Block wallBanner
      ) {
         this.color = color;
         this.colorName = colorName;
         this.dye = dye;
         this.wool = wool;
         this.bed = bed;
         this.carpet = carpet;
         this.stainedGlass = stainedGlass;
         this.stainedGlassPane = stainedGlassPane;
         this.terracotta = terracotta;
         this.glazedTerracotta = glazedTerracotta;
         this.concrete = concrete;
         this.concretePowder = concretePowder;
         this.banner = banner;
         this.shulker = shulker;
         this.wallBanner = wallBanner;
      }
   }

   public static class WoodItems {
      public String prefix;
      public Item planks;
      public Item log;
      public Item strippedLog;
      public Item strippedWood;
      public Item wood;
      public Item sign;
      public Item hangingSign;
      public Item door;
      public Item button;
      public Item stairs;
      public Item slab;
      public Item fence;
      public Item fenceGate;
      public Item boat;
      public Item sapling;
      public Item leaves;
      public Item pressurePlate;
      public Item trapdoor;

      public WoodItems(
         String prefix,
         Item planks,
         Item log,
         Item strippedLog,
         Item strippedWood,
         Item wood,
         Item sign,
         Item hangingSign,
         Item door,
         Item button,
         Item stairs,
         Item slab,
         Item fence,
         Item fenceGate,
         Item boat,
         Item sapling,
         Item leaves,
         Item pressurePlate,
         Item trapdoor
      ) {
         this.prefix = prefix;
         this.planks = planks;
         this.log = log;
         this.strippedLog = strippedLog;
         this.strippedWood = strippedWood;
         this.wood = wood;
         this.sign = sign;
         this.hangingSign = hangingSign;
         this.door = door;
         this.button = button;
         this.stairs = stairs;
         this.slab = slab;
         this.fence = fence;
         this.fenceGate = fenceGate;
         this.boat = boat;
         this.sapling = sapling;
         this.leaves = leaves;
         this.pressurePlate = pressurePlate;
         this.trapdoor = trapdoor;
      }

      public boolean isNetherWood() {
         return this.planks == Items.CRIMSON_PLANKS || this.planks == Items.WARPED_PLANKS;
      }
   }
}
