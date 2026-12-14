package adris.altoclef.ui.autopilot.layout;

import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.catalog.core.CatalogEntry;
import adris.altoclef.catalog.core.Licenses;
import adris.altoclef.catalog.core.MaterialsCheck;
import adris.altoclef.catalog.core.SizeClass;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Catalog: search and filters, the results, and the details of the picked entry with Get it. */
final class CatalogView {
   static final int RESULT_H = 28;
   private static final String[][] CATEGORIES = {
      {"all", "All", "Everything"},
      {"farm", "Farms", "Farms: they make items by themselves"},
      {"build", "Builds", "Houses, towers, bases"},
      {"decoration", "Decoration", "Decoration: circles, statues, details"},
      {"utility", "Utility", "Technical helpers: sorters, mob switches, loaders"}
   };
   private static final String[][] DIFFICULTIES = {
      {"any", "Any", "Any difficulty"},
      {"easy", "Easy", "Easy to build and use"},
      {"medium", "Medium", "Some redstone or careful placing"},
      {"hard", "Hard", "Big or tricky; for later"}
   };

   private CatalogView() {
   }

   static void build(Canvas c, Rect a, UiModel m, ViewState v) {
      int y = a.y();
      // Row 1: search, categories, sources and refresh.
      int searchW = Math.max(120, Math.min(200, a.w() * 28 / 100));
      El input = c.add(new El(El.Kind.INPUT, new Rect(a.x(), y, searchW, 18)).id("search").textOf("Search farms and builds..."));
      input.tooltip = "Type words like iron, house, gold, sugar cane";
      int x = a.x() + searchW + 8;
      for (String[] cat : CATEGORIES) {
         boolean on = cat[0].equals("all") ? v.category == null : cat[0].equals(v.category);
         x = c.chip(x, y + 2, cat[1], on, "cat:category:" + cat[0], cat[2]).rect.right() + 3;
      }

      int right = a.right();
      El refresh = c.button(new Rect(right - 18, y + 1, 18, 16), "", Icon.REFRESH, "cat:refresh",
         m.catalogRefreshing ? "Looking online..." : "Look online for new entries now", Paint.Style.GHOST);
      refresh.enabled(!m.catalogRefreshing);
      right = refresh.rect.x() - 3;
      c.buttonLeftOf(right, y + 1, 16, "Sources", Icon.LIST, "cat:sources", "Where the entries come from, and how each source is doing", Paint.Style.GHOST)
         .selected(v.showSources);
      y += 22;
      // Row 2: size, difficulty, tested.
      x = a.x();
      c.text(x, y + 3, "Size", Theme.TEXT_FAINT);
      x += c.m.width("Size") + 5;
      x = c.chip(x, y, "Any", v.size == null, "cat:size:any", "Any size").rect.right() + 3;
      for (SizeClass s : new SizeClass[]{SizeClass.SMALL, SizeClass.MEDIUM, SizeClass.LARGE}) {
         x = c.chip(x, y, s.label, v.size == s, "cat:size:" + s.name().toLowerCase(Locale.ROOT), s.label + ": " + s.hint).rect.right() + 3;
      }

      x += 8;
      c.text(x, y + 3, "Difficulty", Theme.TEXT_FAINT);
      x += c.m.width("Difficulty") + 5;
      for (String[] d : DIFFICULTIES) {
         boolean on = d[0].equals("any") ? v.difficulty == null : d[0].equals(v.difficulty);
         x = c.chip(x, y, d[1], on, "cat:difficulty:" + d[0], d[2]).rect.right() + 3;
      }

      x += 8;
      El tested = c.button(new Rect(x, y, c.buttonWidth("Tested only", Icon.STAR) - 2, 14), "Tested only", Icon.STAR, "cat:tested",
         "Only entries that were built and checked in a test world", Paint.Style.CHIP).selected(v.testedOnly);
      x = tested.rect.right() + 6;
      String found = m.results.size() + " found";
      if (c.m.width(found) <= a.right() - x) {
         c.textAligned(x, y + 3, a.right() - x, found, Theme.TEXT_FAINT, El.Align.RIGHT);
      }

      y += 20;
      int listW = Math.max(200, a.w() * 40 / 100);
      Rect list = new Rect(a.x(), y, listW, a.bottom() - y);
      Rect details = new Rect(a.x() + listW + 8, y, a.w() - listW - 8, a.bottom() - y);
      results(c, list, m, v);
      if (v.showSources) {
         sources(c, details, m, v);
      } else if (m.selected == null) {
         nothingPicked(c, details, m);
      } else {
         details(c, details, m, v);
      }
   }

