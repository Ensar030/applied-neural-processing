package com.ensar.aenpu.gametest;

import com.ensar.aenpu.AeNpu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AeNpu.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BootGameTests {
    private BootGameTests() {
    }

    @GameTest(template = "empty")
    public static void loadsWithAe2(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded(AeNpu.MOD_ID), "aenpu is not loaded");
        h.assertTrue(ModList.get().isLoaded("ae2"), "ae2 is not loaded");
        // AE2 parts we build on: pattern provider, molecular assembler, the three processors and presses
        for (String item : new String[] {"pattern_provider", "molecular_assembler", "blank_pattern",
                "calculation_processor_press", "engineering_processor_press", "printed_silicon", "charger"}) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("ae2", item);
            h.assertTrue(BuiltInRegistries.ITEM.containsKey(id), "missing AE2 item " + id);
        }
        h.assertTrue(BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(AeNpu.id("main")), "creative tab missing");
        h.succeed();
    }
}
