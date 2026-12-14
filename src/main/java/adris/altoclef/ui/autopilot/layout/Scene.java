package adris.altoclef.ui.autopilot.layout;

import java.util.ArrayList;
import java.util.List;

/** Everything on screen for one frame, in drawing order, plus the scroll areas. */
public final class Scene {
   public record ScrollArea(String id, Rect viewport, int contentHeight, int scroll) {
      public int maxScroll() {
         return Math.max(0, this.contentHeight - this.viewport.h());
      }
   }

   public final List<El> els = new ArrayList<>();
   public final List<ScrollArea> scrolls = new ArrayList<>();
   public Rect panel = new Rect(0, 0, 0, 0);
   public final int width;
   public final int height;

   public Scene(int width, int height) {
      this.width = width;
      this.height = height;
   }

   public El add(El e) {
      this.els.add(e);
      return e;
   }

   /** The top-most clickable element under the mouse, or null. */
   public El hit(double x, double y) {
      for (int i = this.els.size() - 1; i >= 0; i--) {
         El e = this.els.get(i);
         if (e.action != null && e.contains(x, y)) {
            return e.enabled ? e : null;
         }
      }

      return null;
   }

   /** The top-most element under the mouse that has a tooltip or an action (disabled ones too), or null. */
   public El hover(double x, double y) {
      for (int i = this.els.size() - 1; i >= 0; i--) {
         El e = this.els.get(i);
         if ((e.tooltip != null || e.action != null) && e.contains(x, y)) {
            return e;
         }
      }

      return null;
   }

   /** The innermost scroll area under the mouse, or null. */
   public ScrollArea scrollAt(double x, double y) {
      ScrollArea best = null;
      for (ScrollArea a : this.scrolls) {
         if (a.viewport().contains(x, y) && a.maxScroll() > 0 && (best == null || a.viewport().w() * a.viewport().h() < best.viewport().w() * best.viewport().h())) {
            best = a;
         }
      }

      return best;
   }

   public ScrollArea scroll(String id) {
      for (ScrollArea a : this.scrolls) {
         if (a.id().equals(id)) {
            return a;
         }
      }

      return null;
   }

   public El find(El.Kind kind, String id) {
      for (El e : this.els) {
         if (e.kind == kind && id.equals(e.id)) {
            return e;
         }
      }

      return null;
   }

   /** The first element with this action (tests and the tutorial use it). */
   public El byAction(String action) {
      for (El e : this.els) {
         if (action.equals(e.action)) {
            return e;
         }
      }

      return null;
   }
}
