package altoclef.schemgen.designs.deco;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/** Street lamp: stone foot, dark timber pole, iron-bracketed lantern(s). */
public final class LampPost {
    private LampPost() {
    }

    public static Design small(BlockRegistry reg) {
        Design d = new Design("lamp-post-small", "Lamp Post (small)", "decoration");
        d.family = "lamp-post";
        d.sizeLabel = "small";
        Grid g = new Grid(reg, 2, 5, 1);
        Kit k = new Kit(g, d.id);
        k.set(0, 0, 0, "mossy_stone_brick_wall");
        k.fill(0, 1, 0, 0, 3, 0, "spruce_fence");
        k.set(0, 4, 0, "spruce_fence");
        k.set(1, 4, 0, "spruce_fence");
        k.set(1, 3, 0, lantern(true));
        k.finish();
        d.grid = g;
        d.description = "A single street lantern on a spruce pole with a mossy stone foot. Good along paths and roads.";
        d.tags("light", "path", "village");
        return d;
    }

    /** A taller post on a carved stone foot with a crossbar and a lantern hanging from each end. */
    public static Design large(BlockRegistry reg) {
        Design d = new Design("lamp-post-large", "Lamp Post (double)", "decoration");
        d.family = "lamp-post";
        d.sizeLabel = "double";
        Grid g = new Grid(reg, 3, 6, 1);
        Kit k = new Kit(g, d.id);
        k.set(0, 0, 0, stairs("stone_brick_stairs", "east"));
        k.set(1, 0, 0, "chiseled_stone_bricks");
        k.set(2, 0, 0, stairs("stone_brick_stairs", "west"));
        k.set(1, 1, 0, "mossy_stone_brick_wall");
        k.fill(1, 2, 0, 1, 4, 0, "spruce_fence");
        k.fill(0, 5, 0, 2, 5, 0, "spruce_fence");
        k.set(0, 4, 0, lantern(true));
        k.set(2, 4, 0, lantern(true));
        k.finish();
        d.grid = g;
        d.description = "A tall street lamp on a carved stone foot, with a crossbar and a lantern at each end. Good at "
                + "crossroads, squares and gateways.";
        d.tags("light", "path", "square", "village");
        return d;
    }
}
