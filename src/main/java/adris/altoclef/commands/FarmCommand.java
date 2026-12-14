package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.commandsystem.CommandQueue;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.depot.StorageSources;
import adris.altoclef.farm.CreeperFarmDesign;
import adris.altoclef.farm.FarmBuildTask;
import adris.altoclef.farm.FarmSite;
import adris.altoclef.farm.MeteorFlight;
import adris.altoclef.tasksystem.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Creeper sky farm: {@code @farm site | status | materials | gather | build | stash | options floors <n> | options flight on|off}.
 */
public class FarmCommand extends RawLineCommand {
   /** Farm materials that live in the bank chests between gathering and building. */
   public static final String[] STORED = new String[]{"cobblestone", "glass", "trapdoor", "ladder", "fence", "torch", "chest", "hopper", "dirt"};

   public FarmCommand() {
      super(
         "farm",
         "Creeper sky farm: @farm site | status | materials | gather | build | stash | options floors <n> | options flight on|off",
         "site | status | materials | gather | build | stash | options ..."
      );
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "status" : words.get(0);
      String p = mod.getModSettings().getCommandPrefix();
      switch (sub) {
         case "site" -> {
            this.setSite(mod);
            this.done();
         }
         case "materials" -> {
            this.materials(mod);
            this.done();
         }
         case "gather" -> {
            this.gather(mod);
            this.done();
         }
         case "build" -> {
            if (FarmSite.site().isEmpty()) {
               mod.log("No farm site yet: stand (or boat) over deep ocean and run " + p + "farm site.");
               this.done();
               return;
            }

            mod.log("Building the creeper farm (resumes where it left off). " + p + "stop to stop.");
            mod.runUserTask(new FarmBuildTask(), this::done);
         }
         case "stash" -> {
            List<Item> items = new ArrayList<>();
            for (String m : STORED) {
               items.addAll(Arrays.asList(TaskCatalogue.getItemMatches(m)));
            }

            items.add(Items.BUCKET);
            Task store = StorageSources.storeTask(mod, items.toArray(Item[]::new));
            if (store == null) {
               mod.log("Nowhere to stash the farm materials here: " + p + "depot set (among your chests) or " + p + "furnaces build first.");
               this.done();
               return;
            }

            mod.log("Stashing farm materials in " + StorageSources.storeName(mod) + ".");
            mod.runUserTask(store, this::done);
         }
         case "options" -> {
            this.options(mod, words);
            this.done();
         }
         default -> {
            this.status(mod);
            this.done();
         }
      }
   }

   private void setSite(AltoClef mod) {
      FarmSite.Site site = FarmSite.get();
      BlockPos at = mod.getPlayer().blockPosition();
      if (site.hasSite && site.stage > 0 && (site.x != at.getX() || site.z != at.getZ())) {
         mod.log("Moving the site resets build progress (was at stage " + site.stage + ").");
      }

      site.hasSite = true;
      site.x = at.getX();
      site.z = at.getZ();
      site.stage = 0;
      FarmSite.save();
      // Is it over water?
      int waterDepth = 0;
      String below = "?";
      for (int y = Math.min(at.getY(), 80); y > mod.getWorld().getMinY(); y--) {
         BlockState s = mod.getWorld().getBlockState(new BlockPos(at.getX(), y, at.getZ()));
         if (s.getFluidState().isEmpty()) {
            if (!s.isAir()) {
               below = s.getBlock().getName().getString();
               break;
            }
         } else {
            waterDepth++;
         }
      }

      CreeperFarmDesign d = site.design();
      mod.log("Farm site saved: centre " + site.x + ", " + site.z + " (bottom floor Y=" + site.baseY + ", " + site.floors + " floors, AFK platform Y="
         + (site.baseY + d.platformDy()) + ").");
      if (waterDepth < 10) {
         mod.log("Warning: only " + waterDepth + " blocks of water below (ground: " + below + "). Pick deep ocean so nothing else spawns within 128 blocks.");
      } else {
         mod.log("Water below: " + waterDepth + " blocks deep, then " + below + ".");
      }
   }