   // ================================================================ results

   private static void results(Canvas c, Rect r, UiModel m, ViewState v) {
      if (m.results.isEmpty()) {
         c.card(r, 0xFF151C24, Theme.CARD_BORDER);
         String title = m.catalogRefreshing && m.catalogTotal == 0 ? "Looking online..." : "Nothing found";
         String text = m.catalogTotal == 0 ? (m.catalogRefreshing ? "The catalog is loading." : "The catalog is empty. Check Sources.")
            : "Try fewer filters or other words.";
         PlanView.empty(c, r.inset(6), title, text, null, null);
         return;
      }

      Canvas s = c.beginScroll("results", r, v);
      int w = r.w() - Canvas.SCROLL_GUTTER;
      int y = r.y();
      for (CatalogEntry e : m.results) {
         Rect row = new Rect(r.x(), y, w, RESULT_H);
         boolean sel = e.key().equals(v.selectedKey);
         s.fill(row, sel ? 0xFF1F3042 : Theme.CARD);
         s.row(row, "cat:select:" + e.key(), sel, e.name + (e.description == null || e.description.isBlank() ? "" : ": " + e.description));
         if (sel) {
            s.fill(new Rect(row.x(), row.y(), 2, row.h()), Theme.BLUE);
         }

         s.item(row.x() + 5, row.y() + 6, icon(e));
         int tx = row.x() + 26;
         int rx = row.right() - 6;
         if ("gametest".equals(e.verified)) {
            s.icon(rx - 7, row.y() + 6, Icon.STAR, Theme.GOLD);
            rx -= 11;
         }

         s.textFit(tx, row.y() + 5, rx - tx, e.name, Theme.TEXT, true);
         s.textFit(tx, row.y() + 16, row.right() - 6 - tx, subtitle(e), Theme.TEXT_DIM);
         y += RESULT_H + 2;
      }

      s.endScroll(y - r.y());
   }

   static String subtitle(CatalogEntry e) {
      List<String> bits = new ArrayList<>();
      bits.add(categoryName(e));
      if (e.size != null) {
         bits.add(e.size[0] + "×" + e.size[1] + "×" + e.size[2]);
      }

      if (!e.difficulty.isBlank()) {
         bits.add(cap(e.difficulty));
      }

      if (e.author != null && !e.author.isBlank()) {
         bits.add("by " + e.author);
      }

      return String.join(" · ", bits);
   }

   static String categoryName(CatalogEntry e) {
      return switch (e.categoryGroup()) {
         case "farm" -> "Farm";
         case "build" -> "Build";
         case "decoration" -> "Decoration";
         case "utility" -> "Utility";
         default -> cap(e.category);
      };
   }

   /** An item that stands for the entry: what a farm makes, else one per category. */
   static String icon(CatalogEntry e) {
      if (!e.outputPerHour.isEmpty()) {
         return e.outputPerHour.keySet().iterator().next();
      }

      return switch (e.categoryGroup()) {
         case "farm" -> "hopper";
         case "build" -> "bricks";
         case "decoration" -> "flower_pot";
         case "utility" -> "redstone";
         default -> "paper";
      };
   }

   // ================================================================ details

   private static void nothingPicked(Canvas c, Rect r, UiModel m) {
      c.card(r, 0xFF151C24, Theme.CARD_BORDER);
      int ok = 0;
      int bad = 0;
      for (UiModel.Source s : m.sources) {
         if (s.ok()) {
            ok++;
         } else if (s.state().equals("ERROR")) {
            bad++;
         }
      }

      String text = "Pick a farm or build on the left to see its picture, materials and Get it."
         + (m.sources.isEmpty() ? "" : " " + ok + (ok == 1 ? " source works" : " sources work") + (bad > 0 ? ", " + bad + " with a problem (see Sources)." : "."));
      PlanView.empty(c, r.inset(8), "Nothing picked yet", text, null, null);
   }

