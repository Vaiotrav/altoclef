package altoclef.schemgen.designs;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.designs.deco.LampPost;
import altoclef.schemgen.designs.farms.IronFarm;
import altoclef.schemgen.designs.farms.KelpFarm;
import altoclef.schemgen.designs.farms.StemFarm;
import altoclef.schemgen.designs.farms.SugarCaneFarm;
import altoclef.schemgen.designs.utility.TradingHall;

import java.util.ArrayList;
import java.util.List;

/** Every design in the library, in catalogue order (farms, utility, builds, decorations). */
public final class Library {
    private Library() {
    }

    public static List<Design> all(BlockRegistry reg) {
        List<Design> out = new ArrayList<>();
        out.add(IronFarm.basic(reg));
        out.add(SugarCaneFarm.build(reg));
        out.add(StemFarm.pumpkin(reg));
        out.add(StemFarm.melon(reg));
        out.add(KelpFarm.build(reg));
        out.add(TradingHall.build(reg));
        out.add(LampPost.small(reg));
        for (Design d : out) d.faceFrontNorth();
        return out;
    }
}
