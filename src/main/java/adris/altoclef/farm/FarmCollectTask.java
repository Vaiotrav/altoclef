package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.depot.StorageSources;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.Slot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * {@code @farm collect}: up to the collection room (by the access ladder), every farm chest shift-clicked into the
 * inventory (one slot kept free), then everything taken stored in the depot (or the bank chest); again while the
 * chests still had more when the inventory filled. Baritone may not break or place blocks in the farm meanwhile, so
 * it goes in and out by the ladder.
 */
public class FarmCollectTask extends Task {
   private static final long OPEN_TIMEOUT_MS = 20_000L;
   private static final int MAX_ROUNDS = 12;
   private final Map<Item, Integer> taken = new LinkedHashMap<>();
   private final Set<Item> kinds = new HashSet<>();
   private final Set<BlockPos> emptied = new HashSet<>();
   private int takenThisRound;
   private int round;
   private boolean storing;
   private boolean more;
   private Task store;
   private BlockPos opening;
   private long openingSinceMs;
   private int ticksOpen;
   private int ticksSinceClick;
   private boolean finished;
   private String failure;
   private final FarmTrips.Trip trip = new FarmTrips.Trip();

   /** Why it stopped early, or null. */
   public String failure() {
      return this.failure;
   }

   /** What it moved, e.g. "1530 gunpowder, 12 arrow" (empty if nothing). */
   public String summary() {
      List<Map.Entry<Item, Integer>> list = new ArrayList<>(this.taken.entrySet());
      list.sort((a, b) -> b.getValue() - a.getValue());
      List<String> parts = new ArrayList<>();
      for (Map.Entry<Item, Integer> e : list) {
         if (parts.size() == 5) {
            parts.add("...");
            break;
         }

         parts.add(e.getValue() + " " + new ItemStack(e.getKey()).getHoverName().getString().toLowerCase(Locale.ROOT));
      }

      return String.join(", ", parts);
   }

   public int total() {
      int n = 0;
      for (int v : this.taken.values()) {
         n += v;
      }

      return n;
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      // The way in and out is the ladder: no digging through the farm or building in it.
      FarmSite.site().ifPresent(site -> FarmTrips.protect(mod, site.design()));
      this.taken.clear();
      this.kinds.clear();
      this.emptied.clear();
      this.takenThisRound = 0;
      this.round = 0;
      this.storing = false;
      this.more = false;
      this.store = null;
      this.opening = null;
      this.finished = false;
      this.failure = null;
   }

   @Override
   protected void onStop(Task interruptTask) {
      StorageHelper.closeScreen();
      AltoClef.getInstance().getBehaviour().pop();
   }

   private void fail(String message) {
      this.failure = message;
      this.finished = true;
      StorageHelper.closeScreen();
   }

   private static int freeSlots(AltoClef mod) {
      int free = 0;
      for (int i = 0; i < 36; i++) {
         if (mod.getPlayer().getInventory().getItem(i).isEmpty()) {
            free++;
         }
      }

      return free;
   }