   private static void details(Canvas c, Rect r, UiModel m, ViewState v) {
      CatalogEntry e = m.selected;
      c.card(r, 0xFF151C24, Theme.CARD_BORDER);
      boolean mine = e.key().equals(m.getItKey);
      int barH = mine && m.getIt == UiModel.GetItStage.READY ? (readyFitsOneRow(c, r.w() - 2, m) ? 44 : 66) : 30;
      Rect bar = new Rect(r.x() + 1, r.bottom() - barH, r.w() - 2, barH - 1);
      Rect vp = new Rect(r.x() + 1, r.y() + 1, r.w() - 2, r.h() - barH - 1);
      Canvas s = c.beginScroll("details", vp, v);
      int x = vp.x() + 8;
      int w = vp.w() - 16 - Canvas.SCROLL_GUTTER + 4;
      int y = vp.y() + 8;
      y = picture(s, x, y, w, Math.max(48, Math.min(112, vp.h() * 38 / 100)), e, v);
      s.textFit(x, y, w, e.name, Theme.TEXT, true).shadow();
      y += 12;
      String credit = (e.author == null || e.author.isBlank() ? "" : "by " + e.author + " · ") + Licenses.describe(e.license);
      El page = null;
      if (e.sourceUrl != null && !e.sourceUrl.isBlank()) {
         page = s.buttonLeftOf(x + w, y - 3, 14, "Source page", Icon.LINK, "cat:page", "Open the page this comes from (asks first): " + e.sourceUrl, Paint.Style.GHOST);
      }

      s.textFit(x, y, (page == null ? x + w : page.rect.x() - 6) - x, credit, Theme.TEXT_DIM);
      y += 13;
      if (!e.tags.isEmpty()) {
         int tx = x;
         for (String tag : e.tags) {
            int tw = s.m.width(tag) + 8;
            if (tx + tw > x + w) {
               break;
            }

            Rect t = new Rect(tx, y, tw, 11);
            s.fill(t, 0xFF202A35);
            s.text(tx + 4, y + 2, tag, Theme.TEXT_DIM);
            tx += tw + 3;
         }

         y += 15;
      }

      if (e.description != null && !e.description.isBlank()) {
         y = s.paragraph(x, y, w, e.description, Theme.TEXT_DIM, 4) + 4;
      }

      y = facts(s, x, y, w, e, m);
      if (!m.selectedVersionWarning.isBlank()) {
         List<String> lines = Text.wrap(s.m, m.selectedVersionWarning, w - 22, 4);
         int h = lines.size() * 10 + 8;
         Rect box = new Rect(x, y, w, h);
         s.fill(box, 0x30FFB547);
         s.outline(box, 0x80FFB547);
         s.icon(x + 5, y + 5, Icon.WARN, Theme.AMBER);
         s.paragraph(x + 16, y + 5, w - 22, m.selectedVersionWarning, Theme.AMBER, 4);
         y += h + 6;
      }

      y = materials(s, x, y, w, e, m);
      s.endScroll(y + 6 - vp.y());
      getItBar(c, bar, e, m, v);
   }

   private static int picture(Canvas s, int x, int y, int w, int maxH, CatalogEntry e, ViewState v) {
      int h = Math.max(48, Math.min(maxH, w * 9 / 16));
      Rect box = new Rect(x, y, w, h);
      String kind = e.previews.containsKey(v.previewKind) ? v.previewKind : e.previews.isEmpty() ? null : e.previews.keySet().iterator().next();
      s.fill(box, 0xFF0D1217);
      if (kind == null) {
         s.item(box.x() + (w - 32) / 2, box.y() + (h - 32) / 2 - 6, icon(e), 2);
         s.textAligned(box.x(), box.y() + (h + 32) / 2 - 2, w, "No picture", Theme.TEXT_FAINT, El.Align.CENTER);
      } else {
         El img = s.add(new El(El.Kind.IMAGE, box).textOf("Loading picture..."));
         img.image = e.previews.get(kind);
         img.tooltip = e.name + " (" + kindName(kind) + ")";
      }

      s.outline(box, Theme.CARD_BORDER);
      y += h + 3;
      if (e.previews.size() > 1) {
         int cx = x + w;
         List<String> kinds = new ArrayList<>(e.previews.keySet());
         java.util.Collections.reverse(kinds);
         for (String k : kinds) {
            String label = kindName(k);
            int cw = s.buttonWidth(label, null) - 2;
            cx -= cw;
            s.chip(cx, y, label, k.equals(kind), "cat:preview:" + k, "Show the " + label.toLowerCase(Locale.ROOT) + " picture");
            cx -= 3;
         }

         y += 18;
      } else {
         y += 3;
      }

      return y;
   }

   static String kindName(String kind) {
      return switch (kind) {
         case "iso" -> "3D";
         case "front" -> "Front";
         case "top" -> "Top";
         default -> cap(kind);
      };
   }