   private void options(AltoClef mod, List<String> words) {
      FarmSite.Site site = FarmSite.get();
      String what = words.size() > 1 ? words.get(1) : "";
      switch (what) {
         case "floors" -> {
            int n = parseInt(words, 2, -1);
            if (n < 1 || n > 20) {
               mod.log("Floors: 1-20 (now " + site.floors + ").");
               return;
            }

            if (site.stage > 2 && n != site.floors) {
               mod.log("Note: the build is past the base; changing floors changes which stages are left.");
            }

            site.floors = n;
            FarmSite.save();
            mod.log("Farm floors: " + n + ".");
         }
         case "flight" -> {
            if (words.size() > 2) {
               site.flightAssist = words.get(2).equalsIgnoreCase("on") || words.get(2).equalsIgnoreCase("true");
               FarmSite.save();
            }

            mod.log("Flight assist (Meteor 'flight', only to fly up to the farm during " + mod.getModSettings().getCommandPrefix() + "farm build): "
               + (site.flightAssist ? "on" : "off") + (MeteorFlight.available() ? "" : " (Meteor Client not found: pillars up instead)"));
         }
         default -> mod.log("Options: floors <n> (now " + site.floors + "), flight on|off (now " + (site.flightAssist ? "on" : "off") + ").");
      }
   }

   /** Materials still needed: the remaining stages' totals, buckets and scaffold. */
   public static Map<String, Integer> remainingNeeds(FarmSite.Site site) {
      CreeperFarmDesign d = site.design();
      Map<String, Integer> bom = d.billOfMaterials();
      if (site.stage <= 0) {
         return bom;
      }

      // Rough: drop the parts of finished build stages.
      Map<String, Integer> left = new LinkedHashMap<>(bom);
      List<CreeperFarmDesign.Stage> stages = d.stages();
      Map<String, Integer> done = new LinkedHashMap<>();
      for (int i = 0; i < Math.min(site.stage, stages.size()); i++) {
         CreeperFarmDesign.Stage st = stages.get(i);
         for (int dy = st.dyMin(); dy <= st.dyMax(); dy++) {
            for (int x = 0; x < CreeperFarmDesign.WIDTH_X; x++) {
               for (int z = 0; z < CreeperFarmDesign.LENGTH_Z; z++) {
                  CreeperFarmDesign.Cell c = d.cell(x, dy + CreeperFarmDesign.BELOW, z);
                  if (st.includes(c, dy)) {
                     String m = switch (c) {
                        case SOLID, ANY_SOLID -> "cobblestone";
                        case GLASS -> "glass";
                        case TRAPDOOR_TOP -> "trapdoor";
                        case LADDER -> "ladder";
                        case FENCE -> "fence";
                        case TORCH -> "torch";
                        case CHEST -> "chest";
                        case HOPPER -> "hopper";
                        default -> null;
                     };
                     if (m != null) {
                        done.merge(m, 1, Integer::sum);
                     }
                  }
               }
            }
         }
      }

      done.forEach((k, v) -> left.merge(k, -v, Integer::sum));
      left.replaceAll((k, v) -> Math.max(0, v));
      return left;
   }

   private static int have(AltoClef mod, String material) {
      Item[] items = material.equals("bucket") ? new Item[]{Items.BUCKET, Items.WATER_BUCKET} : TaskCatalogue.getItemMatches(material);
      return mod.getItemStorage().getItemCountInventoryOnly(items) + StorageSources.count(mod, items);
   }

   private void materials(AltoClef mod) {
      FarmSite.Site site = FarmSite.get();
      CreeperFarmDesign d = site.design();
      Map<String, Integer> bom = d.billOfMaterials();
      mod.log("Creeper farm, " + site.floors + " floors - bill of materials (have = inventory + depot + bank chests):");
      int total = 0;
      for (Map.Entry<String, Integer> e : bom.entrySet()) {
         String note = switch (e.getKey()) {
            case "cobblestone" -> " (pads, walls, roof, shaft, room, pillar)";
            case "glass" -> " (room ceiling, AFK platform, walkway)";
            case "trapdoor" -> " (any wooden, hung top-half under every floor)";
            case "dirt" -> " (scaffold, removed at the end)";
            case "bucket" -> " (for " + d.waterSourceCount() + " water sources, refilled at the basin)";
            default -> "";
         };
         total += e.getValue();
         mod.log("  " + e.getKey() + ": " + e.getValue() + note + "  - have " + have(mod, e.getKey()));
      }

      mod.log("  total items: " + total + ". Hoppers need " + 5 * bom.get("hopper") + " iron, buckets " + 3 * bom.get("bucket") + " iron.");
   }

