package adris.altoclef.catalog;

/** How one catalog source is doing, in words for the Catalog screen and {@code @ap catalog sources}. */
public record SourceStatus(String id, String name, Kind kind, State state, String message, int count, String link) {
   public enum Kind {
      LIBRARY,
      LIST,
      GITHUB
   }

   public enum State {
      LOADING,
      OK,
      /** Entries shown from a saved copy: the site could not be asked right now. */
      SAVED_COPY,
      ERROR,
      /** Found, but not used (no open license). */
      NOT_USED,
      OFF
   }

   public SourceStatus loading() {
      return new SourceStatus(this.id, this.name, this.kind, State.LOADING, "Looking online...", this.count, this.link);
   }

   public boolean usable() {
      return this.state == State.OK || this.state == State.SAVED_COPY;
   }
}
