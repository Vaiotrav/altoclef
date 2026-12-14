package adris.altoclef.project;

import adris.altoclef.Debug;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.BlockStateString;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Shows where designs go: the box around a placement waiting for {@code @schem confirm} (yellow) with the outline of
 * its bottom layer (cyan) and an arrow out of its front, a previewed project (green, {@code @project <id> preview}),
 * and the project being built with its current layer (white). Drawn as debug gizmos each client tick; if the game
 * refuses those, as particles instead.
 */
public final class ProjectPreview {
   private static final int PENDING = 0xFFFFD23F;
   private static final int OUTLINE = 0xFF3FE0FF;
   private static final int PROJECT = 0xFF55FF55;
   private static final int BUILDING = 0xFFFFFFFF;
   private static int previewId = -1;
   private static long previewUntilMs;
   private static volatile int buildingId = -1;
   private static boolean gizmosBroken;
   private static int ticks;
   /** Recent layer outlines (a few: the placement, a preview and a build can show at once). */
   private static final List<Outline> OUTLINES = new ArrayList<>();

   /** A layer outline of one design object (turned as placed) at one position. */
   private record Outline(BlockGrid grid, int x, int y, int z, int layer, List<double[]> lines) {
   }

   private ProjectPreview() {
   }

   /** Show a project's box for a while (or hide it if it is showing). Returns true if now shown. */
   public static boolean toggle(int projectId) {
      if (previewId == projectId && System.currentTimeMillis() < previewUntilMs) {
         previewId = -1;
         return false;
      }

      previewId = projectId;
      previewUntilMs = System.currentTimeMillis() + 120_000L;
      return true;
   }

   public static void setBuilding(int projectId) {
      buildingId = projectId;
   }

   public static void clearBuilding(int projectId) {
      if (buildingId == projectId) {
         buildingId = -1;
      }
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         return;
      }

