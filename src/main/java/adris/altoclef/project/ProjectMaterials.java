package adris.altoclef.project;

import adris.altoclef.AltoClef;
import adris.altoclef.depot.StorageSources;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.Bom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Material checklists: what a design or project needs, what you carry, what storage holds and what is missing. */
public final class ProjectMaterials {
   public static final String BUCKET = "minecraft:bucket";

   private ProjectMaterials() {
   }

   /** One checklist row. {@code storage} is the depot and furnace-bank chests together (when usable from here). */
   public record Line(String id, Item item, String name, int need, int inventory, int storage) {
      public int missing() {
         return Math.max(0, this.need - this.inventory - this.storage);
      }

      public int have() {
         return this.inventory + this.storage;
      }
   }

   /** Everything a design needs: items, plus buckets for its water and lava (they are refilled, so at most 8 + 4). */
   public static Map<String, Integer> needsOf(Bom bom) {
      Map<String, Integer> needs = new LinkedHashMap<>(bom.items());
      int buckets = bom.bucketsNeeded(true);
      if (buckets > 0) {
         needs.merge(BUCKET, buckets, Math::max);
      }

      return needs;
   }

   /** What is left to build of a project (from its first unfinished layer up), or null if its design is missing. */
   public static Map<String, Integer> remaining(Projects.Project p) {
      return ProjectGatherTask.remainingNeeds(p);
   }

   /** The design of a placement with its substitutions (null if the design file is missing). */
   public static Bom bomOf(Projects.Placement p) {
      BlockGrid g = Projects.get().grid(p);
      return g == null ? null : Bom.of(g, p.subs, McStates::itemExists);
   }

   public static List<Line> lines(AltoClef mod, Map<String, Integer> needs) {
      List<Line> out = new ArrayList<>();
      boolean inGame = mod != null && mod.getPlayer() != null;
      for (Map.Entry<String, Integer> e : needs.entrySet()) {
         Item item = McStates.item(e.getKey());
         if (item == null) {
            item = Items.BARRIER;
         }

         int inv = inGame ? inventory(mod, e.getKey(), item) : 0;
         int stored = inGame ? storage(mod, e.getKey(), item) : 0;
         out.add(new Line(e.getKey(), item, new ItemStack(item).getHoverName().getString(), e.getValue(), inv, stored));
      }

      return out;
   }

   private static Item[] countedAs(String id, Item item) {
      return id.equals(BUCKET) ? new Item[]{Items.BUCKET, Items.WATER_BUCKET, Items.LAVA_BUCKET} : new Item[]{item};
   }

   public static int inventory(AltoClef mod, String id, Item item) {
      return mod.getItemStorage().getItemCountInventoryOnly(countedAs(id, item));
   }

   public static int storage(AltoClef mod, String id, Item item) {
      return StorageSources.count(mod, countedAs(id, item));
   }

   public static int totalMissing(List<Line> lines) {
      int n = 0;
      for (Line l : lines) {
         n += l.missing();
      }

      return n;
   }

   /** "640 stone bricks, 12 oak stairs, ..." for up to {@code max} entries (then "+N more"). */
   public static String join(Map<String, Integer> counts, int max) {
      StringBuilder sb = new StringBuilder();
      int i = 0;
      for (Map.Entry<String, Integer> e : counts.entrySet()) {
         if (i == max) {
            sb.append(", +").append(counts.size() - max).append(" more");
            break;
         }

         if (i++ > 0) {
            sb.append(", ");
         }

         sb.append(e.getValue()).append(' ').append(McStates.niceName(e.getKey()));
      }

      return sb.toString();
   }

   /** Chat lines for a checklist, several items per line. Missing counts are listed after "missing". */
   public static void print(AltoClef mod, List<Line> lines, boolean withHave) {
      StringBuilder sb = new StringBuilder();
      int onLine = 0;
      for (Line l : lines) {
         if (onLine == 6) {
            mod.log("  " + sb);
            sb.setLength(0);
            onLine = 0;
         }

         if (onLine++ > 0) {
            sb.append(", ");
         }

         sb.append(l.need()).append(' ').append(l.name());
         if (withHave) {
            sb.append(l.missing() > 0 ? " (missing " + l.missing() + ")" : " (ok)");
         }
      }

      if (!sb.isEmpty()) {
         mod.log("  " + sb);
      }
   }
}
