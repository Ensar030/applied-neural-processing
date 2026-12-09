package com.ensar.aenpu.net;

import com.ensar.aenpu.terminal.NeuralPlanningMenu;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Network payloads of the Neural Planning Terminal. Replies are handed to the open menu. */
public final class NpuPayloads {
    private NpuPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(QueryKeysPayload.TYPE, QueryKeysPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof com.ensar.aenpu.terminal.PlanHost m
                    && sp.containerMenu.stillValid(sp)) {
                m.handleQuery(sp, p.keys());
            }
        });
        r.playToServer(EncodePayload.TYPE, EncodePayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof NeuralPlanningMenu m && m.stillValid(sp)) {
                m.handleEncode(sp, p.steps(), p.skipExisting(), p.plan().orElse(null));
            }
        });
        r.playToServer(TakeOutputPayload.TYPE, TakeOutputPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof NeuralPlanningMenu m && m.stillValid(sp)) {
                m.handleTake(sp, p.toInventory());
            }
        });
        r.playToServer(EditClickPayload.TYPE, EditClickPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof NeuralPlanningMenu m && m.stillValid(sp)) {
                m.handleEditClick(sp, p.toInventory());
            }
        });
        r.playToClient(EditSlotPayload.TYPE, EditSlotPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof NeuralPlanningMenu m) {
                m.clientReceive(p);
            }
        });
        r.playToClient(OutputStatePayload.TYPE, OutputStatePayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof NeuralPlanningMenu m) {
                m.clientReceive(p);
            }
        });
        r.playToClient(CortexStatusPayload.TYPE, CortexStatusPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof com.ensar.aenpu.menu.NeuralCortexMenu m) {
                m.clientReceive(p);
            }
        });
        r.playToServer(BusActionPayload.TYPE, BusActionPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof com.ensar.aenpu.menu.SynapseBusMenu m
                    && m.stillValid(sp)) {
                m.handleAction(sp, p);
            }
        });
        r.playToClient(BusStatePayload.TYPE, BusStatePayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof com.ensar.aenpu.menu.SynapseBusMenu m) {
                m.clientReceive(p);
            }
        });
        r.playToClient(KeyInfoPayload.TYPE, KeyInfoPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof com.ensar.aenpu.terminal.PlanHost m) {
                m.clientReceive(p);
            }
        });
        r.playToClient(EncodeResultPayload.TYPE, EncodeResultPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player().containerMenu instanceof NeuralPlanningMenu m) {
                m.clientReceive(p);
            }
        });
    }
}
