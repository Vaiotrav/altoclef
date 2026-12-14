package adris.altoclef.ui.screen;

import adris.altoclef.commands.GenCommand;
import adris.altoclef.design.gen.CastleGen;
import adris.altoclef.design.gen.GenRequest;
import adris.altoclef.design.gen.HouseGen;
import adris.altoclef.design.gen.Picture;
import adris.altoclef.design.gen.StatueGen;
import adris.altoclef.design.gen.StatuePalettes;
import adris.altoclef.design.gen.Style;
import adris.altoclef.project.GenState;
import adris.altoclef.project.Projects;
import adris.altoclef.project.SkinSource;
import adris.altoclef.ui.CommandDispatch;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * H screen, Generate tab: pick a wall, house, tower, castle or statue, set it up with buttons, put it where you look,
 * see a picture of it, move it, try another seed, and confirm it. Every action runs a {@code @gen} or {@code @schem}
 * command, so it works the same as typing it.
 */
public class GenerateScreen extends Screen {
   private static final int MARGIN = 6;
   private static final int ROW = 22;
   // Remembered between openings: the settings of each kind, and which kind and view were shown.
   private static final Map<GenRequest.Kind, GenRequest> SETTINGS = new EnumMap<>(GenRequest.Kind.class);
   private static GenRequest.Kind kind;
   private static boolean topView;
   private int leftW;
   private int rightX;
   private int rightW;
   private int infoY;
   private int pictureY;
   private int pictureBottom;
   private int summaryY;
   private boolean hadPending;
   private String seenSource = "";
   private boolean wasBusy;
   private final List<String> skins = new ArrayList<>();

   public GenerateScreen() {
      super(Component.literal("AltoClef - Generate"));
   }

   private static GenRequest current() {
      if (kind == null) {
         GenRequest last = GenState.last;
         kind = last != null ? last.kind : GenRequest.Kind.WALL;
      }

      return SETTINGS.computeIfAbsent(kind, k -> {
         GenRequest last = GenState.last;
         return last != null && last.kind == k ? last.copy() : GenRequest.defaults(k, GenCommand.randomSeed());
      });
   }

