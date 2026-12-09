package com.ensar.aenpu.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.slot.AppEngSlot;
import com.ensar.aenpu.blockentity.NeuralCortexBlockEntity;
import com.ensar.aenpu.net.CortexStatusPayload;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Neural Cortex: 9 Neural Pattern slots, player inventory, and a status list sent from the server. */
public class NeuralCortexMenu extends AEBaseMenu implements com.ensar.aenpu.terminal.PlanHost {
    private static final int STATUS_INTERVAL = 10;

    private final NeuralCortexBlockEntity host;
    private int ticks;
    private List<CortexStatusPayload.Row> lastSent;
    // client side
    private List<CortexStatusPayload.Row> rows = List.of();

    public NeuralCortexMenu(int id, Inventory playerInventory, NeuralCortexBlockEntity host) {
        super(NpuRegistries.CORTEX_MENU.get(), id, playerInventory, host);
        this.host = host;
        var inv = host.getPatternInventory();
        for (int i = 0; i < inv.size(); i++) {
            addSlot(new AppEngSlot(inv, i), SlotSemantics.ENCODED_PATTERN);
        }
        createPlayerInventorySlots(playerInventory);
    }

    public NeuralCortexBlockEntity getHost() {
        return host;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (isServerSide() && getPlayer() instanceof ServerPlayer sp && (ticks++ % STATUS_INTERVAL == 0)) {
            var now = host.statusRows();
            if (!now.equals(lastSent)) {
                lastSent = now;
                PacketDistributor.sendToPlayer(sp, new CortexStatusPayload(now));
            }
        }
    }

    public void clientReceive(CortexStatusPayload p) {
        rows = p.rows();
    }

    public List<CortexStatusPayload.Row> rows() {
        return rows;
    }

    // ---- read-only plan view of an inserted Neural Pattern (PlanHost) --------------------------

    private @org.jetbrains.annotations.Nullable com.ensar.aenpu.net.KeyInfoPayload pendingInfo;

    @Override
    public boolean isNeural() {
        return true;
    }

    @Override
    public boolean viewOnly() {
        return true;
    }

    /** like the terminals, but "has a pattern" ignores the Neural Cortexes (their sub-patterns are the plan) */
    @Override
    public void handleQuery(ServerPlayer player, List<appeng.api.stacks.AEKey> keys) {
        var g = host.getMainNode().getGrid();
        boolean online = g != null && host.getMainNode().isActive();
        List<com.ensar.aenpu.net.KeyInfoPayload.Entry> out = new java.util.ArrayList<>();
        if (online) {
            var inv = g.getStorageService().getCachedInventory();
            for (var k : keys.subList(0, Math.min(keys.size(), com.ensar.aenpu.terminal.NeuralPlanningMenu.MAX_QUERY))) {
                out.add(new com.ensar.aenpu.net.KeyInfoPayload.Entry(k, inv.get(k),
                        com.ensar.aenpu.terminal.PatternEncoder.hasPlainPattern(g, k)));
            }
        }
        PacketDistributor.sendToPlayer(player, new com.ensar.aenpu.net.KeyInfoPayload(out, 0, online));
    }

    @Override
    public void clientReceive(com.ensar.aenpu.net.KeyInfoPayload p) {
        pendingInfo = p;
    }

    @Override
    public com.ensar.aenpu.net.KeyInfoPayload takeInfo() {
        var p = pendingInfo;
        pendingInfo = null;
        return p;
    }

    @Override
    public com.ensar.aenpu.net.EncodeResultPayload takeResult() {
        return null;
    }

    @Override
    public net.minecraft.world.item.ItemStack edit() {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public com.ensar.aenpu.net.OutputStatePayload output() {
        return new com.ensar.aenpu.net.OutputStatePayload(net.minecraft.world.item.ItemStack.EMPTY, 0);
    }

    /** client: the Neural Pattern in pattern slot {@code i} */
    public net.minecraft.world.item.ItemStack pattern(int i) {
        var slots = getSlots(SlotSemantics.ENCODED_PATTERN);
        return i < slots.size() ? slots.get(i).getItem() : net.minecraft.world.item.ItemStack.EMPTY;
    }
}
