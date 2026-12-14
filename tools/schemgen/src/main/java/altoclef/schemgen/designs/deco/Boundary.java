package altoclef.schemgen.designs.deco;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.core.Grid;
import altoclef.schemgen.designs.Kit;

import static altoclef.schemgen.designs.Kit.*;

/**
 * Hedges, fences and low walls: straight pieces seven blocks long with a way through, to be placed one after another
 * along a garden, a field or a yard.
 */
public final class Boundary {
    private Boundary() {
    }

    /** A clipped hedge, two blocks high, with a gate under an arch of leaves in the middle. */
    public static Design hedgeArch(BlockRegistry reg) {
        Design d = new Design("hedge-arch", "Hedge with Arched Gate", "decoration");
        Grid g = new Grid(reg, 7, 3, 1);
        Kit k = new Kit(g, d.id);
        for (int x = 0; x < 7; x++) {
            if (x == 3) continue;
            k.set(x, 0, 0, leaves("oak_leaves"));
            k.set(x, 1, 0, leaves("oak_leaves"));
        }
        k.set(3, 0, 0, st("spruce_fence_gate", "facing", "south"));
        for (int x = 2; x <= 4; x++) k.set(x, 2, 0, leaves("oak_leaves"));
        k.finish();
        d.grid = g;
        d.description = "A clipped hedge two blocks high with a wooden gate under an arch of leaves. Place several in a "
                + "row to close in a garden.";
        d.tags("hedge", "garden", "gate", "boundary", "village");
        d.note("The leaves are placed so they never wither, even far from any tree trunk.");
        return d;
    }

    /** Post-and-rail fence for a paddock, with a double gate wide enough for horses and carts. */
    public static Design paddockFence(BlockRegistry reg) {
        Design d = new Design("paddock-fence", "Paddock Fence with Gate", "decoration");
        Grid g = new Grid(reg, 7, 2, 1);
        Kit k = new Kit(g, d.id);
        for (int x : new int[]{0, 3, 6}) {
            k.set(x, 0, 0, axis("spruce_log", "y"));
            k.set(x, 1, 0, axis("spruce_log", "y"));
        }
        k.set(1, 0, 0, "spruce_fence");
        k.set(2, 0, 0, "spruce_fence");
        k.set(4, 0, 0, st("spruce_fence_gate", "facing", "south"));
        k.set(5, 0, 0, st("spruce_fence_gate", "facing", "south"));
        k.finish();
        d.grid = g;
        d.description = "A post-and-rail fence with a double gate, wide enough for horses. Animals cannot get over it on their own.";
        d.tags("fence", "farm", "animals", "horses", "gate", "boundary");
        return d;
    }

    /** A low wall of rough stone with a coping, between two gate pillars with lanterns on top. */
    public static Design gardenWall(BlockRegistry reg) {
        Design d = new Design("garden-wall", "Low Garden Wall", "decoration");
        Grid g = new Grid(reg, 7, 3, 1);
        Kit k = new Kit(g, d.id);
        for (int x : new int[]{0, 6}) {
            k.set(x, 0, 0, x == 0 ? "mossy_stone_bricks" : "stone_bricks");
            k.set(x, 1, 0, x == 0 ? "stone_bricks" : "cracked_stone_bricks");
            k.set(x, 2, 0, lantern(false));
        }
        for (int x = 1; x <= 5; x++) {
            k.set(x, 0, 0, k.footStone(x, 0, 0));
            k.set(x, 1, 0, x == 3 ? leaves("oak_leaves")
                    : k.pickSalt(x, 1, 0, 71, "mossy_stone_brick_wall", 2, "stone_brick_wall", 2, "mossy_cobblestone_wall", 1,
                    "cobblestone_wall", 1));
        }
        k.finish();
        d.grid = g;
        d.description = "A low wall of rough stone with a coping and two pillars with lanterns, a little overgrown. "
                + "Good around a garden, a yard or a well.";
        d.tags("wall", "garden", "boundary", "light", "village", "medieval");
        return d;
    }
}
