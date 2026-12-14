package adris.altoclef.ui.autopilot;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.Autopilot;
import adris.altoclef.autopilot.core.Plan;
import adris.altoclef.autopilot.core.Step;
import adris.altoclef.autopilot.core.StepSpec;
import adris.altoclef.autopilot.core.StepStatus;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.goals.Goals;
import adris.altoclef.autopilot.core.state.History;
import adris.altoclef.autopilot.core.state.ProjectRecord;
import adris.altoclef.autopilot.core.state.WorldState;
import adris.altoclef.catalog.Catalog;
import adris.altoclef.catalog.GetIt;
import adris.altoclef.catalog.SourceStatus;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.ui.AltoClefClientInit;
import adris.altoclef.ui.autopilot.layout.UiModel;
import adris.altoclef.ui.autopilot.layout.ViewState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Reads Autopilot, the catalog and Get it into a {@link UiModel} for the screen. Game thread. */
final class ScreenModel {
   private ScreenModel() {
   }

   static UiModel build(ViewState view) {
      UiModel m = new UiModel();
      Minecraft mc = Minecraft.getInstance();
      Autopilot ap = Autopilot.get();
      m.now = System.currentTimeMillis();
      m.inWorld = AltoClef.inGame() && mc.player != null;
      m.goals = Goals.all();
      WorldState ws = ap.world();
      m.mode = switch (ws.mode) {
         case RUNNING -> UiModel.Mode.RUNNING;
         case PAUSED -> UiModel.Mode.PAUSED;
         default -> UiModel.Mode.OFF;
      };
      Plan plan = ws.plan;
      if (plan != null) {
         m.goalId = plan.goalId;
         m.steps = new ArrayList<>(plan.steps);
         m.planComplete = plan.isComplete();
         m.stepsDone = plan.countWith(StepStatus.DONE);
         m.stepsSkipped = plan.countWith(StepStatus.SKIPPED);
      }

      Step step = ap.currentStep();
      StepSpec detour = ap.currentDetour();
      m.currentStepId = step == null ? null : step.id();
      m.nowTitle = nz(ap.status());
      m.nowWhy = nz(ap.statusWhy());
      Optional<GoalDefinition> goal = ap.goal();
      m.nowIcon = detour != null && detour.icon != null ? detour.icon
         : step != null && step.spec.icon != null ? step.spec.icon
         : goal.map(GoalDefinition::icon).orElse(null);
      if (step != null && step.problems > 0 && step.note != null && !step.note.isBlank()) {
         m.nowNote = "Problem " + step.problems + " of " + ap.settings().maxFixAttempts + ": " + step.note;
      }

      m.progress = ap.progress();
      m.eta = nz(ap.etaText());
      m.resumeInMs = ap.resumeCountdownMs();
      m.canResume = ap.canResume();
      m.pauseReason = ws.pauseReason;
      m.maxFixAttempts = ap.settings().maxFixAttempts;
      m.farms = new ArrayList<>(ws.farms.values());
      m.farmCollectMinutes = ap.settings().farmCollectMinutes;
      int waiting = 0;
      for (ProjectRecord p : ap.projects().all()) {
         if (!p.built) {
            waiting++;
         }
      }

      m.projectsWaiting = waiting;
      m.history = History.newest(ws.history, 200);
      m.firstRunDone = ap.settings().firstRunDone;
      catalog(m, view);
      m.keyOpen = keyName(AutopilotKeys.openKey(), "U");
      m.keyStop = keyName(AltoClefClientInit.stopKey(), "`");
      m.keyAltoClef = keyName(AutopilotKeys.commandScreenKey(), "H");
      return m;
   }

   private static void catalog(UiModel m, ViewState view) {
      Catalog cat = Catalog.get();
      m.results = cat.search(view.query());
      m.catalogTotal = cat.entries().size();
      m.catalogRefreshing = cat.refreshing();
      m.catalogProblem = cat.configProblem();
      m.gameVersion = nz(cat.gameVersion());
      m.sourcesFile = "altoclef/" + cat.sourcesFile().getName();
      List<UiModel.Source> sources = new ArrayList<>();
      for (SourceStatus s : cat.statuses()) {
         sources.add(new UiModel.Source(nz(s.name()), s.kind().name(), s.state().name(), nz(s.message()), s.count(), nz(s.link())));
      }

      m.sources = sources;
      if (view.selectedKey != null) {
         for (CatalogEntry e : cat.entries()) {
            if (e.key().equals(view.selectedKey)) {
               m.selected = e;
               break;
            }
         }
      }

      if (m.selected != null) {
         m.selectedCheck = m.selected.materialsKnown() ? cat.materials(m.selected) : null;
         m.selectedVersionWarning = nz(cat.versionWarning(m.selected));
         Catalog.FileState fs = cat.fileState(m.selected);
         m.selectedFile = fs.stage().name();
         m.selectedFileMessage = nz(fs.message());
      }

      GetIt gi = GetIt.get();
      m.getIt = switch (gi.stage()) {
         case PREPARING -> UiModel.GetItStage.PREPARING;
         case READY -> UiModel.GetItStage.READY;
         case FAILED -> UiModel.GetItStage.FAILED;
         default -> UiModel.GetItStage.IDLE;
      };
      CatalogEntry busy = gi.entry();
      m.getItKey = busy == null ? null : busy.key();
      m.getItName = busy == null ? "" : nz(busy.name);
      m.getItMessage = nz(gi.message());
      BlockPos o = gi.origin();
      m.getItWhere = o == null ? "" : o.getX() + ", " + o.getY() + ", " + o.getZ();
   }

   static String keyName(KeyMapping key, String fallback) {
      if (key == null || key.isUnbound()) {
         return key == null ? fallback : "none";
      }

      String s = key.getTranslatedKeyMessage().getString();
      return s.isBlank() ? fallback : s;
   }

   private static String nz(String s) {
      return s == null ? "" : s;
   }
}
