package adris.altoclef.ui.screen;

import adris.altoclef.AltoClef;
import adris.altoclef.commands.ProjectCommand;
import adris.altoclef.design.Bom;
import adris.altoclef.design.SchematicFormats;
import adris.altoclef.farm.AfkSchedule;
import adris.altoclef.farm.FarmSite;
import adris.altoclef.project.McStates;
import adris.altoclef.project.ProjectMaterials;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SchematicFiles;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.ui.CommandDispatch;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * H screen, Projects tab: build projects with progress bars, the schematic files to place, the controls for a design
 * being placed, and a materials checklist (need, on you, in storage, missing). Every button runs a {@code @schem} or
 * {@code @project} command, so it works the same as typing it.
 */
public class ProjectsScreen extends Screen {
   private static final int MARGIN = 6;
   private static final int ROW_H = 20;
   private static final int CHECK_ROW_H = 18;
   // Remembered between openings.
   private static boolean showFiles;
   private static int selectedId = -1;
   private static String selectedFile;
   private int leftW;
   private int rightX;
   private int rightW;
   private int headerY;
   private int listY;
   private int listRows;
   private int scroll;
   private int infoY;
   private int checkY;
   private int checkRows;
   private int checkScroll;
   private int seenProjects = -1;
   private int seenFiles = -1;
   private boolean hadPending;
   private List<Projects.Project> projects = new ArrayList<>();
   private List<File> files = new ArrayList<>();
   private final List<Button> projectButtons = new ArrayList<>();
   /** Collect, AFK and auto-collect: shown while the creeper farm is selected. */
   private final List<Button> farmButtons = new ArrayList<>();
   private Button buildButton;
   private Button gatherButton;
   private Button pauseButton;
   private Button removeButton;
   private Button placeButton;
   private Button dupesButton;
   private long removeArmedUntil;
   private long dupesArmedUntil;
   private int dupeCount;
   private int ticks;
   // Materials checklist, worked out on the loader thread.
   private volatile String needsKey = "";
   private volatile Needs needs;
   private List<ProjectMaterials.Line> lines = new ArrayList<>();

   private record Needs(String key, String title, Map<String, Integer> items, Map<String, Integer> unobtainable, String error) {
   }

   public ProjectsScreen() {
      super(Component.literal("AltoClef - Projects"));
   }

   private static String p() {
      return CommandDispatch.prefix();
   }

