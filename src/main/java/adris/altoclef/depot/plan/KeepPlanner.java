package adris.altoclef.depot.plan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What {@code @depot deposit all} leaves in the inventory: the keep-list setting ({@code depotKeep}). Pure logic, unit
 * tested. Works on whole stacks ("keep at least N"), because a container quick-move always moves a whole stack.
 *
 * <p>Rules (one per string, count optional):</p>
 * <ul>
 *   <li>{@code tools} - the best pickaxe, axe, shovel, hoe and shears</li>
 *   <li>{@code sword} - the best sword</li>
 *   <li>{@code food 16} - at least 16 good food, best first (not rotten flesh, spider eyes, ...)</li>
 *   <li>{@code scaffold 64} - at least 64 scaffold (throwaway) blocks, of the kind you have most of</li>
 *   <li>{@code torch 64}, {@code water_bucket 1}, ... - at least that many of an item (no count = all of it)</li>
 * </ul>
 * Worn armor and the offhand are never deposited.
 */
public final class KeepPlanner {
   private KeepPlanner() {
   }

   public enum ToolKind {
      PICKAXE,
      AXE,
      SHOVEL,
      HOE,
      SHEARS,
      SWORD
   }

   /**
    * One inventory stack. {@code tier}: higher is better (e.g. wood 1 ... netherite 6). {@code nutrition}: 0 if not
    * food. {@code junkFood}: edible but not worth keeping.
    */
   public record Stack(int slot, String id, int count, ToolKind tool, int tier, int durabilityLeft, int nutrition, boolean junkFood,
      boolean scaffold) {
      public static Stack item(int slot, String id, int count) {
         return new Stack(slot, id, count, null, 0, 0, 0, false, false);
      }
   }

   public record Rule(String kind, int count) {
   }

   public static final List<String> DEFAULT = List.of("tools", "sword", "food 16", "torch 64", "scaffold 64");

   public static List<Rule> parse(List<String> lines) {
      List<Rule> rules = new ArrayList<>();
      if (lines == null) {
         return rules;
      }

      for (String line : lines) {
         if (line == null || line.isBlank()) {
            continue;
         }

         String[] parts = line.strip().toLowerCase(Locale.ROOT).split("\\s+");
         String kind = parts[0].contains(":") ? parts[0].substring(parts[0].indexOf(':') + 1) : parts[0];
         int count = Integer.MAX_VALUE;
         if (parts.length > 1) {
            try {
               count = Math.max(0, Integer.parseInt(parts[1]));
            } catch (NumberFormatException e) {
               count = Integer.MAX_VALUE;
            }
         }

         rules.add(new Rule(kind, count));
      }

      return rules;
   }

   /** Slots to keep (everything else in the main inventory is deposited). */
   public static Set<Integer> keepSlots(List<Stack> stacks, List<Rule> rules) {
      Set<Integer> keep = new HashSet<>();
      for (Rule rule : rules) {
         switch (rule.kind) {
            case "tools", "tool" -> {
               for (ToolKind k : new ToolKind[]{ToolKind.PICKAXE, ToolKind.AXE, ToolKind.SHOVEL, ToolKind.HOE, ToolKind.SHEARS}) {
                  bestTool(stacks, k, keep);
               }
            }
            case "sword", "weapon" -> bestTool(stacks, ToolKind.SWORD, keep);
            case "food" -> keepUpTo(stacks.stream().filter(s -> s.nutrition > 0 && !s.junkFood)
               .sorted(Comparator.comparingInt((Stack s) -> -s.nutrition).thenComparingInt(s -> -s.count).thenComparingInt(s -> s.slot))
               .toList(), rule.count, keep);
            case "scaffold" -> {
               // Prefer one kind (the one you have most of), so Baritone has a steady supply.
               Map<String, Integer> totals = new LinkedHashMap<>();
               for (Stack s : stacks) {
                  if (s.scaffold) {
                     totals.merge(s.id, s.count, Integer::sum);
                  }
               }

               List<Stack> ordered = stacks.stream().filter(Stack::scaffold)
                  .sorted(Comparator.comparingInt((Stack s) -> -totals.get(s.id)).thenComparing(Stack::id).thenComparingInt(s -> -s.count)
                     .thenComparingInt(s -> s.slot))
                  .toList();
               keepUpTo(ordered, rule.count, keep);
            }
            default -> keepUpTo(stacks.stream().filter(s -> s.id.equals(rule.kind))
               .sorted(Comparator.comparingInt((Stack s) -> -s.count).thenComparingInt(s -> s.slot)).toList(), rule.count, keep);
         }
      }

      return keep;
   }

   private static void bestTool(List<Stack> stacks, ToolKind kind, Set<Integer> keep) {
      stacks.stream().filter(s -> s.tool == kind)
         .max(Comparator.comparingInt((Stack s) -> s.tier).thenComparingInt(s -> s.durabilityLeft).thenComparingInt(s -> -s.slot))
         .ifPresent(s -> keep.add(s.slot));
   }

   private static void keepUpTo(List<Stack> ordered, int count, Set<Integer> keep) {
      int kept = 0;
      for (Stack s : ordered) {
         if (kept >= count) {
            break;
         }

         keep.add(s.slot);
         kept += s.count;
      }
   }
}
