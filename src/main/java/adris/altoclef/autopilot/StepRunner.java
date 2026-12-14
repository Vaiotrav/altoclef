package adris.altoclef.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Placement;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepCheck;
import adris.altoclef.autopilot.core.StepSpec;
import adris.altoclef.autopilot.core.Tiers;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.autopilot.tasks.AtHomeTask;
import adris.altoclef.autopilot.tasks.CollectFarmTask;
import adris.altoclef.autopilot.tasks.CraftingCornerTask;
import adris.altoclef.autopilot.tasks.GatherTask;
import adris.altoclef.autopilot.tasks.LightAreaTask;
import adris.altoclef.autopilot.tasks.StayNearTask;
import adris.altoclef.autopilot.tasks.WaitTask;
import adris.altoclef.bank.BankSmeltTask;
import adris.altoclef.bank.BuildFurnaceBankTask;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.commands.ArmorCommand;
import adris.altoclef.commands.SmeltCommand;
import adris.altoclef.tasks.misc.EquipArmorTask;
import adris.altoclef.tasks.misc.PlaceBedAndSetSpawnTask;
import adris.altoclef.tasks.misc.SleepThroughNightTask;
import adris.altoclef.tasks.resources.CollectFoodTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;

/** Turns a step into the AltoClef task that does it. */
final class StepRunner {
   /** What to run: a task, or nothing to do (done already), or a reason it can't run here. */
   record Prepared(Task task, boolean nothingToDo, String cannot) {
      static Prepared run(Task t) {
         return t == null ? new Prepared(null, false, "No way to do this here.") : new Prepared(t, false, null);
      }

      static Prepared done() {
         return new Prepared(null, true, null);
      }

      static Prepared cannot(String why) {
         return new Prepared(null, false, why);
      }
   }

   private StepRunner() {
   }

   static Prepared prepare(Autopilot ap, StepSpec spec, Snapshot snap) {
      AltoClef mod = AltoClef.getInstance();
      WorldState ws = ap.world();
      BlockPos home = ws.home == null ? null : new BlockPos(ws.home.x, ws.home.y, ws.home.z);
      BlockPos here = mod.getPlayer().blockPosition();
      return switch (spec.kind) {
         case GET -> Prepared.run(getTask(spec, snap, ap.depot()));
         case GATHER -> {
            Map.Entry<String, Integer> e = spec.items.entrySet().iterator().next();
            yield Prepared.run(new GatherTask(e.getKey(), e.getValue(), spec.intArg("batchSlots", 24), ap.depot(), () -> KeepRules.keep(ws.plan)));
         }
         case EQUIP_ARMOR -> Prepared.run(armorTask(spec, snap));
         case FOOD -> Prepared.run(new CollectFoodTask(spec.intArg("units", 20)));
         case PLACE_BED -> Prepared.run(home != null ? new AtHomeTask(home, new PlaceBedAndSetSpawnTask()) : new PlaceBedAndSetSpawnTask());
         case SLEEP -> Prepared.run(new SleepThroughNightTask());
         case DEPOT_SETUP -> {
            Task t = ap.depot().setUp(home);
            yield t == null ? Prepared.cannot("The " + ap.depot().name() + " can't be set up by Autopilot.") : Prepared.run(t);
         }
         case FURNACE_BANK -> Prepared.run(new AtHomeTask(home, new BuildFurnaceBankTask(spec.intArg("furnaces", 8))));
         case CRAFTING_CORNER -> Prepared.run(new CraftingCornerTask(home != null ? home : here));
         case LIGHT_AREA -> Prepared.run(new LightAreaTask(home != null ? home : here, spec.intArg("radius", 16)));
         case DEPOT_STORE -> {
            if (!ap.depot().exists()) {
               yield Prepared.cannot("There is no " + ap.depot().name() + " here.");
            }

            Task t = ap.depot().storeAllExcept(KeepRules.keep(ws.plan));
            yield t == null ? Prepared.done() : Prepared.run(t);
         }
         case DEPOT_TAKE -> {
            Task t = ap.depot().take(spec.items);
            yield t == null ? Prepared.cannot("There is no " + ap.depot().name() + " here.") : Prepared.run(t);
         }
         case DEPOT_SORT -> {
            Task t = ap.depot().sort();
            yield t == null ? Prepared.done() : Prepared.run(t);
         }
         case SMELT -> smelt(spec, snap);
         case BUILD_PROJECT -> build(ap, spec);
         case COLLECT_FARM -> {
            FarmRecord f = ws.farms.get(spec.arg("farm"));
            if (f == null || f.containers.isEmpty()) {
               yield Prepared.cannot("I don't know where that farm's chests are.");
            }

            List<BlockPos> list = new ArrayList<>();
            for (Pos p : f.containers) {
               list.add(new BlockPos(p.x, p.y, p.z));
            }

            yield Prepared.run(new CollectFarmTask(list));
         }
         case RUN_FARM -> {
            FarmRecord f = ws.farms.get(spec.arg("farm"));
            Pos c = f == null ? null : f.center();
            if (c == null) {
               yield Prepared.cannot("I don't know where that farm is.");
            }

            yield Prepared.run(new StayNearTask(new BlockPos(c.x, c.y, c.z), 6, spec.intArg("minutes", 10) * 60_000L));
         }
         case IDLE -> {
            Task wait = new WaitTask(spec.intArg("seconds", 60) * 1000L, "Waiting for work");
            yield Prepared.run(home != null ? new AtHomeTask(home, wait) : wait);
         }
         case SET_HOME, REGISTER_FARM, NEEDS_USER -> Prepared.done();
      };
   }

