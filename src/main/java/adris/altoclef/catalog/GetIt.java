package adris.altoclef.catalog;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.autopilot.Autopilot;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.Licenses;
import adris.altoclef.catalog.core.MaterialsCheck;
import adris.altoclef.design.BlockGrid;
import adris.altoclef.design.Footprint;
import adris.altoclef.design.SchematicFormats;
import adris.altoclef.design.Transform;
import adris.altoclef.project.ProjectAim;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SchematicFiles;
import adris.altoclef.ui.CommandDispatch;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * "Get it": download the entry, read it with AltoClef's schematic reader, compare its materials with the inventory and
 * the depot, and make it the placement being made in AltoClef's project list: the same yellow outline as
 * {@code @schem place}, where the player looks, front toward them. Move it, turn it, then Build here turns it into a
 * project ({@code @projects}) and starts the Build goal, which gathers what is missing and builds it with AltoClef's
 * project builder. One at a time; everything here runs on the game thread.
 */
public final class GetIt {
   public enum Stage {
      IDLE,
      PREPARING,
      /** Downloaded and read; the outline shows where it would be built. Waiting for Build here / Cancel. */
      READY,
      FAILED
   }

   /** Catalog files live under schematics/altoclef-catalog/, so the placement's file name starts with this. */
   private static final String CATALOG_FOLDER = "altoclef-catalog/";
   private static final GetIt INSTANCE = new GetIt();
   private Stage stage = Stage.IDLE;
   private CatalogEntry entry;
   private MaterialsCheck.Summary check;
   private String message = "";
   /** The placement this made (the project list's pending one while it is still ours). */
   private Projects.Placement placement;
   private ClientLevel level;
   private int token;
   private int ticks;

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

