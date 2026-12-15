package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import adris.altoclef.design.Bom;
import adris.altoclef.design.Footprint;
import adris.altoclef.design.SchematicFormats;
import adris.altoclef.design.Transform;
import adris.altoclef.project.McStates;
import adris.altoclef.project.ProjectAim;
import adris.altoclef.project.ProjectMaterials;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SchematicFiles;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;

/**
 * {@code @schem}: schematic files and placing designs.
 *
 * <pre>
 * @schem list [filter]                         files in .minecraft/schematics with size and block count
 * @schem materials [name|#id]                  what a file, the placement or a project needs
 * @schem place name [rotate 90] [mirror x|z]  put a design where you look (preview outline)
 * @schem nudge dx dy dz | forward 2 | up        move it
 * @schem rotate [90|180|270|left|right]         turn it in place
 * @schem mirror x|z                             mirror it
 * @schem here                                   move it to where you look now
 * @schem confirm / cancel                       make it a project / drop it
 * @schem substitute from to|skip|reset          build another block instead (or leave it out)
 * @schem gather|build [#id]                     same as @project id gather|build
 * @schem options [#id] flight on|off | terrain keep|clear
 * @schem save [#id] [name] [litematic|schem]   write the design (as placed) into the schematics folder
 * @schem preview [#id]                          show or hide a project's outline
 * </pre>
 */
public class SchemCommand extends RawLineCommand {
   public SchemCommand() {
      super("schem", "Schematics and designs: @schem list | materials [name] | place <name> [rotate 90] [mirror x|z] | nudge | rotate | mirror | here | "
         + "confirm | cancel | substitute <from> <to|skip> | gather | build | options | save | preview",
         "list | materials [name] | place <name> [rotate N] [mirror x|z] | nudge dx dy dz | rotate [deg] | mirror x|z | here | confirm | cancel | "
         + "substitute <from> <to|skip|reset> | gather | build | options ... | save [#id] [name] [litematic|schem] | preview [#id]");
   }

   private static String prefix(AltoClef mod) {
      return mod.getModSettings().getCommandPrefix();
   }

   /** Run on the game thread (after background loading), finishing the command afterwards. */
   private void later(Runnable r) {
      Minecraft.getInstance().execute(() -> {
         try {
            if (AltoClef.inGame()) {
               r.run();
            }
         } finally {
            this.done();
         }
      });
   }

   private static String reason(Throwable e) {
      Throwable t = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
      if (t instanceof RuntimeException && t.getCause() != null && t.getMessage() == null) {
         t = t.getCause();
      }

      return t.getMessage() != null ? t.getMessage() : t.toString();
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "help" : words.get(0).toLowerCase(Locale.ROOT);
      List<String> rest = words.subList(Math.min(1, words.size()), words.size());
      switch (sub) {
         case "list", "ls", "files" -> this.list(mod, rest);
         case "materials", "mats", "bom", "cost" -> this.materials(mod, rest);
         case "place", "load", "paste" -> this.place(mod, rest);
         case "nudge", "move", "shift" -> {
            this.nudge(mod, rest);
            this.done();
         }
         case "rotate", "turn" -> {
            this.rotate(mod, rest);
            this.done();
         }
         case "mirror", "flip" -> {
            this.mirror(mod, rest);
            this.done();
         }
         case "here" -> {
            this.here(mod);
            this.done();
         }
         case "confirm", "ok", "accept" -> {
            this.confirm(mod);
            this.done();
         }
         case "cancel", "drop", "discard" -> {
            Projects.Placement pending = Projects.get().pending();
            if (pending == null) {
               mod.log("Nothing is being placed.");
            } else {
               Projects.get().clearPending();
               mod.log("Dropped " + pending.name + ".");
            }

            this.done();
         }
         case "substitute", "sub", "swap", "replace" -> {
            this.substitute(mod, rest);
            this.done();
         }
         case "gather", "build" -> this.route(mod, rest, sub);
         case "options", "option" -> {
            Projects.Project project = this.projectArg(mod, rest);
            if (project != null) {
               ProjectCommand.options(mod, project, this.withoutId(rest));
            }

            this.done();
         }
         case "save", "export" -> this.save(mod, rest);
         case "preview", "show" -> {
            this.preview(mod, rest);
            this.done();
         }
         default -> {
            this.help(mod);
            this.done();
         }
      }
   }