   private static int facts(Canvas s, int x, int y, int w, CatalogEntry e, UiModel m) {
      int lw = 62;
      List<String[]> rows = new ArrayList<>();
      rows.add(new String[]{"Size", e.size == null ? "Shown after the download" : e.sizeText() + " blocks (" + e.sizeClass().label.toLowerCase(Locale.ROOT) + ")"});
      rows.add(new String[]{"Difficulty", e.difficulty.isBlank() ? "Not given" : cap(e.difficulty)});
      rows.add(new String[]{"Tested", switch (e.verified) {
         case "gametest" -> "Yes: built and checked in a test world";
         case "design-only" -> "Design checked, not built in a test";
         default -> "Not tested";
      }});
      if (!e.outputPerHour.isEmpty()) {
         List<String> out = new ArrayList<>();
         for (Map.Entry<String, Double> o : e.outputPerHour.entrySet()) {
            out.add(FarmsView.fmt(o.getValue()) + " " + ItemNames.pretty(o.getKey()));
         }

         rows.add(new String[]{"Makes", String.join(", ", out) + " per hour" + ("gametest".equals(e.outputSource) ? " (measured)" : " (estimate)")});
      }

      if (!e.requirements.isEmpty()) {
         rows.add(new String[]{"Needs", String.join(", ", e.requirements)});
      }

      if (e.minecraft != null && !e.minecraft.isBlank()) {
         rows.add(new String[]{"Made for", "Minecraft " + e.minecraft + (m.gameVersion.isBlank() ? "" : " (you play " + m.gameVersion + ")")});
      }

      rows.add(new String[]{"From", e.sourceName == null || e.sourceName.isBlank() ? e.sourceId : e.sourceName});
      for (String[] row : rows) {
         s.text(x, y, row[0], Theme.TEXT_FAINT);
         int color = row[0].equals("Tested") ? ("gametest".equals(e.verified) ? Theme.GREEN : "design-only".equals(e.verified) ? Theme.TEXT : Theme.AMBER) : Theme.TEXT;
         y = s.paragraph(x + lw, y, w - lw, row[1], color, 3) + 1;
      }

      return y + 5;
   }

   private static int materials(Canvas s, int x, int y, int w, CatalogEntry e, UiModel m) {
      s.bold(x, y, "Materials", Theme.TEXT);
      MaterialsCheck.Summary check = m.selectedCheck;
      if (!e.materialsKnown() || check == null) {
         return s.paragraph(x, y + 13, w, e.buildable() ? "Counted after the download: press Get it." : "This entry has no file to build.", Theme.TEXT_DIM, 2);
      }

      if (check.needTotal() == 0) {
         return s.paragraph(x, y + 13, w, "Nothing to gather.", Theme.TEXT_DIM, 1);
      }

      String have = "you have " + check.haveTotal() + " of " + check.needTotal();
      s.textAligned(x, y, w, have, check.allReady() ? Theme.GREEN : Theme.TEXT_DIM, El.Align.RIGHT);
      y += 12;
      s.progress(new Rect(x, y, w, 4), check.readyFraction(), check.allReady() ? Theme.GREEN : Theme.BLUE)
         .tip("Inventory + depot, against what the build needs");
      y += 9;
      for (MaterialsCheck.Row row : check.rows()) {
         s.item(x, y, row.item());
         String count = row.have() + " / " + row.need();
         int color = row.ready() ? Theme.GREEN : row.obtainable() ? Theme.AMBER : Theme.RED;
         int cw = s.m.width(count);
         s.text(x + w - cw, y + 4, count, color);
         String name = cap(ItemNames.pretty(row.item()));
         El label = s.textFit(x + 20, y + 4, w - 26 - cw, name, row.ready() ? Theme.TEXT_DIM : Theme.TEXT);
         String tip = name + ": need " + row.need() + ", " + row.inInventory() + " on you, " + row.inDepot() + " in the depot."
            + (row.ready() ? "" : row.obtainable() ? " I can gather the rest." : " I can't get this by myself: bring it.");
         s.add(new El(El.Kind.ROW, new Rect(x, y, w, 17)).tip(tip));
         label.tooltip = null;
         y += 18;
      }

      if (!check.mustBring().isEmpty()) {
         List<String> names = new ArrayList<>();
         for (String item : check.mustBring()) {
            names.add(ItemNames.pretty(item));
         }

         y = s.paragraph(x, y + 2, w, "You have to bring: " + String.join(", ", names) + ".", Theme.RED, 3);
      }

      return y;
   }