   private void status(AltoClef mod) {
      String p = mod.getModSettings().getCommandPrefix();
      FarmSite.Site site = FarmSite.site().orElse(null);
      if (site == null) {
         mod.log("No farm site. Stand or boat over deep ocean and run " + p + "farm site. Options: floors " + FarmSite.get().floors + ".");
         return;
      }

      CreeperFarmDesign d = site.design();
      List<CreeperFarmDesign.Stage> stages = d.stages();
      String stageText = site.stage >= stages.size() ? "finished" : "stage " + (site.stage + 1) + "/" + stages.size() + ": " + stages.get(site.stage).label();
      mod.log("Farm site " + site.x + ", " + site.z + " - " + site.floors + " floors from Y=" + site.baseY + ", AFK at " + d.afkSpot().toShortString() + "; " + stageText + ".");
      List<String> missing = new ArrayList<>();
      remainingNeeds(site).forEach((m, n) -> {
         int h = have(mod, m);
         if (h < n) {
            missing.add(m + " " + (n - h));
         }
      });
      mod.log(missing.isEmpty() ? "  Materials: all there (inventory + depot + bank)." : "  Missing: " + String.join(", ", missing) + " (" + p + "farm gather).");
      mod.log("  Flight assist " + (site.flightAssist ? "on" : "off") + (MeteorFlight.available() ? "" : " (Meteor not found)") + ".");
   }

   /** Queue everything still missing, in inventory-sized batches with a stash into the bank chests after each. */
   private void gather(AltoClef mod) {
      String p = mod.getModSettings().getCommandPrefix();
      if (!FurnaceBank.get().exists()) {
         mod.log("Build a furnace bank first (" + p + "furnaces build 16): gathering stores everything in its chests and smelts there.");
         return;
      }

      FarmSite.Site site = FarmSite.get();
      Map<String, Integer> missing = new LinkedHashMap<>();
      remainingNeeds(site).forEach((m, n) -> {
         int h = have(mod, m);
         if (h < n) {
            missing.put(m, n - h);
         }
      });
      if (missing.isEmpty()) {
         mod.log("Nothing to gather: inventory, depot and bank chests already hold the farm's materials. Next: " + p + "farm build.");
         return;
      }

      List<String> q = new ArrayList<>();
      int glass = missing.getOrDefault("glass", 0);
      int hoppers = missing.getOrDefault("hopper", 0);
      int buckets = missing.getOrDefault("bucket", 0);
      int iron = 5 * hoppers + 3 * buckets;
      int fuelItems = glass + iron;
      int haveFuel = mod.getItemStorage().getItemCountInventoryOnly(Items.COAL, Items.CHARCOAL) + StorageSources.count(mod, Items.COAL, Items.CHARCOAL);
      int charcoal = Math.max(0, (fuelItems + 7) / 8 - haveFuel);
      if (charcoal > 0) {
         q.add("smelt charcoal " + charcoal);
      }

      if (glass > 0) {
         q.add("smelt glass " + glass);
      }

      // Hoppers and buckets: iron is smelted at the bank automatically (bank routing).
      if (hoppers > 0) {
         q.add("get hopper " + hoppers + " nodepot");
      }

      if (buckets > 0) {
         q.add("get bucket " + buckets + " nodepot");
      }

      if (!q.isEmpty()) {
         q.add("farm stash");
      }

      boolean small = false;
      for (String m : new String[]{"ladder", "fence", "torch", "chest"}) {
         int n = missing.getOrDefault(m, 0);
         if (n > 0) {
            q.add("get " + m + " " + n + " nodepot");
            small = true;
         }
      }

      if (small) {
         q.add("farm stash");
      }

      batches(q, "trapdoor", missing.getOrDefault("trapdoor", 0), 192);
      batches(q, "dirt", missing.getOrDefault("dirt", 0), 192);
      batches(q, "cobblestone", missing.getOrDefault("cobblestone", 0), 576);
      q.add("farm status");
      CommandQueue.getInstance().addAll(q);
      mod.log("Queued " + q.size() + " commands for the farm materials (" + String.join(", ", missing.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList()) + ").");
      mod.log("Everything goes into " + (StorageSources.storeName(mod) == null ? "the bank chests" : StorageSources.storeName(mod)) + ". After " + p + "stop, run " + p + "farm gather again to queue only what is still missing.");
   }

   private static void batches(List<String> q, String item, int count, int batch) {
      while (count > 0) {
         int n = Math.min(batch, count);
         q.add("get " + item + " " + n + " nodepot");
         q.add("farm stash");
         count -= n;
      }
   }

   /** {@code @farm build} is a long job: the journal resumes it (the build itself resumes at its saved stage). */
   @Override
   public String journalLine(String line) {
      return subCommand(line).equals("build") ? "farm build" : null;
   }
}
