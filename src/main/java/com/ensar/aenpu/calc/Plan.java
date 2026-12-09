package com.ensar.aenpu.calc;

import java.util.List;
import java.util.Map;

/**
 * Result of planning: the node graph for the GUI and the ordered steps (one pattern each) for encoding.
 *
 * @param nodes    every material in the tree, in topological order (target first)
 * @param edges    input → product links with total amounts
 * @param steps    recipes to encode, leaves first
 * @param warnings things the player should know (skipped cycles, too many steps …)
 */
public record Plan<K>(K target, long amount, Map<K, Node<K>> nodes, List<Edge<K>> edges, List<Step<K>> steps,
        List<Warning> warnings) {

    public enum Status {
        /** made by a planned step */
        CRAFTED,
        /** raw material (no recipe planned) */
        BASE,
        /** an existing pattern in the network makes it */
        EXISTING_PATTERN,
        /** fully available in storage (only with respectStock) */
        FROM_STOCK,
        /** the player stopped the tree here */
        STOPPED,
        /** no usable recipe found */
        NO_RECIPE
    }

    /**
     * @param alternatives usable recipes for this key (switchable with ◀ ▶); {@code chosen} indexes into it, -1 if none
     * @param depth        longest distance from the target (layout column)
     * @param hasRecipes   some recipe makes this key, even if the plan stops here (pattern, raw material, stop)
     */
    public record Node<K>(K key, long amount, Status status, List<CalcRecipe<K>> alternatives, int chosen, int depth,
            boolean hasRecipes) {
        public CalcRecipe<K> recipe() {
            return chosen < 0 ? null : alternatives.get(chosen);
        }
    }

    public record Edge<K>(K from, K to, long amount) {
    }

    /**
     * One pattern to encode.
     *
     * @param output  the key this step was planned for: the pattern's primary output
     * @param inputs  resolved inputs per craft (variants chosen)
     * @param crafts  how often the step runs for the requested amount
     */
    public record Step<K>(K output, CalcRecipe<K> recipe, List<CalcRecipe.Output<K>> inputs, long crafts) {
    }

    public record Warning(Kind kind, String detail) {
        public enum Kind {
            CYCLE_SKIPPED, NO_RECIPE, TOO_MANY_STEPS
        }
    }
}
