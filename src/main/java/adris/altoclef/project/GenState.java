package adris.altoclef.project;

import adris.altoclef.design.gen.GenRequest;
import adris.altoclef.design.gen.Picture;
import java.util.List;

/** Shared between {@code @gen} and the H screen's Generate tab: the settings and the last design made. */
public final class GenState {
   /** The last request, for "again" (a new seed) and as the screen's starting settings. */
   public static volatile GenRequest last;
   /** The design just made: its pictures and biggest materials, while it is the design being placed. */
   public static volatile Made made;
   /** True while a design is being generated. */
   public static volatile boolean busy;

   public record Made(String source, String name, String description, Picture front, Picture top, int blocks, List<String> materials) {
   }

   private GenState() {
   }

   /** The made design if it is the one being placed now. */
   public static Made forPending() {
      Projects.Placement pending = Projects.get().pending();
      Made m = made;
      return pending != null && m != null && "gen".equals(pending.kind) && m.source.equals(pending.source) ? m : null;
   }
}
