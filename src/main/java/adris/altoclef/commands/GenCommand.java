package adris.altoclef.commands;

import adris.altoclef.AltoClef;
import adris.altoclef.commandsystem.RawLineCommand;
import adris.altoclef.design.Bom;
import adris.altoclef.design.Footprint;
import adris.altoclef.design.gen.GenRequest;
import adris.altoclef.design.gen.GenResult;
import adris.altoclef.design.gen.HouseGen;
import adris.altoclef.design.gen.Picture;
import adris.altoclef.design.gen.StatueGen;
import adris.altoclef.design.gen.StatuePalettes;
import adris.altoclef.design.gen.Style;
import adris.altoclef.project.BlockColors;
import adris.altoclef.project.GenState;
import adris.altoclef.project.McStates;
import adris.altoclef.project.ProjectAim;
import adris.altoclef.project.ProjectMaterials;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SchematicFiles;
import adris.altoclef.project.SkinSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Original designs made on the spot: walls, houses, towers, castles and skin statues. Each is put where you look as
 * the design being placed (like {@code @schem place}); confirm it to make it a project, then gather and build it.
 *
 * <pre>
 * @gen wall <length> <height> [stone|sand|deepslate|overgrown] [seed] [nolanterns]
 * @gen house <width> <depth> [floors] [oak|spruce|dark_oak|birch] [seed]
 * @gen tower <radius> <height> [style] [seed]
 * @gen castle [small|medium|large|size] [style] [seed]
 * @gen statue <me|player|file> [scale] [natural|terracotta|wool|concrete|all] [stand|wave] [dither] [slim|wide]
 * @gen again                      the same with a new seed, in the same spot
 * @gen preview | confirm | cancel
 * </pre>
 */
public class GenCommand extends RawLineCommand {
   public GenCommand() {
      super("gen", "Generate original designs where you look: @gen wall 24 12 [style] | house 9 7 [floors] [wood] | tower 5 20 | castle [size] | statue me "
         + "[scale] [palette] [pose] | again | preview | confirm | cancel",
         "wall <length> <height> [style] [seed] | house <width> <depth> [floors] [style] [seed] | tower <radius> <height> [style] [seed] | castle [size] "
            + "[style] [seed] | statue <skin> [scale] [palette] [pose] | again | preview | confirm | cancel");
   }

   private static String prefix(AltoClef mod) {
      return mod.getModSettings().getCommandPrefix();
   }

   public static long randomSeed() {
      return ThreadLocalRandom.current().nextInt(1, 100000);
   }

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
      Throwable t = e;
      while ((t instanceof CompletionException || t.getMessage() == null) && t.getCause() != null) {
         t = t.getCause();
      }

