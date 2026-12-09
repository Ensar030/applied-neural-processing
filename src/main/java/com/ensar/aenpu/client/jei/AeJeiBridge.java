package com.ensar.aenpu.client.jei;

import appeng.api.stacks.GenericStack;
import mezz.jei.api.ingredients.IIngredientType;
import org.jetbrains.annotations.Nullable;
import tamaized.ae2jeiintegration.api.integrations.jei.IngredientConverter;
import tamaized.ae2jeiintegration.api.integrations.jei.IngredientConverters;

/**
 * Bridge to ae2jeiintegration's converters (gases via Applied Mekanistics and others).
 * Loaded only when that mod is present.
 */
final class AeJeiBridge {
    private AeJeiBridge() {
    }

    static <T> @Nullable GenericStack toGeneric(IIngredientType<T> type, T ingredient) {
        IngredientConverter<T> c = IngredientConverters.getConverter(type);
        return c == null ? null : c.getStackFromIngredient(ingredient);
    }

    /** JEI ingredient for an AE key, as {type, ingredient}; null if no converter knows it. */
    static Object @Nullable [] fromGeneric(GenericStack stack) {
        for (IngredientConverter<?> c : IngredientConverters.getConverters()) {
            Object ing = c.getIngredientFromStack(stack);
            if (ing != null) {
                return new Object[] {c.getIngredientType(), ing};
            }
        }
        return null;
    }
}
