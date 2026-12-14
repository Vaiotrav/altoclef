package adris.altoclef.smartget;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.util.helpers.StorageHelper;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractFurnaceMenu;

/**
 * On a shared server the nearest furnace may be someone else's. The smelting tasks take whatever is in the output slot
 * and swap out the input and fuel, so they only use a furnace that was empty when the bot first opened it (or one it
 * loaded itself): one holding someone else's things is left alone and another one is used (or placed).
 */
public final class SharedFurnaces {
   private static final Set<BlockPos> ours = new HashSet<>();

   private SharedFurnaces() {
   }

   /**
    * Call while a container is open, before working in it. True when it is not a furnace, or a furnace the bot may use;
    * false when it closed the furnace and marked it so it is not picked again.
    */
   public static boolean mayUseOpen(AltoClef mod) {
      if (!(mod.getPlayer().containerMenu instanceof AbstractFurnaceMenu menu)) {
         return true;
      }

      BlockPos pos = mod.getItemStorage().getLastBlockPosInteraction().orElse(null);
      if (pos == null) {
         return true;
      }

      synchronized (ours) {
         if (ours.contains(pos)) {
            return true;
         }

         boolean empty = !menu.getSlot(AbstractFurnaceMenu.INGREDIENT_SLOT).hasItem()
            && !menu.getSlot(AbstractFurnaceMenu.FUEL_SLOT).hasItem()
            && !menu.getSlot(AbstractFurnaceMenu.RESULT_SLOT).hasItem();
         if (empty) {
            ours.add(pos.immutable());
            return true;
         }
      }

      Debug.logMessage("Leaving the furnace at " + pos.toShortString() + " alone: someone else's things are in it.");
      mod.getBlockScanner().requestBlockUnreachable(pos.immutable(), 0);
      StorageHelper.closeScreen();
      return false;
   }
}
