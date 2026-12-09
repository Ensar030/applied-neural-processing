package com.ensar.aenpu.calc;

import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * What the planner knows about the world.
 *
 * @param isBase       raw materials the tree stops at (ores, raw metals, configured tags)
 * @param hasPattern   a pattern for this key already exists in the network: reuse, do not plan again
 * @param stock        amount available in the ME network
 * @param respectStock if true, a key fully covered by stock is taken from storage instead of crafted
 * @param maxSteps     more planned steps than this produce a warning (Neural Pattern limit)
 */
public record PlanContext<K>(Predicate<K> isBase, Predicate<K> hasPattern, ToLongFunction<K> stock,
        boolean respectStock, int maxSteps) {

    public static <K> PlanContext<K> empty() {
        return new PlanContext<>(k -> false, k -> false, k -> 0, false, 64);
    }
}