   private void help(AltoClef mod) {
      String p = prefix(mod);
      mod.log("Schematics: " + p + "schem list, " + p + "schem place <name> (where you look), then " + p + "schem confirm; " + p + "project <id> gather, "
         + p + "project <id> build. While placing: " + p + "schem nudge forward 2, " + p + "schem rotate, " + p + "schem mirror x, " + p + "schem here, " + p
         + "schem cancel. Also: " + p + "schem materials <name>, " + p + "schem substitute <from> <to>, " + p + "schem save. The H screen, Projects tab, has buttons for all of it.");
   }

   // ---------------------------------------------------------------- files

   private void list(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      List<File> files = SchematicFiles.list();
      if (files.isEmpty()) {
         mod.log("No schematic files in " + SchematicFiles.dir() + ". Put .litematic, .schem, .schematic or .nbt files there (Litematica and WorldEdit "
            + "save there), or make a design: " + p + "gen wall 24 12.");
         this.done();
         return;
      }

      String filter = String.join(" ", words).toLowerCase(Locale.ROOT);
      SchematicFiles.scan().whenComplete((v, e) -> this.later(() -> {
         List<File> shown = new ArrayList<>();
         for (File f : SchematicFiles.list()) {
            if (filter.isEmpty() || SchematicFiles.name(f).toLowerCase(Locale.ROOT).contains(filter)) {
               shown.add(f);
            }
         }

         if (shown.isEmpty()) {
            mod.log("No schematic file matches \"" + filter + "\". " + p + "schem list shows them all.");
            return;
         }

         mod.log(shown.size() + " schematic file" + (shown.size() == 1 ? "" : "s") + (filter.isEmpty() ? "" : " matching \"" + filter + "\"") + ":");
         int max = 15;
         for (int i = 0; i < Math.min(max, shown.size()); i++) {
            File f = shown.get(i);
            SchematicFiles.Info info = SchematicFiles.info(f);
            mod.log("  " + SchematicFiles.name(f) + " (" + SchematicFormats.extension(f.getName()) + ") - " + (info == null ? "not read" : info.describe()));
         }

         if (shown.size() > max) {
            mod.log("  +" + (shown.size() - max) + " more: " + p + "schem list <part of the name>, or the H screen, Projects tab.");
         }

         mod.log("Place one where you look: " + p + "schem place <name>. Its materials: " + p + "schem materials <name>.");
      }));
   }

   /** The file for a name, or null after saying what to do. */
   private File findFile(AltoClef mod, String name) {
      String p = prefix(mod);
      File f = SchematicFiles.find(name);
      if (f != null) {
         return f;
      }

      List<String> like = SchematicFiles.suggestions(name);
      if (like.isEmpty()) {
         mod.log("No schematic file called \"" + name + "\" in " + SchematicFiles.dir() + ". " + p + "schem list shows the files there.");
      } else {
         mod.log("\"" + name + "\" matches " + like.size() + " files: " + String.join(", ", like.subList(0, Math.min(6, like.size())))
            + (like.size() > 6 ? ", ..." : "") + ". Use more of the name.");
      }

      return null;
   }

   private void materials(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      if (words.isEmpty()) {
         Projects.Placement pending = Projects.get().pending();
         if (pending != null) {
            Bom bom = ProjectMaterials.bomOf(pending);
            if (bom == null) {
               mod.log("The design being placed is gone; place it again: " + p + "schem place <name>.");
            } else {
               printBom(mod, pending.name + " (being placed, " + pending.sizeText() + ")", bom);
            }

            this.done();
            return;
         }

         Projects.Project current = Projects.get().current();
         if (current != null) {
            ProjectCommand.materials(mod, current);
         } else {
            mod.log("Say which schematic: " + p + "schem materials <name> (" + p + "schem list shows them), or " + p + "project <id> materials.");
         }

         this.done();
         return;
      }

      String name = String.join(" ", words);
      if (ProjectCommand.parseId(name) >= 0 && name.matches("#?\\d+")) {
         Projects.Project project = Projects.get().project(ProjectCommand.parseId(name));
         if (project == null) {
            mod.log("There is no project " + name + " in this world. " + p + "projects lists them.");
         } else if (project.isFarm()) {
            AltoClef.getCommandExecutor().executeWithPrefix("farm materials");
         } else {
            ProjectCommand.materials(mod, project);
         }

         this.done();
         return;
      }

      File f = this.findFile(mod, name);
      if (f == null) {
         this.done();
         return;
      }

      SchematicFiles.load(f).thenApply(grid -> new Object[]{grid, Bom.of(grid, Map.of(), McStates::itemExists)}).whenComplete((r, e) -> this.later(() -> {
         if (e != null) {
            mod.log("Couldn't read " + f.getName() + ": " + reason(e) + ". Litematica (.litematic), WorldEdit (.schem, .schematic) and structure (.nbt) files work.");
            return;
         }

         BlockGrid grid = (BlockGrid)r[0];
         printBom(mod, SchematicFiles.name(f) + " (" + grid.width() + "x" + grid.height() + "x" + grid.length() + ")", (Bom)r[1]);
         mod.log("Place it where you look: " + p + "schem place " + SchematicFiles.name(f) + ".");
      }));
   }

