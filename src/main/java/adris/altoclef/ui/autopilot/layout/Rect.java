package adris.altoclef.ui.autopilot.layout;

/** A rectangle in GUI pixels (after the GUI scale). */
public record Rect(int x, int y, int w, int h) {
   public int right() {
      return this.x + this.w;
   }

   public int bottom() {
      return this.y + this.h;
   }

   public int centerY() {
      return this.y + this.h / 2;
   }

   public boolean contains(double px, double py) {
      return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
   }

   public Rect inset(int n) {
      return this.inset(n, n);
   }

   public Rect inset(int dx, int dy) {
      return new Rect(this.x + dx, this.y + dy, Math.max(0, this.w - 2 * dx), Math.max(0, this.h - 2 * dy));
   }

   public Rect withY(int ny) {
      return new Rect(this.x, ny, this.w, this.h);
   }

   public Rect withH(int nh) {
      return new Rect(this.x, this.y, this.w, Math.max(0, nh));
   }

   public Rect withW(int nw) {
      return new Rect(this.x, this.y, Math.max(0, nw), this.h);
   }

   /** The part below {@code dy} pixels from the top. */
   public Rect below(int dy) {
      return new Rect(this.x, this.y + dy, this.w, Math.max(0, this.h - dy));
   }

   public boolean intersects(Rect o) {
      return this.x < o.right() && o.x < this.right() && this.y < o.bottom() && o.y < this.bottom();
   }

   /** True when this rectangle lies completely inside {@code o}. */
   public boolean inside(Rect o) {
      return this.x >= o.x && this.y >= o.y && this.right() <= o.right() && this.bottom() <= o.bottom();
   }
}
