package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.plan.ItemCategory;
import adris.altoclef.depot.plan.KeepPlanner;
import adris.altoclef.depot.plan.SortPlanner;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasks.InteractWithBlockTask;
import adris.altoclef.tasks.construction.DestroyBlockTask;
import adris.altoclef.tasks.construction.PlaceBlockTask;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.WorldHelper;
import baritone.api.utils.input.Input;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * {@code @depot sort}: gives every depot container a category ({@link ItemCategory}), moves items to the containers of
 * their category, and puts a sign on top of each stack of containers saying what it holds.
 *
 * <ol>
 *   <li>Opens the containers it has never seen, so it knows what everything holds.</li>
 *   <li>Decides the categories ({@link SortPlanner}: labels are sticky, so sorting again moves nothing). If the depot is
 *   too small it adds double chests first ({@code depotAutoExpand}).</li>
 *   <li>Stores your inventory (except the keep-list), each item in its own section.</li>
 *   <li>Takes misplaced items out of their container and stores them in the right one, round after round.</li>
 *   <li>Signs: a standing sign on top of each stack (a stack 2 high gets a temporary block to stand on, removed again).
 *   Signs you wrote yourself are left alone.</li>
 * </ol>
 * Stopping halfway is safe: running it again carries on.
 */
public class DepotSortTask extends Task {
   private static final long LABEL_TIMEOUT_MS = 90_000L;
   private static final int MAX_MOVE_ROUNDS = 40;
   private static final Block[] SCAFFOLD = {Blocks.COBBLESTONE, Blocks.DIRT, Blocks.COBBLED_DEEPSLATE, Blocks.NETHERRACK};

   private enum Phase {
      APPROACH,
      CLEANUP,
      SCAN,
      PLAN,
      EXPAND,
      STORE,
      MOVE_TAKE,
      MOVE_STORE,
      FINAL_STORE,
      LABEL,
      DONE
   }

   private enum Step {
      CHECK,
      BREAK,
      SIGNS,
      STAND,
      PLACE,
      EDIT,
      CLEANUP
   }

   /** One sign: on top of the highest container of a stack. */
   private static final class LabelJob {
      final BlockPos top;
      final BlockPos sign;
      final String[] lines;
      Step step = Step.CHECK;
      BlockPos stand;
      BlockPos scaffold;
      boolean scaffoldPlaced;
      /** The step block is in the depot's temp-block list (so a cut-short sort removes it next time). */
      boolean tempRecorded;
      long startMs;
      int waitTicks;

      LabelJob(BlockPos top, String[] lines) {
         this.top = top;
         this.sign = top.above();
         this.lines = lines;
      }
   }

