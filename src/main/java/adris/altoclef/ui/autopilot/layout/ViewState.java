package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.catalog.core.CatalogQuery;
import adris.altoclef.catalog.core.SizeClass;
import java.util.HashMap;
import java.util.Map;

/**
 * What the player picked on the screen: tab, filters, selection, scroll positions. Kept while the game runs, so the
 * screen opens where it was left. Changing it is pure ({@link #apply}); the game screen does the rest of the actions.
 */
public final class ViewState {
   public enum Tab {
      HOME("Home", "What I'm doing now, and the goals to pick"),
      PLAN("Plan", "Every step of the goal: skip one, or move one up"),
      CATALOG("Catalog", "Farms and builds to get: search, look, Get it"),
      FARMS("Farms", "Your farms: what they make, when they were emptied, Collect now"),
      HISTORY("History", "What happened, in plain sentences");

      public final String label;
      public final String tooltip;

      Tab(String label, String tooltip) {
         this.label = label;
         this.tooltip = tooltip;
      }
   }

   public static final long CONFIRM_MS = 4000L;
   public static final int TUTORIAL_PAGES = 5;

   public Tab tab = Tab.HOME;
   /** Tutorial page shown, or -1. */
   public int tutorialPage = -1;
   public final Map<String, Integer> scroll = new HashMap<>();
   public String selectedKey;
   /** Catalog filters; null means any. */
   public String category;
   public SizeClass size;
   public String difficulty;
   public boolean testedOnly;
   public String search = "";
   public boolean showSources;
   public String previewKind = "iso";
   public String historyFilter = "all";
   /** An action waiting for its second click ("Sure?"), and until when. */
   public String confirm;
   public long confirmUntil;
   /** Bumped when filters change, so the screen searches again. */
   public int queryVersion;

   public CatalogQuery query() {
      CatalogQuery q = new CatalogQuery();
      q.text = this.search == null ? "" : this.search;
      q.category = this.category;
      q.size = this.size;
      q.difficulty = this.difficulty;
      q.verifiedOnly = this.testedOnly;
      return q;
   }

   public int scroll(String id) {
      return this.scroll.getOrDefault(id, 0);
   }

   public void scrollBy(String id, int delta) {
      this.scroll.put(id, Math.max(0, this.scroll(id) + delta));
   }

   public boolean confirming(String action, long now) {
      return action.equals(this.confirm) && now < this.confirmUntil;
   }

   /**
    * Actions that need a second click: the first click only arms them. Returns true when the action should run now.
    */
   public boolean confirmed(String action, long now) {
      if (this.confirming(action, now)) {
         this.confirm = null;
         return true;
      }

      this.confirm = action;
      this.confirmUntil = now + CONFIRM_MS;
      return false;
   }

   /** Screen-only actions (tabs, filters, selection, tutorial pages). Returns false for actions the game must do. */
   public boolean apply(String action) {
      int colon = action.indexOf(':');
      String verb = colon < 0 ? action : action.substring(0, colon);
      String arg = colon < 0 ? "" : action.substring(colon + 1);
      switch (verb) {
         case "tab" -> {
            for (Tab t : Tab.values()) {
               if (t.name().equalsIgnoreCase(arg)) {
                  this.tab = t;
                  this.confirm = null;
               }
            }

            return true;
         }
         case "cat" -> {
            return this.catalogAction(arg);
         }
         case "hist" -> {
            this.historyFilter = arg;
            this.scroll.remove("history");
            return true;
         }
         case "tut" -> {
            switch (arg) {
               case "next" -> this.tutorialPage = Math.min(TUTORIAL_PAGES - 1, this.tutorialPage + 1);
               case "back" -> this.tutorialPage = Math.max(0, this.tutorialPage - 1);
               case "open" -> this.tutorialPage = 0;
               default -> {
                  return false;
               }
            }

            return true;
         }
         default -> {
            return false;
         }
      }
   }

   private boolean catalogAction(String arg) {
      int colon = arg.indexOf(':');
      String what = colon < 0 ? arg : arg.substring(0, colon);
      String value = colon < 0 ? "" : arg.substring(colon + 1);
      switch (what) {
         case "select" -> {
            this.selectedKey = value;
            this.showSources = false;
            this.scroll.remove("details");
            return true;
         }
         case "category" -> {
            this.category = value.isEmpty() || value.equals("all") ? null : value;
            this.filtersChanged();
            return true;
         }
         case "size" -> {
            this.size = null;
            for (SizeClass s : SizeClass.values()) {
               if (s.name().equalsIgnoreCase(value)) {
                  this.size = s;
               }
            }

            this.filtersChanged();
            return true;
         }
         case "difficulty" -> {
            this.difficulty = value.isEmpty() || value.equals("any") ? null : value;
            this.filtersChanged();
            return true;
         }
         case "tested" -> {
            this.testedOnly = !this.testedOnly;
            this.filtersChanged();
            return true;
         }
         case "sources" -> {
            this.showSources = !this.showSources;
            this.scroll.remove("details");
            return true;
         }
         case "preview" -> {
            this.previewKind = value;
            return true;
         }
         default -> {
            return false;
         }
      }
   }

   public void searchChanged(String text) {
      if (!text.equals(this.search)) {
         this.search = text;
         this.filtersChanged();
      }
   }

   private void filtersChanged() {
      this.queryVersion++;
      this.scroll.remove("results");
   }
}
