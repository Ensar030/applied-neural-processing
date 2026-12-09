package com.ensar.aenpu.blockentity;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.ISubMenuHost;
import appeng.helpers.IPriorityHost;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.util.inv.filter.IAEItemFilter;
import appeng.api.inventories.InternalInventory;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.part.SynapseBusPart;
import com.ensar.aenpu.pattern.NeuralPatternContents;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pattern provider for Neural Patterns. Exposes every sub-pattern to the ME network, so the AE2
 * crafting CPU does all scheduling; the Cortex only routes each push to a matching Synapse Bus.
 */
public class NeuralCortexBlockEntity extends BlockEntity
        implements IInWorldGridNodeHost, ICraftingProvider, IActionHost, IPriorityHost, InternalInventoryHost {
    public static final int SLOTS = 9;

    private static final IGridNodeListener<NeuralCortexBlockEntity> NODE_LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(NeuralCortexBlockEntity owner, IGridNode node) {
            owner.setChanged();
        }

        @Override
        public void onStateChanged(NeuralCortexBlockEntity owner, IGridNode node, State state) {
            owner.recheckBuses();
        }

        @Override
        public void onGridChanged(NeuralCortexBlockEntity owner, IGridNode node) {
            owner.recheckBuses();
        }
    };

    /** one Cortex per network: the buses of this grid check again how many Cortexes they see */
    private void recheckBuses() {
        IGrid grid = mainNode.getGrid();
        if (grid != null) {
            SynapseBusPart.recheckLater(level, grid.getMachines(SynapseBusPart.class));
        }
    }

    private final IManagedGridNode mainNode = GridHelper.createManagedNode(this, NODE_LISTENER)
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setIdlePowerUsage(2.0)
            .setInWorldNode(true)
            .setTagName("proxy")
            .addService(ICraftingProvider.class, this);

    /** only Neural Patterns, one per slot (decided 2026-12-09: no plain AE2 patterns) */
    private final AppEngInternalInventory patterns = new AppEngInternalInventory(this, SLOTS, 1, new IAEItemFilter() {
        @Override
        public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return stack.getItem() instanceof NeuralPatternItem;
        }
    });
    private int priority;
    /** Decoded sub-patterns and their recipe type; rebuilt lazily after the inventory changed. */
    private List<IPatternDetails> details = List.of();
    /**
     * Recipe type per sub-pattern, keyed by the pattern's definition: a running crafting job keeps the pattern
     * objects it planned with, and they must still find their type after the slots changed and were decoded again.
     */
    private final Map<appeng.api.stacks.AEItemKey, String> recipeTypes = new java.util.HashMap<>();
    private boolean dirtyPatterns = true;
    private int roundRobin;

    public NeuralCortexBlockEntity(BlockPos pos, BlockState state) {
        super(NpuRegistries.NEURAL_CORTEX_BE.get(), pos, state);
        mainNode.setVisualRepresentation(NpuRegistries.NEURAL_CORTEX_ITEM.get());
    }

    public IManagedGridNode getMainNode() {
        return mainNode;
    }

    public ItemStack getPattern(int slot) {
        return patterns.getStackInSlot(slot);
    }

    public void setPattern(int slot, ItemStack stack) {
        patterns.setItemDirect(slot, stack.copy());
        patternsChanged();
    }

    public InternalInventory getPatternInventory() {
        return patterns;
    }

    private void patternsChanged() {
        dirtyPatterns = true;
        setChanged();
        ICraftingProvider.requestUpdate(mainNode);
    }

    // ---- InternalInventoryHost ---------------------------------------------------------------

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        patternsChanged();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        patternsChanged();
    }

    @Override
    public boolean isClientSide() {
        return level == null || level.isClientSide;
    }

    // ---- IActionHost / IPriorityHost ---------------------------------------------------------

    @Override
    public IGridNode getActionableNode() {
        return mainNode.getNode();
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public void setPriority(int priority) {
        this.priority = priority;
        setChanged();
        ICraftingProvider.requestUpdate(mainNode);
    }

    @Override
    public int getPatternPriority() {
        return priority;
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(NpuRegistries.CORTEX_MENU.get(), player, MenuLocators.forBlockEntity(this));
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(NpuRegistries.NEURAL_CORTEX_ITEM.get());
    }

    // ---- lifecycle -------------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            GridHelper.onFirstTick(this, be -> be.mainNode.create(be.level, be.worldPosition));
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        recheckBuses(); // runs next tick, when this Cortex has left the grid
        mainNode.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        mainNode.destroy();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        patterns.writeToNBT(tag, "patterns", registries);
        tag.putInt("priority", priority);
        mainNode.saveToNBT(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        patterns.readFromNBT(tag, "patterns", registries);
        priority = tag.getInt("priority");
        mainNode.loadFromNBT(tag);
        dirtyPatterns = true;
    }

    @Override
    public IGridNode getGridNode(Direction dir) {
        return mainNode.getNode();
    }

    // ---- ICraftingProvider -----------------------------------------------------------------

    private void rebuildPatterns() {
        dirtyPatterns = false;
        recipeTypes.clear();
        if (level == null) {
            details = List.of();
            return;
        }
        List<IPatternDetails> out = new ArrayList<>();
        for (ItemStack stack : patterns) {
            if (!(stack.getItem() instanceof NeuralPatternItem)) {
                continue;
            }
            for (NeuralPatternContents.Entry entry : NeuralPatternItem.contents(stack).entries()) {
                IPatternDetails d = PatternDetailsHelper.decodePattern(entry.pattern(), level);
                if (d == null) {
                    AeNpu.LOG.warn("Neural Cortex at {}: undecodable sub-pattern {}", worldPosition, entry.pattern());
                    continue;
                }
                out.add(d);
                recipeTypes.putIfAbsent(d.getDefinition(), entry.recipeType());
            }
        }
        details = List.copyOf(out);
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        if (dirtyPatterns) {
            rebuildPatterns();
        }
        return details;
    }

    public String recipeTypeOf(IPatternDetails d) {
        if (dirtyPatterns) {
            rebuildPatterns();
        }
        return recipeTypes.getOrDefault(d.getDefinition(), "");
    }

    /** status of every sub-pattern for the Cortex screen (server side) */
    public List<com.ensar.aenpu.net.CortexStatusPayload.Row> statusRows() {
        List<com.ensar.aenpu.net.CortexStatusPayload.Row> out = new ArrayList<>();
        IGrid grid = mainNode.getGrid();
        List<SynapseBusPart> buses = new ArrayList<>();
        if (grid != null) {
            grid.getActiveMachines(SynapseBusPart.class).forEach(b -> {
                if (b.reachableCortexes().contains(this)) {
                    buses.add(b); // its own buses, and the stopped ones that also reach this Cortex
                }
            });
        }
        for (IPatternDetails d : getAvailablePatterns()) {
            var primary = d.getPrimaryOutput();
            String type = recipeTypeOf(d);
            List<com.ensar.aenpu.net.CortexStatusPayload.BusRef> refs = new ArrayList<>();
            for (SynapseBusPart bus : buses) {
                if (bus.handles(type, d) && refs.size() < 64) {
                    refs.add(new com.ensar.aenpu.net.CortexStatusPayload.BusRef(bus.getBlockEntity().getBlockPos(),
                            bus.getSide(), !bus.canAcceptWork() || bus.pendingAmount(primary.what()) > 0));
                }
            }
            out.add(new com.ensar.aenpu.net.CortexStatusPayload.Row(primary.what(), primary.amount(), type, refs));
            if (out.size() >= com.ensar.aenpu.net.CortexStatusPayload.MAX_ROWS) {
                break;
            }
        }
        return out;
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive()) {
            return false;
        }
        String type = recipeTypeOf(pattern);
        List<SynapseBusPart> buses = new ArrayList<>();
        for (SynapseBusPart bus : grid.getActiveMachines(SynapseBusPart.class)) {
            if (bus.ownCortex() == this && bus.handles(type, pattern) && bus.canAcceptWork()) {
                buses.add(bus);
            }
        }
        if (buses.isEmpty()) {
            return false;
        }
        // stable order, then rotate so parallel machines share the work
        buses.sort(Comparator.comparingLong((SynapseBusPart b) -> b.getBlockEntity().getBlockPos().asLong())
                .thenComparing(b -> b.getSide().ordinal()));
        int start = Math.floorMod(roundRobin, buses.size());
        for (int i = 0; i < buses.size(); i++) {
            SynapseBusPart bus = buses.get((start + i) % buses.size());
            if (bus.push(pattern, inputs)) {
                roundRobin = start + i + 1;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isBusy() {
        return false;
    }
}
