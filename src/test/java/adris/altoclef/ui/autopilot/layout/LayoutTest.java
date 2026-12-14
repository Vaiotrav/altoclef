package adris.altoclef.ui.autopilot.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The Autopilot screen at GUI scales 2, 3 and 4 on a 2560 x 1440 screen: everything stays inside the panel, nothing
 * overlaps, every button has a tooltip and is big enough, and text fits. Uses Minecraft's real font widths when the
 * game jar is around (it is during the Gradle build).
 */
class LayoutTest {
   /** GUI width, height and scale for 2560 x 1440. */
   static final int[][] SCREENS = {{1280, 720, 2}, {853, 480, 3}, {640, 360, 4}};
   static final MockFont FONT = new MockFont();
   private static final Set<El.Kind> SOLID = EnumSet.of(El.Kind.TEXT, El.Kind.BUTTON, El.Kind.ITEM, El.Kind.INPUT, El.Kind.PROGRESS, El.Kind.KEY,
      El.Kind.IMAGE);

   static Scene scene(UiModel m, ViewState v, int[] screen) {
      return AutopilotLayout.build(m, v, FONT, screen[0], screen[1]);
   }

   static ViewState tab(ViewState.Tab tab) {
      ViewState v = new ViewState();
      v.tab = tab;
      v.selectedKey = "library:iron-farm";
      return v;
   }

   @Test
   void fontIsMinecrafts() {
      assertTrue(FONT.real, "Minecraft's font files were not found (game jar missing from the test class path?)");
      assertEquals(4, FONT.width(" "));
      assertEquals(6, FONT.width("A"));
      assertEquals(2, FONT.width("i"));
      assertEquals(FONT.width("Autopilot") + 9, FONT.boldWidth("Autopilot"));
   }

   @Test
   void everyTabAtEveryScale() {
      for (int[] screen : SCREENS) {
         for (ViewState.Tab t : ViewState.Tab.values()) {
            check(scene(SampleModels.running(), tab(t), screen), t + "@gui" + screen[2]);
         }
      }
   }

   @Test
   void homeInEveryMode() {
      for (int[] screen : SCREENS) {
         check(scene(SampleModels.paused(), tab(ViewState.Tab.HOME), screen), "paused@gui" + screen[2]);
         check(scene(SampleModels.countdown(), tab(ViewState.Tab.HOME), screen), "countdown@gui" + screen[2]);
         check(scene(SampleModels.fresh(), tab(ViewState.Tab.HOME), screen), "fresh@gui" + screen[2]);
         UiModel off = SampleModels.running();
         off.mode = UiModel.Mode.OFF;
         off.planComplete = true;
         check(scene(off, tab(ViewState.Tab.HOME), screen), "done@gui" + screen[2]);
         UiModel away = SampleModels.fresh();
         away.inWorld = false;
         check(scene(away, tab(ViewState.Tab.HOME), screen), "notInWorld@gui" + screen[2]);
      }
   }

   @Test
   void catalogStates() {
      for (int[] screen : SCREENS) {
         UiModel m = SampleModels.running();
         SampleModels.getItReady(m);
         check(scene(m, tab(ViewState.Tab.CATALOG), screen), "getItReady@gui" + screen[2]);
         ViewState sources = tab(ViewState.Tab.CATALOG);
         sources.showSources = true;
         check(scene(SampleModels.running(), sources, screen), "sources@gui" + screen[2]);
         UiModel none = SampleModels.fresh();
         check(scene(none, tab(ViewState.Tab.CATALOG), screen), "nothingPicked@gui" + screen[2]);
         none.results = List.of();
         check(scene(none, tab(ViewState.Tab.CATALOG), screen), "noResults@gui" + screen[2]);
         UiModel failed = SampleModels.running();
         failed.getIt = UiModel.GetItStage.FAILED;
         failed.getItKey = failed.selected.key();
         failed.getItMessage = "Not found (404).";
         check(scene(failed, tab(ViewState.Tab.CATALOG), screen), "getItFailed@gui" + screen[2]);
         ViewState other = tab(ViewState.Tab.CATALOG);
         UiModel busy = SampleModels.running();
         busy.getIt = UiModel.GetItStage.PREPARING;
         busy.getItKey = "example:stone-ring-9";
         busy.getItName = "Stone ring 9x9";
         check(scene(busy, other, screen), "busyOther@gui" + screen[2]);
      }
   }

