package adris.altoclef.design.gen;

/** The average texture colour of a block (0xRRGGBB), or -1 if unknown. In game it is read from the loaded textures. */
@FunctionalInterface
public interface ColorSource {
   int rgb(String blockId);
}
