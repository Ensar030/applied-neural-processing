package com.ensar.aenpu.calc;

import java.util.ArrayList;
import java.util.List;

/** Supplies all recipes that produce a given key. Implementations: Vanilla/AE2 (server), JEI (client). */
@FunctionalInterface
public interface RecipeSource<K> {
    List<CalcRecipe<K>> recipesFor(K output);

    /** Combines sources; recipes with an id already seen are dropped (first source wins). */
    @SafeVarargs
    static <K> RecipeSource<K> combined(RecipeSource<K>... sources) {
        return output -> {
            List<CalcRecipe<K>> all = new ArrayList<>();
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (RecipeSource<K> s : sources) {
                for (CalcRecipe<K> r : s.recipesFor(output)) {
                    if (ids.add(r.id())) {
                        all.add(r);
                    }
                }
            }
            return all;
        };
    }
}
