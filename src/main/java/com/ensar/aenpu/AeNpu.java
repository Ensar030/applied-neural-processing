package com.ensar.aenpu;

import com.ensar.aenpu.registry.NpuRegistries;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(AeNpu.MOD_ID)
public final class AeNpu {
    public static final String MOD_ID = "aenpu";
    public static final Logger LOG = LogUtils.getLogger();

    public AeNpu(IEventBus modBus, ModContainer container) {
        NpuRegistries.register(modBus);
        com.ensar.aenpu.part.NeuralPlanningTerminalPart.registerModels();
        com.ensar.aenpu.part.SynapseBusPart.registerModels();
        com.ensar.aenpu.part.NeuralEncodingTerminalPart.registerEncodingModels();
        modBus.addListener(com.ensar.aenpu.net.NpuPayloads::register);
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(DevCommands::register);
        }
        LOG.info("Applied Neural Processing loaded");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
