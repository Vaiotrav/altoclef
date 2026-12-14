package adris.altoclef.design.gen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * The blocks a statue may be made of. All are full, solid cubes that stay as placed (no copper that turns green, no
 * concrete powder, ice, coral, leaves or falling blocks), so a statue looks the same from every side and the builder
 * never sees a block it has to fix again.
 */
public final class StatuePalettes {
   public static final String[] NAMES = {"natural", "terracotta", "wool", "concrete", "all"};
   static final String[] COLORS = {"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue",
      "purple", "magenta", "pink"};
   /** Stone, wood and other blocks the bot can gather in the overworld by itself. */
   static final String[] NATURAL = {"stone", "cobblestone", "mossy_cobblestone", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "smooth_stone",
      "andesite", "polished_andesite", "diorite", "polished_diorite", "granite", "polished_granite", "tuff", "calcite", "dripstone_block", "cobbled_deepslate",
      "polished_deepslate", "deepslate_bricks", "deepslate_tiles", "sandstone", "smooth_sandstone", "cut_sandstone", "red_sandstone", "smooth_red_sandstone",
      "cut_red_sandstone", "bricks", "oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks", "mangrove_planks",
      "cherry_planks", "white_wool", "light_gray_wool", "gray_wool", "black_wool", "brown_wool", "pink_wool", "coal_block", "hay_block", "pumpkin", "melon"};
   /** Extra blocks for "all": from the Nether, the End, the ocean and a few crafted ones. */
   static final String[] EXTRA = {"quartz_block", "smooth_quartz", "nether_bricks", "red_nether_bricks", "blackstone", "polished_blackstone",
      "polished_blackstone_bricks", "crimson_planks", "warped_planks", "prismarine", "prismarine_bricks", "dark_prismarine", "end_stone", "end_stone_bricks",
      "purpur_block", "packed_mud", "mud_bricks", "moss_block", "lapis_block", "dried_kelp_block", "honeycomb_block", "amethyst_block", "netherrack",
      "obsidian", "pale_oak_planks", "bamboo_planks"};
   /** Wool colours that sheep have without dye. */
   public static final List<String> SHEEP_WOOL = List.of("white_wool", "light_gray_wool", "gray_wool", "black_wool", "brown_wool", "pink_wool");

   private StatuePalettes() {
   }

   /** The palette for a word (null if unknown). */
   public static String resolve(String word) {
      if (word == null) {
         return null;
      }

      return switch (word.toLowerCase(Locale.ROOT)) {
         case "natural", "nature", "stone", "stones", "earth", "default" -> "natural";
         case "terracotta", "clay", "terra" -> "terracotta";
         case "wool", "wools" -> "wool";
         case "concrete", "concretes" -> "concrete";
         case "all", "everything", "any", "colour", "color", "colourful", "colorful" -> "all";
         default -> null;
      };
   }

   /** Block ids ("minecraft:...") of a palette. */
   public static List<String> blocks(String palette) {
      LinkedHashSet<String> out = new LinkedHashSet<>();
      switch (palette) {
         case "terracotta" -> {
            out.add("terracotta");
            for (String c : COLORS) {
               out.add(c + "_terracotta");
            }
         }
         case "wool" -> {
            for (String c : COLORS) {
               out.add(c + "_wool");
            }
         }
         case "concrete" -> {
            for (String c : COLORS) {
               out.add(c + "_concrete");
            }
         }
         case "all" -> {
            for (String p : NAMES) {
               if (!p.equals("all")) {
                  out.addAll(strip(blocks(p)));
               }
            }

            out.addAll(List.of(EXTRA));
         }
         default -> out.addAll(List.of(NATURAL));
      }

      List<String> ids = new ArrayList<>();
      for (String b : out) {
         ids.add("minecraft:" + b);
      }

      return ids;
   }

   private static List<String> strip(List<String> ids) {
      List<String> out = new ArrayList<>();
      for (String id : ids) {
         out.add(id.substring(id.indexOf(':') + 1));
      }

      return out;
   }
}
