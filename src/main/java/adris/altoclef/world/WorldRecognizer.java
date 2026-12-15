package adris.altoclef.world;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.depot.Depot;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.ClientTickEvent;
import adris.altoclef.ui.notify.Level;
import adris.altoclef.ui.notify.Notifier;
import adris.altoclef.util.helpers.WorldHelper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/**
 * Finds a world's saved data when its key has none (a Realm joined for the first time since keys changed, a server whose
 * address was typed differently...). On joining:
 * <ol>
 *    <li>Realm: data saved under this join's address, under the Realm's name, or under the old Realm addresses merged by
 *    the first migration (when no other Realm has data) is linked at once.</li>
 *    <li>Otherwise every other saved world of the same kind (online or singleplayer) with a depot in this dimension is a
 *    candidate: as chunks load, its containers are compared with the blocks at their positions ({@link DepotMatch}).
 *    A match links that world's data here.</li>
 * </ol>
 * The player gets one toast: "Recognised your world: depot and N projects restored".
 */
public final class WorldRecognizer {
   private static final WorldRecognizer INSTANCE = new WorldRecognizer();
   /** Stop looking this long after joining. */
   private static final long GIVE_UP_MS = 30 * 60 * 1000L;
   private boolean subscribed;
   private int ticks;
   private String key;
   private String dim;
   private boolean settled;
   private long since;
   private final Map<String, List<DepotMatch.Expected>> candidates = new LinkedHashMap<>();
   private final Set<String> rejected = new HashSet<>();

   private WorldRecognizer() {
   }

   public static WorldRecognizer get() {
      return INSTANCE;
   }

   public void init() {
      if (!this.subscribed) {
         this.subscribed = true;
         EventBus.subscribe(ClientTickEvent.class, evt -> this.tick());
      }
   }

   /** What it is doing, for the World screen. */
   public synchronized String status() {
      if (this.key == null) {
         return "";
      }

      if (!this.settled && !this.candidates.isEmpty()) {
         return "Looking for a saved depot here (" + this.candidates.size() + " saved world" + (this.candidates.size() == 1 ? "" : "s") + " to compare)";
      }

      return "";
   }

   private synchronized void tick() {
      if (!AltoClef.inGame() || Minecraft.getInstance().level == null) {
         this.key = null;
         return;
      }

      if (this.ticks++ % 20 != 0) {
         return;
      }

      try {
         this.check();
      } catch (Exception e) {
         this.settled = true;
         Debug.logError("Could not check whether this world is a saved one", e);
      }
   }

   private void check() {
      WorldRegistry reg = WorldRegistry.get();
      String k = WorldKey.current();
      if (WorldKeys.UNKNOWN.equals(k)) {
         return;
      }

      long now = System.currentTimeMillis();
      if (!k.equals(this.key)) {
         this.key = k;
         this.dim = null;
         this.settled = false;
         this.since = now;
         this.candidates.clear();
         this.rejected.clear();
         String label = WorldKey.label();
         if (!WorldKeys.isSingleplayer(k) && label != null && !label.isBlank()) {
            reg.setLabel(k, label);
         }

         if (reg.hasData(k)) {
            this.settled = true;
            return;
         }

         List<WorldRegistry.LinkResult> found = this.onJoin(k);
         if (!found.isEmpty()) {
            this.settled = true;
            announce(found);
            return;
         }
      }

      if (this.settled) {
         return;
      }

      if (reg.hasData(k) || now - this.since > GIVE_UP_MS) {
         this.settled = true;
         this.candidates.clear();
         return;
      }

      String d = WorldHelper.getCurrentDimension().name();
      if (!d.equals(this.dim)) {
         this.dim = d;
         this.buildCandidates(k, d);
      }

      if (!this.candidates.isEmpty()) {
         this.compare(k);
      }
   }

   /** The quick checks on joining a Realm. */
   private List<WorldRegistry.LinkResult> onJoin(String k) {
      WorldRegistry reg = WorldRegistry.get();
      List<WorldRegistry.LinkResult> out = new ArrayList<>();
      if (!WorldKeys.isRealm(k)) {
         return out;
      }

      String address = WorldKey.realmAddress();
      if (address != null) {
         this.tryLink(WorldKeys.server(address), k, "this Realm's address was used as its key", out);
      }

      String name = WorldKey.realmName();
      if (name != null && k.startsWith("realm:")) {
         this.tryLink(WorldKeys.realmByName(name), k, "same Realm name", out);
      }

      String legacy = reg.legacyGroup();
      if (legacy != null && !reg.isAlias(legacy) && reg.hasData(legacy)) {
         boolean otherRealm = false;
         for (String other : reg.keysWithData()) {
            String r = reg.resolve(other);
            if (WorldKeys.isRealm(r) && !r.equals(k) && reg.hasData(r)) {
               otherRealm = true;
               break;
            }
         }

         if (!otherRealm) {
            this.tryLink(legacy, k, "the Realm saved under its old addresses", out);
         }
      }

      return out;
   }

   private void tryLink(String from, String to, String why, List<WorldRegistry.LinkResult> out) {
      WorldRegistry reg = WorldRegistry.get();
      String src = reg.resolve(from);
      if (src.equals(to) || !reg.hasData(src)) {
         return;
      }

      WorldRegistry.LinkResult r = reg.link(src, to, why);
      if (r != null) {
         out.add(r);
      }
   }

   private void buildCandidates(String k, String d) {
      this.candidates.clear();
      WorldRegistry reg = WorldRegistry.get();
      for (String other : Depot.get().worldStore().keys()) {
         if (other.equals(k) || this.rejected.contains(other) || reg.isAlias(other) || !WorldKeys.sameFamily(other, k)) {
            continue;
         }

         List<DepotMatch.Expected> boxes = Depot.get().savedBoxes(other, d);
         if (!boxes.isEmpty()) {
            this.candidates.put(other, boxes);
         }
      }
   }

   private void compare(String k) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return;
      }

      List<String> matched = new ArrayList<>();
      for (Map.Entry<String, List<DepotMatch.Expected>> e : new ArrayList<>(this.candidates.entrySet())) {
         DepotMatch.Result r = DepotMatch.evaluate(e.getValue(), x -> {
            BlockPos p = new BlockPos(x.x(), x.y(), x.z());
            if (!level.isLoaded(p)) {
               return null;
            }

            return Depot.id(level.getBlockState(p).getBlock().asItem());
         });
         switch (r.verdict()) {
            case MATCH -> matched.add(e.getKey());
            case NO_MATCH -> {
               this.candidates.remove(e.getKey());
               this.rejected.add(e.getKey());
            }
            default -> {
            }
         }
      }

      if (matched.isEmpty()) {
         return;
      }

      List<WorldRegistry.LinkResult> out = new ArrayList<>();
      for (String m : matched) {
         this.tryLink(m, k, "its depot is here", out);
         this.candidates.remove(m);
      }

      this.settled = true;
      this.candidates.clear();
      announce(out);
   }

   /** One toast for what was linked. */
   static void announce(List<WorldRegistry.LinkResult> results) {
      int depots = 0;
      int projects = 0;
      boolean other = false;
      for (WorldRegistry.LinkResult r : results) {
         depots += r.count("depot");
         projects += r.count("projects");
         other |= r.any();
      }

      String detail = WorldKeys.restoredText(depots, projects, other);
      if (detail != null) {
         Notifier.toast(Level.SUCCESS, "Recognised your world", detail);
      }
   }
}