   private static void getItBar(Canvas c, Rect r, CatalogEntry e, UiModel m, ViewState v) {
      c.fill(r, 0xFF18212B);
      c.hline(r.x(), r.y(), r.w(), Theme.CARD_BORDER);
      int x = r.x() + 8;
      int y = r.y() + 6;
      boolean mine = e.key().equals(m.getItKey);
      boolean busyOther = !mine && m.getItKey != null && (m.getIt == UiModel.GetItStage.PREPARING || m.getIt == UiModel.GetItStage.READY);
      if (mine && m.getIt == UiModel.GetItStage.READY) {
         c.textFit(x, y, r.w() - 16, m.getItMessage, Theme.TEXT_DIM);
         int by = y + 13;
         boolean oneRow = readyFitsOneRow(c, r.w(), m);
         // Row 1: Build here, the arrows, Up, Down ... Cancel (right). The rest follows, or goes on row 2 when narrow.
         int limit = c.buttonLeftOf(r.right() - 6, by, 18, "Cancel", null, "getit:cancel", "Forget it: remove the outline, build nothing",
            Paint.Style.DANGER).rect.x() - 6;
         String where = m.getItWhere.isBlank() ? "" : " (" + m.getItWhere + ")";
         int bx = c.button(x, by, 18, "Build here", Icon.CHECK, "getit:build", "Make it a project and start building it inside the yellow outline" + where,
            Paint.Style.PRIMARY).rect.right() + 6;
         bx = nudge(c, bx, by, Icon.LEFT, "left", "Move the outline one block to the left");
         bx = nudge(c, bx, by, Icon.RIGHT, "right", "Move the outline one block to the right");
         bx = nudge(c, bx, by, Icon.UP, "away", "Move the outline one block away from you");
         bx = nudge(c, bx, by, Icon.DOWN, "closer", "Move the outline one block closer to you");
         bx = c.button(bx, by, 18, "Up", null, "getit:move:up", "Move the outline one block up", Paint.Style.GHOST).rect.right() + 2;
         bx = c.button(bx, by, 18, "Down", null, "getit:move:down", "Move the outline one block down", Paint.Style.GHOST).rect.right() + 6;
         if (!oneRow) {
            by += 22;
            bx = x;
         }

         bx = c.button(bx, by, 18, "Turn", Icon.REFRESH, "getit:turn", "Turn it a quarter turn clockwise", Paint.Style.GHOST).rect.right() + 2;
         bx = c.button(bx, by, 18, "Here", Icon.HAND, "getit:here", "Move it to the block you look at", Paint.Style.GHOST).rect.right() + 2;
         c.button(bx, by, 18, "Show me", Icon.EYE, "getit:show", "Close this screen to look at the yellow outline (" + m.keyOpen + " brings you back)",
            Paint.Style.SECONDARY);
         return;
      }

      El get;
      if (mine && m.getIt == UiModel.GetItStage.PREPARING) {
         get = c.button(x, y, 18, "Getting it...", Icon.CLOCK, "getit:start", "Downloading and reading the file", Paint.Style.PRIMARY).enabled(false);
      } else {
         String tip = !e.buildable() ? "This entry has no schematic file to build"
            : !m.inWorld ? "Join a world first"
            : "Download it, compare the materials with what you have, and show where it would go. Nothing is built until you press Build here.";
         get = c.button(x, y, 18, mine && m.getIt == UiModel.GetItStage.FAILED ? "Try again" : "Get it", Icon.DOWN, "getit:start", tip, Paint.Style.PRIMARY);
         get.enabled(e.buildable() && m.inWorld);
      }

      int tx = get.rect.right() + 8;
      String text;
      int color = Theme.TEXT_FAINT;
      if (mine && m.getIt == UiModel.GetItStage.FAILED) {
         text = m.getItMessage;
         color = Theme.RED;
      } else if (mine && m.getIt == UiModel.GetItStage.PREPARING) {
         text = m.getItMessage;
      } else if (busyOther) {
         text = "Busy with " + m.getItName + ".";
         El cancel = c.buttonLeftOf(r.right() - 6, y, 18, "Cancel that", null, "getit:cancel", "Forget " + m.getItName + " (removes its outline)", Paint.Style.GHOST);
         c.textFit(tx, y + 5, cancel.rect.x() - tx - 6, text, Theme.AMBER);
         return;
      } else {
         text = switch (m.selectedFile) {
            case "READY" -> "Downloaded.";
            case "DOWNLOADING", "READING" -> "Downloading...";
            case "FAILED" -> m.selectedFileMessage;
            default -> e.buildable() ? "Downloads a " + kindWord(e) + " file." : "";
         };
         if (m.selectedFile.equals("FAILED")) {
            color = Theme.RED;
         }
      }

      c.textFit(tx, y + 5, r.right() - 8 - tx, text, color);
   }