   @Test
   void emptyTabs() {
      for (int[] screen : SCREENS) {
         for (ViewState.Tab t : ViewState.Tab.values()) {
            check(scene(SampleModels.fresh(), tab(t), screen), "empty " + t + "@gui" + screen[2]);
         }
      }
   }

   @Test
   void tutorialPages() {
      for (int[] screen : SCREENS) {
         for (int p = 0; p < ViewState.TUTORIAL_PAGES; p++) {
            ViewState v = tab(ViewState.Tab.HOME);
            v.tutorialPage = p;
            Scene s = scene(SampleModels.fresh(), v, screen);
            check(s, "tutorial " + p + "@gui" + screen[2]);
            assertNotNull(s.byAction(p == ViewState.TUTORIAL_PAGES - 1 ? "tut:done" : "tut:next"));
            assertNotNull(s.byAction("tut:skip"));
         }
      }
   }

   @Test
   void viewActions() {
      ViewState v = new ViewState();
      assertTrue(v.apply("tab:catalog"));
      assertEquals(ViewState.Tab.CATALOG, v.tab);
      assertTrue(v.apply("cat:category:farm"));
      assertEquals("farm", v.query().category);
      assertTrue(v.apply("cat:category:all"));
      assertNull(v.query().category);
      assertTrue(v.apply("cat:size:large"));
      assertEquals(adris.altoclef.catalog.core.SizeClass.LARGE, v.query().size);
      assertTrue(v.apply("cat:difficulty:easy"));
      assertEquals("easy", v.query().difficulty);
      assertTrue(v.apply("cat:tested"));
      assertTrue(v.query().verifiedOnly);
      assertTrue(v.apply("cat:select:library:iron-farm"));
      assertEquals("library:iron-farm", v.selectedKey);
      assertFalse(v.apply("cat:refresh"), "refresh is done by the game");
      assertFalse(v.apply("goal:progress"));
      assertFalse(v.apply("ap:pause"));
      v.tutorialPage = 0;
      assertTrue(v.apply("tut:next"));
      assertEquals(1, v.tutorialPage);
      assertTrue(v.apply("tut:back"));
      assertTrue(v.apply("tut:back"));
      assertEquals(0, v.tutorialPage);
      for (int i = 0; i < 10; i++) {
         v.apply("tut:next");
      }

      assertEquals(ViewState.TUTORIAL_PAGES - 1, v.tutorialPage);
      assertFalse(v.apply("tut:done"), "closing the tour is saved by the game");
   }

   @Test
   void dangerousActionsNeedTwoClicks() {
      ViewState v = new ViewState();
      assertFalse(v.confirmed("ap:stop", 1000));
      assertTrue(v.confirming("ap:stop", 1500));
      assertTrue(v.confirmed("ap:stop", 2000));
      assertFalse(v.confirming("ap:stop", 2100), "used up");
      assertFalse(v.confirmed("ap:stop", 3000));
      assertFalse(v.confirmed("ap:stop", 3000 + ViewState.CONFIRM_MS + 1), "too late: the first click is forgotten");
      // The armed button says so.
      UiModel m = SampleModels.running();
      ViewState home = tab(ViewState.Tab.HOME);
      home.confirmed("ap:stop", m.now);
      El stop = scene(m, home, SCREENS[0]).byAction("ap:stop");
      assertEquals("Sure? Stop", stop.text);
   }

   @Test
   void scrollingClampsAndClips() {
      ViewState v = tab(ViewState.Tab.HISTORY);
      v.scroll.put("history", 1_000_000);
      Scene s = scene(SampleModels.running(), v, SCREENS[2]);
      Scene.ScrollArea a = s.scroll("history");
      assertNotNull(a);
      assertTrue(a.maxScroll() > 0, "36 history lines do not fit at GUI 4");
      assertEquals(a.maxScroll(), a.scroll());
      assertEquals(a.maxScroll(), v.scroll("history"));
      for (El e : s.els) {
         if (e.clip != null && e.clip.equals(a.viewport())) {
            assertTrue(e.rect.intersects(a.viewport()), "off-screen rows are not added: " + e);
         }
      }

      assertNotNull(s.find(El.Kind.SCROLLBAR, "history"));
      assertEquals(a, s.scrollAt(a.viewport().x() + 5, a.viewport().y() + 5));
   }