   private boolean isOpen(AltoClef mod, BlockPos chest) {
      if (!(mod.getPlayer().containerMenu instanceof ChestMenu)) {
         return false;
      }

      Optional<BlockPos> last = mod.getItemStorage().getLastBlockPosInteraction();
      return last.isPresent() && last.get().equals(chest);
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      this.ticksSinceClick++;
      if (this.finished) {
         return null;
      }

      FarmSite.Site site = FarmSite.site().orElse(null);
      if (site == null) {
         this.fail("No farm site in this world.");
         return null;
      }

      CreeperFarmDesign d = site.design();
      if (this.storing) {
         return this.storeTick(mod);
      }

      BlockPos chest = null;
      for (BlockPos c : d.chests()) {
         if (!this.emptied.contains(c)) {
            chest = c;
            break;
         }
      }

      if (chest == null || freeSlots(mod) <= 1) {
         StorageHelper.closeScreen();
         if (chest != null && this.takenThisRound == 0) {
            this.fail("Your inventory is full: make room (" + mod.getModSettings().getCommandPrefix() + "deposit) and collect again.");
            return null;
         }

         this.more = chest != null;
         if (this.takenThisRound > 0 && !FarmTrips.ladderBuilt(site, d)) {
            // No way down but flying or breaking out (and Baritone may not touch the farm): leave it with the player.
            String p = mod.getModSettings().getCommandPrefix();
            this.fail("took " + this.summary() + " into your inventory, but without the ladder from the sea the bot can't take it down to the depot ("
               + p + "farm build builds that ladder). Take it down yourself.");
            return null;
         }

         if (this.takenThisRound > 0) {
            this.storing = true;
         } else {
            this.finished = true;
         }

         return null;
      }

      if (this.isOpen(mod, chest)) {
         this.loot(mod, chest);
         return null;
      }

      this.ticksOpen = 0;
      if (!FarmTrips.reachable(mod, site, d)) {
         this.fail(FarmTrips.unreachable(mod, site));
         return null;
      }

      if (!FarmTrips.inFarm(mod, d) || mod.getPlayer().position().distanceTo(Vec3.atCenterOf(d.roomSpot())) > 8.0) {
         this.setDebugState("Going to the farm's collection room");
         this.opening = null;
         Task go = this.trip.toward(mod, d, d.roomSpot());
         if (go == null) {
            this.fail(this.trip.failure());
         }

         return go;
      }

      long now = System.currentTimeMillis();
      if (!chest.equals(this.opening)) {
         this.opening = chest;
         this.openingSinceMs = now;
      } else if (now - this.openingSinceMs > OPEN_TIMEOUT_MS) {
         // Can't open this one (blocked, or not a chest): skip it.
         this.emptied.add(chest);
         this.opening = null;
         return null;
      }

      if (!mod.getWorld().getBlockState(chest).hasBlockEntity()) {
         this.emptied.add(chest);
         return null;
      }

      this.setDebugState("Opening the farm chest at " + chest.toShortString());
      return new InteractWithBlockTask(chest);
   }

   /** Shift-click the next stack out of the open chest; the chest is done when nothing is left in it. */
   private void loot(AltoClef mod, BlockPos chest) {
      this.ticksOpen++;
      this.opening = null;
      if (this.ticksOpen < 4 || this.ticksSinceClick < 2 || !mod.getSlotHandler().canDoSlotAction()) {
         return;
      }

      ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
      if (!cursor.isEmpty()) {
         mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false).ifPresent(slot -> {
            mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.PICKUP);
            this.ticksSinceClick = 0;
         });
         return;
      }

      int containerSlots = mod.getPlayer().containerMenu.slots.size() - 36;
      for (int i = 0; i < containerSlots; i++) {
         ItemStack stack = mod.getPlayer().containerMenu.getSlot(i).getItem();
         if (!stack.isEmpty()) {
            Slot slot = Slot.getFromCurrentScreen(i);
            if (slot != null) {
               this.setDebugState("Taking " + stack.getCount() + " " + stack.getHoverName().getString() + " out of the farm chest");
               this.taken.merge(stack.getItem(), stack.getCount(), Integer::sum);
               this.kinds.add(stack.getItem());
               this.takenThisRound += stack.getCount();
               mod.getSlotHandler().clickSlot(slot, 0, ContainerInput.QUICK_MOVE);
               this.ticksSinceClick = 0;
               return;
            }
         }
      }

      // Empty (both halves of a double chest show here, so its other half will be empty too).
      this.emptied.add(chest);
      StorageHelper.closeScreen();
   }

   private Task storeTick(AltoClef mod) {
      if (this.store == null) {
         this.store = StorageSources.storeTask(mod, this.kinds.toArray(Item[]::new));
         if (this.store == null) {
            String p = mod.getModSettings().getCommandPrefix();
            this.fail("Nowhere to put the farm loot: set up a depot (" + p + "depot set, among your chests) or a furnace bank. It stays in your inventory.");
            return null;
         }
      }

      if (!this.store.isFinished()) {
         this.setDebugState("Putting the farm loot in " + StorageSources.storeName(mod));
         return this.store;
      }

      this.store = null;
      this.storing = false;
      if (this.more && ++this.round < MAX_ROUNDS) {
         // The inventory filled before the chests were empty: go back for the rest.
         this.emptied.clear();
         this.takenThisRound = 0;
         this.more = false;
      } else {
         this.finished = true;
      }

      return null;
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof FarmCollectTask;
   }

   @Override
   protected String toDebugString() {
      return "Emptying the creeper farm's chests into the depot";
   }
}
