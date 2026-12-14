package adris.altoclef.autopilot.core.state;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A block position without Minecraft classes (saved in JSON). */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class Pos {
   public int x;
   public int y;
   public int z;

   public Pos() {
   }

   public Pos(int x, int y, int z) {
      this.x = x;
      this.y = y;
      this.z = z;
   }

   public double distanceTo(double ox, double oy, double oz) {
      double dx = this.x + 0.5 - ox;
      double dy = this.y + 0.5 - oy;
      double dz = this.z + 0.5 - oz;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   @Override
   public boolean equals(Object o) {
      return o instanceof Pos p && p.x == this.x && p.y == this.y && p.z == this.z;
   }

   @Override
   public int hashCode() {
      return (this.x * 31 + this.y) * 31 + this.z;
   }

   @Override
   public String toString() {
      return this.x + " " + this.y + " " + this.z;
   }
}
