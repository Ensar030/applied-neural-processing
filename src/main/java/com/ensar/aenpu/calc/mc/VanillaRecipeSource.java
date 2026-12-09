package com.ensar.aenpu.calc.mc;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.recipes.AERecipeTypes;
import appeng.recipes.handlers.ChargerRecipe;
import appeng.recipes.handlers.InscriberProcessType;
import appeng.recipes.handlers.InscriberRecipe;
import com.ensar.aenpu.calc.CalcRecipe;
import com.ensar.aenpu.calc.RecipeSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * Server-side recipe source: crafting table, furnace, stonecutter, AE2 inscriber and charger, read
 * straight from the {@link RecipeManager}. Used without JEI and to validate on the server.
 * Recipe types are named like the JEI categories so bus filters match either source.
 */
public final class VanillaRecipeSource implements RecipeSource<AEKey> {
    public static final String CRAFTING = "minecraft:crafting";
    public static final String SMELTING = "minecraft:smelting";
    public static final String STONECUTTING = "minecraft:stonecutting";
    public static final String INSCRIBER = "ae2:inscriber";
    public static final String CHARGER = "ae2:charger";

    private final RecipeManager recipes;
    private final HolderLookup.Provider registries;
    private Map<AEKey, List<CalcRecipe<AEKey>>> index;

    public VanillaRecipeSource(RecipeManager recipes, HolderLookup.Provider registries) {
        this.recipes = recipes;
        this.registries = registries;
    }

    @Override
    public List<CalcRecipe<AEKey>> recipesFor(AEKey output) {
        if (index == null) {
            index = buildIndex();
        }
        return index.getOrDefault(output, List.of());
    }

    private Map<AEKey, List<CalcRecipe<AEKey>>> buildIndex() {
        Map<AEKey, List<CalcRecipe<AEKey>>> idx = new HashMap<>();
        for (RecipeHolder<CraftingRecipe> h : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!h.value().isSpecial()) {
                add(idx, simple(h, CRAFTING, true, h.value().getIngredients(), List.of()));
            }
        }
        for (var h : recipes.getAllRecipesFor(RecipeType.SMELTING)) {
            add(idx, simple(h, SMELTING, false, h.value().getIngredients(), List.of()));
        }
        for (var h : recipes.getAllRecipesFor(RecipeType.STONECUTTING)) {
            add(idx, simple(h, STONECUTTING, true, h.value().getIngredients(), List.of()));
        }
        for (RecipeHolder<InscriberRecipe> h : recipes.getAllRecipesFor(AERecipeTypes.INSCRIBER)) {
            InscriberRecipe r = h.value();
            List<Ingredient> consumed = new ArrayList<>();
            List<Ingredient> kept = new ArrayList<>();
            consumed.add(r.getMiddleInput());
            for (Ingredient side : List.of(r.getTopOptional(), r.getBottomOptional())) {
                if (!side.isEmpty()) {
                    (r.getProcessType() == InscriberProcessType.PRESS ? consumed : kept).add(side);
                }
            }
            add(idx, simple(h, INSCRIBER, false, consumed, kept));
        }
        for (RecipeHolder<ChargerRecipe> h : recipes.getAllRecipesFor(AERecipeTypes.CHARGER)) {
            add(idx, simple(h, CHARGER, false, List.of(h.value().getIngredient()), List.of()));
        }
        return idx;
    }

    private CalcRecipe<AEKey> simple(RecipeHolder<? extends Recipe<?>> h, String type, boolean crafting,
            List<Ingredient> inputs, List<Ingredient> catalysts) {
        ItemStack result = h.value().getResultItem(registries);
        AEItemKey out = AEItemKey.of(result);
        if (out == null || result.isEmpty()) {
            return null;
        }
        List<CalcRecipe.Ingredient<AEKey>> ins = groupIngredients(inputs);
        if (ins == null) {
            return null;
        }
        List<AEKey> cats = new ArrayList<>();
        for (Ingredient c : catalysts) {
            List<AEKey> opts = options(c);
            if (!opts.isEmpty()) {
                cats.add(opts.get(0));
            }
        }
        return new CalcRecipe<>(h.id().toString(), type, ins,
                List.of(new CalcRecipe.Output<>(out, result.getCount())), cats, crafting);
    }

    /** Identical ingredients (same option list) are merged and counted. Returns null for unusable input. */
    private static List<CalcRecipe.Ingredient<AEKey>> groupIngredients(List<Ingredient> inputs) {
        Map<List<AEKey>, Long> grouped = new LinkedHashMap<>();
        for (Ingredient ing : inputs) {
            if (ing.isEmpty()) {
                continue;
            }
            List<AEKey> opts = options(ing);
            if (opts.isEmpty()) {
                return null; // e.g. empty tag: recipe can never be made
            }
            if (java.util.Arrays.stream(ing.getItems()).allMatch(s -> s.is(NpuPlanning.ORES))) {
                return null; // ore processing (smelting/crushing ores) is mining, not a plan step
            }
            grouped.merge(opts, 1L, Long::sum);
        }
        if (grouped.isEmpty()) {
            return null;
        }
        List<CalcRecipe.Ingredient<AEKey>> out = new ArrayList<>();
        grouped.forEach((opts, n) -> out.add(new CalcRecipe.Ingredient<>(opts, n)));
        return out;
    }

    private static List<AEKey> options(Ingredient ing) {
        List<AEKey> out = new ArrayList<>();
        for (ItemStack s : ing.getItems()) {
            AEItemKey k = AEItemKey.of(s);
            if (k != null && !out.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }

    private static void add(Map<AEKey, List<CalcRecipe<AEKey>>> idx, CalcRecipe<AEKey> r) {
        if (r == null) {
            return;
        }
        for (CalcRecipe.Output<AEKey> o : r.outputs()) {
            idx.computeIfAbsent(o.key(), k -> new ArrayList<>()).add(r);
        }
    }
}