   private Button button(String label, int x, int y, int w, String tooltip, Runnable action) {
      return this.addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).tooltip(Tooltip.create(Component.literal(tooltip))).build());
   }

   @Override
   protected void init() {
      this.projectButtons.clear();
      this.farmButtons.clear();
      this.gatherButton = null;
      this.buildButton = null;
      this.pauseButton = null;
      this.removeButton = null;
      this.placeButton = null;
      this.dupesButton = null;
      this.leftW = Math.max(170, Math.min((int)(this.width * 0.46), this.width - 210));
      this.rightX = MARGIN * 2 + this.leftW;
      this.rightW = this.width - this.rightX - MARGIN;
      int y = ScreenTabs.addRow(this::addRenderableWidget, ScreenTabs.Tab.PROJECTS, MARGIN, MARGIN, this.leftW);
      int half = (this.leftW - 2) / 2;
      this.addRenderableWidget(Button.builder(Component.literal(showFiles ? "Projects" : "[Projects]"), b -> {
         showFiles = false;
         this.scroll = 0;
         this.rebuildWidgets();
      }).bounds(MARGIN, y, half, 18).tooltip(Tooltip.create(Component.literal("Your build projects in this world"))).build()).active = showFiles;
      this.addRenderableWidget(Button.builder(Component.literal(showFiles ? "[Schematic files]" : "Schematic files"), b -> {
         showFiles = true;
         this.scroll = 0;
         this.rebuildWidgets();
      }).bounds(MARGIN + half + 2, y, this.leftW - half - 2, 18).tooltip(Tooltip.create(Component.literal("Files in .minecraft/schematics to place"))).build()).active = !showFiles;
      y += 22;
      this.headerY = y;
      y += 12;
      this.listY = y;
      this.listRows = Math.max(3, (this.height - this.listY - (showFiles ? 56 : 80)) / ROW_H);
      int by = this.listY + this.listRows * ROW_H + 6;
      int bw = (this.leftW - 4) / 3;
      if (!showFiles) {
         this.gatherButton = this.button("Gather", MARGIN, by, bw, "Collect what the project still needs, minus what you carry and what the depot holds; "
            + "each batch is stored in the depot (@project <id> gather)", () -> this.runOnSelected("gather"));
         this.buildButton = this.button("Build", MARGIN + bw + 2, by, bw, "Build it layer by layer from the bottom, refilling from the depot; resumes where it "
            + "stopped (@project <id> build)", () -> this.runOnSelected("build"));
         this.pauseButton = this.button("Pause", MARGIN + 2 * (bw + 2), by, this.leftW - 2 * (bw + 2), "Stop building or gathering this project for now "
            + "(Build carries on later)", () -> this.runOnSelected("pause"));
         by += 24;
         Button preview = this.button("Preview", MARGIN, by, bw, "Show or hide its outline in the world for 2 minutes", () -> this.runOnSelected("preview"));
         this.removeButton = this.button("Remove", MARGIN + bw + 2, by, bw, "Forget this project (blocks already built stay). Click twice.", this::remove);
         Button mats = this.button("Materials", MARGIN + 2 * (bw + 2), by, this.leftW - 2 * (bw + 2), "List what it still needs (toast and Activity tab)", () -> this.runOnSelected(
            "materials"));
         this.projectButtons.addAll(List.of(this.gatherButton, this.buildButton, this.pauseButton, preview, this.removeButton, mats));
         by += 24;
         this.dupesButton = this.button("Remove copies", MARGIN, by, this.leftW, "Remove projects that are copies of another (same design, same place, "
            + "same turn), keeping the one built furthest (@project remove all-duplicates). Click twice.", this::removeDupes);
      } else {
         this.placeButton = this.button("Place where I look", MARGIN, by, this.leftW - bw - 2, "Put the selected file where you looked when you opened this "
            + "screen, front toward you; then adjust and confirm on the right (@schem place <name>)", this::place);
         this.button("Refresh", MARGIN + this.leftW - bw, by, bw, "Read the schematics folder again", () -> {
            this.seenFiles = -1;
            SchematicFiles.scan();
         });
         by += 24;
         // quiet-ui: the list goes to a toast and the Activity tab, not chat.
         this.button("List materials", MARGIN, by, this.leftW, "List the selected file's materials in the Activity tab (@schem materials <name>)", () -> {
            if (selectedFile != null) {
               CommandDispatch.run("schem materials " + selectedFile);
            }
         });
         SchematicFiles.scan();
      }

      this.initRightPanel();
      this.refresh();
   }

   private void initRightPanel() {
      int x = this.rightX;
      int w = this.rightW;
      int y = MARGIN + 12;
      Projects.Placement pending = Projects.get().pending();
      this.hadPending = pending != null;
      if (pending != null) {
         y += 22;
         int b3 = (w - 4) / 3;
         this.button("Rotate", x, y, b3, "Turn it 90 degrees clockwise in place (@schem rotate)", () -> CommandDispatch.run("schem rotate"));
         this.button("Mirror X", x + b3 + 2, y, b3, "Mirror it east-west (@schem mirror x)", () -> CommandDispatch.run("schem mirror x"));
         this.button("Mirror Z", x + 2 * (b3 + 2), y, w - 2 * (b3 + 2), "Mirror it north-south (@schem mirror z)", () -> CommandDispatch.run("schem mirror z"));
         y += 22;
         int b4 = (w - 6) / 4;
         this.button("Forward", x, y, b4, "Move it 1 block away from you (@schem nudge forward)", () -> CommandDispatch.run("schem nudge forward"));
         this.button("Back", x + b4 + 2, y, b4, "Move it 1 block toward you (@schem nudge back)", () -> CommandDispatch.run("schem nudge back"));
         this.button("Left", x + 2 * (b4 + 2), y, b4, "Move it 1 block to your left (@schem nudge left)", () -> CommandDispatch.run("schem nudge left"));
         this.button("Right", x + 3 * (b4 + 2), y, w - 3 * (b4 + 2), "Move it 1 block to your right (@schem nudge right)", () -> CommandDispatch.run("schem nudge right"));
         y += 22;
         this.button("Up", x, y, b3, "Move it 1 block up (@schem nudge up)", () -> CommandDispatch.run("schem nudge up"));
         this.button("Down", x + b3 + 2, y, b3, "Move it 1 block down (@schem nudge down)", () -> CommandDispatch.run("schem nudge down"));
         this.button("Move here", x + 2 * (b3 + 2), y, w - 2 * (b3 + 2), "Move it to where you looked when you opened this screen (@schem here)",
            () -> CommandDispatch.run("schem here"));
         y += 22;
         int b2 = (w - 2) / 2;
         this.addRenderableWidget(Button.builder(Component.literal("Confirm").withStyle(ChatFormatting.GREEN), b -> CommandDispatch.run("schem confirm"))
            .bounds(x, y, b2, 20).tooltip(Tooltip.create(Component.literal("Make it a project (@schem confirm); then Gather and Build it"))).build());
         this.addRenderableWidget(Button.builder(Component.literal("Cancel").withStyle(ChatFormatting.RED), b -> CommandDispatch.run("schem cancel"))
            .bounds(x + b2 + 2, y, w - b2 - 2, 20).tooltip(Tooltip.create(Component.literal("Drop this placement (@schem cancel)"))).build());
         y += 24;
      } else if (!showFiles) {
         y += 34;
         int b2 = (w - 2) / 2;
         Button flight = this.button("Flight", x, y, b2, "Fly up to high layers with Meteor's flight module (off: pillar up)", () -> this.toggleOption("flight"));
         Button terrain = this.button("Terrain", x + b2 + 2, y, w - b2 - 2, "Where the design has air: clear what is there, or keep it", () -> this.toggleOption("terrain"));
         this.projectButtons.add(flight);
         this.projectButtons.add(terrain);
         y += 24;
         if (FarmSite.site().isPresent()) {
            // Farm-only row (shown while the farm is selected).
            int b3 = (w - 4) / 3;
            this.farmButtons.add(this.button("Collect", x, y, b3, "Empty the farm chests into the depot: up the access ladder and back (@farm collect)",
               () -> CommandDispatch.run("farm collect")));
            this.farmButtons.add(this.button("AFK", x + b3 + 2, y, b3, "Stand on the AFK platform so the farm runs; @stop ends it (@farm afk)",
               () -> CommandDispatch.run("farm afk")));
            this.farmButtons.add(this.button("Auto: off", x + 2 * (b3 + 2), y, w - 2 * (b3 + 2), "While AFK, empty the chests into the depot every so often: "
               + "off, 15, 30, 60, 120 minutes (@farm options collect)", this::cycleAutoCollect));
            y += 24;
         }
      }

      this.infoY = MARGIN + 12;
      this.checkY = y + 12;
      this.checkRows = Math.max(1, (this.height - MARGIN - this.checkY - 12) / CHECK_ROW_H);
   }

   private Projects.Project selected() {
      for (Projects.Project project : this.projects) {
         if (project.id == selectedId) {
            return project;
         }
      }

      return null;
   }

   private void runOnSelected(String action) {
      Projects.Project project = this.selected();
      if (project != null) {
         CommandDispatch.run("project " + project.id + " " + action);
      }
   }

   private void toggleOption(String option) {
      Projects.Project project = this.selected();
      if (project != null && project.isFarm()) {
         // The farm's two options here: flying up, and the ladder from the sea.
         FarmSite.Site site = FarmSite.get();
         if (option.equals("flight")) {
            CommandDispatch.run("farm options flight " + (site.flightAssist ? "off" : "on"));
         } else {
            CommandDispatch.run("farm options access " + (site.wantsAccess() ? "none" : "ladder"));
         }
      } else if (project != null) {
         String value = option.equals("flight") ? (project.flight ? "off" : "on") : (project.keepTerrain ? "clear" : "keep");
         CommandDispatch.run("project " + project.id + " options " + option + " " + value);
      }
   }

   /** Auto-collect while AFK: off, 15, 30, 60, 120 minutes, round and round. */
   private void cycleAutoCollect() {
      int next = AfkSchedule.nextStep(FarmSite.get().collectMinutes);

      CommandDispatch.run("farm options collect " + (next == 0 ? "off" : String.valueOf(next)));
   }

   private void remove() {
      Projects.Project project = this.selected();
      if (project == null) {
         return;
      }

      long now = System.currentTimeMillis();
      if (now < this.removeArmedUntil) {
         this.removeArmedUntil = 0;
         CommandDispatch.run("project " + project.id + " remove");
         selectedId = -1;
      } else {
         this.removeArmedUntil = now + 3000;
      }
   }

   private void removeDupes() {
      long now = System.currentTimeMillis();
      if (now < this.dupesArmedUntil) {
         this.dupesArmedUntil = 0;
         CommandDispatch.run("project remove all-duplicates");
         selectedId = -1;
      } else {
         this.dupesArmedUntil = now + 3000;
      }
   }

   private void place() {
      if (selectedFile != null) {
         CommandDispatch.run("schem place " + selectedFile);
      }
   }

   private void refresh() {
      this.projects = Projects.get().list();
      this.seenProjects = Projects.get().version();
      this.dupeCount = Projects.get().duplicates().size();
      this.files = SchematicFiles.list();
      this.seenFiles = SchematicFiles.version();
      if (selectedId < 0 && !this.projects.isEmpty()) {
         Projects.Project current = Projects.get().current();
         selectedId = current != null ? current.id : this.projects.getFirst().id;
      }

      this.scroll = Math.min(this.scroll, this.maxScroll());
      this.requestNeeds();
      this.updateButtons();
   }

   private int rowCount() {
      return showFiles ? this.files.size() : this.projects.size();
   }

   private int maxScroll() {
      return Math.max(0, this.rowCount() - this.listRows);
   }

   private boolean selectedFileListed() {
      if (selectedFile == null) {
         return false;
      }

      for (File f : this.files) {
         if (SchematicFiles.name(f).equals(selectedFile)) {
            return true;
         }
      }

      return false;
   }

   private void updateButtons() {
      Projects.Project project = showFiles ? null : this.selected();
      boolean has = project != null;
      for (Button b : this.projectButtons) {
         b.active = has;
      }

      if (has && this.pauseButton != null && this.buildButton != null) {
         AltoClef mod = AltoClef.getInstance();
         boolean running = mod != null && mod.getPlayer() != null && ProjectCommand.isRunning(mod, project);
         this.pauseButton.active = running || project.status.equals("building") || project.status.equals("gathering");
         this.buildButton.setMessage(Component.literal(project.status.equals("done") ? "Check again" : project.layer > 0 ? "Build (resume)" : "Build"));
         FarmSite.Site site = FarmSite.get();
         for (Button b : this.projectButtons) {
            String label = b.getMessage().getString();
            if (label.startsWith("Flight")) {
               b.setMessage(Component.literal("Flight: " + ((project.isFarm() ? site.flightAssist : project.flight) ? "on" : "off")));
            } else if (label.startsWith("Terrain") || label.startsWith("Access")) {
               b.setMessage(Component.literal(project.isFarm() ? "Access: " + site.access : "Terrain: " + (project.keepTerrain ? "keep" : "clear")));
               b.setTooltip(Tooltip.create(Component.literal(project.isFarm() ? "Ladder from the sea up to the collection room, built by Build (@farm options access)"
                  : "Where the design has air: clear what is there, or keep it")));
            }
         }
      }

      for (Button b : this.farmButtons) {
         b.setVisible(has && project.isFarm());
         if (b.getMessage().getString().startsWith("Auto")) {
            int minutes = FarmSite.get().collectMinutes;
            b.setMessage(Component.literal("Auto: " + (minutes > 0 ? minutes + " min" : "off")));
         }
      }

      if (this.removeButton != null) {
         boolean armed = System.currentTimeMillis() < this.removeArmedUntil;
         this.removeButton.setMessage(armed ? Component.literal("Sure? Click").withStyle(ChatFormatting.RED) : Component.literal("Remove"));
      }

      if (this.dupesButton != null) {
         boolean armed = System.currentTimeMillis() < this.dupesArmedUntil;
         this.dupesButton.active = this.dupeCount > 0;
         this.dupesButton.setMessage(armed ? Component.literal("Sure? Click to remove " + this.dupeCount + (this.dupeCount == 1 ? " copy" : " copies"))
            .withStyle(ChatFormatting.RED) : Component.literal(this.dupeCount > 0 ? "Remove copies (" + this.dupeCount + ")" : "Remove copies (none)"));
      }

      if (this.placeButton != null) {
         this.placeButton.active = this.selectedFileListed();
      }
   }

   // ---------------------------------------------------------------- materials checklist

   /** Start working out what the shown thing needs, unless already done for it. */
   private void requestNeeds() {
      Projects.Placement pending = Projects.get().pending();
      String key;
      Supplier<Needs> work;
      if (pending != null) {
         key = "pending|" + Projects.get().version();
         work = () -> {
            Bom bom = ProjectMaterials.bomOf(pending);
            return bom == null ? new Needs("", "", Map.of(), Map.of(), "its design is missing")
               : new Needs("", "Materials for " + pending.name + " (all of it)", ProjectMaterials.needsOf(bom), bom.unobtainable(), null);
         };
      } else if (showFiles) {
         File f = selectedFile == null ? null : SchematicFiles.find(selectedFile);
         if (f == null) {
            this.needsKey = "";
            this.needs = null;
            return;
         }

         key = "file|" + f.getAbsolutePath() + "|" + f.lastModified();
         work = () -> {
            try {
               Bom bom = Bom.of(SchematicFiles.read(f), Map.of(), McStates::itemExists);
               return new Needs("", "Materials for " + SchematicFiles.name(f), ProjectMaterials.needsOf(bom), bom.unobtainable(), null);
            } catch (Exception e) {
               return new Needs("", "", Map.of(), Map.of(), "can't read it: " + e.getMessage());
            }
         };
      } else {
         Projects.Project project = this.selected();
         if (project == null) {
            this.needsKey = "";
            this.needs = null;
            return;
         }

         key = "project|" + project.id + "|" + Projects.get().version();
         if (project.isFarm()) {
            this.needsKey = key;
            this.needs = new Needs(key, "", Map.of(), Map.of(), "The creeper farm: " + p() + "farm materials lists what it needs.");
            return;
         }

         work = () -> {
            Map<String, Integer> remaining = ProjectMaterials.remaining(project);
            Bom bom = ProjectMaterials.bomOf(project);
            if (remaining == null || bom == null) {
               return new Needs("", "", Map.of(), Map.of(), "its design file is missing");
            }

            String part = project.layer > 0 ? "layers " + (project.layer + 1) + "-" + project.h : "all of it";
            return new Needs("", "Still needed for " + project.label() + " (" + part + ")", remaining, bom.unobtainable(), null);
         };
      }

      if (key.equals(this.needsKey)) {
         return;
      }

      this.needsKey = key;
      this.checkScroll = 0;
      String wanted = key;
      SchematicFiles.submit(work).whenComplete((n, e) -> {
         if (wanted.equals(this.needsKey)) {
            this.needs = e != null ? new Needs(wanted, "", Map.of(), Map.of(), String.valueOf(e.getMessage()))
               : new Needs(wanted, n.title(), n.items(), n.unobtainable(), n.error());
         }
      });
   }

   private void updateLines() {
      Needs n = this.needs;
      AltoClef mod = AltoClef.getInstance();
      if (n == null || !n.key().equals(this.needsKey) || n.error() != null || mod == null) {
         this.lines = new ArrayList<>();
         return;
      }

      List<ProjectMaterials.Line> out = ProjectMaterials.lines(mod, n.items());
      // Missing first, then most needed.
      out.sort((a, b) -> a.missing() > 0 != b.missing() > 0 ? (a.missing() > 0 ? -1 : 1) : Integer.compare(b.need(), a.need()));
      this.lines = out;
   }

   @Override
   public void tick() {
      super.tick();
      boolean pendingNow = Projects.get().pending() != null;
      if (pendingNow != this.hadPending) {
         this.rebuildWidgets();
         return;
      }

      if (Projects.get().version() != this.seenProjects || SchematicFiles.version() != this.seenFiles) {
         this.refresh();
      }

      if (this.ticks++ % 20 == 0 || this.lines.isEmpty() && this.needs != null) {
         this.updateLines();
      }

      this.updateButtons();
   }

   // ---------------------------------------------------------------- input

   private int rowAt(double mx, double my) {
      if (mx < MARGIN || mx >= MARGIN + this.leftW || my < this.listY || my >= this.listY + this.listRows * ROW_H) {
         return -1;
      }

      int index = this.scroll + (int)((my - this.listY) / ROW_H);
      return index < this.rowCount() ? index : -1;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      int index = this.rowAt(event.x(), event.y());
      if (index >= 0) {
         if (showFiles) {
            String name = SchematicFiles.name(this.files.get(index));
            boolean again = name.equals(selectedFile);
            selectedFile = name;
            if (doubleClick && again) {
               this.place();
            }
         } else {
            selectedId = this.projects.get(index).id;
            this.removeArmedUntil = 0;
         }

         this.requestNeeds();
         this.updateLines();
         this.updateButtons();
         return true;
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (mx >= MARGIN && mx < MARGIN + this.leftW && my >= this.listY && my < this.listY + this.listRows * ROW_H) {
         this.scroll = Math.clamp(this.scroll - (int)Math.signum(sy), 0, this.maxScroll());
         return true;
      }

      if (mx >= this.rightX && my >= this.checkY) {
         this.checkScroll = Math.clamp(this.checkScroll - (int)Math.signum(sy), 0, Math.max(0, this.lines.size() - this.checkRows));
         return true;
      }

      return super.mouseScrolled(mx, my, sx, sy);
   }

   // ---------------------------------------------------------------- drawing

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      int mx = g.mouseX();
      int my = g.mouseY();
      String header;
      if (showFiles) {
         header = this.files.size() + " files in .minecraft/schematics (double-click: place)";
      } else {
         header = this.projects.isEmpty() ? "No projects in this world yet" : this.projects.size() + " project" + (this.projects.size() == 1 ? "" : "s") + " in this world";
      }

      g.text(this.font, this.font.plainSubstrByWidth(header, this.leftW), MARGIN, this.headerY, 0xFFE0E0E0);
      int listH = this.listRows * ROW_H;
      g.fill(MARGIN - 1, this.listY - 1, MARGIN + this.leftW + 1, this.listY + listH + 1, 0x90000000);
      String hover = null;
      if (this.rowCount() == 0) {
         String msg = showFiles
            ? "No schematic files. Put .litematic, .schem, .schematic or .nbt files in " + SchematicFiles.dir() + " (Litematica and WorldEdit save there), then Refresh."
            : "Place a design first: Schematic files above, or " + p() + "gen wall 24 12 (Generate). Then confirm it on the right, Gather, and Build.";
         int ty = this.listY + 6;
         for (FormattedCharSequence line : this.font.split(Component.literal(msg), this.leftW - 12)) {
            g.text(this.font, line, MARGIN + 6, ty, 0xFFC0C0C0);
            ty += 10;
         }
      } else {
         int last = Math.min(this.rowCount(), this.scroll + this.listRows);
         for (int i = this.scroll; i < last; i++) {
            int y = this.listY + (i - this.scroll) * ROW_H;
            boolean isSelected;
            if (showFiles) {
               File f = this.files.get(i);
               String name = SchematicFiles.name(f);
               isSelected = name.equals(selectedFile);
               this.rowBackground(g, y, isSelected);
               SchematicFiles.Info info = SchematicFiles.info(f);
               String detail = info == null ? "reading..." : info.describe();
               g.text(this.font, this.font.plainSubstrByWidth(name, this.leftW - 8), MARGIN + 4, y + 2, 0xFFFFFFFF);
               g.text(this.font, this.font.plainSubstrByWidth(SchematicFormats.extension(f.getName()) + ", " + detail, this.leftW - 8), MARGIN + 4, y + 11,
                  info != null && info.error() != null ? 0xFFFF8080 : 0xFFA0A0A0);
               if (this.isOver(mx, my, y)) {
                  hover = name + ": " + detail + ". Double-click to place it where you looked.";
               }
            } else {
               Projects.Project project = this.projects.get(i);
               isSelected = project.id == selectedId;
               this.rowBackground(g, y, isSelected);
               this.projectRow(g, project, y);
               if (this.isOver(mx, my, y)) {
                  hover = ProjectCommand.describe(project);
               }
            }

            if (this.isOver(mx, my, y)) {
               g.fill(MARGIN, y, MARGIN + this.leftW, y + ROW_H, 0x30FFFFFF);
            }
         }

         if (this.rowCount() > this.listRows) {
            int barH = Math.max(8, listH * this.listRows / this.rowCount());
            int barY = this.listY + (listH - barH) * this.scroll / Math.max(1, this.maxScroll());
            g.fill(MARGIN + this.leftW - 2, barY, MARGIN + this.leftW, barY + barH, 0xC0FFFFFF);
         }
      }

      if (this.rightW >= 80) {
         this.extractRightPanel(g, mx, my);
      }

      super.extractRenderState(g);
      if (hover != null) {
         g.setTooltipForNextFrame(this.font, Component.literal(hover), mx, my);
      }
   }

   private boolean isOver(int mx, int my, int rowY) {
      return mx >= MARGIN && mx < MARGIN + this.leftW && my >= rowY && my < rowY + ROW_H;
   }

   private void rowBackground(GuiGraphicsExtractor g, int y, boolean selected) {
      if (selected) {
         g.fill(MARGIN, y, MARGIN + this.leftW, y + ROW_H, 0x6040A0FF);
         g.outline(MARGIN, y, this.leftW, ROW_H, 0xFF60C0FF);
      }
   }

   private void projectRow(GuiGraphicsExtractor g, Projects.Project project, int y) {
      int color = switch (project.status) {
         case "done" -> 0xFF60FF60;
         case "building", "gathering" -> 0xFFFFFF80;
         case "paused" -> 0xFFFFC080;
         default -> 0xFFFFFFFF;
      };
      String status = switch (project.status) {
         case "building" -> "building";
         case "gathering" -> "gathering";
         case "done" -> "done";
         case "paused" -> "paused";
         default -> project.layer > 0 ? "stopped" : "planned";
      };
      int statusW = this.font.width(status);
      g.text(this.font, this.font.plainSubstrByWidth(project.label(), this.leftW - statusW - 14), MARGIN + 4, y + 2, 0xFFFFFFFF);
      g.text(this.font, status, MARGIN + this.leftW - statusW - 4, y + 2, color);
      // Progress bar.
      int barX = MARGIN + 4;
      int barW = this.leftW - 8 - 34;
      int barY = y + 12;
      int pct = project.isFarm() ? (project.total <= 0 ? 0 : Math.min(100, project.layer * 100 / project.total)) : project.percent();
      g.fill(barX, barY, barX + barW, barY + 5, 0xFF303030);
      g.fill(barX, barY, barX + barW * pct / 100, barY + 5, project.status.equals("done") ? 0xFF40C040 : 0xFF3FA0E0);
      g.text(this.font, pct + "%", barX + barW + 4, barY - 2, 0xFFC0C0C0);
   }

   private int panelText(GuiGraphicsExtractor g, String text, int y, int color) {
      for (FormattedCharSequence line : this.font.split(Component.literal(text), this.rightW)) {
         if (y > this.height - MARGIN - 9) {
            return y;
         }

         g.text(this.font, line, this.rightX, y, color);
         y += 10;
      }

      return y;
   }

   private void extractRightPanel(GuiGraphicsExtractor g, int mx, int my) {
      g.fill(this.rightX - 3, MARGIN - 2, this.width - MARGIN + 2, this.height - MARGIN + 2, 0x90000000);
      AltoClef mod = AltoClef.getInstance();
      String status = "Idle";
      if (mod != null && mod.getUserTaskChain() != null) {
         Task task = mod.getUserTaskChain().getCurrentTask();
         if (mod.isPaused()) {
            status = "Paused";
         } else if (task != null) {
            status = task.toString();
         }
      }

      g.text(this.font, this.font.plainSubstrByWidth("Now: " + status, this.rightW), this.rightX, MARGIN, 0xFFFFFF80);
      Projects.Placement pending = Projects.get().pending();
      int y = this.infoY;
      if (pending != null) {
         String text = "Placing " + pending.name + ": " + pending.sizeText() + " at " + pending.x + " " + pending.y + " " + pending.z + ", turned "
            + pending.transform().degrees() + "°" + (pending.mirror.isEmpty() ? "" : ", mirrored") + ". Yellow outline in the world; arrow = front.";
         int end = this.infoY + 22;
         for (FormattedCharSequence line : this.font.split(Component.literal(text), this.rightW)) {
            if (y < end) {
               g.text(this.font, line, this.rightX, y, 0xFFFFD23F);
            }

            y += 10;
         }
      } else if (!showFiles) {
         Projects.Project project = this.selected();
         String text;
         if (project == null) {
            text = this.projects.isEmpty() ? "No project selected." : "Pick a project on the left.";
         } else if (project.isFarm()) {
            text = ProjectCommand.describe(project) + ". Farm commands: " + p() + "farm.";
         } else {
            text = project.label() + ": " + project.sizeText() + " at " + project.x + " " + project.y + " " + project.z + ", layer "
               + Math.min(project.layer + 1, project.h) + "/" + project.h + ", " + project.placed + "/" + project.total + " blocks"
               + (project.stuck > 0 ? ", " + project.stuck + " couldn't be placed" : "") + ".";
         }

         int end = this.infoY + 34;
         for (FormattedCharSequence line : this.font.split(Component.literal(text), this.rightW)) {
            if (y < end) {
               g.text(this.font, line, this.rightX, y, 0xFFE0E0E0);
            }

            y += 10;
         }
      }

      this.extractChecklist(g, mx, my);
   }

   private void extractChecklist(GuiGraphicsExtractor g, int mx, int my) {
      Needs n = this.needs;
      int y = this.checkY - 12;
      if (n == null || !n.key().equals(this.needsKey)) {
         if (!this.needsKey.isEmpty()) {
            this.panelText(g, "Working out the materials...", y, 0xFFA0A0A0);
         } else if (showFiles) {
            this.panelText(g, "Pick a file to see what it needs.", y, 0xFFA0A0A0);
         }

         return;
      }

      if (n.error() != null) {
         this.panelText(g, n.error(), y, 0xFFFFC080);
         return;
      }

      int missingKinds = 0;
      for (ProjectMaterials.Line l : this.lines) {
         if (l.missing() > 0) {
            missingKinds++;
         }
      }

      g.text(this.font, this.font.plainSubstrByWidth(n.title(), this.rightW), this.rightX, y, 0xFFFFFFFF);
      if (this.lines.isEmpty()) {
         this.panelText(g, n.items().isEmpty() ? "Nothing more is needed." : "Counting...", this.checkY + 2, 0xFF60FF60);
         return;
      }

      int numW = Math.max(30, this.font.width("99999") + 4);
      int nameW = this.rightW - 18 - numW * 4;
      int colNeed = this.rightX + 18 + nameW;
      int headY = this.checkY;
      g.text(this.font, "need", colNeed + numW - this.font.width("need") - 2, headY, 0xFFA0A0A0);
      g.text(this.font, "on you", colNeed + 2 * numW - this.font.width("on you") - 2, headY, 0xFFA0A0A0);
      g.text(this.font, "stored", colNeed + 3 * numW - this.font.width("stored") - 2, headY, 0xFFA0A0A0);
      g.text(this.font, "missing", colNeed + 4 * numW - this.font.width("missing") - 2, headY, 0xFFA0A0A0);
      int rows = Math.max(1, this.checkRows - 1 - (n.unobtainable().isEmpty() ? 0 : 1));
      this.checkScroll = Math.min(this.checkScroll, Math.max(0, this.lines.size() - rows));
      int last = Math.min(this.lines.size(), this.checkScroll + rows);
      String tip = null;
      for (int i = this.checkScroll; i < last; i++) {
         ProjectMaterials.Line l = this.lines.get(i);
         int ry = headY + 11 + (i - this.checkScroll) * CHECK_ROW_H;
         g.item(new ItemStack(l.item()), this.rightX, ry);
         int missing = l.missing();
         g.text(this.font, this.font.plainSubstrByWidth(l.name(), nameW - 2), this.rightX + 18, ry + 4, 0xFFFFFFFF);
         this.number(g, l.need(), colNeed + numW, ry + 4, 0xFFFFFFFF);
         this.number(g, l.inventory(), colNeed + 2 * numW, ry + 4, 0xFFC0C0C0);
         this.number(g, l.storage(), colNeed + 3 * numW, ry + 4, 0xFFC0C0C0);
         if (missing > 0) {
            this.number(g, missing, colNeed + 4 * numW, ry + 4, 0xFFFF6060);
         } else {
            g.text(this.font, "ok", colNeed + 4 * numW - this.font.width("ok") - 2, ry + 4, 0xFF60FF60);
         }

         if (mx >= this.rightX && mx < this.rightX + this.rightW && my >= ry && my < ry + CHECK_ROW_H) {
            tip = l.name() + ": need " + l.need() + ", " + l.inventory() + " on you, " + l.storage() + " in the depot/bank" + (missing > 0 ? ", " + missing + " missing" : "");
         }
      }

      int footY = headY + 11 + rows * CHECK_ROW_H + 2;
      if (this.lines.size() > rows) {
         g.text(this.font, "Scroll for more (" + this.lines.size() + " kinds)", this.rightX, Math.min(footY, this.height - MARGIN - 20), 0xFFA0A0A0);
         footY += 10;
      }

      if (!n.unobtainable().isEmpty()) {
         Map<String, Integer> skipped = new LinkedHashMap<>(n.unobtainable());
         this.panelText(g, "Left out (can't be gathered): " + ProjectMaterials.join(skipped, 4) + ". Swap: " + p() + "schem substitute <block> <other>.",
            Math.min(footY, this.height - MARGIN - 20), 0xFFFFC080);
      } else if (missingKinds == 0) {
         this.panelText(g, "Everything is there.", Math.min(footY, this.height - MARGIN - 10), 0xFF60FF60);
      }

      if (tip != null) {
         g.setTooltipForNextFrame(this.font, Component.literal(tip), mx, my);
      }
   }

   private void number(GuiGraphicsExtractor g, int value, int rightEdge, int y, int color) {
      String s = value >= 100000 ? value / 1000 + "k" : String.valueOf(value);
      g.text(this.font, s, rightEdge - this.font.width(s) - 2, y, color);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