   private Phase phase;
   private Task sub;
   private boolean finished;
   private String failure;
   private boolean expanded;
   private int shortSlots;
   private int labelled;
   private int sections;
   private int movedStacks;
   private int moveRounds;
   private boolean roundStarted;
   private int lastMisplaced;
   private final Set<Depot.Box> takenThisRound = Collections.newSetFromMap(new IdentityHashMap<>());
   private List<LabelJob> labels;
   private LabelJob job;
   private int signsPlaced;
   private int signsKept;
   private final List<String> skipped = new ArrayList<>();
   private boolean triedDepotSigns;
   private boolean inventoryTooFull;

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(ItemHelper.WOOD_SIGN);
      this.phase = Phase.APPROACH;
      this.sub = null;
      this.finished = false;
      this.failure = null;
      this.expanded = false;
      this.shortSlots = 0;
      this.labelled = 0;
      this.sections = 0;
      this.movedStacks = 0;
      this.moveRounds = 0;
      this.roundStarted = false;
      this.lastMisplaced = Integer.MAX_VALUE;
      this.takenThisRound.clear();
      this.labels = null;
      this.job = null;
      this.signsPlaced = 0;
      this.signsKept = 0;
      this.skipped.clear();
      this.triedDepotSigns = false;
      this.inventoryTooFull = false;
      if (!Depot.get().exists()) {
         this.fail(Depot.missingMessage());
      }
   }

   private void fail(String message) {
      this.failure = message;
      this.finished = true;
   }

   public String failure() {
      return this.failure;
   }

   private void stage(String text) {
      this.setDebugState("Sorting the depot: " + text);
      JobJournal.get().progress("sort: " + this.phase.name().toLowerCase(), text);
   }

   /** Run a subtask until it finishes, then go to {@code next} (one idle tick in between, so the old one is stopped). */
   private Task runThen(Supplier<Task> task, Phase next) {
      if (this.sub == null) {
         this.sub = task.get();
      }

      if (!this.sub.isFinished()) {
         return this.sub;
      }

      this.sub = null;
      this.phase = next;
      return null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      if (!Depot.get().exists()) {
         this.fail(Depot.missingMessage());
         return null;
      }

      switch (this.phase) {
         case APPROACH:
            // Containers far away are not loaded: walk to the depot before looking for new or removed ones.
            if (Depot.get().distance() > 24) {
               this.stage("going to the depot");
               return new GetToBlockTask(Depot.get().data().get().centerPos());
            }

            Depot.get().redetect(mod);
            this.phase = Phase.CLEANUP;
            return null;
         case CLEANUP:
            return this.tickCleanup(mod);
         case SCAN:
            if (this.sub == null && Depot.get().unknownCount() == 0) {
               this.phase = Phase.PLAN;
               return null;
            }

            this.stage("reading containers never opened");
            return this.runThen(() -> new DepotScanTask(true), Phase.PLAN);
         case PLAN:
            this.plan(mod);
            return null;
         case EXPAND:
            this.stage("adding double chests");
            if (this.sub != null && this.sub.isFinished() && ((DepotExpandTask)this.sub).failure() != null) {
               Debug.logWarning(((DepotExpandTask)this.sub).failure());
            }

            return this.runThen(() -> new DepotExpandTask(Math.max(1, Math.min(4, (this.shortSlots + 53) / 54))), Phase.PLAN);
         case STORE:
            this.stage("storing your inventory");
            return this.runThen(() -> DepotStoreTask.all().strict().quiet(), Phase.MOVE_TAKE);
         case MOVE_TAKE:
            return this.tickTake(mod);
         case MOVE_STORE:
            this.stage("putting items in their section (round " + this.moveRounds + ")");
            return this.runThen(() -> DepotStoreTask.all().strict().quiet(), Phase.MOVE_TAKE);
         case FINAL_STORE:
            this.stage("storing what is left");
            return this.runThen(() -> DepotStoreTask.all().quiet(), mod.getModSettings().isDepotSortSigns() ? Phase.LABEL : Phase.DONE);
         case LABEL:
            return this.tickLabels(mod);
         default:
            this.report(mod);
            this.finished = true;
            return null;
      }
   }

   // ---------------------------------------------------------------- temporary blocks left by a cut-short sort

   private Task tickCleanup(AltoClef mod) {
      for (BlockPos p : Depot.get().tempBlocks()) {
         BlockState s = mod.getWorld().getBlockState(p);
         if (!mod.getChunkTracker().isChunkLoaded(p)) {
            continue;
         }

         if (s.isAir() || !isScaffoldBlock(s)) {
            Depot.get().removeTempBlock(p);
            return null;
         }

         this.stage("removing the block left at " + p.toShortString());
         return new DestroyBlockTask(p);
      }

      this.phase = Phase.SCAN;
      return null;
   }

   private static boolean isScaffoldBlock(BlockState s) {
      Item item = s.getBlock().asItem();
      return AltoClef.getInstance().getModSettings().isThrowaway(item) && !Depot.isDepotBlock(s);
   }

   // ---------------------------------------------------------------- plan

   private void plan(AltoClef mod) {
      List<Depot.Box> boxes = Depot.get().boxes();
      Map<String, Integer> totals = new LinkedHashMap<>(Depot.get().totals());
      // What the inventory will store too (everything but the keep-list).
      List<KeepPlanner.Stack> stacks = InventoryFacts.stacks(mod);
      Set<Integer> keep = KeepPlanner.keepSlots(stacks, KeepPlanner.parse(mod.getModSettings().getDepotKeep()));
      for (KeepPlanner.Stack s : stacks) {
         if (!keep.contains(s.slot())) {
            totals.merge(s.id(), s.count(), Integer::sum);
         }
      }

      Map<ItemCategory, Integer> needs = SortPlanner.needs(totals, id -> Depot.category(Depot.item(id)),
         id -> Depot.item(id).getDefaultMaxStackSize());
      List<SortPlanner.Box> plan = new ArrayList<>();
      for (int i = 0; i < boxes.size(); i++) {
         plan.add(new SortPlanner.Box(i, i, boxes.get(i).slots, boxes.get(i).label()));
      }

      SortPlanner.Result result = SortPlanner.assign(plan, needs);
      this.shortSlots = result.shortSlots();
      if (this.shortSlots > 0 && !this.expanded && mod.getModSettings().isDepotAutoExpand()) {
         this.expanded = true;
         Debug.logMessage("The depot needs about " + this.shortSlots + " more slots to sort everything: adding "
            + Math.max(1, Math.min(4, (this.shortSlots + 53) / 54)) + " double chest(s) (depotAutoExpand).");
         this.phase = Phase.EXPAND;
         return;
      }

      int changed = 0;
      Set<ItemCategory> used = new HashSet<>();
      for (int i = 0; i < boxes.size(); i++) {
         ItemCategory before = boxes.get(i).label();
         ItemCategory after = result.labels().get(i);
         if (before != after) {
            changed++;
         }

         Depot.get().setLabel(boxes.get(i), after);
         if (after != null) {
            used.add(after);
         }
      }

      Depot.get().save();
      this.labelled = changed;
      this.sections = used.size();
      this.lastMisplaced = Integer.MAX_VALUE;
      this.phase = Phase.STORE;
   }

   // ---------------------------------------------------------------- move misplaced items

   private Map<ItemCategory, Integer> roomByLabel() {
      Map<ItemCategory, Integer> room = new EnumMap<>(ItemCategory.class);
      for (Depot.Box b : Depot.get().boxes()) {
         if (b.label() != null) {
            room.merge(b.label(), b.freeOrGuess(), Integer::sum);
         }
      }

      return room;
   }

   private int spareRoom() {
      int room = 0;
      for (Depot.Box b : Depot.get().boxes()) {
         if (b.label() == null) {
            room += b.freeOrGuess();
         }
      }

      return room;
   }

   /** Item ids in this container that belong elsewhere and have somewhere to go. */
   private Set<String> misplaced(Depot.Box box, Map<ItemCategory, Integer> room, int spare) {
      Set<String> out = new HashSet<>();
      ItemCategory label = box.label();
      for (Map.Entry<String, Integer> e : box.items.entrySet()) {
         if (e.getValue() <= 0) {
            continue;
         }

         ItemCategory c = Depot.category(Depot.item(e.getKey()));
         if (c == label) {
            continue;
         }

         boolean ownRoom = room.getOrDefault(c, 0) > 0;
         if (label != null ? ownRoom || spare > 0 : ownRoom) {
            out.add(e.getKey());
         }
      }

      return out;
   }

   private int misplacedCount() {
      Map<ItemCategory, Integer> room = this.roomByLabel();
      int spare = this.spareRoom();
      int n = 0;
      for (Depot.Box b : Depot.get().boxes()) {
         for (String id : this.misplaced(b, room, spare)) {
            n += b.items.getOrDefault(id, 0);
         }
      }

      return n;
   }

   private static int freeInventorySlots(AltoClef mod) {
      int free = 0;
      for (int i = 0; i < 36; i++) {
         if (mod.getPlayer().getInventory().getItem(i).isEmpty()) {
            free++;
         }
      }

      return free;
   }

   private Task tickTake(AltoClef mod) {
      if (this.sub != null) {
         if (!this.sub.isFinished()) {
            this.stage("taking out misplaced items (round " + this.moveRounds + ")");
            return this.sub;
         }

         this.movedStacks += ((DepotTakeTask)this.sub).taken();
         this.sub = null;
         return null;
      }

      int free = freeInventorySlots(mod);
      if (!this.roundStarted) {
         // A new round: stop when nothing is misplaced, or the last round did not help.
         int misplaced = this.misplacedCount();
         if (misplaced == 0 || misplaced >= this.lastMisplaced || this.moveRounds >= MAX_MOVE_ROUNDS) {
            this.phase = Phase.FINAL_STORE;
            return null;
         }

         if (free <= 2) {
            this.inventoryTooFull = true;
            this.phase = Phase.FINAL_STORE;
            return null;
         }

         this.lastMisplaced = misplaced;
         this.roundStarted = true;
         this.takenThisRound.clear();
      }

      Map<ItemCategory, Integer> room = this.roomByLabel();
      int spare = this.spareRoom();
      Depot.Box next = null;
      Set<String> ids = null;
      if (free > 2) {
         double best = Double.MAX_VALUE;
         for (Depot.Box b : Depot.get().boxes()) {
            if (this.takenThisRound.contains(b)) {
               continue;
            }

            Set<String> m = this.misplaced(b, room, spare);
            if (!m.isEmpty() && DepotVisitTask.dist(b) < best) {
               best = DepotVisitTask.dist(b);
               next = b;
               ids = m;
            }
         }
      }

      if (next != null) {
         this.takenThisRound.add(next);
         Set<String> take = ids;
         this.sub = new DepotTakeTask(next, stack -> take.contains(Depot.id(stack.getItem())));
         return null;
      }

      // Inventory full or every container visited: put what was taken in its section, then start another round.
      this.roundStarted = false;
      this.moveRounds++;
      this.phase = Phase.MOVE_STORE;
      return null;
   }

   // ---------------------------------------------------------------- signs

   private static String[] signLines(List<ItemCategory> categories) {
      String[] lines = {"", "", "", ""};
      if (categories.size() == 1) {
         ItemCategory c = categories.get(0);
         lines[1] = c == null ? "Spare" : c.line1;
         lines[2] = c == null ? "" : c.line2;
         return lines;
      }

      for (int i = 0; i < categories.size() && i < 4; i++) {
         ItemCategory c = categories.get(i);
         lines[i] = c == null ? "Spare" : c.label;
      }

      return lines;
   }

   /** Text a sign of ours can have (so an old label of ours may be replaced, but never a sign you wrote). */
   private static boolean isOurText(String[] text) {
      Set<String> known = new HashSet<>();
      known.add("");
      known.add("Spare");
      for (ItemCategory c : ItemCategory.values()) {
         known.add(c.label);
         known.add(c.line1);
         known.add(c.line2);
      }

      for (String line : text) {
         if (!known.contains(line.strip())) {
            return false;
         }
      }

      return true;
   }

   private static String[] readSign(AltoClef mod, BlockPos pos) {
      if (!(mod.getWorld().getBlockEntity(pos) instanceof SignBlockEntity sign)) {
         return null;
      }

      List<Component> messages = sign.getText(SignTextSlot.FRONT).getMessages(false);
      String[] out = {"", "", "", ""};
      for (int i = 0; i < messages.size() && i < 4; i++) {
         out[i] = messages.get(i).getString().strip();
      }

      return out;
   }

   private static boolean sameText(String[] a, String[] b) {
      for (int i = 0; i < 4; i++) {
         if (!a[i].strip().equals(b[i].strip())) {
            return false;
         }
      }

      return true;
   }

   /** Does this stack still need a (new) sign? Same test as the CHECK step, for counting signs to make. */
   private static boolean needsSign(AltoClef mod, LabelJob job) {
      BlockState at = mod.getWorld().getBlockState(job.sign);
      if (at.getBlock() instanceof SignBlock) {
         String[] text = readSign(mod, job.sign);
         return text == null || !sameText(text, job.lines) && isOurText(text);
      }

      return (at.isAir() || at.canBeReplaced()) && at.getFluidState().isEmpty();
   }

   private List<LabelJob> planLabels() {
      // Stacks: containers above each other (same x/z of the main half).
      Map<Long, List<Depot.Box>> stacks = new LinkedHashMap<>();
      for (Depot.Box b : Depot.get().boxes()) {
         long key = (long)b.pos[0] << 32 ^ b.pos[2] & 0xFFFFFFFFL;
         stacks.computeIfAbsent(key, k -> new ArrayList<>()).add(b);
      }

      List<LabelJob> out = new ArrayList<>();
      for (List<Depot.Box> stack : stacks.values()) {
         stack.sort(Comparator.comparingInt((Depot.Box b) -> b.pos[1]).reversed());
         List<ItemCategory> categories = new ArrayList<>();
         for (Depot.Box b : stack) {
            if (!categories.contains(b.label())) {
               categories.add(b.label());
            }
         }

         out.add(new LabelJob(stack.get(0).blockPos(), signLines(categories)));
      }

      return out;
   }

   private static boolean passable(AltoClef mod, BlockPos p) {
      BlockState s = mod.getWorld().getBlockState(p);
      return s.getCollisionShape(mod.getWorld(), p).isEmpty() && s.getFluidState().isEmpty();
   }

   private static boolean floor(AltoClef mod, BlockPos p) {
      BlockState s = mod.getWorld().getBlockState(p);
      return !s.getCollisionShape(mod.getWorld(), p).isEmpty() && !Depot.isDepotBlock(s);
   }

   /** Where to stand to click the top of the stack: feet at least as high as the top container, within reach. */
   private static BlockPos findStand(AltoClef mod, LabelJob job) {
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;
      for (int dy = 0; dy <= 1; dy++) {
         for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
               if (dx == 0 && dz == 0) {
                  continue;
               }

               double d = Math.sqrt(dx * dx + dz * dz);
               double score = d + dy * 0.5;
               if (d > 3.2 || score >= bestScore) {
                  continue;
               }

               BlockPos p = job.top.offset(dx, dy, dz);
               if (passable(mod, p) && passable(mod, p.above()) && floor(mod, p.below()) && !Depot.get().isProtected(p.below())) {
                  best = p;
                  bestScore = score;
               }
            }
         }
      }

      return best;
   }

   /** A stack two high: stand on a temporary block in front of it. Sets {@code job.stand} and {@code job.scaffold}. */
   private static boolean planScaffold(AltoClef mod, LabelJob job) {
      List<Direction> sides = new ArrayList<>();
      BlockState top = mod.getWorld().getBlockState(job.top);
      if (top.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
         sides.add(top.getValue(BlockStateProperties.HORIZONTAL_FACING));
      } else if (top.hasProperty(BlockStateProperties.FACING) && top.getValue(BlockStateProperties.FACING).getAxis().isHorizontal()) {
         sides.add(top.getValue(BlockStateProperties.FACING));
      }

      for (Direction d : Direction.Plane.HORIZONTAL) {
         if (!sides.contains(d)) {
            sides.add(d);
         }
      }

      for (Direction d : sides) {
         BlockPos stand = job.top.relative(d);
         BlockPos scaffold = stand.below();
         if (passable(mod, stand) && passable(mod, stand.above()) && passable(mod, scaffold) && floor(mod, scaffold.below())
            && !Depot.get().isProtected(scaffold)) {
            job.stand = stand;
            job.scaffold = scaffold;
            return true;
         }
      }

      return false;
   }

   private static boolean atStand(AltoClef mod, BlockPos stand) {
      Vec3 p = mod.getPlayer().position();
      return Math.abs(p.x - (stand.getX() + 0.5)) < 0.8 && Math.abs(p.z - (stand.getZ() + 0.5)) < 0.8 && Math.abs(p.y - stand.getY()) < 0.6;
   }

   private void skip(LabelJob job, String why) {
      this.skipped.add(job.top.toShortString() + " (" + why + ")");
      if (job.scaffoldPlaced || job.tempRecorded) {
         job.step = Step.CLEANUP;
         job.startMs = System.currentTimeMillis();
      } else {
         this.job = null;
      }
   }

   private Task tickLabels(AltoClef mod) {
      if (this.labels == null) {
         this.labels = this.planLabels();
      }

      if (this.job == null) {
         if (this.labels.isEmpty()) {
            this.phase = Phase.DONE;
            return null;
         }

         Vec3 me = mod.getPlayer().position();
         this.labels.sort(Comparator.comparingDouble(j -> me.distanceTo(Vec3.atCenterOf(j.sign))));
         this.job = this.labels.remove(0);
      }

      LabelJob job = this.job;
      if (job.step != Step.CHECK && job.step != Step.SIGNS && job.step != Step.CLEANUP && job.startMs > 0
         && System.currentTimeMillis() - job.startMs > LABEL_TIMEOUT_MS) {
         this.skip(job, "timed out");
         return null;
      }

      if (!mod.getChunkTracker().isChunkLoaded(job.sign)) {
         this.skip(job, "not loaded");
         return null;
      }

      this.stage("signs (" + this.signsPlaced + " placed, " + this.labels.size() + " to go)");
      BlockState at = mod.getWorld().getBlockState(job.sign);
      switch (job.step) {
         case CHECK: {
            if (at.getBlock() instanceof SignBlock) {
               String[] text = readSign(mod, job.sign);
               if (text != null && sameText(text, job.lines)) {
                  this.job = null;
               } else if (text == null || isOurText(text)) {
                  job.step = Step.BREAK;
                  job.startMs = System.currentTimeMillis();
               } else {
                  this.signsKept++;
                  this.job = null;
               }
            } else if ((at.isAir() || at.canBeReplaced()) && at.getFluidState().isEmpty()) {
               job.step = Step.SIGNS;
            } else {
               this.skip(job, "a block is on top");
            }

            return null;
         }
         case BREAK:
            if (at.isAir() || at.canBeReplaced() && !(at.getBlock() instanceof SignBlock)) {
               job.step = Step.SIGNS;
               return null;
            }

            return new DestroyBlockTask(job.sign);
         case SIGNS: {
            int have = mod.getItemStorage().getItemCount(ItemHelper.WOOD_SIGN);
            if (have > 0) {
               job.step = Step.STAND;
               job.startMs = System.currentTimeMillis();
               return null;
            }

            int want = 1;
            for (LabelJob other : this.labels) {
               if (needsSign(mod, other)) {
                  want++;
               }
            }

            want = Math.min(16, want);
            if (!this.triedDepotSigns && Depot.get().count(ItemHelper.WOOD_SIGN) > 0) {
               this.triedDepotSigns = true;
               this.sub = new DepotFetchTask(new ItemTarget(ItemHelper.WOOD_SIGN, want)).quiet();
            }

            if (this.sub instanceof DepotFetchTask) {
               if (!this.sub.isFinished()) {
                  return this.sub;
               }

               this.sub = null;
               return null;
            }

            this.setDebugState("Sorting the depot: making signs for the labels");
            return TaskCatalogue.getItemTask("sign", want);
         }
         case STAND:
            if (job.stand == null) {
               job.stand = findStand(mod, job);
               if (job.stand == null && !planScaffold(mod, job)) {
                  this.skip(job, "no spot to stand on near the top");
                  return null;
               }
            }

            if (job.scaffold != null && !job.scaffoldPlaced) {
               if (!passable(mod, job.scaffold)) {
                  if (job.tempRecorded && isScaffoldBlock(mod.getWorld().getBlockState(job.scaffold))) {
                     job.scaffoldPlaced = true;
                  } else {
                     this.skip(job, "the spot in front is taken");
                     return null;
                  }
               } else {
                  if (!job.tempRecorded) {
                     job.tempRecorded = true;
                     Depot.get().addTempBlock(job.scaffold);
                  }

                  this.setDebugState("Sorting the depot: a step to reach the top of the stack");
                  return new PlaceBlockTask(job.scaffold, SCAFFOLD, true, true);
               }
            }

            if (!atStand(mod, job.stand)) {
               this.setDebugState("Sorting the depot: going to the stack at " + job.top.toShortString());
               return new GetToBlockTask(job.stand);
            }

            job.step = Step.PLACE;
            return null;
         case PLACE:
            if (at.getBlock() instanceof SignBlock) {
               job.step = Step.EDIT;
               job.waitTicks = 0;
               return null;
            }

            if (mod.getItemStorage().getItemCount(ItemHelper.WOOD_SIGN) <= 0) {
               job.step = Step.SIGNS;
               return null;
            }

            this.setDebugState("Sorting the depot: placing a sign on " + job.top.toShortString());
            return new InteractWithBlockTask(new ItemTarget(ItemHelper.WOOD_SIGN, 1), Direction.UP, job.top, Input.CLICK_RIGHT, false, true);
         case EDIT: {
            Screen screen = Minecraft.getInstance().gui.screen();
            if (screen instanceof AbstractSignEditScreen) {
               this.write(mod, screen, job);
               this.signsPlaced++;
               job.step = Step.CLEANUP;
               job.startMs = System.currentTimeMillis();
               return null;
            }

            if (++job.waitTicks > 80) {
               Debug.logWarning("The sign at " + job.sign.toShortString() + " did not open for writing; the next sort tries again.");
               job.step = Step.CLEANUP;
               job.startMs = System.currentTimeMillis();
            }

            return null;
         }
         default:
            if ((job.scaffoldPlaced || job.tempRecorded) && job.scaffold != null) {
               BlockState s = mod.getWorld().getBlockState(job.scaffold);
               if (!s.isAir() && isScaffoldBlock(s)) {
                  if (System.currentTimeMillis() - job.startMs > 45_000L) {
                     Debug.logWarning("Could not remove the step block at " + job.scaffold.toShortString() + "; the next sort tries again.");
                     this.job = null;
                     return null;
                  }

                  this.setDebugState("Sorting the depot: removing the step block");
                  return new DestroyBlockTask(job.scaffold);
               }

               Depot.get().removeTempBlock(job.scaffold);
            }

            this.job = null;
            return null;
      }
   }

   /** Fill in the sign editor and close it (closing sends the text to the server). */
   private void write(AltoClef mod, Screen screen, LabelJob job) {
      List<EditBox> lines = new ArrayList<>();
      for (GuiEventListener child : screen.children()) {
         if (child instanceof EditBox box) {
            lines.add(box);
         }
      }

      if (lines.size() >= 4) {
         for (int i = 0; i < 4; i++) {
            lines.get(i).setValue(job.lines[i]);
         }
      } else if (mod.getPlayer().connection != null) {
         // Unexpected editor layout: send the text directly (the server takes the first update after placing).
         mod.getPlayer().connection.send(new ServerboundSignUpdatePacket(job.sign, List.of(job.lines), SignTextSlot.FRONT));
      }

      screen.onClose();
   }

   // ---------------------------------------------------------------- report

   private void report(AltoClef mod) {
      String p = mod.getModSettings().getCommandPrefix();
      StringBuilder sb = new StringBuilder("Depot sorted: ").append(this.sections).append(" sections");
      if (this.labelled > 0) {
         sb.append(", ").append(this.labelled).append(" container").append(this.labelled == 1 ? "" : "s").append(" given a new section");
      }

      sb.append(", ").append(this.movedStacks).append(" stack").append(this.movedStacks == 1 ? "" : "s").append(" moved, ")
         .append(this.signsPlaced).append(" sign").append(this.signsPlaced == 1 ? "" : "s").append(" placed.");
      Debug.logMessage(sb.toString());
      if (this.shortSlots > 0) {
         int pairs = (this.shortSlots + 53) / 54;
         Debug.logMessage("Not enough room to keep every section together (about " + this.shortSlots + " slots short): " + p + "depot expand "
            + pairs + " adds " + pairs + " double chest" + (pairs == 1 ? "" : "s") + ", then sort again.");
      }

      if (this.inventoryTooFull) {
         Debug.logMessage("Your inventory was too full to move everything: free a few slots (or shorten the depotKeep list) and sort again.");
      }

      if (this.signsKept > 0) {
         Debug.logMessage("Kept " + this.signsKept + " sign" + (this.signsKept == 1 ? "" : "s") + " you wrote yourself.");
      }

      if (!this.skipped.isEmpty()) {
         Debug.logMessage("No sign on " + this.skipped.size() + " stack" + (this.skipped.size() == 1 ? "" : "s") + ": "
            + String.join(", ", this.skipped.subList(0, Math.min(4, this.skipped.size()))) + (this.skipped.size() > 4 ? ", ..." : "") + ".");
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().pop();
      mod.getInputControls().release(Input.SNEAK);
      Depot.get().save();
      if (this.failure != null) {
         Debug.logWarning(this.failure);
      }
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotSortTask;
   }

   @Override
   protected String toDebugString() {
      return "Sorting the depot";
   }
}
