package com.ensar.aenpu.calc;

import java.util.List;
import java.util.Objects;

/**
 * One recipe as the planner sees it, independent of Minecraft.
 *
 * @param id        unique id (recipe id, or JEI category + index); used to remember the player's choice
 * @param type      recipe type / machine category, e.g. {@code minecraft:smelting}; becomes the bus filter
 * @param inputs    consumed per craft; each input may offer alternatives (tags)
 * @param outputs   produced per craft; first entry is the primary output
 * @param catalysts kept by the machine, not consumed (e.g. inscriber presses); shown, never planned
 * @param crafting  true for crafting-table recipes (run in a Molecular Assembler as crafting pattern)
 */
public record CalcRecipe<K>(String id, String type, List<Ingredient<K>> inputs, List<Output<K>> outputs,
        List<K> catalysts, boolean crafting) {

    public CalcRecipe {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        catalysts = List.copyOf(catalysts);
    }

    /** How much of {@code key} one craft produces (0 if it is not an output). */
    public long outputPerCraft(K key) {
        long n = 0;
        for (Output<K> o : outputs) {
            if (o.key().equals(key)) {
                n += o.amount();
            }
        }
        return n;
    }

    /**
     * One input slot: any of {@code options} (all interchangeable), {@code amount} per craft. {@code perOption}
     * overrides the amount for single options (e.g. 2 Redstone instead of 20 mB Redstone chemical).
     */
    public record Ingredient<K>(List<K> options, long amount, java.util.Map<K, Long> perOption) {
        public Ingredient {
            options = List.copyOf(options);
            perOption = java.util.Map.copyOf(perOption);
            if (options.isEmpty() || amount <= 0) {
                throw new IllegalArgumentException("empty ingredient");
            }
        }

        public Ingredient(List<K> options, long amount) {
            this(options, amount, java.util.Map.of());
        }

        public static <K> Ingredient<K> of(K key, long amount) {
            return new Ingredient<>(List.of(key), amount);
        }

        /** per-craft amount when {@code option} is used */
        public long amountFor(K option) {
            return perOption.getOrDefault(option, amount);
        }
    }

    public record Output<K>(K key, long amount) {
    }
}
