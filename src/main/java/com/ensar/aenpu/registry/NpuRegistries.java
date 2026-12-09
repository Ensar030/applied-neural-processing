package com.ensar.aenpu.registry;

import appeng.api.AECapabilities;
import appeng.api.parts.RegisterPartCapabilitiesEvent;
import appeng.items.parts.PartItem;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.block.NeuralCortexBlock;
import com.ensar.aenpu.blockentity.NeuralCortexBlockEntity;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.part.NeuralPlanningTerminalPart;
import com.ensar.aenpu.part.SynapseBusPart;
import com.ensar.aenpu.terminal.NeuralPlanningMenu;
import appeng.menu.implementations.MenuTypeBuilder;
import net.minecraft.world.inventory.MenuType;
import com.ensar.aenpu.pattern.NeuralPatternContents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Central registration of all aenpu content. */
public final class NpuRegistries {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AeNpu.MOD_ID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AeNpu.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AeNpu.MOD_ID);
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, AeNpu.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, AeNpu.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AeNpu.MOD_ID);

    // ---- data components ---------------------------------------------------------------------
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<NeuralPatternContents>> NEURAL_PATTERN_CONTENTS =
            COMPONENTS.registerComponentType("neural_pattern_contents", b -> b
                    .persistent(NeuralPatternContents.CODEC)
                    .networkSynchronized(NeuralPatternContents.STREAM_CODEC));

    // ---- blocks ------------------------------------------------------------------------------
    public static final DeferredBlock<NeuralCortexBlock> NEURAL_CORTEX = BLOCKS.registerBlock("neural_cortex",
            NeuralCortexBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.2f, 11f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NeuralCortexBlockEntity>> NEURAL_CORTEX_BE =
            BLOCK_ENTITIES.register("neural_cortex",
                    () -> BlockEntityType.Builder.of(NeuralCortexBlockEntity::new, NEURAL_CORTEX.get()).build(null));

    // ---- items -------------------------------------------------------------------------------
    public static final DeferredItem<BlockItem> NEURAL_CORTEX_ITEM = ITEMS.registerSimpleBlockItem(NEURAL_CORTEX);

    // NPU chain: water-transform → charger → inscriber (see PLAN.md §3)
    public static final DeferredItem<Item> NEURAL_CRYSTAL = ITEMS.registerSimpleItem("neural_crystal");
    public static final DeferredItem<Item> CHARGED_NEURAL_CRYSTAL = ITEMS.registerSimpleItem("charged_neural_crystal");
    public static final DeferredItem<Item> NEURAL_PROCESSOR_PRESS = ITEMS.registerSimpleItem("neural_processor_press");
    public static final DeferredItem<Item> PRINTED_NEURAL_CIRCUIT = ITEMS.registerSimpleItem("printed_neural_circuit");
    public static final DeferredItem<Item> NEURAL_PROCESSOR = ITEMS.registerSimpleItem("neural_processor");
    public static final DeferredItem<Item> BLANK_NEURAL_PATTERN = ITEMS.registerSimpleItem("blank_neural_pattern");

    public static final DeferredItem<NeuralPatternItem> NEURAL_PATTERN =
            ITEMS.registerItem("neural_pattern", NeuralPatternItem::new);

    public static final DeferredItem<PartItem<SynapseBusPart>> SYNAPSE_BUS = ITEMS.register("synapse_bus",
            () -> new PartItem<>(new Item.Properties(), SynapseBusPart.class, SynapseBusPart::new));

    public static final DeferredItem<PartItem<NeuralPlanningTerminalPart>> NEURAL_PLANNING_TERMINAL =
            ITEMS.register("neural_planning_terminal", () -> new PartItem<>(new Item.Properties(),
                    NeuralPlanningTerminalPart.class, NeuralPlanningTerminalPart::new));

    public static final DeferredItem<PartItem<com.ensar.aenpu.part.NeuralEncodingTerminalPart>> NEURAL_ENCODING_TERMINAL =
            ITEMS.register("neural_encoding_terminal", () -> new PartItem<>(new Item.Properties(),
                    com.ensar.aenpu.part.NeuralEncodingTerminalPart.class,
                    com.ensar.aenpu.part.NeuralEncodingTerminalPart::new));

    // ---- menus -------------------------------------------------------------------------------
    public static final DeferredHolder<MenuType<?>, MenuType<NeuralPlanningMenu>> PLANNING_MENU =
            MENUS.register("neural_planning_terminal", () -> MenuTypeBuilder
                    .create(NeuralPlanningMenu::new, NeuralPlanningTerminalPart.class)
                    .buildUnregistered(AeNpu.id("neural_planning_terminal")));

    public static final DeferredHolder<MenuType<?>, MenuType<NeuralPlanningMenu>> ENCODING_MENU =
            MENUS.register("neural_encoding_terminal", () -> MenuTypeBuilder
                    .create(NeuralPlanningMenu::new, com.ensar.aenpu.part.NeuralEncodingTerminalPart.class)
                    .buildUnregistered(AeNpu.id("neural_encoding_terminal")));

    public static final DeferredHolder<MenuType<?>, MenuType<com.ensar.aenpu.menu.NeuralCortexMenu>> CORTEX_MENU =
            MENUS.register("neural_cortex", () -> MenuTypeBuilder
                    .create(com.ensar.aenpu.menu.NeuralCortexMenu::new, NeuralCortexBlockEntity.class)
                    .buildUnregistered(AeNpu.id("neural_cortex")));

    public static final DeferredHolder<MenuType<?>, MenuType<com.ensar.aenpu.menu.SynapseBusMenu>> BUS_MENU =
            MENUS.register("synapse_bus", () -> MenuTypeBuilder
                    .create(com.ensar.aenpu.menu.SynapseBusMenu::new, SynapseBusPart.class)
                    .buildUnregistered(AeNpu.id("synapse_bus")));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.aenpu"))
                    .icon(() -> new ItemStack(NEURAL_PROCESSOR.get()))
                    .displayItems((params, output) -> ITEMS.getEntries().forEach(e -> {
                        // encoded Neural Patterns only come from the Encoding Terminal, like AE2's encoded patterns
                        if (e != NEURAL_PATTERN) {
                            output.accept(e.get());
                        }
                    }))
                    .build());

    private NpuRegistries() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        COMPONENTS.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(NpuRegistries::registerCapabilities);
        modBus.addListener(NpuRegistries::registerPartCapabilities);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.SPEED_CARD, SYNAPSE_BUS.get(), 4,
                    "item.aenpu.synapse_bus");
            appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.CAPACITY_CARD, SYNAPSE_BUS.get(), 2,
                    "item.aenpu.synapse_bus");
        }));
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, NEURAL_CORTEX_BE.get(), (be, ctx) -> be);
    }

    private static void registerPartCapabilities(RegisterPartCapabilitiesEvent event) {
        event.register(Capabilities.ItemHandler.BLOCK, (part, side) -> part.getReturnInventory(), SynapseBusPart.class);
    }
}
