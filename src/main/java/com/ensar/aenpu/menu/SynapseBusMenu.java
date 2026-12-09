package com.ensar.aenpu.menu;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.menu.implementations.UpgradeableMenu;
import com.ensar.aenpu.blockentity.NeuralCortexBlockEntity;
import com.ensar.aenpu.net.BusActionPayload;
import com.ensar.aenpu.net.BusStatePayload;
import com.ensar.aenpu.part.SynapseBusPart;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Synapse Bus: which sub-patterns it takes, machine sides, blocking, upgrades, and what it still waits for. */
public class SynapseBusMenu extends UpgradeableMenu<SynapseBusPart> {
    private static final int STATE_INTERVAL = 10;

    private int ticks;
    private BusStatePayload lastSent;
    /** server: the definitions behind the entries last sent, by index */
    private List<AEItemKey> definitions = List.of();
    // client side
    private BusStatePayload state;

    public SynapseBusMenu(int id, Inventory playerInventory, SynapseBusPart host) {
        super(NpuRegistries.BUS_MENU.get(), id, playerInventory, host);
    }

    /** the bus has no fuzzy / redstone settings; AE2's default would throw */
    @Override
    protected void loadSettingsFromHost(appeng.api.util.IConfigManager cm) {
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (isServerSide() && getPlayer() instanceof ServerPlayer sp && (ticks++ % STATE_INTERVAL == 0)) {
            sendState(sp);
        }
    }

    private void sendState(ServerPlayer sp) {
        var now = buildState();
        if (!now.equals(lastSent)) {
            lastSent = now;
            PacketDistributor.sendToPlayer(sp, now);
        }
    }

    private BusStatePayload buildState() {
        SynapseBusPart bus = getHost();
        List<BusStatePayload.Entry> entries = new ArrayList<>();
        List<AEItemKey> defs = new ArrayList<>();
        var grid = bus.getMainNode().getGrid();
        if (grid != null) {
            List<NeuralCortexBlockEntity> cortexes = new ArrayList<>();
            var own = bus.ownCortex();
            if (own != null) {
                cortexes.add(own); // only the Cortex this bus hangs behind
            }
            outer:
            for (var cortex : cortexes) {
                for (IPatternDetails d : cortex.getAvailablePatterns()) {
                    if (entries.size() >= BusStatePayload.MAX_ENTRIES) {
                        break outer;
                    }
                    String type = cortex.recipeTypeOf(d);
                    var out = d.getPrimaryOutput();
                    entries.add(new BusStatePayload.Entry(cortex.getBlockPos(), out.what(), out.amount(), type,
                            bus.handles(type, d)));
                    defs.add(d.getDefinition());
                }
            }
        }
        definitions = defs;
        List<BusStatePayload.Amount> waiting = new ArrayList<>();
        for (var e : bus.pendingOutputs()) {
            if (waiting.size() < BusStatePayload.MAX_WAITING) {
                waiting.add(new BusStatePayload.Amount(e.getKey(), e.getLongValue()));
            }
        }
        List<String> subscribed = entries.stream().map(BusStatePayload.Entry::type).distinct()
                .filter(bus::hasRecipeType).toList();
        if (bus.hasRecipeType(SynapseBusPart.ANY_TYPE)) {
            subscribed = new ArrayList<>(subscribed);
            subscribed.add(SynapseBusPart.ANY_TYPE);
        }
        return new BusStatePayload(bus.machineName(), bus.machinePos(), bus.isBlocking(), faceId(bus.getInsertFace()),
                faceId(bus.getExtractFace()), waiting, subscribed, entries,
                bus.reachableCortexes().size());
    }

    static int faceId(@Nullable Direction d) {
        return d == null ? -1 : d.get3DDataValue();
    }

    @Nullable
    static Direction cycle(@Nullable Direction d, int dir) {
        int i = Math.floorMod(faceId(d) + 1 + dir, 7) - 1; // -1 = side touching the bus, then down..east
        return i < 0 ? null : Direction.from3DDataValue(i);
    }

    public void handleAction(ServerPlayer sp, BusActionPayload p) {
        SynapseBusPart bus = getHost();
        var sent = lastSent;
        boolean validIndex = sent != null && p.index() >= 0 && p.index() < definitions.size();
        switch (p.action()) {
            case SELECT -> {
                if (validIndex) {
                    select(definitions.get(p.index()), p.value() != 0);
                }
            }
            case SELECT_GROUP -> {
                if (validIndex) {
                    var e = sent.entries().get(p.index());
                    for (int i = 0; i < sent.entries().size(); i++) {
                        var o = sent.entries().get(i);
                        if (o.cortex().equals(e.cortex()) && o.type().equals(e.type())) {
                            select(definitions.get(i), p.value() != 0);
                        }
                    }
                }
            }
            case SUBSCRIBE -> {
                if (validIndex) {
                    String type = sent.entries().get(p.index()).type();
                    if (p.value() != 0) {
                        bus.addRecipeType(type);
                    } else {
                        bus.removeRecipeType(type);
                    }
                }
            }
            case BLOCKING -> bus.setBlocking(p.value() != 0);
            case INSERT_FACE -> bus.setInsertFace(cycle(bus.getInsertFace(), p.value()));
            case EXTRACT_FACE -> bus.setExtractFace(cycle(bus.getExtractFace(), p.value()));
            case CLEAR_PENDING -> bus.clearPending();
        }
        sendState(sp);
    }

    private void select(AEItemKey def, boolean on) {
        if (on) {
            getHost().addPatternDefinition(def);
        } else {
            getHost().removePatternDefinition(def);
        }
    }

    public void clientReceive(BusStatePayload p) {
        state = p;
    }

    @Nullable
    public BusStatePayload state() {
        return state;
    }

    public void send(BusActionPayload.Action action, int index, int value) {
        PacketDistributor.sendToServer(new BusActionPayload(action, index, value));
    }
}
