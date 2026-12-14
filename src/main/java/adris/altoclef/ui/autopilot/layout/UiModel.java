package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.state.FarmRecord;
import adris.altoclef.autopilot.core.state.HistoryEntry;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.MaterialsCheck;
import java.util.List;

/**
 * What the Autopilot screen shows, read from the game once (by the screen) or made up (by the tests and mockups). Only
 * plain values and Autopilot's own Minecraft-free classes, so the layout can be tested and drawn without the game.
 */
public final class UiModel {
   public enum Mode {
      OFF,
      RUNNING,
      PAUSED
   }

   public enum GetItStage {
      IDLE,
      PREPARING,
      READY,
      FAILED
   }

   public record Source(String name, String kind, String state, String message, int count, String link) {
      public boolean ok() {
         return this.state.equals("OK") || this.state.equals("SAVED_COPY");
      }
   }

   public long now = System.currentTimeMillis();
   public boolean inWorld = true;
   public Mode mode = Mode.OFF;
   /** The goal of the saved plan (running, paused or finished), or null. */
   public String goalId;
   public List<GoalDefinition> goals = List.of();
   /** "What I'm doing now". */
   public String nowTitle = "";
   public String nowWhy = "";
   /** Item id for the now card, or null. */
   public String nowIcon;
   /** A short line under the progress bar: what it waits for, or a problem being fixed. */
   public String nowNote = "";
   public double progress = -1.0;
   public String eta = "";
   /** Continuing by itself in this many ms (after joining), or -1. */
   public long resumeInMs = -1L;
   public boolean canResume;
   public boolean planComplete;
   public String pauseReason;
   public List<Step> steps = List.of();
   public String currentStepId;
   public int stepsDone;
   public int stepsSkipped;
   /** Fixes per step before the watchdog skips it. */
   public int maxFixAttempts = 3;
   public List<FarmRecord> farms = List.of();
   public int farmCollectMinutes = 60;
   /** Projects placed but not built yet (the Build goal needs one). */
   public int projectsWaiting;
   /** Newest first. */
   public List<HistoryEntry> history = List.of();
   public List<CatalogEntry> results = List.of();
   public int catalogTotal;
   public boolean catalogRefreshing;
   public String catalogProblem;
   public CatalogEntry selected;
   public MaterialsCheck.Summary selectedCheck;
   public String selectedVersionWarning = "";
   /** NONE, DOWNLOADING, READING, READY or FAILED. */
   public String selectedFile = "NONE";
   public String selectedFileMessage = "";
   public GetItStage getIt = GetItStage.IDLE;
   /** Key of the entry Get it is busy with. */
   public String getItKey;
   public String getItName = "";
   public String getItMessage = "";
   public String getItWhere = "";
   public List<Source> sources = List.of();
   public String sourcesFile = "altoclef/catalog-sources.json";
   public String gameVersion = "";
   public String keyOpen = "U";
   public String keyStop = "`";
   public String keyAltoClef = "H";
   public boolean firstRunDone = true;

   public boolean active() {
      return this.mode != Mode.OFF;
   }

   public GoalDefinition goal() {
      if (this.goalId == null) {
         return null;
      }

      for (GoalDefinition g : this.goals) {
         if (g.id().equals(this.goalId)) {
            return g;
         }
      }

      return null;
   }

   public int stepIndex() {
      for (int i = 0; i < this.steps.size(); i++) {
         if (this.steps.get(i).id().equals(this.currentStepId)) {
            return i + 1;
         }
      }

      return 0;
   }
}