   @Test
   void buttonsDoWhatTheySay() {
      Scene home = scene(SampleModels.running(), tab(ViewState.Tab.HOME), SCREENS[1]);
      assertNotNull(home.byAction("ap:pause"));
      assertNotNull(home.byAction("tab:plan"));
      for (String g : List.of("base", "farms", "build", "busy")) {
         assertNotNull(home.byAction("goal:" + g), g);
      }

      assertFalse(home.byAction("goal:progress").enabled, "the running goal's button is off");
      Scene paused = scene(SampleModels.paused(), tab(ViewState.Tab.HOME), SCREENS[1]);
      assertTrue(paused.byAction("ap:resume").rect.h() >= 20, "a big Resume button");
      UiModel noProjects = SampleModels.fresh();
      Scene fresh = scene(noProjects, tab(ViewState.Tab.HOME), SCREENS[1]);
      assertNotNull(fresh.byAction("goal:progress"));
      assertNull(fresh.byAction("goal:build"), "Build without a project sends you to the catalog");
      Scene plan = scene(SampleModels.running(), tab(ViewState.Tab.PLAN), SCREENS[1]);
      assertNotNull(plan.byAction("step:skip:progress.iron_tools"));
      assertNotNull(plan.byAction("step:unskip:progress.bed"));
      assertNull(plan.byAction("step:skip:progress.food"), "done steps have no buttons");
      Scene farms = scene(SampleModels.running(), tab(ViewState.Tab.FARMS), SCREENS[1]);
      assertNotNull(farms.byAction("farm:collect:iron-farm"));
      assertFalse(farms.byAction("farm:collect:creeper").enabled, "not built yet");
      UiModel ready = SampleModels.running();
      SampleModels.getItReady(ready);
      Scene cat = scene(ready, tab(ViewState.Tab.CATALOG), SCREENS[2]);
      for (String a : List.of("getit:build", "getit:show", "getit:move:left", "getit:move:up", "getit:cancel")) {
         assertNotNull(cat.byAction(a), a);
      }
   }

   // ================================================================ checks

   static void check(Scene s, String name) {
      List<String> problems = new ArrayList<>();
      Rect screen = new Rect(0, 0, s.width, s.height);
      assertTrue(s.panel.inside(screen), name + ": panel off screen");
      List<El> solid = new ArrayList<>();
      List<El> clickable = new ArrayList<>();
      for (El e : s.els) {
         Rect vis = e.visible();
         if (vis.w() == 0 || vis.h() == 0) {
            continue;
         }

         if (!vis.inside(s.panel)) {
            problems.add("outside the panel: " + e);
         }

         if (e.clip != null && !e.clip.inside(s.panel)) {
            problems.add("clip outside the panel: " + e);
         }

         switch (e.kind) {
            case BUTTON -> {
               if (e.tooltip == null || e.tooltip.isBlank()) {
                  problems.add("button without tooltip: " + e);
               }

               if (e.rect.h() < 14 || e.rect.w() < 14) {
                  problems.add("button too small: " + e);
               }

               int need = FONT.width(e.text) + (e.icon == null ? 0 : Icon.SIZE + (e.text.isEmpty() ? 0 : 4));
               if (need > e.rect.w() - 4) {
                  problems.add("label does not fit: " + e + " needs " + need);
               }
            }
            case TEXT -> {
               if (FONT.width(e.text, e.bold) != e.rect.w()) {
                  problems.add("text rect is not its width: " + e);
               }

               if (e.clip == null && !e.rect.inside(s.panel)) {
                  problems.add("text outside the panel: " + e);
               }
            }
            case ROW -> {
               if (e.action != null && (e.tooltip == null || e.tooltip.isBlank())) {
                  problems.add("clickable row without tooltip: " + e);
               }
            }
            default -> {
            }
         }

         if (SOLID.contains(e.kind)) {
            solid.add(e);
         }

         if (e.action != null) {
            clickable.add(e);
         }
      }

      for (int i = 0; i < solid.size(); i++) {
         for (int j = i + 1; j < solid.size(); j++) {
            El a = solid.get(i);
            El b = solid.get(j);
            if (a.visible().intersects(b.visible())) {
               problems.add("overlap: " + a + " and " + b);
            }
         }
      }

      for (int i = 0; i < clickable.size(); i++) {
         for (int j = i + 1; j < clickable.size(); j++) {
            El a = clickable.get(i);
            El b = clickable.get(j);
            if (a.visible().intersects(b.visible())) {
               problems.add("clickable overlap: " + a + " and " + b);
            }
         }
      }

      assertTrue(problems.isEmpty(), name + ":\n  " + String.join("\n  ", problems.subList(0, Math.min(25, problems.size()))) + (problems.size() > 25
         ? "\n  ... and " + (problems.size() - 25) + " more"
         : ""));
   }
}
