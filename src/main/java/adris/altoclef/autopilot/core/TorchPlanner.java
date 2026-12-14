package adris.altoclef.autopilot.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Picks where to put torches so that every dark spot near home gets light: greedy, nearest spot first, each torch
 * covering spots within {@code cover} blocks (walking distance in x, y and z, like light spreads).
 */
public final class TorchPlanner {
   /** A torch gives light 14; light 1 is enough to stop spawning, so 13 would do. Keep a margin for odd shapes. */
   public static final int DEFAULT_COVER = 11;

   private TorchPlanner() {
   }

   public static List<int[]> plan(List<int[]> darkSpots, int cx, int cy, int cz, int cover) {
      List<int[]> left = new ArrayList<>(darkSpots);
      left.sort(Comparator.comparingInt((int[] p) -> manhattan(p, cx, cy, cz)).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
      List<int[]> torches = new ArrayList<>();
      while (!left.isEmpty()) {
         int[] torch = left.get(0);
         torches.add(torch);
         left.removeIf(p -> manhattan(p, torch[0], torch[1], torch[2]) <= cover);
      }

      return torches;
   }

   private static int manhattan(int[] p, int x, int y, int z) {
      return Math.abs(p[0] - x) + Math.abs(p[1] - y) + Math.abs(p[2] - z);
   }
}