   /** Chat: a design's bill of materials, with what you have and what is missing. */
   public static void printBom(AltoClef mod, String title, Bom bom) {
      String p = prefix(mod);
      mod.log("Materials for " + title + ": " + bom.cells() + " blocks, " + bom.totalItems() + " items (missing = not on you and not in storage):");
      List<ProjectMaterials.Line> lines = ProjectMaterials.lines(mod, ProjectMaterials.needsOf(bom));
      ProjectMaterials.print(mod, lines, true);
      if (bom.water() + bom.lava() > 0) {
         mod.log("  Fluids: " + bom.water() + " water and " + bom.lava() + " lava placements (waterlogged blocks included); buckets are refilled.");
      }

      if (!bom.unobtainable().isEmpty()) {
         String first = bom.unobtainable().keySet().iterator().next().replace("minecraft:", "");
         mod.log("  Can't be gathered, left out unless swapped: " + ProjectMaterials.join(bom.unobtainable(), 8) + ". Swap: " + p + "schem substitute "
            + first + " stone (or skip).");
      }
   }

   // ---------------------------------------------------------------- placing

   private void place(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      int degrees = 0;
      String mirror = "";
      List<String> nameWords = new ArrayList<>();
      for (int i = 0; i < words.size(); i++) {
         String w = words.get(i).toLowerCase(Locale.ROOT);
         if ((w.equals("rotate") || w.equals("rot") || w.equals("turn")) && i + 1 < words.size()) {
            Integer deg = degrees(words.get(++i));
            if (deg == null) {
               mod.log("Rotate by 0, 90, 180 or 270 degrees (clockwise): " + p + "schem place <name> rotate 90.");
               this.done();
               return;
            }

            degrees = deg;
         } else if ((w.equals("mirror") || w.equals("flip")) && i + 1 < words.size()) {
            mirror = words.get(++i).toLowerCase(Locale.ROOT);
            if (!mirror.equals("x") && !mirror.equals("z")) {
               mod.log("Mirror along x or z: " + p + "schem place <name> mirror x.");
               this.done();
               return;
            }
         } else {
            nameWords.add(words.get(i));
         }
      }

      if (nameWords.isEmpty()) {
         mod.log("Say which schematic: " + p + "schem place <name> [rotate 90|180|270] [mirror x|z]. " + p + "schem list shows them.");
         this.done();
         return;
      }

      File f = this.findFile(mod, String.join(" ", nameWords));
      ProjectAim aim = ProjectAim.now();
      if (f == null || aim == null) {
         this.done();
         return;
      }

      int extraDegrees = degrees;
      String mirrorAxis = mirror;
      String fileName = SchematicFiles.name(f);
      mod.log("Reading " + fileName + "...");
      SchematicFiles.load(f).thenApply(BlockGrid::trimmed).whenComplete((grid, e) -> this.later(() -> {
         if (e != null) {
            mod.log("Couldn't read " + f.getName() + ": " + reason(e) + ". Litematica (.litematic), WorldEdit (.schem, .schematic) and structure (.nbt) files work.");
            return;
         }

         if (grid.solidCount() == 0) {
            mod.log(f.getName() + " has no blocks in it (only air).");
            return;
         }

         Projects.Placement placement = new Projects.Placement();
         placement.name = fileName.substring(fileName.lastIndexOf('/') + 1);
         placement.kind = "file";
         placement.source = fileName + "." + SchematicFormats.extension(f.getName());
         this.putPending(mod, placement, grid, aim, extraDegrees, mirrorAxis);
      }));
   }

