package adris.altoclef.ui.autopilot.layout;

/**
 * One thing to draw (and maybe click). The layout makes a list of these; the game screen and the PNG mockups draw the
 * same list, so what the mockups show is what the game shows.
 */
public final class El {
   public enum Kind {
      FILL,
      /** Top colour {@link #color} to bottom colour {@link #color2}. */
      GRADIENT,
      /** A 1 px border. */
      OUTLINE,
      TEXT,
      /** Buttons, chips and tabs (see {@link #style}): background, border, optional icon, label. */
      BUTTON,
      /** A clickable row of a list: highlights on hover, or when {@link #selected}. */
      ROW,
      /** {@link #value} 0..1 in {@link #color} on a track. */
      PROGRESS,
      /** An item icon, 16 px (or 32 px with {@link #scale} 2). */
      ITEM,
      /** A {@link Icon} in {@link #color}, {@link #scale} pixels per icon pixel. */
      ICON,
      /** A catalog preview picture ({@link #image}), kept to its aspect ratio; {@link #text} while it loads. */
      IMAGE,
      /** Where the search box goes; {@link #text} is its hint. */
      INPUT,
      /** Scroll bar of the scroll area {@link #id}: {@link #value} is the top as a fraction, {@link #color2} the visible part (per mille). */
      SCROLLBAR,
      /** A key cap ("U", "`") for the tutorial and the footer. */
      KEY
   }

   public enum Align {
      LEFT,
      CENTER,
      RIGHT
   }

   public final Kind kind;
   public Rect rect;
   public String text = "";
   public int color = Theme.TEXT;
   public int color2;
   public String tooltip;
   public String action;
   public boolean enabled = true;
   public boolean selected;
   public Paint.Style style = Paint.Style.SECONDARY;
   public Icon icon;
   public String item;
   public String image;
   public double value;
   /** Only the part inside this is drawn (and clickable); null: everything. */
   public Rect clip;
   public boolean shadow;
   public boolean bold;
   public int scale = 1;
   public Align align = Align.LEFT;
   public String id;

   public El(Kind kind, Rect rect) {
      this.kind = kind;
      this.rect = rect;
   }

   public El tip(String tooltip) {
      this.tooltip = tooltip;
      return this;
   }

   public El act(String action) {
      this.action = action;
      return this;
   }

   public El enabled(boolean enabled) {
      this.enabled = enabled;
      return this;
   }

   public El selected(boolean selected) {
      this.selected = selected;
      return this;
   }

   public El style(Paint.Style style) {
      this.style = style;
      return this;
   }

   public El icon(Icon icon) {
      this.icon = icon;
      return this;
   }

   public El color(int color) {
      this.color = color;
      return this;
   }

   public El bold() {
      this.bold = true;
      return this;
   }

   public El shadow() {
      this.shadow = true;
      return this;
   }

   public El align(Align align) {
      this.align = align;
      return this;
   }

   public El scale(int scale) {
      this.scale = scale;
      return this;
   }

   public El id(String id) {
      this.id = id;
      return this;
   }

   public El textOf(String text) {
      this.text = text == null ? "" : text;
      return this;
   }

   /** Can be clicked now. */
   public boolean clickable() {
      return this.action != null && this.enabled;
   }

   /** The visible part: the rectangle cut to the clip. */
   public Rect visible() {
      if (this.clip == null) {
         return this.rect;
      }

      int x1 = Math.max(this.rect.x(), this.clip.x());
      int y1 = Math.max(this.rect.y(), this.clip.y());
      int x2 = Math.min(this.rect.right(), this.clip.right());
      int y2 = Math.min(this.rect.bottom(), this.clip.bottom());
      return new Rect(x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1));
   }

   public boolean contains(double x, double y) {
      return this.rect.contains(x, y) && (this.clip == null || this.clip.contains(x, y));
   }

   @Override
   public String toString() {
      return this.kind + " " + this.rect + (this.text.isEmpty() ? "" : " '" + this.text + "'") + (this.action == null ? "" : " -> " + this.action);
   }
}