      return t.getMessage() != null ? t.getMessage() : t.toString();
   }

   @Override
   protected void callWords(AltoClef mod, List<String> words) {
      String sub = words.isEmpty() ? "help" : words.get(0).toLowerCase(Locale.ROOT);
      String p = prefix(mod);
      switch (sub) {
         case "help", "?" -> {
            this.help(mod);
            this.done();
         }
         case "styles", "list", "options" -> {
            mod.log("Styles: walls, towers and castles " + String.join(", ", Style.NAMES) + "; houses " + String.join(", ", HouseGen.STYLES)
               + ". Statues: palettes " + String.join(", ", StatuePalettes.NAMES) + "; poses " + String.join(", ", StatueGen.POSES)
               + "; scale 0.5 to 3; add dither for smoother colours. Skins: me, a player name, or a picture in " + SkinSource.dir().getPath() + ".");
            this.done();
         }
         case "confirm", "ok", "accept", "yes", "keep" -> {
            SchemCommand.confirmPending(mod);
            this.done();
         }
         case "cancel", "drop", "discard", "no" -> {
            Projects.Placement pending = Projects.get().pending();
            if (pending == null) {
               mod.log("Nothing is being placed.");
            } else {
               Projects.get().clearPending();
               mod.log("Dropped " + pending.name + ".");
            }

            this.done();
         }
         case "preview", "show", "picture" -> {
            this.preview(mod);
            this.done();
         }
         case "again", "reroll", "another", "new", "next", "seed" -> this.again(mod);
         case "nudge", "move", "shift", "rotate", "turn", "mirror", "flip", "here", "materials", "mats" -> {
            this.done();
            AltoClef.getCommandExecutor().executeWithPrefix("schem " + String.join(" ", words));
         }
         default -> {
            GenRequest request;
            try {
               request = GenRequest.parse(words, GenCommand::randomSeed);
            } catch (GenRequest.BadRequest e) {
               mod.log(e.getMessage() + " Examples: " + p + "gen wall 24 12 overgrown, " + p + "gen house 9 7, " + p + "gen castle, " + p
                  + "gen statue me. " + p + "gen help explains more.");
               this.done();
               return;
            }

            ProjectAim aim = ProjectAim.now();
            if (aim == null) {
               this.done();
               return;
            }

            this.make(mod, request, aim);
         }
      }
   }

   private void help(AltoClef mod) {
      String p = prefix(mod);
      mod.log("Make an original design where you look: " + p + "gen wall 24 12 [stone|sand|deepslate|overgrown], " + p + "gen house 9 7 [floors] "
         + "[oak|spruce|dark_oak|birch], " + p + "gen tower 5 20, " + p + "gen castle [small|medium|large], " + p + "gen statue me [scale] "
         + "[natural|terracotta|wool|concrete|all] [stand|wave]. Then " + p + "gen confirm, " + p + "project <id> gather, " + p + "project <id> build. "
         + p + "gen again tries another seed in the same spot. The H screen, Generate tab, has buttons for all of it.");
   }

   private void preview(AltoClef mod) {
      String p = prefix(mod);
      Projects.Placement pending = Projects.get().pending();
      if (pending == null) {
         mod.log("Nothing is being placed. Make a design first: " + p + "gen wall 24 12 (or house, tower, castle, statue).");
         return;
      }

      GenState.Made made = GenState.forPending();
      mod.log("Placing " + pending.name + " (" + pending.sizeText() + ") at " + pending.x + " " + pending.y + " " + pending.z + ": the yellow outline in the "
         + "world shows where (arrow = its front). " + (made != null ? made.description() + ". " : "") + "The H screen, Generate tab, shows a picture of it.");
      if (made != null && !made.materials().isEmpty()) {
         mod.log("Biggest needs: " + String.join(", ", made.materials()) + ". " + p + "schem materials lists everything.");
      }

      mod.log(p + "gen confirm keeps it, " + p + "gen again tries another seed, " + p + "gen cancel drops it.");
   }

   /** The same request with a new seed, in the spot of the design being placed (or where you look). */
   private void again(AltoClef mod) {
      String p = prefix(mod);
      GenRequest last = GenState.last;
      Projects.Placement pending = Projects.get().pending();
      if (last == null) {
         mod.log("Make a design first: " + p + "gen wall 24 12 (or house, tower, castle, statue); then " + p + "gen again tries another seed.");
         this.done();
         return;
      }

      GenRequest next = last.copy();
      next.seed = randomSeed();
      ProjectAim aim;
      int extraDegrees = 0;
      String mirror = null;
      if (pending != null && "gen".equals(pending.kind)) {
         aim = new ProjectAim(new BlockPos(pending.ax, pending.ay, pending.az), pending.facing, true);
         extraDegrees = Math.floorMod(pending.rotation - Footprint.turnsToFace(pending.facing), 4) * 90;
         mirror = pending.mirror.isEmpty() ? null : pending.mirror;
      } else {
         aim = ProjectAim.now();
      }

      if (aim == null) {
         this.done();
         return;
      }

      if (next.kind == GenRequest.Kind.STATUE) {
         mod.log("Statues have no seed; making it again.");
      }

      this.make(mod, next, aim, extraDegrees, mirror);
   }

   private void make(AltoClef mod, GenRequest request, ProjectAim aim) {
      this.make(mod, request, aim, 0, null);
   }

   private record Made(GenResult result, String skinFrom, Picture front, Picture top, Map<String, Integer> materials) {
   }

   private void make(AltoClef mod, GenRequest request, ProjectAim aim, int extraDegrees, String mirror) {
      String p = prefix(mod);
      if (GenState.busy) {
         mod.log("Still making the last design; try again in a moment.");
         this.done();
         return;
      }

      for (String note : request.notes) {
         mod.log(note);
      }

      GenState.last = request.copy();
      boolean statue = request.kind == GenRequest.Kind.STATUE;
      SkinSource.Hint hint = statue ? SkinSource.hint(request.skin) : null;
      mod.log("Making a " + request.summary() + (statue ? "" : ", seed " + request.seed) + "...");
      GenState.busy = true;
      SchematicFiles.submit(() -> {
         try {
            GenResult result;
            String from = null;
            if (statue) {
               SkinSource.Loaded skin = SkinSource.load(hint, request.slim);
               from = skin.from();
               result = request.generateStatue(skin.skin(), skin.name(), BlockColors.INSTANCE);
            } else {
               result = request.generate();
            }

            Picture front = Picture.front(result.grid(), BlockColors.INSTANCE);
            Picture top = Picture.top(result.grid(), BlockColors.INSTANCE);
            Bom bom = Bom.of(result.grid(), Map.of(), McStates::itemExists);
            return new Made(result, from, front, top, biggest(bom, 6));
         } catch (java.io.IOException e) {
            throw new CompletionException(e);
         }
      }).whenComplete((made, e) -> {
         GenState.busy = false;
         this.later(() -> this.placeMade(mod, request, aim, extraDegrees, mirror, made, e));
      });
   }

   private void placeMade(AltoClef mod, GenRequest request, ProjectAim aim, int extraDegrees, String mirror, Made made, Throwable e) {
      String p = prefix(mod);
      boolean statue = request.kind == GenRequest.Kind.STATUE;
      if (e != null) {
         if (statue) {
            mod.log("Couldn't make the statue: " + reason(e) + ". Put a skin picture (64x64 PNG) in " + SkinSource.dir().getPath() + " and use its name, or "
               + p + "gen statue me.");
         } else {
            mod.log("Couldn't make it: " + reason(e) + ". Try again, or other numbers.");
         }

         return;
      }

      GenResult result = made.result();
      Projects.Placement placement = new Projects.Placement();
      placement.name = result.name();
      placement.kind = "gen";
      placement.source = "gen " + request.words();
      placement.groundOffset = result.groundOffset();
      List<String> needs = new ArrayList<>();
      for (Map.Entry<String, Integer> entry : made.materials().entrySet()) {
         needs.add(entry.getValue() + " " + McStates.niceName(entry.getKey()));
      }

      GenState.made = new GenState.Made(placement.source, result.name(), result.description(), made.front(), made.top(), result.grid().solidCount(), needs);
      if (made.skinFrom() != null) {
         mod.log("Skin from " + made.skinFrom() + ".");
      }

      SchemCommand.putPending(mod, placement, result.grid(), aim, extraDegrees, mirror, "gen");
      mod.log("It's a " + result.description() + ". Biggest needs: " + String.join(", ", needs) + ". " + (statue ? "Change it: " + p + "gen statue "
         + request.skin + " 2 wool wave (scale, palette, pose)." : p + "gen again tries another seed; " + p + "gen " + request.words() + " makes this one again."));
      if (statue && !request.palette.equals("natural")) {
         mod.log("Note: the bot can't make " + request.palette + " colours itself (except wool from sheep of that colour). Put them in the depot, or "
            + "swap them: " + p + "schem substitute <block> <other block>.");
      }
   }

   /** The most-needed items, biggest first. */
   private static Map<String, Integer> biggest(Bom bom, int max) {
      List<Map.Entry<String, Integer>> entries = new ArrayList<>(bom.items().entrySet());
      entries.sort((a, b) -> b.getValue() - a.getValue());
      Map<String, Integer> out = new LinkedHashMap<>();
      for (int i = 0; i < Math.min(max, entries.size()); i++) {
         out.put(entries.get(i).getKey(), entries.get(i).getValue());
      }

      return out;
   }
}