   /** Rotation in degrees from "90", "-90", "left", "right", "180", "around"; null if not one of those. */
   private static Integer degrees(String word) {
      return switch (word.toLowerCase(Locale.ROOT).replace("°", "")) {
         case "0", "360" -> 0;
         case "90", "right", "cw", "-270" -> 90;
         case "180", "around", "back", "-180" -> 180;
         case "270", "left", "ccw", "-90" -> 270;
         default -> null;
      };
   }

   /**
    * Make a design the pending placement, in front of the aim and facing the player (front = its north side), then
    * turned by {@code extraDegrees} and mirrored along a world axis. Shared with the generators.
    */
   public static void putPending(AltoClef mod, Projects.Placement placement, BlockGrid grid, ProjectAim aim, int extraDegrees, String mirrorAxis) {
      putPending(mod, placement, grid, aim, extraDegrees, mirrorAxis, "schem");
   }

   /** As above; {@code cmd} is the command named in the "confirm" hint (schem or gen). */
   public static void putPending(AltoClef mod, Projects.Placement placement, BlockGrid grid, ProjectAim aim, int extraDegrees, String mirrorAxis, String cmd) {
      String p = prefix(mod);
      Transform t = new Transform(Footprint.turnsToFace(aim.facing()) + extraDegrees / 90, false, false);
      if (mirrorAxis != null && !mirrorAxis.isEmpty()) {
         t = t.mirroredInWorld(mirrorAxis);
      }

      placement.setTransform(t);
      placement.dim = Projects.currentDim();
      placement.ax = aim.anchor().getX();
      placement.ay = aim.anchor().getY();
      placement.az = aim.anchor().getZ();
      placement.facing = aim.facing();
      try {
         Projects.get().setPending(placement, grid);
      } catch (Exception ex) {
         mod.log("Couldn't save the placement (" + ex.getMessage() + "). Is the disk full? Try again.");
         return;
      }

      Bom bom = Bom.of(Projects.get().grid(placement), placement.subs, McStates::itemExists);
      mod.log("Placed " + placement.name + " (" + placement.sizeText() + ", " + bom.cells() + " blocks) " + (aim.looked() ? "where you look" : "in front of you")
         + ", front toward you, bottom at Y=" + placement.y + ". Check the outline, then " + p + cmd + " confirm. Adjust: " + p + "schem nudge forward 2 (or up, left...), "
         + p + "schem rotate, " + p + "schem mirror x, " + p + "schem here; " + p + cmd + " cancel drops it.");
      if (!bom.unobtainable().isEmpty()) {
         mod.log("Note: " + ProjectMaterials.join(bom.unobtainable(), 5) + " can't be gathered and will be left out unless swapped (" + p
            + "schem substitute <block> <other block>).");
      }
   }

   private Projects.Placement pendingOrSay(AltoClef mod) {
      Projects.Placement pending = Projects.get().pending();
      if (pending == null) {
         String p = prefix(mod);
         mod.log("Nothing is being placed. Place a design first: " + p + "schem place <name> (or " + p + "gen ...). A confirmed project can't be moved: "
            + "remove it and place it again.");
      }

      return pending;
   }

