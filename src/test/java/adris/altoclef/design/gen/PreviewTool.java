package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.Bom;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;

/**
 * Draws every generator, every style with two seeds (statues: every palette with two original test skins), into PNGs
 * in docs/previews, with an index.md listing sizes and materials, so designs can be judged before anyone builds them.
 * Run: {@code gradlew previews} (or with args: output folder, client jar, optional name filter).
 */
public final class PreviewTool {
   private record Job(String file, String title, Supplier<GenResult> make) {
   }

   static List<Job> jobs(ColorSource colors) {
      List<Job> jobs = new ArrayList<>();
      long[] seeds = {1, 2};
      for (String style : Style.NAMES) {
         for (long seed : seeds) {
            jobs.add(new Job("wall-" + style + "-" + seed, "@gen wall 24 12 " + style + " " + seed, () -> WallGen.generate(24, 12, style, seed, true)));
         }
      }

      for (String style : HouseGen.STYLES) {
         for (long seed : seeds) {
            int floors = seed == 1 ? 2 : 3;
            int w = seed == 1 ? 9 : 13;
            int d = seed == 1 ? 7 : 9;
            jobs.add(new Job("house-" + style + "-" + seed, "@gen house " + w + " " + d + " " + floors + " " + style + " " + seed,
               () -> HouseGen.generate(w, d, floors, style, seed)));
         }
      }

      for (String style : Style.NAMES) {
         for (long seed : seeds) {
            int r = seed == 1 ? 5 : 4;
            int h = seed == 1 ? 20 : 14;
            jobs.add(new Job("tower-" + style + "-" + seed, "@gen tower " + r + " " + h + " " + style + " " + seed, () -> TowerGen.generate(r, h, style, seed)));
         }
      }

      for (String style : Style.NAMES) {
         for (long seed : seeds) {
            jobs.add(new Job("castle-" + style + "-" + seed, "@gen castle " + CastleGen.DEFAULT_SIZE + " " + style + " " + seed,
               () -> CastleGen.generate(CastleGen.DEFAULT_SIZE, style, seed)));
         }
      }

      String[] poses = {"stand", "wave"};
      for (String palette : StatuePalettes.NAMES) {
         for (int i = 0; i < 2; i++) {
            String skin = i == 0 ? "builder" : "ranger";
            String pose = poses[(palette.length() + i) % 2];
            jobs.add(new Job("statue-" + palette + "-" + skin, "@gen statue " + skin + " 1 " + palette + " " + pose + " (original test skin)",
               () -> StatueGen.generate(TestSkins.named(skin), skin, 1, palette, pose, false, colors)));
         }
      }

      return jobs;
   }

   public static void main(String[] args) throws Exception {
      Path out = Paths.get(args.length > 0 ? args[0] : "docs/previews");
      Path jar = Paths.get(args.length > 1 ? args[1] : System.getProperty("user.home") + "/.gradle/caches/fabric-loom/26.4/minecraft-client.jar");
      String filter = args.length > 2 ? args[2] : "";
      Files.createDirectories(out);
      PreviewRenderer r = new PreviewRenderer(jar);
      StringBuilder index = new StringBuilder("# Generator previews\n\nMade by `gradlew previews` from the generators and the game's own block textures "
         + "(average colour of each texture). Every style with two seeds; statues use two original test skins. Click a picture to see it full size.\n\n"
         + "| Picture | Command | Size (w x h x l) | Blocks | Biggest needs |\n|---|---|---|---|---|\n");
      for (Job job : jobs(r.colorSource())) {
         if (!job.file.contains(filter)) {
            continue;
         }

         GenResult res = job.make.get();
         BlockGrid g = res.grid();
         Bom bom = Bom.of(g, Map.of(), id -> true);
         String size = g.width() + "x" + g.height() + "x" + g.length();
         String sub = res.description() + " - " + size + ", " + bom.cells() + " blocks";
         File f = out.resolve(job.file + ".png").toFile();
         ImageIO.write(r.sheet(g, job.title, sub), "png", f);
         System.out.println(f + "  " + sub);
         index.append("| [").append(job.file).append("](").append(job.file).append(".png) | `").append(job.title.replace(" (original test skin)", ""))
            .append("` | ").append(size).append(" | ").append(bom.cells()).append(" | ").append(biggest(bom, 5)).append(" |\n");
      }

      if (filter.isEmpty()) {
         Files.writeString(out.resolve("index.md"), index.toString(), StandardCharsets.UTF_8);
      }
   }

   static String biggest(Bom bom, int max) {
      List<Map.Entry<String, Integer>> items = new ArrayList<>(bom.items().entrySet());
      items.sort((a, b) -> b.getValue() - a.getValue());
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < Math.min(max, items.size()); i++) {
         if (i > 0) {
            sb.append(", ");
         }

         sb.append(items.get(i).getValue()).append(' ').append(items.get(i).getKey().replace("minecraft:", "").replace('_', ' '));
      }

      return sb.toString();
   }
}
