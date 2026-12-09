package com.ensar.aenpu.item;

import com.ensar.aenpu.pattern.NeuralPatternContents;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Encoded Neural Pattern: holds many ordinary AE2 patterns. Content lives in a data component. */
public class NeuralPatternItem extends Item {
    public NeuralPatternItem(Properties props) {
        super(props.stacksTo(1));
    }

    public static NeuralPatternContents contents(ItemStack stack) {
        return stack.getOrDefault(NpuRegistries.NEURAL_PATTERN_CONTENTS.get(), NeuralPatternContents.EMPTY);
    }

    public static ItemStack create(NeuralPatternContents contents) {
        ItemStack stack = new ItemStack(NpuRegistries.NEURAL_PATTERN.get());
        stack.set(NpuRegistries.NEURAL_PATTERN_CONTENTS.get(), contents);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        int n = contents(stack).entries().size();
        lines.add(Component.translatable("tooltip.aenpu.neural_pattern.steps", n).withStyle(ChatFormatting.GRAY));
    }
}