   private void nudge(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      Projects.Placement pending = this.pendingOrSay(mod);
      if (pending == null) {
         return;
      }

      int dx = 0;
      int dy = 0;
      int dz = 0;
      boolean ok = !words.isEmpty();
      if (words.size() == 3 && words.stream().allMatch(w -> w.matches("[+-]?\\d+"))) {
         dx = Integer.parseInt(words.get(0).replace("+", ""));
         dy = Integer.parseInt(words.get(1).replace("+", ""));
         dz = Integer.parseInt(words.get(2).replace("+", ""));
      } else {
         String facing = ProjectAim.lookFacing();
         for (int i = 0; i < words.size() && ok; i++) {
            String w = words.get(i).toLowerCase(Locale.ROOT);
            int n = 1;
            if (i + 1 < words.size() && words.get(i + 1).matches("[+-]?\\d+")) {
               n = Integer.parseInt(words.get(++i).replace("+", ""));
            }

            if (w.equals("up") || w.equals("u")) {
               dy += n;
            } else if (w.equals("down") || w.equals("d")) {
               dy -= n;
            } else {
               String dir = Footprint.direction(w, facing);
               if (dir == null) {
                  ok = false;
               } else {
                  int[] step = Footprint.step(dir);
                  dx += step[0] * n;
                  dz += step[1] * n;
               }
            }
         }
      }

      if (!ok || Math.abs(dx) > 256 || Math.abs(dy) > 256 || Math.abs(dz) > 256) {
         mod.log("Move it with " + p + "schem nudge <dx> <dy> <dz> (e.g. 0 0 2), or by direction: " + p + "schem nudge forward 2, back, left, right, up, down, "
            + "north, south, east, west (up to 256 blocks).");
         return;
      }

      pending.ax += dx;
      pending.ay += dy;
      pending.az += dz;
      Projects.get().pendingChanged();
      mod.log("Moved " + pending.name + " by " + dx + " " + dy + " " + dz + " (x y z): now " + pending.x + " " + pending.y + " " + pending.z + " to "
         + (pending.x + pending.w - 1) + " " + (pending.y + pending.h - 1) + " " + (pending.z + pending.l - 1) + ". " + p + "schem confirm when it's right.");
   }

   private void rotate(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      Projects.Placement pending = this.pendingOrSay(mod);
      if (pending == null) {
         return;
      }

      Integer deg = words.isEmpty() ? Integer.valueOf(90) : degrees(words.get(0));
      if (deg == null) {
         mod.log("Rotate by 90, 180 or 270 degrees clockwise (or left/right): " + p + "schem rotate 90.");
         return;
      }

      Transform t = pending.transform();
      for (int i = 0; i < deg / 90; i++) {
         t = t.turnedClockwise();
      }

      pending.setTransform(t);
      Projects.get().pendingChanged();
      mod.log("Turned " + pending.name + " " + deg + "° clockwise: " + pending.sizeText() + " from " + pending.x + " " + pending.y + " " + pending.z + ".");
   }

   private void mirror(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      Projects.Placement pending = this.pendingOrSay(mod);
      if (pending == null) {
         return;
      }

      String axis = words.isEmpty() ? "" : words.get(0).toLowerCase(Locale.ROOT);
      if (!axis.equals("x") && !axis.equals("z")) {
         mod.log("Mirror along x (east-west) or z (north-south): " + p + "schem mirror x.");
         return;
      }

      pending.setTransform(pending.transform().mirroredInWorld(axis));
      Projects.get().pendingChanged();
      mod.log("Mirrored " + pending.name + " along " + axis + ".");
   }

   private void here(AltoClef mod) {
      Projects.Placement pending = this.pendingOrSay(mod);
      ProjectAim aim = ProjectAim.now();
      if (pending == null || aim == null) {
         return;
      }

      // Keep any extra turn the player gave it, relative to the way they face.
      Transform t = pending.transform();
      int extra = Math.floorMod(t.rotation() - Footprint.turnsToFace(pending.facing), 4);
      pending.setTransform(new Transform(Footprint.turnsToFace(aim.facing()) + extra, t.mirrorX(), t.mirrorZ()));
      pending.ax = aim.anchor().getX();
      pending.ay = aim.anchor().getY();
      pending.az = aim.anchor().getZ();
      pending.facing = aim.facing();
      pending.dim = Projects.currentDim();
      Projects.get().pendingChanged();
      mod.log("Moved " + pending.name + " " + (aim.looked() ? "to where you look" : "in front of you") + ": " + pending.x + " " + pending.y + " " + pending.z + ".");
   }

   private void confirm(AltoClef mod) {
      confirmPending(mod);
   }

   /** Make the design being placed a project (shared with @gen confirm). */
   public static void confirmPending(AltoClef mod) {
      String p = prefix(mod);
      if (Projects.get().pending() == null) {
         mod.log("Nothing to confirm: place a design first (" + p + "schem place <name> or " + p + "gen wall 24 12).");
         return;
      }

      // A second confirm of the same design (repeated clicks) must not add a copy.
      Projects.Project same = Projects.get().existingFor(Projects.get().pending());
      if (same != null) {
         Projects.get().clearPending();
         Projects.get().select(same.id);
         mod.log("Already saved as project " + same.label() + "; no copy added.");
         return;
      }

      Projects.Project project;
      try {
         project = Projects.get().confirm();
      } catch (Exception e) {
         mod.log("Couldn't save the project (" + e.getMessage() + "). Try " + p + "schem confirm again.");
         return;
      }

      if (project == null) {
         mod.log("The design being placed is gone (its file was deleted). Place it again: " + p + "schem place <name>.");
         Projects.get().clearPending();
         return;
      }

      mod.log("Project " + project.label() + " saved: " + project.total + " blocks, " + project.sizeText() + " at " + project.x + " " + project.y + " "
         + project.z + ". Next: " + p + "project " + project.id + " gather (collects what's missing), then " + p + "project " + project.id + " build. "
         + p + "project " + project.id + " materials lists what it needs.");
   }

