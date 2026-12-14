package adris.altoclef.design.gen;

import adris.altoclef.design.BlockGrid;

/**
 * A generated design: the blocks (front = the low-z, north side; it faces the player when placed), how many bottom layers
 * go below ground level, a short name and a one-line description that includes the seed.
 */
public record GenResult(BlockGrid grid, int groundOffset, String name, String description) {
}
