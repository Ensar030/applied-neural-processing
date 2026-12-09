package com.ensar.aenpu;

import appeng.crafting.pattern.EncodedPatternItem;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.pattern.NeuralPatternContents;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Development helpers, only registered in the dev environment (never in a built jar): {@code /aenpu demo},
 * {@code /aenpu pack <recipe type>} and {@code /aenpu m6setup} (test network for the encoding round trip).
 */
final class DevCommands {
    private DevCommands() {
    }

    private static NeuralPatternContents.Entry demo(String in, String out, String type) {
        var item = (java.util.function.Function<String, appeng.api.stacks.GenericStack>) id ->
                new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                net.minecraft.resources.ResourceLocation.parse(id))), 1);
        return new NeuralPatternContents.Entry(appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(
                List.of(item.apply(in)), List.of(item.apply(out))), type);
    }

    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("aenpu").requires(s -> s.hasPermission(2))
                .then(Commands.literal("demo").executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    player.getInventory().add(NeuralPatternItem.create(new NeuralPatternContents(List.of(
                            demo("minecraft:raw_iron", "minecraft:iron_ingot", "minecraft:smelting"),
                            demo("minecraft:sand", "minecraft:glass", "minecraft:smelting"),
                            demo("minecraft:cobblestone", "minecraft:stone", "minecraft:smelting"),
                            demo("ae2:silicon", "ae2:printed_silicon", "ae2:inscriber"),
                            demo("minecraft:gold_ingot", "ae2:printed_logic_processor", "ae2:inscriber"),
                            demo("minecraft:diamond", "ae2:printed_engineering_processor", "ae2:inscriber"),
                            demo("ae2:certus_quartz_crystal", "ae2:charged_certus_quartz_crystal", "ae2:charger")))));
                    return 1;
                }))
                .then(Commands.literal("planpattern").executes(ctx -> planPattern(ctx.getSource())))
                .then(Commands.literal("m6setup").executes(ctx -> m6setup(ctx.getSource())))
                .then(Commands.literal("pack").then(Commands.argument("type", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            String type = StringArgumentType.getString(ctx, "type");
                            List<NeuralPatternContents.Entry> entries = new ArrayList<>();
                            var inv = player.getInventory();
                            for (int i = 0; i < inv.getContainerSize(); i++) {
                                ItemStack s = inv.getItem(i);
                                if (s.getItem() instanceof EncodedPatternItem<?>) {
                                    for (int n = 0; n < s.getCount(); n++) {
                                        entries.add(new NeuralPatternContents.Entry(s.copyWithCount(1), type));
                                    }
                                    inv.setItem(i, ItemStack.EMPTY);
                                }
                            }
                            if (entries.isEmpty()) {
                                ctx.getSource().sendFailure(Component.literal("No encoded patterns in inventory"));
                                return 0;
                            }
                            player.getInventory().add(NeuralPatternItem.create(new NeuralPatternContents(entries)));
                            ctx.getSource().sendSuccess(() -> Component.literal("Packed " + entries.size()
                                    + " patterns as " + type), false);
                            return entries.size();
                        }))));
    }

    /** test world: energy cell 20,-60,5 / cortex 21 / cable 22 with Synapse Bus down onto a furnace */
    private static int m6setup(net.minecraft.commands.CommandSourceStack src) {
        var level = src.getLevel();
        var drivePos = new net.minecraft.core.BlockPos(19, -60, 5);
        level.setBlockAndUpdate(drivePos, appeng.core.definitions.AEBlocks.DRIVE.block().defaultBlockState());
        if (level.getBlockEntity(drivePos) instanceof appeng.blockentity.storage.DriveBlockEntity drive) {
            drive.getInternalInventory().insertItem(0, appeng.core.definitions.AEItems.ITEM_CELL_4K.stack(), false);
        }
        level.setBlockAndUpdate(new net.minecraft.core.BlockPos(20, -60, 4),
                appeng.core.definitions.AEBlocks.CRAFTING_STORAGE_4K.block().defaultBlockState());
        var termPos = new net.minecraft.core.BlockPos(22, -60, 6);
        appeng.api.parts.PartHelper.setPart(level, termPos, null, null,
                appeng.core.definitions.AEParts.GLASS_CABLE.item(appeng.api.util.AEColor.TRANSPARENT));
        appeng.api.parts.PartHelper.setPart(level, termPos, net.minecraft.core.Direction.SOUTH, null,
                com.ensar.aenpu.registry.NpuRegistries.NEURAL_ENCODING_TERMINAL.get());
        var furnace = new net.minecraft.core.BlockPos(22, -61, 5);
        if (level.getBlockEntity(furnace) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f) {
            f.setItem(1, new ItemStack(net.minecraft.world.item.Items.COAL, 32));
        }
        if (appeng.api.parts.PartHelper.getPart(level, new net.minecraft.core.BlockPos(22, -60, 5),
                net.minecraft.core.Direction.DOWN) instanceof com.ensar.aenpu.part.SynapseBusPart bus) {
            bus.setExtractFace(net.minecraft.core.Direction.DOWN);
        }
        src.getServer().execute(() -> {
            // next tick: the drive is on the grid
            if (level.getBlockEntity(new net.minecraft.core.BlockPos(21, -60, 5))
                    instanceof com.ensar.aenpu.blockentity.NeuralCortexBlockEntity cortex
                    && cortex.getMainNode().getGrid() != null) {
                var inv = cortex.getMainNode().getGrid().getStorageService().getInventory();
                var s = appeng.api.networking.security.IActionSource.empty();
                inv.insert(appeng.api.stacks.AEItemKey.of(com.ensar.aenpu.registry.NpuRegistries.BLANK_NEURAL_PATTERN.get()),
                        4, appeng.api.config.Actionable.MODULATE, s);
                inv.insert(appeng.api.stacks.AEItemKey.of(net.minecraft.world.item.Items.SAND), 64,
                        appeng.api.config.Actionable.MODULATE, s);
            }
        });
        src.sendSuccess(() -> Component.literal("M6 test network placed"), false);
        return 1;
    }

    /** a Neural Pattern with plan data: 8 sticks from oak logs (planks, sticks), for the plan view */
    private static int planPattern(net.minecraft.commands.CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = src.getPlayerOrException();
        var level = src.getLevel();
        appeng.api.stacks.AEKey stick = appeng.api.stacks.AEItemKey.of(net.minecraft.world.item.Items.STICK);
        appeng.api.stacks.AEKey planks = appeng.api.stacks.AEItemKey.of(net.minecraft.world.item.Items.OAK_PLANKS);
        var choices = new com.ensar.aenpu.calc.PlanChoices<appeng.api.stacks.AEKey>()
                .chooseRecipe(stick, "minecraft:stick")
                .chooseVariant("minecraft:stick", 0, planks).chooseVariant("minecraft:stick", 1, planks);
        var plan = new com.ensar.aenpu.calc.Planner<>(new com.ensar.aenpu.calc.mc.VanillaRecipeSource(
                level.getRecipeManager(), level.registryAccess()),
                com.ensar.aenpu.calc.mc.NpuPlanning.context(null, false)).plan(stick, 8, choices);
        List<NeuralPatternContents.Entry> entries = new ArrayList<>();
        for (var step : com.ensar.aenpu.terminal.EncodeStep.of(plan)) {
            var b = com.ensar.aenpu.terminal.PatternEncoder.build(level, step);
            if (b.pattern() != null) {
                entries.add(new NeuralPatternContents.Entry(b.pattern(), step.type()));
            }
        }
        var spec = com.ensar.aenpu.pattern.PlanSpec.of(stick, 8, choices, true, false);
        player.getInventory().add(NeuralPatternItem.create(new NeuralPatternContents(entries, java.util.Optional.of(spec))));
        src.sendSuccess(() -> Component.literal("Neural Pattern with plan: " + entries.size() + " steps"), false);
        return 1;
    }
}
