package adris.altoclef.catalog;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.autopilot.Autopilot;
import adris.altoclef.autopilot.bridge.ProjectAccess;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Placement;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.autopilot.core.state.Pos;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.Licenses;
import adris.altoclef.catalog.core.MaterialsCheck;
import adris.altoclef.catalog.core.Names;
import adris.altoclef.ui.CommandDispatch;
import baritone.api.selection.ISelection;
import baritone.api.utils.BetterBlockPos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

/**
 * "Get it": download the entry, compare its materials with the inventory and the depot, show where it would stand (a
 * Baritone selection box in front of the player), then, once the player says yes, add it as a project and start the
 * Build goal, which gathers the materials and builds it. One at a time; everything here runs on the game thread.
 */
public final class GetIt {
   public enum Stage {
      IDLE,
      PREPARING,
      /** Downloaded and read; the box shows where it would be built. Waiting for Build here / Cancel. */
      READY,
      FAILED
   }

   private static final GetIt INSTANCE = new GetIt();
   private static final int GAP = 2;
   private Stage stage = Stage.IDLE;
   private CatalogEntry entry;
   private Catalog.Fetched fetched;
   private MaterialsCheck.Summary check;
   private String message = "";
   private BlockPos origin;
   private ISelection selection;
   private ClientLevel level;
   private int token;

   private GetIt() {
   }

   public static GetIt get() {
      return INSTANCE;
   }

   public Stage stage() {
      return this.stage;
   }

   public CatalogEntry entry() {
      return this.entry;
   }

   public String message() {
      return this.message;
   }

   public MaterialsCheck.Summary check() {
      return this.check;
   }

   public BlockPos origin() {
      return this.origin;
   }

   /** Start (or restart) Get it for an entry. Messages also go to chat, so it works from a command too. */
   public void start(CatalogEntry e) {
      this.cancel(false);
      this.entry = e;
      if (!e.buildable()) {
         this.fail("This entry has no schematic file to build.");
         return;
      }

      if (!AltoClef.inGame()) {
         this.fail("Join a world first.");
         return;
      }

      this.stage = Stage.PREPARING;
      this.level = Minecraft.getInstance().level;
      this.message = "Downloading " + e.name + "...";
      int t = ++this.token;
      Catalog.get().fetch(e).whenComplete((f, err) -> Minecraft.getInstance().execute(() -> this.onFetched(t, f, err)));
   }

   private void onFetched(int t, Catalog.Fetched f, Throwable err) {
      if (t != this.token) {
         return;
      }

      if (err != null || f == null) {
         this.fail(err == null ? "Download failed." : Catalog.reason(err));
         return;
      }

      if (!AltoClef.inGame() || Minecraft.getInstance().level != this.level) {
         this.cancel(false);
         return;
      }

      this.fetched = f;
      this.entry = f.entry();
      this.check = Catalog.get().materials(this.entry);
      this.stage = Stage.READY;
      this.placeInFront();
      this.message = this.summary();
      say(this.entry.name + ": " + this.message);
      String warning = Catalog.get().versionWarning(this.entry);
      if (!warning.isEmpty()) {
         say(warning);
      }

      say("The white box shows where it goes. " + CommandDispatch.prefix() + "ap catalog build: build it there. "
         + CommandDispatch.prefix() + "ap catalog here: move it in front of you. " + CommandDispatch.prefix() + "ap catalog cancel: forget it.");
   }

   /** "Has 120 of 300 materials; missing: 40 glass, 2 hoppers (bring 1 lava bucket)". */
   public String summary() {
      if (this.check == null) {
         return "";
      }

      StringBuilder b = new StringBuilder();
      if (this.entry != null && this.entry.size != null) {
         b.append(this.entry.sizeText()).append(", ");
      }

      if (this.check.needTotal() == 0) {
         return b.append("no materials needed.").toString();
      }

      if (this.check.allReady()) {
         return b.append("you have all ").append(this.check.needTotal()).append(" materials (inventory + depot).").toString();
      }

      b.append("you have ").append(this.check.haveTotal()).append(" of ").append(this.check.needTotal()).append(" materials");
      List<String> missing = new ArrayList<>();
      for (MaterialsCheck.Row r : this.check.rows()) {
         if (r.missing() > 0 && missing.size() < 4) {
            missing.add(r.missing() + " " + ItemNames.pretty(r.item()));
         }
      }

      if (!missing.isEmpty()) {
         b.append("; missing ").append(String.join(", ", missing)).append(this.check.rows().stream().filter(r -> r.missing() > 0).count() > 4 ? ", ..." : "");
      }

      if (!this.check.mustBring().isEmpty()) {
         b.append(". You have to bring: ").append(String.join(", ", this.check.mustBring().stream().map(ItemNames::pretty).toList()));
      }

      return b.append(".").toString();
   }

   /** Materials again (after the player fetched or crafted things). */
   public void recheck() {
      if (this.stage == Stage.READY && this.entry != null && AltoClef.inGame()) {
         this.check = Catalog.get().materials(this.entry);
         this.message = this.summary();
      }
   }

