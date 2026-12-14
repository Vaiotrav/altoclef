package adris.altoclef.design.gen;

import java.util.ArrayList;
import java.util.List;

/**
 * Which block texture (under {@code textures/block/}) shows a block's colour best: stairs, slabs and walls use their
 * material's texture, logs their bark, and so on. Also the plain average of a texture's pixels, which statues match
 * against and previews paint with.
 */
public final class Textures {
   /** Grass-coloured tint for leaves and vines (their textures are grey). */
   public static final int FOLIAGE = 0x59AE30;

   private Textures() {
   }

   /** Texture names to try, best first. */
   public static List<String> candidates(String blockId) {
      String p = blockId.contains(":") ? blockId.substring(blockId.indexOf(':') + 1) : blockId;
      List<String> out = new ArrayList<>();
      String special = switch (p) {
         case "smooth_sandstone" -> "sandstone_top";
         case "smooth_red_sandstone" -> "red_sandstone_top";
         case "smooth_quartz", "quartz_block" -> "quartz_block_side";
         case "hay_block" -> "hay_block_side";
         case "furnace" -> "furnace_front";
         case "smoker" -> "smoker_front";
         case "blast_furnace" -> "blast_furnace_front";
         case "crafting_table" -> "crafting_table_front";
         case "barrel" -> "barrel_side";
         case "campfire", "soul_campfire" -> "campfire_log";
         case "chest", "trapped_chest" -> "oak_planks";
         case "ender_chest" -> "obsidian";
         case "iron_chain", "chain" -> "iron_chain";
         case "glass_pane" -> "glass";
         case "bookshelf" -> "bookshelf";
         case "jack_o_lantern" -> "jack_o_lantern";
         case "pumpkin", "carved_pumpkin" -> "pumpkin_side";
         case "melon" -> "melon_side";
         case "grass_block" -> "grass_block_top";
         case "podzol" -> "podzol_side";
         case "mycelium" -> "mycelium_side";
         case "tnt" -> "tnt_side";
         case "bone_block" -> "bone_block_side";
         case "basalt", "polished_basalt" -> p + "_side";
         case "dried_kelp_block" -> "dried_kelp_side";
         case "deepslate" -> "deepslate";
         case "snow_block", "snow" -> "snow";
         case "dirt_path" -> "dirt_path_top";
         case "farmland" -> "farmland";
         default -> null;
      };
      if (special != null) {
         out.add(special);
      }

      String base = p;
      for (String suffix : new String[]{"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_pressure_plate", "_button"}) {
         if (base.endsWith(suffix)) {
            base = base.substring(0, base.length() - suffix.length());
            break;
         }
      }

      if (!base.equals(p)) {
         // smooth_sandstone_stairs -> smooth_sandstone -> sandstone_top; stone_brick -> stone_bricks; oak -> oak_planks
         out.addAll(candidates(base));
         out.add(base + "s");
         out.add(base + "_planks");
         out.add(base + "_block");
      }

      if (p.endsWith("_bed")) {
         out.add(p.replace("_bed", "_wool"));
      }

      if (p.endsWith("_door")) {
         out.add(p + "_bottom");
      }

      if (p.endsWith("_carpet")) {
         out.add(p.replace("_carpet", "_wool"));
      }

      if (p.startsWith("potted_")) {
         out.add("flower_pot");
      }

      out.add(p);
      out.add(p + "_side");
      out.add(p + "_front");
      out.add(p + "_top");
      out.add(p + "_0");
      out.add(p + "_stage0");
      return out;
   }

   /** Grey textures the game tints green. */
   public static boolean tinted(String blockId) {
      String p = blockId.contains(":") ? blockId.substring(blockId.indexOf(':') + 1) : blockId;
      return p.equals("vine") || p.endsWith("_leaves") && !p.equals("cherry_leaves") && !p.equals("azalea_leaves") && !p.equals("flowering_azalea_leaves")
         && !p.equals("pale_oak_leaves") || p.equals("short_grass") || p.equals("tall_grass") || p.equals("fern") || p.equals("grass_block");
   }

   /** Average of the visible pixels, as 0xRRGGBB (averaged in linear light); -1 if nothing is visible. */
   public static int average(int[] argb) {
      double r = 0;
      double g = 0;
      double b = 0;
      double wsum = 0;
      for (int c : argb) {
         int a = c >>> 24;
         if (a < 16) {
            continue;
         }

         double w = a / 255.0;
         r += Oklab.toLinear((c >> 16) & 255) * w;
         g += Oklab.toLinear((c >> 8) & 255) * w;
         b += Oklab.toLinear(c & 255) * w;
         wsum += w;
      }

      if (wsum <= 0) {
         return -1;
      }

      return Oklab.fromLinear(r / wsum) << 16 | Oklab.fromLinear(g / wsum) << 8 | Oklab.fromLinear(b / wsum);
   }

   /** Multiply a colour by a tint (both 0xRRGGBB). */
   public static int tint(int rgb, int tint) {
      int r = ((rgb >> 16) & 255) * ((tint >> 16) & 255) / 255;
      int g = ((rgb >> 8) & 255) * ((tint >> 8) & 255) / 255;
      int b = (rgb & 255) * (tint & 255) / 255;
      return r << 16 | g << 8 | b;
   }
}
