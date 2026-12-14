package adris.altoclef.autopilot.core.goals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** All goals the player can pick, in card order. */
public final class Goals {
   private static final Map<String, GoalDefinition> GOALS = new LinkedHashMap<>();

   static {
      register(new ProgressGoal());
      register(new BaseGoal());
      register(new FarmsGoal());
      register(new BuildGoal());
      register(new KeepBusyGoal());
   }

   private Goals() {
   }

   public static synchronized void register(GoalDefinition goal) {
      GOALS.put(goal.id(), goal);
   }

   public static synchronized Optional<GoalDefinition> byId(String id) {
      return Optional.ofNullable(id == null ? null : GOALS.get(id.strip().toLowerCase(java.util.Locale.ROOT)));
   }

   public static synchronized List<GoalDefinition> all() {
      return Collections.unmodifiableList(new ArrayList<>(GOALS.values()));
   }
}