   // ---------------------------------------------------------------- projects

   /** "#3" or "3" as the first word picks a project; otherwise the current one. Null after saying what to do. */
   private Projects.Project projectArg(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      if (!words.isEmpty() && words.get(0).matches("#?\\d+")) {
         Projects.Project project = Projects.get().project(ProjectCommand.parseId(words.get(0)));
         if (project == null) {
            mod.log("There is no project " + words.get(0) + " in this world. " + p + "projects lists them.");
         }

         return project;
      }

      Projects.Project project = Projects.get().current();
      if (project == null) {
         if (Projects.get().pending() != null) {
            mod.log("Confirm the placement first (" + p + "schem confirm); then it is a project.");
         } else if (Projects.get().list().isEmpty()) {
            mod.log("No projects yet: " + p + "schem place <name>, then " + p + "schem confirm.");
         } else {
            mod.log("Say which project: add its number, e.g. #1 (" + p + "projects lists them).");
         }
      }

      return project;
   }

   private List<String> withoutId(List<String> words) {
      return !words.isEmpty() && words.get(0).matches("#?\\d+") ? words.subList(1, words.size()) : words;
   }

   private void route(AltoClef mod, List<String> words, String action) {
      Projects.Project project = this.projectArg(mod, words);
      if (project == null) {
         this.done();
         return;
      }

      AltoClef.getCommandExecutor().execute(prefix(mod) + "project " + project.id + " " + action, this::done, e -> {
         mod.log(e.getMessage());
         this.done();
      });
   }

   private void substitute(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      Projects.Placement target = Projects.get().pending();
      List<String> args = words;
      if (!words.isEmpty() && words.get(0).matches("#?\\d+")) {
         target = this.projectArg(mod, words);
         args = words.subList(1, words.size());
      } else if (target == null) {
         target = Projects.get().current();
      }

      if (target == null) {
         mod.log("Place a design first (" + p + "schem place <name>), then swap blocks in it: " + p + "schem substitute <from> <to>.");
         return;
      }

      if (args.isEmpty()) {
         mod.log(target.subs.isEmpty() ? "No swaps in " + target.name + ". Add one: " + p + "schem substitute <from> <to|skip>."
            : "Swaps in " + target.name + ": " + target.subs + ". Undo one: " + p + "schem substitute <from> reset.");
         return;
      }

      if (args.size() < 2) {
         mod.log("Say what to build instead: " + p + "schem substitute " + args.get(0) + " <block>, or skip to leave it out, or reset to undo.");
         return;
      }

      String from = BlockStateString.namespaced(args.get(0).toLowerCase(Locale.ROOT));
      String to = args.get(1).toLowerCase(Locale.ROOT);
      BlockGrid grid = Projects.get().sourceGrid(target);
      int cells = grid == null ? 0 : countBlock(grid, from);
      String message;
      switch (to) {
         case "reset", "off", "undo", "none", "clear" -> {
            if (target.subs.remove(from) == null) {
               mod.log("No swap for " + from + " in " + target.name + ".");
               return;
            }

            message = "Builds " + McStates.niceName(from) + " again in " + target.name + ".";
         }
         case "skip", "air", "nothing" -> {
            target.subs.put(from, Bom.SKIP);
            message = "Leaving out " + McStates.niceName(from) + " (" + cells + " blocks) in " + target.name + ".";
         }
         default -> {
            String toId = BlockStateString.namespaced(to);
            if (McStates.block(toId) == null || !McStates.itemExists(toId)) {
               mod.log("Unknown block \"" + to + "\" (or one with no item). Use block ids like stone_bricks, oak_planks or cobblestone, or skip.");
               return;
            }

            target.subs.put(from, toId);
            message = "Building " + McStates.niceName(toId) + " instead of " + McStates.niceName(from) + " (" + cells + " blocks) in " + target.name + ".";
         }
      }

      if (cells == 0 && grid != null && !to.equals("reset")) {
         message += " (The design has no " + McStates.niceName(from) + " though; check the name with " + p + "schem materials.)";
      }

      if (target instanceof Projects.Project project) {
         Projects.get().recount(project);
         if (ProjectCommand.isRunning(mod, project)) {
            message += " It takes effect when the build or gather starts again.";
         }
      } else {
         Projects.get().pendingChanged();
      }

      mod.log(message + " Materials: " + p + "schem materials.");
   }