   /** "x y z to x y z" of the outline, or "". */
   public String where() {
      Projects.Placement p = this.ours();
      return p == null ? "" : p.x + " " + p.y + " " + p.z + " to " + (p.x + p.w - 1) + " " + (p.y + p.h - 1) + " " + (p.z + p.l - 1);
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

   private boolean stillHere(int t) {
      return t == this.token && AltoClef.inGame() && Minecraft.getInstance().level == this.level;
   }

   private void onFetched(int t, Catalog.Fetched f, Throwable err) {
      if (t != this.token) {
         return;
      }

      if (err != null || f == null) {
         this.fail(err == null ? "Download failed." : Catalog.reason(err));
         return;
      }

      if (!this.stillHere(t)) {
         this.reset();
         return;
      }

      this.entry = f.entry();
      this.message = "Reading " + f.entry().name + "...";
      File file = f.file();
      SchematicFiles.load(file).thenApply(BlockGrid::trimmed)
         .whenComplete((grid, e) -> Minecraft.getInstance().execute(() -> this.onRead(t, file, grid, e)));
   }

   private void onRead(int t, File file, BlockGrid grid, Throwable err) {
      if (t != this.token) {
         return;
      }

      if (err != null || grid == null) {
         this.fail("Could not read the file: " + (err == null ? "unknown error" : Catalog.reason(err)));
         return;
      }

      if (grid.solidCount() == 0) {
         this.fail("The file has no blocks in it.");
         return;
      }

      ProjectAim aim = ProjectAim.now();
      if (!this.stillHere(t) || aim == null) {
         this.reset();
         return;
      }

      boolean replaced = Projects.get().pending() != null;
      Projects.Placement p = new Projects.Placement();
      p.name = this.entry.name;
      p.kind = "file";
      p.source = sourceName(file);
      // Like @schem place: in front of where the player looks, front (its north side) toward them.
      p.setTransform(new Transform(Footprint.turnsToFace(aim.facing()), false, false));
      p.dim = Projects.currentDim();
      p.ax = aim.anchor().getX();
      p.ay = aim.anchor().getY();
      p.az = aim.anchor().getZ();
      p.facing = aim.facing();
      try {
         Projects.get().setPending(p, grid);
      } catch (Exception e) {
         this.fail("Could not save the placement (" + e.getMessage() + "). Is the disk full?");
         return;
      }

      this.placement = p;
      this.stage = Stage.READY;
      this.check = Catalog.get().materials(this.entry);
      this.message = this.summary();
      say(this.entry.name + ": " + this.message);
      if (replaced) {
         say("It replaces the design you were placing with " + CommandDispatch.prefix() + "schem.");
      }

      String warning = Catalog.get().versionWarning(this.entry);
      if (!warning.isEmpty()) {
         say(warning);
      }

      String px = CommandDispatch.prefix();
      say("The yellow outline shows where it goes (" + this.where() + "). " + px + "ap catalog build: build it there. " + px
         + "ap catalog here: move it to where you look. " + px + "schem nudge and " + px + "schem rotate work too. " + px
         + "ap catalog cancel: forget it.");
   }

   /** The file's name as the project list keeps it: relative to the schematics folder (like @schem), else the full path. */
   public static String sourceName(File file) {
      try {
         Path dir = SchematicFiles.dir().toAbsolutePath().normalize();
         Path f = file.toPath().toAbsolutePath().normalize();
         if (f.startsWith(dir)) {
            return dir.relativize(f).toString().replace(File.separatorChar, '/');
         }
      } catch (RuntimeException ignored) {
      }

      return file.getAbsolutePath();
   }

   /** "9x21x9, you have 120 of 300 materials; missing 40 glass, 2 hoppers. You have to bring: lava bucket." */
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

   /** The project list's pending placement, if it is still the one this made. */
   private Projects.Placement ours() {
      if (this.stage != Stage.READY || this.placement == null || !AltoClef.inGame()) {
         return null;
      }

      return Projects.get().pending() == this.placement ? this.placement : null;
   }

   /** Move the outline to where the player looks now (keeping any turn they gave it). */
   public void placeInFront() {
      Projects.Placement p = this.ours();
      ProjectAim aim = ProjectAim.now();
      if (p == null || aim == null) {
         return;
      }

      Transform t = p.transform();
      int extra = Math.floorMod(t.rotation() - Footprint.turnsToFace(p.facing), 4);
      p.setTransform(new Transform(Footprint.turnsToFace(aim.facing()) + extra, t.mirrorX(), t.mirrorZ()));
      p.ax = aim.anchor().getX();
      p.ay = aim.anchor().getY();
      p.az = aim.anchor().getZ();
      p.facing = aim.facing();
      p.dim = Projects.currentDim();
      Projects.get().pendingChanged();
   }

   /**
    * Move the outline one block: "left", "right", "away", "closer" (as the player looks now), "up" or "down". Returns
    * false if nothing moved.
    */
   public boolean move(String word) {
      Projects.Placement p = this.ours();
      if (p == null || word == null) {
         return false;
      }

      switch (word) {
         case "up" -> p.ay++;
         case "down" -> p.ay--;
         default -> {
            String dir = Footprint.direction(word, ProjectAim.lookFacing());
            if (dir == null) {
               return false;
            }

            int[] step = Footprint.step(dir);
            p.ax += step[0];
            p.az += step[1];
         }
      }

      Projects.get().pendingChanged();
      return true;
   }

   /** Turn the outline a quarter turn clockwise (seen from above). */
   public void turn() {
      Projects.Placement p = this.ours();
      if (p != null) {
         p.setTransform(p.transform().turnedClockwise());
         Projects.get().pendingChanged();
      }
   }

   /** Build it where the outline is: make it a project and start the Build goal. Returns a message for the player. */
   public String confirm() {
      if (this.stage != Stage.READY || this.entry == null) {
         return "Nothing to build yet: pick something in the catalog and press Get it.";
      }

      if (!AltoClef.inGame()) {
         return "Join a world first.";
      }

      if (this.ours() == null) {
         this.reset();
         return "Something else is being placed now (" + CommandDispatch.prefix() + "schem). Press Get it again.";
      }

      CatalogEntry e = this.entry;
      Projects.Project project;
      try {
         project = Projects.get().confirm();
      } catch (Exception ex) {
         return "Could not save the project (" + ex.getMessage() + "). Press Build here again.";
      }

      if (project == null) {
         this.reset();
         return "The design being placed is gone. Press Get it again.";
      }

      ProjectRecord info = new ProjectRecord();
      info.category = e.isFarm() ? "farm" : e.categoryGroup();
      info.requirements = new ArrayList<>(e.requirements);
      info.outputPerHour = new LinkedHashMap<>(e.outputPerHour);
      info.catalogEntryId = e.key();
      info.author = e.author;
      info.license = e.license;
      info.sourceUrl = e.sourceUrl;
      info.file = project.source;
      Autopilot.get().projects().remember(project, info);
      String credit = (e.author == null || e.author.isBlank() ? "" : "by " + e.author + ", ") + Licenses.describe(e.license);
      String at = project.x + " " + project.y + " " + project.z;
      Autopilot.get().history(HistoryEntry.Kind.INFO, "Got " + e.name + " from the catalog (" + credit + "): project #" + project.id + " at " + at + ".");
      this.reset();
      this.message = "Building " + project.name + ".";
      CommandDispatch.run("autopilot start build " + project.id);
      return "Autopilot builds " + project.name + " at " + at + " (project #" + project.id + ").";
   }

   public void cancel() {
      this.cancel(true);
   }

   private void cancel(boolean tell) {
      boolean wasActive = this.stage == Stage.PREPARING || this.stage == Stage.READY;
      if (this.ours() != null && Minecraft.getInstance().level == this.level) {
         Projects.get().clearPending();
      }

      this.reset();
      if (tell && wasActive) {
         say("Cancelled.");
      }
   }

   private void reset() {
      this.token++;
      this.stage = Stage.IDLE;
      this.entry = null;
      this.check = null;
      this.placement = null;
      this.level = null;
      this.message = "";
   }

   private void fail(String why) {
      CatalogEntry e = this.entry;
      this.reset();
      this.entry = e;
      this.stage = Stage.FAILED;
      this.message = why;
      say((e == null ? "" : e.name + ": ") + why);
   }

   /**
    * Every game tick. Leaving the world or the dimension forgets Get it here (the outline stays in that world's project
    * list); when the player comes back, a catalog design still being placed is picked up again, so a disconnect loses
    * nothing. A placement replaced or confirmed with {@code @schem} ends Get it quietly.
    */
   void tick() {
      if (this.stage == Stage.PREPARING || this.stage == Stage.READY) {
         if (!AltoClef.inGame() || Minecraft.getInstance().level != this.level) {
            this.reset();
         } else if (this.stage == Stage.READY && Projects.get().pending() != this.placement) {
            this.reset();
         }

         return;
      }

      if (++this.ticks % 40 == 0 && AltoClef.inGame()) {
         try {
            this.adopt();
         } catch (RuntimeException e) {
            Debug.logInternal("Catalog: " + e);
         }
      }
   }

   /** A catalog design being placed in this world (from before a disconnect): show it as Get it again. */
   private void adopt() {
      Projects.Placement p = Projects.get().pending();
      if (p == null || p.source == null || !p.source.startsWith(CATALOG_FOLDER) || !Projects.currentDim().equals(p.dim)) {
         return;
      }

      File file = SchematicFiles.dir().resolve(p.source).toFile();
      if (!SchematicFormats.isSchematicFile(file.getName())) {
         return;
      }

      CatalogEntry e = Catalog.get().entryForFile(file);
      if (e == null) {
         return;
      }

      this.stage = Stage.READY;
      this.entry = e;
      this.placement = p;
      this.level = Minecraft.getInstance().level;
      this.check = Catalog.get().materials(e);
      this.message = this.summary();
   }

   private static void say(String text) {
      if (AltoClef.inGame()) {
         Debug.logMessage("Catalog: " + text);
      }
   }
}