   private static Task getTask(StepSpec spec, Snapshot snap, adris.altoclef.autopilot.bridge.DepotAccess depot) {
      List<ItemTarget> targets = new ArrayList<>();
      for (Map.Entry<String, Integer> e : spec.items.entrySet()) {
         if (StepCheck.have(e.getKey(), snap, false) < e.getValue()) {
            targets.add(McItems.target(e.getKey(), e.getValue()));
         }
      }

      if (targets.isEmpty()) {
         return null;
      }

      ItemTarget[] all = targets.toArray(ItemTarget[]::new);
      Task gather = targets.size() == 1 ? TaskCatalogue.getItemTask(targets.get(0)) : TaskCatalogue.getSquashedItemTask(all);
      return depot.wrapGet(all, gather);
   }

   private static Task armorTask(StepSpec spec, Snapshot snap) {
      int tier = Tiers.tierByName(spec.arg("tier"));
      ArmorCommand.ArmorMaterial material = switch (tier) {
         case Tiers.NETHERITE -> ArmorCommand.ArmorMaterial.netherite;
         case Tiers.DIAMOND -> ArmorCommand.ArmorMaterial.diamond;
         case Tiers.IRON -> ArmorCommand.ArmorMaterial.iron;
         default -> ArmorCommand.ArmorMaterial.leather;
      };
      List<Item> wanted = new ArrayList<>();
      for (Item item : ArmorCommand.setFor(material)) {
         String slot = Tiers.armorSlot(McItems.id(item));
         String worn = slot == null ? null : snap.armor.get(slot);
         if (worn == null || Tiers.armorTier(worn) < tier) {
            wanted.add(item);
         }
      }

      return wanted.isEmpty() ? null : new EquipArmorTask(wanted.toArray(Item[]::new));
   }

   private static Prepared smelt(StepSpec spec, Snapshot snap) {
      String out = spec.arg("output");
      int need = spec.intArg("target", 0) - snap.haveWithDepot(out);
      if (out == null || need <= 0) {
         return Prepared.done();
      }

      Optional<TaskCatalogue.SmeltRecipe> recipe = TaskCatalogue.getSmeltRecipe(ItemNames.bare(out));
      if (recipe.isPresent() && FurnaceBank.get().exists() && FurnaceBank.get().inBankDimension()) {
         TaskCatalogue.SmeltRecipe r = recipe.get();
         FurnaceBank.SmeltJob job = new FurnaceBank.SmeltJob(r.name(), r.outputs(), r.materials(), SmeltCommand.materialItems(r), need);
         FurnaceBank.get().setJob(job);
         return Prepared.run(new BankSmeltTask(job, false));
      }

      return Prepared.run(TaskCatalogue.getItemTask(ItemNames.bare(out), snap.have(out) + need));
   }

   private static Prepared build(Autopilot ap, StepSpec spec) {
      Optional<ProjectRecord> found = ap.projects().get(spec.arg("project"));
      if (found.isEmpty()) {
         return Prepared.cannot("The project is gone from the project list.");
      }

      ProjectRecord p = found.get();
      if (p.file == null || !new java.io.File(p.file).isFile()) {
         return Prepared.cannot("The schematic file is missing: " + p.file);
      }

      if (p.origin == null) {
         LocalPlayer player = AltoClef.getInstance().getPlayer();
         BlockPos feet = player.blockPosition();
         int[] o = Placement.originInFront(feet.getX(), feet.getY(), feet.getZ(), Placement.fromYaw(player.getYRot()), p.size[0], p.size[2], 2);
         p.origin = new Pos(o[0], o[1], o[2]);
         p.placed = true;
         ap.projects().changed(p);
         ap.note("Placed " + p.name + " in front of you, corner at " + p.origin + ".");
      }

      return Prepared.run(ap.projects().buildTask(p, new BlockPos(p.origin.x, p.origin.y, p.origin.z), ap.depot()));
   }
}
