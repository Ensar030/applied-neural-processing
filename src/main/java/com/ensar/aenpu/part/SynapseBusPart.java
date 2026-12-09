package com.ensar.aenpu.part;

import appeng.api.behaviors.ExternalStorageStrategy;
import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.api.util.AECableType;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.parts.automation.UpgradeablePart;
import com.ensar.aenpu.registry.NpuRegistries;
import appeng.parts.automation.StackWorldBehaviors;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Connects one machine to the Neural Cortexes of the grid. Pushes the inputs of sub-patterns it is
 * assigned to into the machine, then pulls the expected outputs back into the ME network.
 *
 * <p>Blocking waits while the machine holds pattern ingredients (as in AE2); expected outputs nobody requests
 * expire after {@link #PENDING_EXPIRY_TICKS}. Speed cards pull outputs back faster, capacity cards allow more
 * pushes per tick.
 */
public class SynapseBusPart extends UpgradeablePart implements IGridTickable {
    /** Recipe type wildcard: the bus takes every sub-pattern. */
    public static final String ANY_TYPE = "*";

    private final Set<String> recipeTypes = new HashSet<>();
    private final Set<AEItemKey> patternDefinitions = new HashSet<>();
    @Nullable
    private Direction insertFace;
    @Nullable
    private Direction extractFace;
    private boolean blocking;

    /** Outputs we still expect from the machine. */
    private final KeyCounter pending = new KeyCounter();
    /** Stacks pulled from the machine that the network could not take yet. */
    private final KeyCounter overflow = new KeyCounter();
    /** game time of the last push / pull per pending key; drives the expiry of outputs nobody waits for */
    private final Object2LongOpenHashMap<AEKey> pendingTouched = new Object2LongOpenHashMap<>();
    /** expected outputs that no crafting job requests any more are forgotten after this long without progress */
    public static final long PENDING_EXPIRY_TICKS = 5 * 60 * 20;
    private long pushes;
    /** pushes in the current game tick (capacity cards raise the limit) */
    private long pushTick = -1;
    private int pushesThisTick;

    private final IActionSource source = IActionSource.ofMachine(this);
    private final ReturnInventory returnInventory = new ReturnInventory();

    public SynapseBusPart(IPartItem<?> partItem) {
        super(partItem);
        getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(1.0)
                .addService(IGridTickable.class, this);
    }

    // ---- configuration ---------------------------------------------------------------------

    public void addRecipeType(String type) {
        recipeTypes.add(type);
        getHost().markForSave();
    }

    public void addPatternDefinition(AEItemKey definition) {
        patternDefinitions.add(definition);
        getHost().markForSave();
    }

    public void removeRecipeType(String type) {
        recipeTypes.remove(type);
        getHost().markForSave();
    }

    public void removePatternDefinition(AEItemKey definition) {
        patternDefinitions.remove(definition);
        getHost().markForSave();
    }

    public boolean hasRecipeType(String type) {
        return recipeTypes.contains(type);
    }

    public boolean hasPatternDefinition(AEItemKey definition) {
        return patternDefinitions.contains(definition);
    }

    @Nullable
    public Direction getInsertFace() {
        return insertFace;
    }

    @Nullable
    public Direction getExtractFace() {
        return extractFace;
    }

    /** expected outputs, for the status line */
    public KeyCounter pendingOutputs() {
        return pending;
    }

    /** name of the block the bus faces */
    public Component machineName() {
        var level = getLevel();
        if (level == null || level.getBlockState(targetPos()).isAir()) {
            return Component.translatable("gui.aenpu.bus.no_machine");
        }
        return level.getBlockState(targetPos()).getBlock().getName();
    }

    /** machine position, for the highlight */
    public BlockPos machinePos() {
        return targetPos();
    }

    /** pushes allowed per game tick: 1, 8 with one capacity card, 64 with two */
    public int pushesPerTick() {
        return switch (getInstalledUpgrades(AEItems.CAPACITY_CARD)) {
            case 0 -> 1;
            case 1 -> 8;
            default -> 64;
        };
    }

    @Override
    protected int getUpgradeSlots() {
        return 4;
    }

    @Override
    public void upgradesChanged() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!isClientSide()) {
            MenuOpener.open(NpuRegistries.BUS_MENU.get(), player, MenuLocators.forPart(this));
        }
        return true;
    }

    /** Face of the machine used to insert inputs; {@code null} = the face touching the bus. */
    public void setInsertFace(@Nullable Direction face) {
        insertFace = face;
        getHost().markForSave();
    }

    /** Face of the machine used to pull outputs; {@code null} = the face touching the bus. */
    public void setExtractFace(@Nullable Direction face) {
        extractFace = face;
        getHost().markForSave();
    }

    public void setBlocking(boolean blocking) {
        this.blocking = blocking;
        getHost().markForSave();
    }

    public long pendingAmount(AEKey key) {
        return pending.get(key);
    }

    public boolean handles(String recipeType, IPatternDetails pattern) {
        return recipeTypes.contains(ANY_TYPE) || recipeTypes.contains(recipeType)
                || patternDefinitions.contains(pattern.getDefinition());
    }

    public boolean isBlocking() {
        return blocking;
    }

    /** how many steps this bus pushed since it was placed (status display, tests) */
    public long pushCount() {
        return pushes;
    }

    /** Forget all expected outputs (missing byproduct, broken machine). Already pulled stacks are kept. */
    public void clearPending() {
        pending.clear();
        pendingTouched.clear();
        getHost().markForSave();
    }

    /**
     * Blocking works like AE2's pattern provider: the machine is skipped while it still holds ingredients of one
     * of our patterns (checked in {@link #push}). Expected outputs do not block: a running job keeps requesting a
     * byproduct that never comes, which would stall the bus until the job ends.
     */
    public boolean canAcceptWork() {
        return isActive() && ownCortex() != null;
    }

    // ---- one Neural Cortex per network --------------------------------------------------------

    /** synced to the client for the red status light */
    private boolean cortexConflict;

    private static final int CORTEX_RECHECK_TICKS = 20;
    private List<com.ensar.aenpu.blockentity.NeuralCortexBlockEntity> cortexes = List.of();
    private long cortexesAt = Long.MIN_VALUE / 2;

    /**
     * The Neural Cortexes this bus hangs behind: those reached along the cables without passing through another
     * Cortex (a Cortex ends the search). Exactly one is the bus's own; two or more mean branches of different
     * Cortexes are joined and the bus stops.
     */
    public List<com.ensar.aenpu.blockentity.NeuralCortexBlockEntity> reachableCortexes() {
        long now = getLevel() == null ? 0 : getLevel().getGameTime();
        if (now - cortexesAt >= CORTEX_RECHECK_TICKS || now < cortexesAt) {
            cortexes = findCortexes();
            cortexesAt = now;
        }
        return cortexes;
    }

    private List<com.ensar.aenpu.blockentity.NeuralCortexBlockEntity> findCortexes() {
        var start = getMainNode().getNode();
        if (start == null) {
            return List.of();
        }
        List<com.ensar.aenpu.blockentity.NeuralCortexBlockEntity> found = new ArrayList<>(1);
        Set<appeng.api.networking.IGridNode> seen = new HashSet<>();
        java.util.ArrayDeque<appeng.api.networking.IGridNode> queue = new java.util.ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var node = queue.poll();
            for (var c : node.getConnections()) {
                var other = c.getOtherSide(node);
                if (!seen.add(other)) {
                    continue;
                }
                if (other.getOwner() instanceof com.ensar.aenpu.blockentity.NeuralCortexBlockEntity cortex) {
                    found.add(cortex); // the search stops at a Cortex: what lies behind it is not ours
                } else {
                    queue.add(other);
                }
            }
        }
        found.sort(java.util.Comparator.comparing(com.ensar.aenpu.blockentity.NeuralCortexBlockEntity::getBlockPos));
        return List.copyOf(found);
    }

    /** the Cortex whose patterns this bus runs; null if it hangs behind none or behind several */
    public com.ensar.aenpu.blockentity.@Nullable NeuralCortexBlockEntity ownCortex() {
        var c = reachableCortexes();
        return c.size() == 1 ? c.getFirst() : null;
    }

    /** behind more than one Neural Cortex: the bus does nothing until the branches are separated */
    public boolean hasCortexConflict() {
        if (isClientSide()) {
            return cortexConflict;
        }
        return reachableCortexes().size() > 1;
    }

    /** server: update the synced flag and the model */
    public void recheckCortexes() {
        if (isClientSide() || getBlockEntity() == null || getBlockEntity().isRemoved()) {
            return;
        }
        cortexesAt = Long.MIN_VALUE / 2; // the grid changed: search again
        boolean now = hasCortexConflict();
        if (now != cortexConflict) {
            cortexConflict = now;
            getHost().markForUpdate();
        }
    }

    /** next server tick: grid changes are done by then */
    public static void recheckLater(@Nullable net.minecraft.world.level.Level level,
            java.util.Collection<SynapseBusPart> buses) {
        if (level == null || level.isClientSide() || level.getServer() == null || buses.isEmpty()) {
            return;
        }
        var server = level.getServer();
        List<SynapseBusPart> copy = List.copyOf(buses);
        server.tell(new net.minecraft.server.TickTask(server.getTickCount() + 1,
                () -> copy.forEach(SynapseBusPart::recheckCortexes)));
    }

    @Override
    protected void onMainNodeStateChanged(appeng.api.networking.IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        recheckLater(getLevel(), List.of(this));
    }

    @Override
    public void writeToStream(net.minecraft.network.RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeBoolean(cortexConflict);
    }

    @Override
    public boolean readFromStream(net.minecraft.network.RegistryFriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);
        boolean old = cortexConflict;
        cortexConflict = data.readBoolean();
        return changed || old != cortexConflict;
    }

    /**
     * Drops expected outputs no crafting job requests and that saw no push or pull for
     * {@link #PENDING_EXPIRY_TICKS}. Returns true if something was dropped.
     */
    boolean expireStale(IGrid grid, long now) {
        boolean changed = false;
        var crafting = grid.getCraftingService();
        var it = pending.iterator();
        while (it.hasNext()) {
            var e = it.next();
            AEKey key = e.getKey();
            if (!pendingTouched.containsKey(key)) {
                pendingTouched.put(key, now); // after loading: start the clock now
            }
            if (!crafting.isRequesting(key) && now - pendingTouched.getLong(key) >= PENDING_EXPIRY_TICKS) {
                e.setValue(0);
                pendingTouched.removeLong(key);
                changed = true;
            }
        }
        pending.removeZeros();
        return changed;
    }

    /** test hook: run the expiry as if {@code ticks} had passed */
    public boolean expireStaleAfter(long ticks) {
        IGrid grid = getMainNode().getGrid();
        return grid != null && getLevel() != null && expireStale(grid, getLevel().getGameTime() + ticks);
    }

    // ---- pushing ---------------------------------------------------------------------------

    private BlockPos targetPos() {
        return getBlockEntity().getBlockPos().relative(getSide());
    }

    private Direction touchingFace() {
        return getSide().getOpposite();
    }

    /** Pushes one craft of {@code pattern} into the machine. All or nothing. */
    public boolean push(IPatternDetails pattern, KeyCounter[] inputs) {
        if (!(getLevel() instanceof ServerLevel level) || !canAcceptWork()) {
            return false;
        }
        if (level.getGameTime() != pushTick) {
            pushTick = level.getGameTime();
            pushesThisTick = 0;
        }
        if (pushesThisTick >= pushesPerTick()) {
            return false;
        }
        BlockPos pos = targetPos();
        Direction face = insertFace != null ? insertFace : touchingFace();
        BlockEntity be = level.getBlockEntity(pos);

        // Molecular Assembler & other AE2 crafting machines take the whole pattern.
        ICraftingMachine machine = ICraftingMachine.of(level, pos, touchingFace());
        if (machine != null) {
            if (!machine.acceptsPlans() || !machine.pushPattern(pattern, inputs, touchingFace())) {
                return false;
            }
            expectOutputs(pattern);
            return true;
        }

        if (be == null || !pattern.supportsPushInputsToExternalInventory()) {
            return false;
        }
        // sided machines (furnace: input only from the top): with no face set, the bus tries the face it touches
        // first, then every other face of the machine, and takes the first one that accepts all inputs
        List<PatternProviderTarget> targets = new ArrayList<>();
        for (Direction d : insertFace != null ? List.of(insertFace) : facesTouchingFirst()) {
            PatternProviderTarget t = PatternProviderTarget.get(level, pos, be, d, source);
            if (t != null) {
                targets.add(t);
            }
        }
        if (targets.isEmpty()) {
            return false;
        }
        if (blocking) {
            Set<AEKey> patternInputs = patternInputs();
            for (PatternProviderTarget t : targets) {
                if (t.containsPatternInput(patternInputs)) {
                    return false; // like AE2: the machine still holds ingredients of one of our patterns
                }
            }
        }
        // each input goes to the first face that takes all of it: Mekanism machines take items and chemicals on
        // different sides (metallurgic infuser), the furnace takes fuel and ore on different sides
        Map<AEKey, PatternProviderTarget> where = targetsFor(targets, inputs);
        if (where == null) {
            return false;
        }
        pattern.pushInputsToExternalInventory(inputs, (key, amount) -> {
            long inserted = where.get(key).insert(key, amount, Actionable.MODULATE);
            if (inserted < amount) {
                // simulation said yes, machine said no: keep it so nothing is lost
                overflow.add(key, amount - inserted);
            }
        });
        expectOutputs(pattern);
        return true;
    }

    /** for every input the first target that takes its whole amount, or null if one fits nowhere */
    private static @Nullable Map<AEKey, PatternProviderTarget> targetsFor(List<PatternProviderTarget> targets,
            KeyCounter[] inputs) {
        Map<AEKey, Long> need = new java.util.LinkedHashMap<>();
        for (KeyCounter counter : inputs) {
            for (Object2LongMap.Entry<AEKey> e : counter) {
                need.merge(e.getKey(), e.getLongValue(), Long::sum);
            }
        }
        Map<AEKey, PatternProviderTarget> where = new java.util.HashMap<>();
        for (var e : need.entrySet()) {
            PatternProviderTarget found = null;
            for (PatternProviderTarget t : targets) {
                if (t.insert(e.getKey(), e.getValue(), Actionable.SIMULATE) == e.getValue()) {
                    found = t;
                    break;
                }
            }
            if (found == null) {
                return null;
            }
            where.put(e.getKey(), found);
        }
        return where;
    }

    /**
     * The face the bus touches, then the machine's other faces.
     */
    private List<Direction> facesTouchingFirst() {
        List<Direction> faces = new ArrayList<>(6);
        faces.add(touchingFace());
        for (Direction d : Direction.values()) {
            if (d != touchingFace()) {
                faces.add(d);
            }
        }
        return faces;
    }

    /** inputs of every pattern this bus serves on the grid's cortexes (blocking check) */
    private Set<AEKey> patternInputs() {
        Set<AEKey> keys = new HashSet<>();
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return keys;
        }
        var cortex = ownCortex();
        if (cortex != null) {
            for (IPatternDetails d : cortex.getAvailablePatterns()) {
                if (handles(cortex.recipeTypeOf(d), d)) {
                    for (var in : d.getInputs()) {
                        for (GenericStack option : in.getPossibleInputs()) {
                            keys.add(option.what());
                        }
                    }
                }
            }
        }
        return keys;
    }

    private void expectOutputs(IPatternDetails pattern) {
        long now = getLevel() == null ? 0 : getLevel().getGameTime();
        for (GenericStack out : pattern.getOutputs()) {
            pending.add(out.what(), out.amount());
            pendingTouched.put(out.what(), now);
        }
        pushes++;
        pushesThisTick++;
        getHost().markForSave();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    // ---- pulling outputs back --------------------------------------------------------------

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        int speed = getInstalledUpgrades(AEItems.SPEED_CARD);
        return new TickingRequest(Math.max(1, 5 - speed), 20 - 4 * speed, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!(getLevel() instanceof ServerLevel) || getLevel().getGameTime() - cortexesAt >= CORTEX_RECHECK_TICKS) {
            recheckCortexes(); // cables changed somewhere: keep the red light current
        }
        if (!(getLevel() instanceof ServerLevel level) || !isActive() || ownCortex() == null) {
            return TickRateModulation.SLOWER;
        }
        IGrid grid = node.getGrid();
        boolean didWork = flushOverflow(grid);

        if (!pending.isEmpty()) {
            // like inserting: a set face only, otherwise the touching face first, then the other faces
            List<Map<AEKeyType, ExternalStorageStrategy>> sides = new ArrayList<>();
            for (Direction d : extractFace != null ? List.of(extractFace) : facesTouchingFirst()) {
                sides.add(StackWorldBehaviors.createExternalStorageStrategies(level, targetPos(), d));
            }
            for (Object2LongMap.Entry<AEKey> e : pending) {
                AEKey key = e.getKey();
                for (var strategies : sides) {
                    if (e.getLongValue() <= 0) {
                        break;
                    }
                    ExternalStorageStrategy strategy = strategies.get(key.getType());
                    MEStorage storage = strategy == null ? null : strategy.createWrapper(false, () -> {
                    });
                    if (storage == null) {
                        continue;
                    }
                    long got = storage.extract(key, e.getLongValue(), Actionable.MODULATE, source);
                    if (got > 0) {
                        e.setValue(e.getLongValue() - got);
                        pendingTouched.put(key, level.getGameTime());
                        deliver(grid, key, got);
                        didWork = true;
                    }
                }

            }
            pending.removeZeros();
            didWork |= expireStale(grid, level.getGameTime());
        }
        if (didWork) {
            getHost().markForSave();
        }
        if (pending.isEmpty() && overflow.isEmpty()) {
            return TickRateModulation.IDLE; // no sleep: the bus watches which Cortex it hangs behind
        }
        return didWork ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
    }

    private void deliver(IGrid grid, AEKey key, long amount) {
        long inserted = StorageHelper.poweredInsert(grid.getEnergyService(),
                grid.getStorageService().getInventory(), key, amount, source);
        if (inserted < amount) {
            overflow.add(key, amount - inserted);
        }
    }

    private boolean flushOverflow(IGrid grid) {
        if (overflow.isEmpty()) {
            return false;
        }
        boolean moved = false;
        for (Object2LongMap.Entry<AEKey> e : overflow) {
            long inserted = StorageHelper.poweredInsert(grid.getEnergyService(),
                    grid.getStorageService().getInventory(), e.getKey(), e.getLongValue(), source);
            if (inserted > 0) {
                e.setValue(e.getLongValue() - inserted);
                moved = true;
            }
        }
        overflow.removeZeros();
        return moved;
    }

    /** Machines that push their results (e.g. the Molecular Assembler) hand them to this inventory. */
    public IItemHandler getReturnInventory() {
        return returnInventory;
    }

    private final class ReturnInventory implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            IGrid grid = getMainNode().getGrid();
            AEItemKey key = AEItemKey.of(stack);
            if (grid == null || key == null || !isActive()) {
                return stack;
            }
            long inserted = StorageHelper.poweredInsert(grid.getEnergyService(), grid.getStorageService().getInventory(),
                    key, stack.getCount(), source, simulate ? Actionable.SIMULATE : Actionable.MODULATE);
            if (!simulate && inserted > 0) {
                long expected = pending.get(key);
                if (expected > 0) {
                    pending.set(key, Math.max(0, expected - inserted));
                    pending.removeZeros();
                }
                getHost().markForSave();
            }
            return stack.copyWithCount(stack.getCount() - (int) inserted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return true;
        }
    }

    /** items the network could not take yet drop with the bus instead of vanishing */
    @Override
    public void addAdditionalDrops(List<ItemStack> drops, boolean wrenched) {
        super.addAdditionalDrops(drops, wrenched);
        for (Object2LongMap.Entry<AEKey> e : overflow) {
            if (e.getKey() instanceof AEItemKey item) {
                long left = e.getLongValue();
                while (left > 0) {
                    int n = (int) Math.min(left, item.getMaxStackSize());
                    drops.add(item.toStack(n));
                    left -= n;
                }
            }
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        overflow.clear();
    }

    // ---- persistence -----------------------------------------------------------------------

    @Override
    public void writeToNBT(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeToNBT(tag, registries);
        ListTag types = new ListTag();
        recipeTypes.forEach(t -> types.add(StringTag.valueOf(t)));
        tag.put("recipe_types", types);
        ListTag defs = new ListTag();
        patternDefinitions.forEach(d -> defs.add(d.toTagGeneric(registries)));
        tag.put("pattern_defs", defs);
        if (insertFace != null) {
            tag.putString("insert_face", insertFace.getSerializedName());
        }
        if (extractFace != null) {
            tag.putString("extract_face", extractFace.getSerializedName());
        }
        tag.putBoolean("blocking", blocking);
        tag.put("pending", writeCounter(pending, registries));
        tag.put("overflow", writeCounter(overflow, registries));
        tag.putLong("pushes", pushes);
    }

    @Override
    public void readFromNBT(CompoundTag tag, HolderLookup.Provider registries) {
        super.readFromNBT(tag, registries);
        recipeTypes.clear();
        for (Tag t : tag.getList("recipe_types", Tag.TAG_STRING)) {
            recipeTypes.add(t.getAsString());
        }
        patternDefinitions.clear();
        for (Tag t : tag.getList("pattern_defs", Tag.TAG_COMPOUND)) {
            if (AEKey.fromTagGeneric(registries, (CompoundTag) t) instanceof AEItemKey key) {
                patternDefinitions.add(key);
            }
        }
        insertFace = tag.contains("insert_face") ? Direction.byName(tag.getString("insert_face")) : null;
        extractFace = tag.contains("extract_face") ? Direction.byName(tag.getString("extract_face")) : null;
        blocking = tag.getBoolean("blocking");
        readCounter(tag.getList("pending", Tag.TAG_COMPOUND), pending, registries);
        readCounter(tag.getList("overflow", Tag.TAG_COMPOUND), overflow, registries);
        pushes = tag.getLong("pushes");
        pendingTouched.clear(); // expiry restarts after loading: game time keeps running, nothing is lost
    }

    private static ListTag writeCounter(KeyCounter counter, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Object2LongMap.Entry<AEKey> e : counter) {
            list.add(GenericStack.writeTag(registries, new GenericStack(e.getKey(), e.getLongValue())));
        }
        return list;
    }

    private static void readCounter(ListTag list, KeyCounter counter, HolderLookup.Provider registries) {
        counter.clear();
        for (Tag t : list) {
            GenericStack s = GenericStack.readTag(registries, (CompoundTag) t);
            if (s != null) {
                counter.add(s.what(), s.amount());
            }
        }
    }

    // ---- shape & model: AE2 bus shape, own front, AE2 status lights ------------------------

    private static final net.minecraft.resources.ResourceLocation MODEL_BASE =
            com.ensar.aenpu.AeNpu.id("part/synapse_bus_base");
    private static final IPartModel MODELS_OFF = new appeng.parts.PartModel(MODEL_BASE,
            appeng.core.AppEng.makeId("part/import_bus_off"));
    private static final IPartModel MODELS_ON = new appeng.parts.PartModel(MODEL_BASE,
            appeng.core.AppEng.makeId("part/import_bus_on"));
    private static final IPartModel MODELS_HAS_CHANNEL = new appeng.parts.PartModel(MODEL_BASE,
            appeng.core.AppEng.makeId("part/import_bus_has_channel"));

    /** red status light: more than one Neural Cortex on the network */
    private static final net.minecraft.resources.ResourceLocation MODEL_CONFLICT =
            com.ensar.aenpu.AeNpu.id("part/synapse_bus_conflict");
    private static final IPartModel MODELS_CONFLICT = new appeng.parts.PartModel(MODEL_BASE, MODEL_CONFLICT);

    public static void registerModels() {
        appeng.api.parts.PartModels.registerModels(MODEL_BASE, MODEL_CONFLICT);
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(6, 6, 11, 10, 10, 13);
        bch.addBox(5, 5, 13, 11, 11, 14);
        bch.addBox(4, 4, 14, 12, 12, 16);
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 5;
    }

    @Override
    public IPartModel getStaticModels() {
        if (cortexConflict && isPowered()) {
            return MODELS_CONFLICT;
        }
        if (isActive() && isPowered()) {
            return MODELS_HAS_CHANNEL;
        }
        return isPowered() ? MODELS_ON : MODELS_OFF;
    }
}