   /** True when every Get it button fits in one row of a bar this wide (else Turn, Here and Show me go on a second row). */
   private static boolean readyFitsOneRow(Canvas c, int width, UiModel m) {
      int w = 8 + c.buttonWidth("Build here", Icon.CHECK) + 6 + 4 * 20 + c.buttonWidth("Up", null) + 2 + c.buttonWidth("Down", null) + 6
         + c.buttonWidth("Turn", Icon.REFRESH) + 2 + c.buttonWidth("Here", Icon.HAND) + 2 + c.buttonWidth("Show me", Icon.EYE) + 6
         + c.buttonWidth("Cancel", null) + 6;
      return w <= width;
   }

   private static int nudge(Canvas c, int x, int y, Icon icon, String dir, String tip) {
      return c.button(new Rect(x, y, 18, 18), "", icon, "getit:move:" + dir, tip, Paint.Style.GHOST).rect.right() + 2;
   }

   private static String kindWord(CatalogEntry e) {
      String k = e.primaryKind();
      return k == null ? "schematic" : k.equals("litematic") ? "Litematica" : "schematic";
   }

   // ================================================================ sources

   private static void sources(Canvas c, Rect r, UiModel m, ViewState v) {
      c.card(r, 0xFF151C24, Theme.CARD_BORDER);
      int x = r.x() + 8;
      int y = r.y() + 8;
      c.bold(x, y + 3, "Sources", Theme.TEXT);
      c.buttonLeftOf(r.right() - 8, y, 16, "Back", null, "cat:sources", "Back to the picked entry", Paint.Style.GHOST);
      y += 20;
      if (m.catalogProblem != null && !m.catalogProblem.isBlank()) {
         y = c.paragraph(x, y, r.w() - 16, m.catalogProblem, Theme.RED, 3) + 4;
      }

      Rect vp = new Rect(r.x() + 1, y, r.w() - 2, r.bottom() - y - 1);
      Canvas s = c.beginScroll("sources", vp, v);
      int w = vp.w() - 16 - Canvas.SCROLL_GUTTER + 4;
      int sy = vp.y();
      for (UiModel.Source src : m.sources) {
         Icon icon;
         int color;
         switch (src.state()) {
            case "OK" -> {
               icon = Icon.CHECK;
               color = Theme.GREEN;
            }
            case "LOADING" -> {
               icon = Icon.CLOCK;
               color = Theme.BLUE;
            }
            case "SAVED_COPY" -> {
               icon = Icon.CLOCK;
               color = Theme.AMBER;
            }
            case "ERROR" -> {
               icon = Icon.CROSS;
               color = Theme.RED;
            }
            default -> {
               icon = Icon.DOT;
               color = Theme.TEXT_FAINT;
            }
         }

         s.icon(x, sy + 1, icon, color);
         String count = src.count() + (src.count() == 1 ? " entry" : " entries");
         int cw = s.m.width(count);
         s.text(x + w - cw, sy, count, Theme.TEXT_DIM);
         s.textFit(x + 12, sy, w - 12 - cw - 6, src.name(), Theme.TEXT, true);
         sy += 11;
         if (src.message() != null && !src.message().isBlank()) {
            sy = s.paragraph(x + 12, sy, w - 12, src.message(), src.state().equals("ERROR") ? Theme.AMBER : Theme.TEXT_DIM, 3);
         }

         if (src.link() != null && !src.link().isBlank()) {
            s.button(x + 12, sy + 1, 14, "Open page", Icon.LINK, "cat:link:" + src.link(), "Open " + src.link() + " (asks first)", Paint.Style.GHOST);
            sy += 17;
         }

         sy += 7;
      }

      sy = s.paragraph(x, sy, w, "Add your own lists of farms and builds in " + m.sourcesFile + " (one example is in it).", Theme.TEXT_FAINT, 3);
      s.endScroll(sy + 6 - vp.y());
   }

   static String cap(String s) {
      return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }
}