   private static int countBlock(BlockGrid grid, String blockId) {
      int[] counts = grid.counts();
      List<String> palette = grid.palette();
      int n = 0;
      for (int i = 0; i < counts.length; i++) {
         if (BlockStateString.parse(palette.get(i)).block().equals(blockId)) {
            n += counts[i];
         }
      }

      return n;
   }

   private void preview(AltoClef mod, List<String> words) {
      if (words.isEmpty() && Projects.get().pending() != null) {
         mod.log("The design being placed is always outlined (yellow, arrow = its front). " + prefix(mod) + "schem confirm or cancel ends that.");
         return;
      }

      Projects.Project project = this.projectArg(mod, words);
      if (project != null) {
         ProjectCommand.preview(mod, project);
      }
   }

   /** {@code @schem save [#id|pending] [name] [litematic|schem]}: the design as placed (turned, swaps applied). */
   private void save(AltoClef mod, List<String> words) {
      String p = prefix(mod);
      List<String> args = new ArrayList<>(words);
      boolean litematic = true;
      if (!args.isEmpty()) {
         String last = args.get(args.size() - 1).toLowerCase(Locale.ROOT).replace(".", "");
         if (last.equals("schem") || last.equals("sponge") || last.equals("worldedit")) {
            litematic = false;
            args.remove(args.size() - 1);
         } else if (last.equals("litematic") || last.equals("litematica")) {
            args.remove(args.size() - 1);
         }
      }

      Projects.Placement target;
      if (!args.isEmpty() && args.get(0).equalsIgnoreCase("pending")) {
         target = Projects.get().pending();
         args.remove(0);
         if (target == null) {
            mod.log("Nothing is being placed.");
            this.done();
            return;
         }
      } else if (!args.isEmpty() && args.get(0).matches("#?\\d+")) {
         target = this.projectArg(mod, args);
         args.remove(0);
      } else {
         target = Projects.get().pending() != null ? Projects.get().pending() : this.projectArg(mod, List.of());
      }

      if (target == null) {
         this.done();
         return;
      }

      if (target.isFarm()) {
         mod.log("The creeper farm is built in stages and can't be saved as a schematic.");
         this.done();
         return;
      }

      BlockGrid grid = Projects.get().grid(target);
      if (grid == null) {
         mod.log("The design of " + target.name + " is missing; nothing to save.");
         this.done();
         return;
      }

      String name = args.isEmpty() ? target.name : String.join("_", args);
      BlockGrid out = Bom.substituted(grid, target.subs);
      boolean asLitematic = litematic;
      SchematicFiles.save(out, name, litematic).whenComplete((f, e) -> this.later(() -> {
         if (e != null) {
            mod.log("Couldn't save " + name + ": " + reason(e) + ".");
            return;
         }

         mod.log("Saved " + f.getName() + " (" + out.width() + "x" + out.height() + "x" + out.length() + ", turned as placed, swaps applied) in "
            + SchematicFiles.dir() + "." + (asLitematic ? " Litematica can load it; " : " WorldEdit can load it; ") + p + "schem place "
            + SchematicFiles.name(f) + " places it again.");
      }));
   }

   @Override
   public String journalLine(String line) {
      String sub = subCommand(line);
      if (!sub.equals("build") && !sub.equals("gather")) {
         return null;
      }

      String[] w = line.strip().split("\\s+");
      Projects.Project project = w.length > 2 && w[2].matches("#?\\d+") ? Projects.get().project(ProjectCommand.parseId(w[2])) : Projects.get().current();
      if (project == null) {
         return null;
      }

      if (project.isFarm()) {
         return sub.equals("build") ? "farm build" : null;
      }

      return "project " + project.id + " " + sub;
   }
}