   private Button button(String label, int x, int y, int w, String tooltip, Runnable action) {
      return this.addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).tooltip(Tooltip.create(Component.literal(tooltip)))
         .build());
   }

   private void changed() {
      current().fit();
      this.rebuildWidgets();
   }

   @Override
   protected void init() {
      this.labels.clear();
      this.leftW = Math.max(180, Math.min((int)(this.width * 0.46), this.width - 220));
      this.rightX = MARGIN * 2 + this.leftW;
      this.rightW = this.width - this.rightX - MARGIN;
      GenRequest r = current();
      int y = ScreenTabs.addRow(this::addRenderableWidget, ScreenTabs.Tab.GENERATE, MARGIN, MARGIN, this.leftW);
      // What to make.
      GenRequest.Kind[] kinds = GenRequest.Kind.values();
      int kw = (this.leftW - (kinds.length - 1) * 2) / kinds.length;
      for (int i = 0; i < kinds.length; i++) {
         GenRequest.Kind k = kinds[i];
         String label = Character.toUpperCase(k.word.charAt(0)) + k.word.substring(1);
         Button b = this.button(k == kind ? "[" + label + "]" : label, MARGIN + i * (kw + 2), y, i == kinds.length - 1 ? this.leftW - i * (kw + 2) : kw,
            switch (k) {
               case WALL -> "A castle wall: plinth, buttresses, arrow slits, walkway and battlements";
               case HOUSE -> "A timber-framed house: stone ground floor, white upper floors, steep roof, furnished";
               case TOWER -> "A round tower with a cone roof, floors, ladder and windows";
               case CASTLE -> "Four corner towers, curtain walls, a gatehouse and a keep";
               case STATUE -> "A statue of a player's skin on a pedestal, in blocks that match the colours";
            }, () -> {
               kind = k;
               this.rebuildWidgets();
            });
         b.active = k != kind;
      }

      y += ROW + 2;
      switch (r.kind) {
         case WALL -> {
            y = this.numberRow("Length", r.a, y, v -> r.a = v, 1, 8);
            y = this.numberRow("Height", r.b, y, v -> r.b = v, 1, 4);
            y = this.styleRow(r, y, Style.NAMES);
            this.button("Lanterns: " + (r.lanterns ? "on" : "off"), MARGIN, y, this.leftW, "Lanterns on the walkway railing and along the face", () -> {
               r.lanterns = !r.lanterns;
               this.changed();
            });
            y += ROW;
         }
         case HOUSE -> {
            y = this.numberRow("Width", r.a, y, v -> r.a = v, 1, 4);
            y = this.numberRow("Depth", r.b, y, v -> r.b = v, 1, 4);
            y = this.numberRow("Floors", r.c, y, v -> r.c = v, 1, 0);
            y = this.styleRow(r, y, HouseGen.STYLES);
         }
         case TOWER -> {
            y = this.numberRow("Radius", r.a, y, v -> r.a = v, 1, 0);
            y = this.numberRow("Height", r.b, y, v -> r.b = v, 1, 4);
            y = this.styleRow(r, y, Style.NAMES);
         }
         case CASTLE -> {
            int b3 = (this.leftW - 4) / 3;
            this.button(r.a == 32 ? "[Small]" : "Small", MARGIN, y, b3, "32 x 32 blocks", () -> {
               r.a = 32;
               this.changed();
            });
            this.button(r.a == CastleGen.DEFAULT_SIZE ? "[Medium]" : "Medium", MARGIN + b3 + 2, y, b3, CastleGen.DEFAULT_SIZE + " x " + CastleGen.DEFAULT_SIZE
               + " blocks", () -> {
               r.a = CastleGen.DEFAULT_SIZE;
               this.changed();
            });
            this.button(r.a == 56 ? "[Large]" : "Large", MARGIN + 2 * (b3 + 2), y, this.leftW - 2 * (b3 + 2), "56 x 56 blocks", () -> {
               r.a = 56;
               this.changed();
            });
            y += ROW;
            y = this.numberRow("Size", r.a, y, v -> r.a = v, 2, 8);
            y = this.styleRow(r, y, Style.NAMES);
         }
         case STATUE -> {
            this.loadSkins();
            String skin = r.skin;
            this.button("Skin: " + skin, MARGIN, y, this.leftW, "Whose skin: you (me), players in the game, or pictures in " + SkinSource.dir().getPath()
               + " (64x64 PNG skins). Click for the next one.", () -> {
               int i = this.skins.indexOf(r.skin);
               r.skin = this.skins.get((i + 1) % this.skins.size());
               this.changed();
            });
            y += ROW;
            int half = (this.leftW - 2) / 2;
            this.button("Scale: " + StatueGen.scaleText(r.scale) + " (" + StatueGen.figureSize(r.scale)[1] + " tall)", MARGIN, y, half,
               "Blocks per skin pixel: 1 makes it 32 blocks tall", () -> {
                  r.scale = next(StatueGen.SCALES, r.scale);
                  this.changed();
               });
            this.button("Pose: " + r.pose, MARGIN + half + 2, y, this.leftW - half - 2, "stand: arms down; wave: right arm up", () -> {
               r.pose = r.pose.equals("stand") ? "wave" : "stand";
               this.changed();
            });
            y += ROW;
            this.button("Palette: " + r.palette, MARGIN, y, half, "natural: stone, wood and sheep wool the bot can gather itself; terracotta, wool, concrete: "
               + "all colours (bring dyed blocks yourself); all: everything", () -> {
               r.palette = next(StatuePalettes.NAMES, r.palette);
               this.changed();
            });
            this.button("Dither: " + (r.dither ? "on" : "off"), MARGIN + half + 2, y, this.leftW - half - 2, "Mix two blocks in a fine pattern where no block "
               + "matches a colour well", () -> {
               r.dither = !r.dither;
               this.changed();
            });
            y += ROW;
            this.button("Arms: " + (r.slim == null ? "from the skin" : r.slim ? "slim" : "wide"), MARGIN, y, this.leftW, "Slim (3 wide) or wide (4 wide) "
               + "arms; usually the skin says", () -> {
               r.slim = r.slim == null ? Boolean.TRUE : r.slim ? Boolean.FALSE : null;
               this.changed();
            });
            y += ROW;
         }
      }

      if (r.kind != GenRequest.Kind.STATUE) {
         int bw = 90;
         this.button("New seed", MARGIN + this.leftW - bw, y, bw, "Another random variation of the same design", () -> {
            r.seed = GenCommand.randomSeed();
            this.changed();
         });
         y += ROW;
      }

      this.summaryY = y + 2;
      y += 26;
      this.addRenderableWidget(Button.builder(Component.literal("Place where I look").withStyle(ChatFormatting.GREEN), b -> CommandDispatch.run("gen "
            + current().words()))
         .bounds(MARGIN, y, this.leftW, 20)
         .tooltip(Tooltip.create(Component.literal("Make it and put it where you looked when you opened this screen, front toward you (@gen "
            + current().words() + "). Then check it, move it and confirm it on the right.")))
         .build());
      this.initRightPanel();
   }

   private interface IntSetter {
      void set(int value);
   }

   /** "Label 24  [-big] [-1] [+1] [+big]" */
   private int numberRow(String label, int value, int y, IntSetter set, int small, int big) {
      int bw = 26;
      int count = big > 0 ? 4 : 2;
      int x = MARGIN + this.leftW - count * (bw + 2) + 2;
      if (big > 0) {
         this.button("-" + big, x, y, bw, label + " -" + big, () -> {
            set.set(value - big);
            this.changed();
         });
         x += bw + 2;
      }

      this.button("-" + small, x, y, bw, label + " -" + small, () -> {
         set.set(value - small);
         this.changed();
      });
      x += bw + 2;
      this.button("+" + small, x, y, bw, label + " +" + small, () -> {
         set.set(value + small);
         this.changed();
      });
      x += bw + 2;
      if (big > 0) {
         this.button("+" + big, x, y, bw, label + " +" + big, () -> {
            set.set(value + big);
            this.changed();
         });
      }

      this.labels.add(new Label(label + ": " + value, MARGIN + 2, y + 6));
      return y + ROW;
   }

   private record Label(String text, int x, int y) {
   }

   private final List<Label> labels = new ArrayList<>();

   private int styleRow(GenRequest r, int y, String[] styles) {
      this.button("Style: " + r.style.replace('_', ' '), MARGIN, y, this.leftW, "Click for the next style: " + String.join(", ", styles).replace('_', ' '), () -> {
         r.style = next(styles, r.style);
         this.changed();
      });
      return y + ROW;
   }

   private static String next(String[] options, String current) {
      for (int i = 0; i < options.length; i++) {
         if (options[i].equals(current)) {
            return options[(i + 1) % options.length];
         }
      }

      return options[0];
   }

   private static double next(double[] options, double current) {
      for (int i = 0; i < options.length; i++) {
         if (options[i] == current) {
            return options[(i + 1) % options.length];
         }
      }

      return options[1];
   }

   private void loadSkins() {
      this.skins.clear();
      this.skins.add("me");
      for (String f : SkinSource.files()) {
         if (!this.skins.contains(f)) {
            this.skins.add(f);
         }
      }

      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener conn = mc.getConnection();
      if (conn != null) {
         String me = mc.getUser().getName();
         for (PlayerInfo info : conn.getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (!name.equalsIgnoreCase(me) && this.skins.stream().noneMatch(name::equalsIgnoreCase) && this.skins.size() < 40) {
               this.skins.add(name);
            }
         }
      }

      if (!this.skins.contains(current().skin)) {
         this.skins.add(1, current().skin);
      }
   }

   private void initRightPanel() {
      int x = this.rightX;
      int w = this.rightW;
      Projects.Placement pending = Projects.get().pending();
      this.hadPending = pending != null;
      this.seenSource = pending == null ? "" : pending.source;
      this.wasBusy = GenState.busy;
      this.infoY = MARGIN;
      int bottom = this.height - MARGIN - 20;
      if (pending != null) {
         int b2 = (w - 2) / 2;
         this.addRenderableWidget(Button.builder(Component.literal("Confirm").withStyle(ChatFormatting.GREEN), b -> CommandDispatch.run("gen confirm"))
            .bounds(x, bottom, b2, 20).tooltip(Tooltip.create(Component.literal("Keep it: make it a project (@gen confirm); then Gather and Build it in the "
               + "Projects tab"))).build());
         this.addRenderableWidget(Button.builder(Component.literal("Cancel").withStyle(ChatFormatting.RED), b -> CommandDispatch.run("gen cancel"))
            .bounds(x + b2 + 2, bottom, w - b2 - 2, 20).tooltip(Tooltip.create(Component.literal("Drop it (@gen cancel)"))).build());
         int b4 = (w - 6) / 4;
         int y = bottom - ROW;
         this.button("Up", x, y, b4, "Move it 1 block up (@schem nudge up)", () -> CommandDispatch.run("schem nudge up"));
         this.button("Down", x + b4 + 2, y, b4, "Move it 1 block down (@schem nudge down)", () -> CommandDispatch.run("schem nudge down"));
         this.button("Here", x + 2 * (b4 + 2), y, b4, "Move it to where you looked when you opened this screen (@schem here)", () -> CommandDispatch.run(
            "schem here"));
         this.button("Rotate", x + 3 * (b4 + 2), y, w - 3 * (b4 + 2), "Turn it 90 degrees clockwise (@schem rotate)", () -> CommandDispatch.run("schem rotate"));
         y -= ROW;
         this.button("Forward", x, y, b4, "1 block away from you (@schem nudge forward)", () -> CommandDispatch.run("schem nudge forward"));
         this.button("Back", x + b4 + 2, y, b4, "1 block toward you (@schem nudge back)", () -> CommandDispatch.run("schem nudge back"));
         this.button("Left", x + 2 * (b4 + 2), y, b4, "1 block to your left (@schem nudge left)", () -> CommandDispatch.run("schem nudge left"));
         this.button("Right", x + 3 * (b4 + 2), y, w - 3 * (b4 + 2), "1 block to your right (@schem nudge right)", () -> CommandDispatch.run(
            "schem nudge right"));
         y -= ROW;
         boolean gen = "gen".equals(pending.kind);
         if (gen) {
            boolean statue = pending.source.startsWith("gen statue");
            this.button(topView ? "From above" : "Front", x, y, b2, "Picture: the front (as you see it when placing) or the view from above (front at the "
               + "bottom)", () -> {
               topView = !topView;
               this.rebuildWidgets();
            });
            Button again = this.button("New seed", x + b2 + 2, y, w - b2 - 2, "The same design with another random seed, in the same spot (@gen again)",
               () -> CommandDispatch.run("gen again"));
            again.active = !statue;
         }

         this.pictureY = this.infoY + 34;
         this.pictureBottom = y - 4 - 40;
      } else {
         this.pictureY = this.infoY + 34;
         this.pictureBottom = bottom;
      }
   }

   @Override
   public void tick() {
      super.tick();
      Projects.Placement pending = Projects.get().pending();
      String source = pending == null ? "" : pending.source;
      if (pending != null != this.hadPending || !source.equals(this.seenSource) || GenState.busy != this.wasBusy) {
         this.rebuildWidgets();
      }
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g) {
      GenRequest r = current();
      for (Label label : this.labels) {
         g.text(this.font, label.text(), label.x(), label.y(), 0xFFFFFFFF);
      }

      String summary = r.summary() + (r.kind == GenRequest.Kind.STATUE ? "" : ", seed " + r.seed);
      int sy = this.summaryY;
      for (FormattedCharSequence line : this.font.split(Component.literal(summary), this.leftW)) {
         if (sy < this.summaryY + 22) {
            g.text(this.font, line, MARGIN, sy, 0xFFE0E0A0);
         }

         sy += 10;
      }

      if (this.rightW >= 80) {
         this.extractRight(g);
      }

      super.extractRenderState(g);
   }

   private void extractRight(GuiGraphicsExtractor g) {
      int x = this.rightX;
      int w = this.rightW;
      Projects.Placement pending = Projects.get().pending();
      GenState.Made made = GenState.forPending();
      List<String> text = new ArrayList<>();
      int color = 0xFFE0E0E0;
      if (GenState.busy) {
         text.add("Making it...");
         color = 0xFFFFFF80;
      } else if (pending == null) {
         text.add("Set it up on the left, then Place where I look. A picture shows here, a yellow outline in the world; move it, try other seeds, then "
            + "Confirm. Then Gather and Build it in the Projects tab.");
      } else if (made == null) {
         text.add("Placing " + pending.name + " (" + pending.sizeText() + "). Confirm keeps it; Cancel drops it. "
            + ("gen".equals(pending.kind) ? "" : "It's a schematic file: the Projects tab has all its controls."));
         color = 0xFFFFD23F;
      } else {
         text.add("Placing " + made.description() + ": " + pending.sizeText() + ", " + made.blocks() + " blocks, at " + pending.x + " " + pending.y + " "
            + pending.z + ".");
         color = 0xFFFFD23F;
      }

      int y = this.infoY;
      for (String t : text) {
         for (FormattedCharSequence line : this.font.split(Component.literal(t), w)) {
            if (y < this.pictureY - 2) {
               g.text(this.font, line, x, y, color);
            }

            y += 10;
         }
      }

      if (made != null && !GenState.busy) {
         int mY = this.pictureBottom + 4;
         String needs = "Needs: " + String.join(", ", made.materials());
         for (FormattedCharSequence line : this.font.split(Component.literal(needs), w)) {
            if (mY < this.pictureBottom + 40) {
               g.text(this.font, line, x, mY, 0xFFC0C0C0);
            }

            mY += 10;
         }

         this.picture(g, topView ? made.top() : made.front(), x, this.pictureY, w, this.pictureBottom - this.pictureY);
      }
   }

   /** Draw a picture as big as fits, one square per block. */
   private void picture(GuiGraphicsExtractor g, Picture pic, int x, int y, int w, int h) {
      if (pic == null || w < 8 || h < 8) {
         return;
      }

      g.fill(x, y, x + w, y + h, 0x60000000);
      int scale = Math.max(1, Math.min(w / pic.width(), h / pic.height()));
      int step = 1;
      while (pic.width() / step > w || pic.height() / step > h) {
         step++;
      }

      int cols = pic.width() / step;
      int rows = pic.height() / step;
      int ox = x + (w - cols * scale) / 2;
      int oy = y + (h - rows * scale) / 2;
      for (int j = 0; j < rows; j++) {
         int runStart = 0;
         int runColor = pic.at(0, j * step);
         for (int i = 1; i <= cols; i++) {
            int c = i < cols ? pic.at(i * step, j * step) : Integer.MIN_VALUE;
            if (c != runColor) {
               if (runColor != Picture.EMPTY) {
                  g.fill(ox + runStart * scale, oy + j * scale, ox + i * scale, oy + (j + 1) * scale, 0xFF000000 | runColor);
               }

               runStart = i;
               runColor = c;
            }
         }
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
