package com.ensar.aenpu.client;

import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.client.screen.NeuralPlanningScreen;
import com.ensar.aenpu.client.screen.PlanSession;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.ensar.aenpu.registry.NpuRegistries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@Mod(value = AeNpu.MOD_ID, dist = Dist.CLIENT)
public final class AeNpuClient {
    public AeNpuClient(IEventBus modBus) {
        modBus.addListener(AeNpuClient::registerScreens);
        modBus.addListener(AeNpuClient::registerItemColors);
        NeoForge.EVENT_BUS.addListener(Highlights::render);
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            // dev: /aenpujei <item> logs what JEI gives us for that output
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RegisterClientCommandsEvent e) ->
                    e.getDispatcher().register(net.minecraft.commands.Commands.literal("aenpujei")
                            .then(net.minecraft.commands.Commands.argument("item",
                                    net.minecraft.commands.arguments.ResourceLocationArgument.id()).executes(ctx -> {
                                var id = net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "item");
                                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
                                com.ensar.aenpu.client.jei.JeiRecipeSource.dump(appeng.api.stacks.AEItemKey.of(item));
                                return 1;
                            }))));
        }
        NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent e) -> PlanSession.invalidateRecipes());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> PlanSession.invalidateRecipes());
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(NpuRegistries.PLANNING_MENU.get(),
                (com.ensar.aenpu.terminal.NeuralPlanningMenu m, net.minecraft.world.entity.player.Inventory i,
                        net.minecraft.network.chat.Component t) -> new NeuralPlanningScreen<>(m, i, t));
        event.register(NpuRegistries.ENCODING_MENU.get(),
                (com.ensar.aenpu.terminal.NeuralPlanningMenu m, net.minecraft.world.entity.player.Inventory i,
                        net.minecraft.network.chat.Component t) -> new NeuralPlanningScreen<>(m, i, t));
        appeng.init.client.InitScreens.register(event, NpuRegistries.CORTEX_MENU.get(),
                com.ensar.aenpu.client.screen.NeuralCortexScreen::new, "/screens/aenpu/neural_cortex.json");
        appeng.init.client.InitScreens.register(event, NpuRegistries.BUS_MENU.get(),
                com.ensar.aenpu.client.screen.SynapseBusScreen::new, "/screens/aenpu/synapse_bus.json");
    }

    /** terminal item: the three light layers are tinted like AE2's own terminals (fluix colours, opaque) */
    private static void registerItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item e) {
        var color = new appeng.client.render.StaticItemColor(appeng.api.util.AEColor.TRANSPARENT);
        e.register((stack, tint) -> 0xFF000000 | color.getColor(stack, tint),
                com.ensar.aenpu.registry.NpuRegistries.NEURAL_PLANNING_TERMINAL.get(),
                com.ensar.aenpu.registry.NpuRegistries.NEURAL_ENCODING_TERMINAL.get());
    }
}
