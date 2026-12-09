package com.ensar.aenpu.terminal;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import appeng.menu.AEBaseMenu;
import com.ensar.aenpu.net.EncodeResultPayload;
import com.ensar.aenpu.net.KeyInfoPayload;
import com.ensar.aenpu.net.OutputStatePayload;
import com.ensar.aenpu.part.NeuralPlanningTerminalPart;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Menu of the Neural Planning Terminal. No slots: the server answers stock/pattern queries for the keys
 * of the client's plan, encodes patterns onto the terminal's output stack and hands them out one by one. Client-side, replies are parked here and picked
 * up by the screen (keeps client classes out of common code).
 */
public class NeuralPlanningMenu extends AEBaseMenu implements PlanHost {
    public static final int MAX_QUERY = 512;

    private final NeuralPlanningTerminalPart host;
    // client side: latest replies, consumed by the screen
    private @Nullable KeyInfoPayload pendingInfo;
    private @Nullable EncodeResultPayload pendingResult;
    private OutputStatePayload output = new OutputStatePayload(ItemStack.EMPTY, 0);

    private ItemStack edit = ItemStack.EMPTY;

    public NeuralPlanningMenu(int id, Inventory playerInventory, NeuralPlanningTerminalPart host) {
        super(host.isNeural() ? NpuRegistries.ENCODING_MENU.get() : NpuRegistries.PLANNING_MENU.get(), id,
                playerInventory, host);
        this.host = host;
    }

    /** Neural Encoding Terminal: one Neural Pattern per encode */
    @Override
    public boolean isNeural() {
        return host.isNeural();
    }

    /**
     * Re-encoding a loaded Neural Pattern rewrites it in the edit slot and takes no blank (proposal, see PLAN M6).
     * An empty edit slot takes one Blank Neural Pattern and puts the result on the output stack.
     */
    public static final boolean REWRITE_LOADED = true;

    private @Nullable IGrid grid() {
        return host.getMainNode().getGrid();
    }

    // ---- server ------------------------------------------------------------------------------

    @Override
    public void handleQuery(ServerPlayer player, List<AEKey> keys) {
        IGrid g = grid();
        List<KeyInfoPayload.Entry> out = new ArrayList<>();
        long blanks = 0;
        if (g != null && host.getMainNode().isActive()) {
            var inv = g.getStorageService().getCachedInventory();
            var crafting = g.getCraftingService();
            for (AEKey k : keys.subList(0, Math.min(keys.size(), MAX_QUERY))) {
                out.add(new KeyInfoPayload.Entry(k, inv.get(k), crafting.isCraftable(k)));
            }
            blanks = inv.get(AEItemKey.of(isNeural() ? NpuRegistries.BLANK_NEURAL_PATTERN.get() : AEItems.BLANK_PATTERN));
        }
        PacketDistributor.sendToPlayer(player, new KeyInfoPayload(out, blanks, g != null && host.getMainNode().isActive()));
        sendOutput(player);
    }

    private void sendOutput(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new OutputStatePayload(host.peekOutput(), host.output().size()));
        if (host instanceof com.ensar.aenpu.part.NeuralEncodingTerminalPart enc) {
            PacketDistributor.sendToPlayer(player, new com.ensar.aenpu.net.EditSlotPayload(enc.edit()));
        }
    }

    /** edit slot of the Encoding Terminal: put a Neural Pattern in (swap) or take it out */
    public void handleEditClick(ServerPlayer player, boolean toInventory) {
        if (!(host instanceof com.ensar.aenpu.part.NeuralEncodingTerminalPart enc)) {
            return;
        }
        ItemStack cursor = getCarried();
        if (cursor.getItem() instanceof com.ensar.aenpu.item.NeuralPatternItem) {
            ItemStack old = enc.edit();
            enc.setEdit(cursor.split(1));
            if (!old.isEmpty()) {
                if (cursor.isEmpty()) {
                    setCarried(old);
                } else if (!player.getInventory().add(old)) {
                    player.drop(old, false);
                }
            }
        } else if (!enc.edit().isEmpty()) {
            if (toInventory) {
                if (player.getInventory().add(enc.edit().copy())) {
                    enc.takeEdit();
                }
            } else if (cursor.isEmpty()) {
                setCarried(enc.takeEdit());
            }
        }
        sendOutput(player);
    }

    /** top pattern of the output stack onto the cursor (if free) or into the inventory */
    public void handleTake(ServerPlayer player, boolean toInventory) {
        ItemStack top = host.peekOutput();
        if (!top.isEmpty()) {
            if (toInventory) {
                if (player.getInventory().add(top.copy())) {
                    host.popOutput();
                }
            } else if (getCarried().isEmpty()) {
                setCarried(host.popOutput());
            }
        }
        sendOutput(player);
    }

    public void handleEncode(ServerPlayer player, List<EncodeStep> steps, boolean skipExisting,
            @Nullable com.ensar.aenpu.pattern.PlanSpec plan) {
        IGrid g = grid();
        if (g == null || !host.getMainNode().isActive()) {
            PacketDistributor.sendToPlayer(player, new EncodeResultPayload(0, 0,
                    List.of(Component.translatable("gui.aenpu.encode.error.offline"))));
            return;
        }
        if (host instanceof com.ensar.aenpu.part.NeuralEncodingTerminalPart enc) {
            boolean rewrite = REWRITE_LOADED && !enc.edit().isEmpty();
            if (!rewrite && host.outputRoom() < 1) {
                PacketDistributor.sendToPlayer(player, new EncodeResultPayload(0, 0,
                        List.of(Component.translatable("gui.aenpu.encode.error.output_full", 0))));
                return;
            }
            var r = PatternEncoder.encodeNeural(player.level(), g, getActionSource(), steps, skipExisting, plan,
                    !rewrite);
            if (r.pattern() != null) {
                if (rewrite) {
                    enc.setEdit(r.pattern());
                } else {
                    host.pushOutput(List.of(r.pattern()));
                }
            }
            PacketDistributor.sendToPlayer(player, new EncodeResultPayload(r.pattern() == null ? 0 : 1, r.skipped(),
                    r.errors()));
            sendOutput(player);
            return;
        }
        var r = PatternEncoder.encode(player.level(), g, getActionSource(), steps, skipExisting, host.outputRoom());
        host.pushOutput(r.patterns());
        PacketDistributor.sendToPlayer(player, new EncodeResultPayload(r.patterns().size(), r.skipped(), r.errors()));
        sendOutput(player);
    }

    // ---- client ------------------------------------------------------------------------------

    @Override
    public void clientReceive(KeyInfoPayload p) {
        pendingInfo = p;
    }

    public void clientReceive(EncodeResultPayload p) {
        pendingResult = p;
    }

    public void clientReceive(OutputStatePayload p) {
        output = p;
    }

    public void clientReceive(com.ensar.aenpu.net.EditSlotPayload p) {
        edit = p.stack();
    }

    /** client: the Neural Pattern in the edit slot */
    @Override
    public ItemStack edit() {
        return edit;
    }

    /** client: what the output slot shows */
    @Override
    public OutputStatePayload output() {
        return output;
    }

    @Override
    public @Nullable KeyInfoPayload takeInfo() {
        var p = pendingInfo;
        pendingInfo = null;
        return p;
    }

    @Override
    public @Nullable EncodeResultPayload takeResult() {
        var p = pendingResult;
        pendingResult = null;
        return p;
    }

    public NeuralPlanningTerminalPart getHost() {
        return host;
    }
}