   /** Put the box in front of the player, a few blocks away, facing the way they look. */
   public void placeInFront() {
      LocalPlayer p = Minecraft.getInstance().player;
      if (this.stage != Stage.READY || p == null || this.entry == null || this.entry.size == null) {
         return;
      }

      BlockPos feet = p.blockPosition();
      int[] o = Placement.originInFront(feet.getX(), feet.getY(), feet.getZ(), Placement.fromYaw(p.getYRot()), this.entry.size[0], this.entry.size[2], GAP);
      this.origin = new BlockPos(o[0], o[1], o[2]);
      this.showBox();
   }

   /** Nudge the box (the arrow buttons). */
   public void move(int dx, int dy, int dz) {
      if (this.stage == Stage.READY && this.origin != null) {
         this.origin = this.origin.offset(dx, dy, dz);
         this.showBox();
      }
   }

   private void showBox() {
      this.hideBox();
      if (this.origin == null || this.entry == null || this.entry.size == null) {
         return;
      }

      try {
         BlockPos max = this.origin.offset(this.entry.size[0] - 1, this.entry.size[1] - 1, this.entry.size[2] - 1);
         this.selection = AltoClef.getInstance().getClientBaritone().getSelectionManager()
            .addSelection(new BetterBlockPos(this.origin), new BetterBlockPos(max));
      } catch (RuntimeException e) {
         Debug.logInternal("Catalog: could not show the placement box: " + e);
      }
   }

   private void hideBox() {
      if (this.selection != null) {
         try {
            AltoClef.getInstance().getClientBaritone().getSelectionManager().removeSelection(this.selection);
         } catch (RuntimeException ignored) {
         }

         this.selection = null;
      }
   }

   /** Build it where the box is: add the project and start the Build goal. Returns a message for the player. */
   public String confirm() {
      if (this.stage != Stage.READY || this.fetched == null || this.origin == null || this.entry == null) {
         return "Nothing to build yet: pick something in the catalog and press Get it.";
      }

      if (!AltoClef.inGame()) {
         return "Join a world first.";
      }

      CatalogEntry e = this.entry;
      ProjectAccess projects = Autopilot.get().projects();
      ProjectRecord p = new ProjectRecord();
      p.id = uniqueId(projects, Names.slug(e.name));
      p.name = e.name;
      p.category = e.isFarm() ? "farm" : e.categoryGroup();
      p.file = this.fetched.file().getAbsolutePath();
      p.origin = new Pos(this.origin.getX(), this.origin.getY(), this.origin.getZ());
      p.placed = true;
      p.materials = new LinkedHashMap<>(e.materials);
      p.requirements = new ArrayList<>(e.requirements);
      p.size = e.size.clone();
      p.outputPerHour = new LinkedHashMap<>(e.outputPerHour);
      p.catalogEntryId = e.key();
      p.author = e.author;
      p.license = e.license;
      p.sourceUrl = e.sourceUrl;
      projects.put(p);
      String credit = (e.author == null || e.author.isBlank() ? "" : "by " + e.author + ", ") + Licenses.describe(e.license);
      Autopilot.get().history(HistoryEntry.Kind.INFO, "Got " + e.name + " from the catalog (" + credit + "), to build at " + p.origin + ".");
      this.hideBox();
      this.reset();
      this.message = "Building " + p.name + ".";
      CommandDispatch.run("autopilot start build " + p.id);
      return "Autopilot builds " + p.name + " at " + p.origin + " (project " + p.id + ").";
   }

   static String uniqueId(ProjectAccess projects, String base) {
      String b = base == null || base.isBlank() ? "build" : base;
      String id = b;
      for (int i = 2; projects.get(id).isPresent(); i++) {
         id = b + "-" + i;
      }

      return id;
   }

   public void cancel() {
      this.cancel(true);
   }

   private void cancel(boolean tell) {
      boolean wasActive = this.stage == Stage.PREPARING || this.stage == Stage.READY;
      this.hideBox();
      this.reset();
      if (tell && wasActive) {
         say("Cancelled.");
      }
   }

   private void reset() {
      this.token++;
      this.stage = Stage.IDLE;
      this.entry = null;
      this.fetched = null;
      this.check = null;
      this.origin = null;
      this.level = null;
      this.message = "";
   }

   private void fail(String why) {
      this.hideBox();
      CatalogEntry e = this.entry;
      this.reset();
      this.entry = e;
      this.stage = Stage.FAILED;
      this.message = why;
      say((e == null ? "" : e.name + ": ") + why);
   }

   /** Every game tick: forget the box when the player leaves the world or changes dimension. */
   void tick() {
      if ((this.stage == Stage.PREPARING || this.stage == Stage.READY) && (!AltoClef.inGame() || Minecraft.getInstance().level != this.level)) {
         this.cancel(false);
      }
   }

   private static void say(String text) {
      if (AltoClef.inGame()) {
         Debug.logMessage("Catalog: " + text);
      }
   }
}
