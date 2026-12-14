package altoclef.schemgen.designs;

import altoclef.schemgen.core.BlockRegistry;
import altoclef.schemgen.core.Design;
import altoclef.schemgen.designs.builds.Blacksmith;
import altoclef.schemgen.designs.builds.Bridge;
import altoclef.schemgen.designs.builds.Chapel;
import altoclef.schemgen.designs.builds.Dock;
import altoclef.schemgen.designs.builds.Gatehouse;
import altoclef.schemgen.designs.builds.Lighthouse;
import altoclef.schemgen.designs.builds.MarketStall;
import altoclef.schemgen.designs.builds.Stable;
import altoclef.schemgen.designs.builds.Watchtower;
import altoclef.schemgen.designs.builds.Well;
import altoclef.schemgen.designs.builds.Windmill;
import altoclef.schemgen.designs.deco.Bench;
import altoclef.schemgen.designs.deco.Boundary;
import altoclef.schemgen.designs.deco.LampPost;
import altoclef.schemgen.designs.deco.Path;
import altoclef.schemgen.designs.farms.IronFarm;
import altoclef.schemgen.designs.farms.KelpFarm;
import altoclef.schemgen.designs.farms.StemFarm;
import altoclef.schemgen.designs.farms.SugarCaneFarm;
import altoclef.schemgen.designs.utility.StorageHall;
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
        out.add(Well.small(reg));
        out.add(Well.large(reg));
        out.add(MarketStall.single(reg));
        out.add(MarketStall.market(reg));
        out.add(Watchtower.build(reg));
        out.add(Lighthouse.build(reg));
        out.add(Chapel.build(reg));
        out.add(Blacksmith.build(reg));
        out.add(StorageHall.small(reg));
        out.add(StorageHall.large(reg));
        out.add(Bridge.shortBridge(reg));
        out.add(Bridge.longBridge(reg));
        out.add(Dock.shortDock(reg));
        out.add(Dock.longDock(reg));
        out.add(Gatehouse.small(reg));
        out.add(Gatehouse.large(reg));
        out.add(Windmill.build(reg));
        out.add(Stable.small(reg));
        out.add(Stable.large(reg));
        out.add(LampPost.small(reg));
        out.add(LampPost.large(reg));
        out.add(Bench.plain(reg));
        out.add(Bench.planters(reg));
        out.add(Bench.table(reg));
        out.add(Boundary.hedgeArch(reg));
        out.add(Boundary.paddockFence(reg));
        out.add(Boundary.gardenWall(reg));
        out.add(Path.cobbled(reg));
        out.add(Path.road(reg));
        out.add(Path.stepping(reg));
        for (Design d : out) d.faceFrontNorth();
        return out;
    }
}