      ticks++;
      try {
         Projects projects = Projects.get();
         String dim = WorldHelper.getCurrentDimension().name();
         Projects.Placement pending = projects.pending();
         if (pending != null && dim.equals(pending.dim)) {
            draw(pending, PENDING, 0, true);
         }

         if (previewId >= 0 && System.currentTimeMillis() < previewUntilMs) {
            Projects.Project p = projects.project(previewId);
            if (p != null && dim.equals(p.dim)) {
               draw(p, PROJECT, Math.min(p.layer, Math.max(0, p.h - 1)), false);
            }
         }

         if (buildingId >= 0 && buildingId != previewId) {
            Projects.Project p = projects.project(buildingId);
            if (p != null && dim.equals(p.dim) && !p.isFarm()) {
               draw(p, BUILDING, Math.min(p.layer, Math.max(0, p.h - 1)), false);
            }
         }
      } catch (Throwable t) {
         if (!gizmosBroken) {
            gizmosBroken = true;
            Debug.logInternal("Preview gizmos failed, using particles: " + t);
         }
      }
   }

   private static void draw(Projects.Placement p, int color, int layer, boolean arrow) {
      AABB box = new AABB(p.x, p.y, p.z, p.x + p.w, p.y + p.h, p.z + p.l);
      List<double[]> lines = outlineOf(p, layer);
      if (!gizmosBroken) {
         try {
            Gizmos.cuboid(box, GizmoStyle.stroke(color, 2.0f));
            for (double[] s : lines) {
               Gizmos.line(new Vec3(s[0], s[1], s[2]), new Vec3(s[3], s[4], s[5]), OUTLINE, 2.0f);
            }

            if (arrow) {
               Vec3[] a = frontArrow(p);
               Gizmos.arrow(a[0], a[1], color, 2.5f);
            }

            return;
         } catch (Throwable t) {
            gizmosBroken = true;
            Debug.logInternal("Preview gizmos failed, using particles: " + t);
         }
      }

      if (ticks % 10 == 0) {
         particles(box, lines, color);
      }
   }

   /** Middle of the front side (where the design's north side ended up), pointing out of it. */
   private static Vec3[] frontArrow(Projects.Placement p) {
      String front = p.transform().direction("north");
      double cx = p.x + p.w / 2.0;
      double cz = p.z + p.l / 2.0;
      double y = p.y + 0.5;
      return switch (front) {
         case "south" -> new Vec3[]{new Vec3(cx, y, p.z + p.l), new Vec3(cx, y, p.z + p.l + 3)};
         case "east" -> new Vec3[]{new Vec3(p.x + p.w, y, cz), new Vec3(p.x + p.w + 3, y, cz)};
         case "west" -> new Vec3[]{new Vec3(p.x, y, cz), new Vec3(p.x - 3, y, cz)};
         default -> new Vec3[]{new Vec3(cx, y, p.z), new Vec3(cx, y, p.z - 3)};
      };
   }

   /** Edges between filled and empty cells of one layer, as line segments in world coordinates. */
   private static List<double[]> outlineOf(Projects.Placement p, int layer) {
      BlockGrid g = Projects.get().grid(p);
      for (Outline o : OUTLINES) {
         if (o.grid == g && o.x == p.x && o.y == p.y && o.z == p.z && o.layer == layer) {
            return o.lines;
         }
      }

      List<double[]> out = new ArrayList<>();
      if (g != null && layer < g.height()) {
         boolean[] solid = g.solidPalette();
         double y = p.y + layer + 0.02;
         int w = g.width();
         int l = g.length();
         for (int z = 0; z < l; z++) {
            for (int x = 0; x < w; x++) {
               if (!solid[g.id(x, layer, z)]) {
                  continue;
               }

               double wx = p.x + x;
               double wz = p.z + z;
               if (z == 0 || !solid[g.id(x, layer, z - 1)]) {
                  out.add(new double[]{wx, y, wz, wx + 1, y, wz});
               }

               if (z == l - 1 || !solid[g.id(x, layer, z + 1)]) {
                  out.add(new double[]{wx, y, wz + 1, wx + 1, y, wz + 1});
               }

               if (x == 0 || !solid[g.id(x - 1, layer, z)]) {
                  out.add(new double[]{wx, y, wz, wx, y, wz + 1});
               }

               if (x == w - 1 || !solid[g.id(x + 1, layer, z)]) {
                  out.add(new double[]{wx + 1, y, wz, wx + 1, y, wz + 1});
               }

               if (out.size() > 6000) {
                  break;
               }
            }
         }
      }

      OUTLINES.add(0, new Outline(g, p.x, p.y, p.z, layer, out));
      while (OUTLINES.size() > 4) {
         OUTLINES.remove(OUTLINES.size() - 1);
      }

      return out;
   }

   private static void particles(AABB box, List<double[]> lines, int color) {
      Minecraft mc = Minecraft.getInstance();
      DustParticleOptions dust = new DustParticleOptions(color & 0xFFFFFF, 1.0f);
      DustParticleOptions edge = new DustParticleOptions(OUTLINE & 0xFFFFFF, 0.8f);
      double[][] corners = {
         {box.minX, box.minY, box.minZ}, {box.maxX, box.minY, box.minZ}, {box.maxX, box.minY, box.maxZ}, {box.minX, box.minY, box.maxZ},
         {box.minX, box.maxY, box.minZ}, {box.maxX, box.maxY, box.minZ}, {box.maxX, box.maxY, box.maxZ}, {box.minX, box.maxY, box.maxZ}
      };
      int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
      int budget = 1500;
      for (int[] e : edges) {
         budget -= dotted(mc, dust, corners[e[0]], corners[e[1]], budget);
      }

      for (double[] s : lines) {
         if (budget <= 0) {
            break;
         }

         mc.level.addParticle(edge, (s[0] + s[3]) / 2, s[1] + 0.1, (s[2] + s[5]) / 2, 0, 0, 0);
         budget--;
      }
   }

   private static int dotted(Minecraft mc, DustParticleOptions dust, double[] a, double[] b, int budget) {
      double len = Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
      int n = Math.min(budget, Math.max(1, (int)Math.ceil(len)));
      for (int i = 0; i <= n; i++) {
         double t = (double)i / n;
         mc.level.addParticle(dust, a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, 0, 0, 0);
      }

      return n + 1;
   }

   /** Text for a block id (for messages). */
   static String nice(String state) {
      return McStates.niceName(BlockStateString.parse(state).block());
   }
}
