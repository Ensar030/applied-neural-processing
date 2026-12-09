package com.ensar.aenpu.terminal;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageHelper;
import appeng.core.definitions.AEItems;
import appeng.crafting.pattern.AEProcessingPattern;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Server side of "Encode": turns planned steps into standard AE2 patterns. Crafting and stonecutting
 * patterns are rebuilt from the recipe id and verified with the recipe itself; everything else becomes a
 * processing pattern (like AE2's own encoding terminal, whose processing mode also trusts the client).
 */
public final class PatternEncoder {
    public static final int MAX_STEPS = 256;
    public static final int MAX_INPUTS = AEProcessingPattern.MAX_INPUT_SLOTS;
    public static final String CRAFTING = "minecraft:crafting";
    public static final String STONECUTTING = "minecraft:stonecutting";

    private PatternEncoder() {
    }

    /** A pattern, or why the step cannot be encoded. */
    public record Built(EncodeStep step, @Nullable ItemStack pattern, @Nullable Component error) {
    }

    public record Result(int encoded, int skipped, List<Component> errors, List<ItemStack> leftovers) {
    }

    public static Built build(Level level, EncodeStep step) {
        try {
            if (step.type().equals(CRAFTING)) {
                return crafting(level, step);
            }
            if (step.type().equals(STONECUTTING)) {
                return stonecutting(level, step);
            }
            return processing(step);
        } catch (RuntimeException e) {
            return new Built(step, null, Component.translatable("gui.aenpu.encode.error.invalid", step.recipeId()));
        }
    }

    private static Built processing(EncodeStep step) {
        List<GenericStack> ins = step.inputs().stream().filter(s -> s.amount() > 0).toList();
        if (ins.isEmpty() || ins.size() > MAX_INPUTS || step.output().amount() <= 0) {
            return fail(step, "gui.aenpu.encode.error.invalid");
        }
        return new Built(step, PatternDetailsHelper.encodeProcessingPattern(ins, List.of(step.output())), null);
    }

    @SuppressWarnings("unchecked")
    private static Built crafting(Level level, EncodeStep step) {
        RecipeHolder<?> holder = level.getRecipeManager().byKey(ResourceLocation.parse(step.recipeId())).orElse(null);
        if (holder == null || !(holder.value() instanceof CraftingRecipe recipe)) {
            return fail(step, "gui.aenpu.encode.error.unknown_recipe");
        }
        var ings = recipe.getIngredients();
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        if (recipe instanceof ShapedRecipe shaped) {
            for (int r = 0; r < shaped.getHeight(); r++) {
                for (int c = 0; c < shaped.getWidth(); c++) {
                    grid[r * 3 + c] = pick(ings.get(r * shaped.getWidth() + c), step);
                }
            }
        } else {
            if (ings.size() > 9) {
                return fail(step, "gui.aenpu.encode.error.invalid");
            }
            for (int i = 0; i < ings.size(); i++) {
                grid[i] = pick(ings.get(i), step);
            }
        }
        CraftingInput input = CraftingInput.of(3, 3, Arrays.asList(grid));
        if (!recipe.matches(input, level)) {
            return fail(step, "gui.aenpu.encode.error.mismatch");
        }
        ItemStack out = recipe.assemble(input, level.registryAccess());
        if (out.isEmpty()) {
            return fail(step, "gui.aenpu.encode.error.mismatch");
        }
        ItemStack pattern = PatternDetailsHelper.encodeCraftingPattern((RecipeHolder<CraftingRecipe>) holder, grid, out,
                false, false);
        return new Built(step, pattern, null);
    }

    @SuppressWarnings("unchecked")
    private static Built stonecutting(Level level, EncodeStep step) {
        RecipeHolder<?> holder = level.getRecipeManager().byKey(ResourceLocation.parse(step.recipeId())).orElse(null);
        if (holder == null || !(holder.value() instanceof StonecutterRecipe recipe)) {
            return fail(step, "gui.aenpu.encode.error.unknown_recipe");
        }
        ItemStack in = pick(recipe.getIngredients().get(0), step);
        if (in.isEmpty() || !recipe.matches(new SingleRecipeInput(in), level)) {
            return fail(step, "gui.aenpu.encode.error.mismatch");
        }
        ItemStack out = recipe.assemble(new SingleRecipeInput(in), level.registryAccess());
        return new Built(step, PatternDetailsHelper.encodeStonecuttingPattern((RecipeHolder<StonecutterRecipe>) holder,
                AEItemKey.of(in), AEItemKey.of(out), false), null);
    }

    /** The player's chosen variant for this slot, else the ingredient's first option. */
    private static ItemStack pick(Ingredient ing, EncodeStep step) {
        if (ing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (GenericStack s : step.inputs()) {
            if (s.what() instanceof AEItemKey key) {
                ItemStack st = key.toStack();
                if (ing.test(st)) {
                    return st;
                }
            }
        }
        ItemStack[] items = ing.getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[0].copyWithCount(1);
    }

    private static Built fail(EncodeStep step, String key) {
        return new Built(step, null, Component.translatable(key, step.recipeId()));
    }

    /** Patterns written by {@link #encode}: the blanks for them are already taken from the network. */
    public record Encoded(int skipped, List<Component> errors, List<ItemStack> patterns) {
    }

    /**
     * Builds the patterns of all steps and takes one blank pattern per pattern from the network. Refuses the whole
     * batch (and takes nothing) if there are not enough blanks or more patterns than {@code room}.
     */
    public static Encoded encode(Level level, IGrid grid, IActionSource src, List<EncodeStep> steps,
            boolean skipExisting, int room) {
        List<Component> errors = new ArrayList<>();
        List<ItemStack> patterns = new ArrayList<>();
        int skipped = 0;
        for (EncodeStep step : steps.subList(0, Math.min(steps.size(), MAX_STEPS))) {
            if (skipExisting && grid.getCraftingService().isCraftable(step.output().what())) {
                skipped++;
                continue;
            }
            Built b = build(level, step);
            if (b.pattern() != null) {
                patterns.add(b.pattern());
            } else {
                errors.add(b.error());
            }
        }
        if (patterns.isEmpty()) {
            return new Encoded(skipped, errors, List.of());
        }
        if (patterns.size() > room) {
            errors.add(0, Component.translatable("gui.aenpu.encode.error.output_full", Math.max(0, room)));
            return new Encoded(skipped, errors, List.of());
        }
        var energy = grid.getEnergyService();
        var storage = grid.getStorageService().getInventory();
        AEKey blank = AEItemKey.of(AEItems.BLANK_PATTERN);
        long have = StorageHelper.poweredExtraction(energy, storage, blank, patterns.size(), src, Actionable.SIMULATE);
        if (have < patterns.size()) {
            errors.add(0, Component.translatable("gui.aenpu.encode.error.blanks", patterns.size() - have));
            return new Encoded(skipped, errors, List.of());
        }
        StorageHelper.poweredExtraction(energy, storage, blank, patterns.size(), src);
        return new Encoded(skipped, errors, patterns);
    }

    /** A finished Neural Pattern, or why none was made. */
    public record NeuralEncoded(@Nullable ItemStack pattern, int steps, int skipped, List<Component> errors) {
    }

    /**
     * "Exists" for the Neural Encoding Terminal: an AE2 pattern outside the Neural Cortexes makes the key. Patterns
     * that come from Neural Patterns do not count, otherwise re-encoding a pattern would skip all of its own steps.
     */
    public static boolean hasPlainPattern(IGrid grid, AEKey key) {
        var crafting = grid.getCraftingService();
        if (!crafting.isCraftable(key)) {
            return false;
        }
        java.util.Set<AEItemKey> neural = new java.util.HashSet<>();
        for (var cortex : grid.getActiveMachines(com.ensar.aenpu.blockentity.NeuralCortexBlockEntity.class)) {
            cortex.getAvailablePatterns().forEach(d -> neural.add(d.getDefinition()));
        }
        return crafting.getCraftingFor(key).stream().anyMatch(d -> !neural.contains(d.getDefinition()));
    }

    /**
     * Builds one Neural Pattern from all steps. All or nothing: a step that cannot be encoded would break the chain,
     * so any error refuses the whole pattern. With {@code takeBlank} one Blank Neural Pattern is taken from the
     * network; without it the caller rewrites an existing Neural Pattern.
     */
    public static NeuralEncoded encodeNeural(Level level, IGrid grid, IActionSource src, List<EncodeStep> steps,
            boolean skipExisting, @Nullable com.ensar.aenpu.pattern.PlanSpec plan, boolean takeBlank) {
        List<Component> errors = new ArrayList<>();
        List<com.ensar.aenpu.pattern.NeuralPatternContents.Entry> entries = new ArrayList<>();
        int skipped = 0;
        if (steps.size() > MAX_STEPS) {
            return new NeuralEncoded(null, 0, 0, List.of(Component.translatable("gui.aenpu.encode.error.too_many",
                    MAX_STEPS)));
        }
        for (EncodeStep step : steps) {
            if (skipExisting && hasPlainPattern(grid, step.output().what())) {
                skipped++;
                continue;
            }
            Built b = build(level, step);
            if (b.pattern() != null) {
                entries.add(new com.ensar.aenpu.pattern.NeuralPatternContents.Entry(b.pattern(), step.type()));
            } else {
                errors.add(b.error());
            }
        }
        if (!errors.isEmpty()) {
            errors.add(0, Component.translatable("gui.aenpu.encode.error.neural_incomplete", errors.size()));
            return new NeuralEncoded(null, 0, skipped, errors);
        }
        if (entries.isEmpty()) {
            return new NeuralEncoded(null, 0, skipped, List.of(Component.translatable("gui.aenpu.encode.error.nothing")));
        }
        if (takeBlank) {
            var energy = grid.getEnergyService();
            var storage = grid.getStorageService().getInventory();
            AEKey blank = AEItemKey.of(com.ensar.aenpu.registry.NpuRegistries.BLANK_NEURAL_PATTERN.get());
            if (StorageHelper.poweredExtraction(energy, storage, blank, 1, src, Actionable.SIMULATE) < 1) {
                return new NeuralEncoded(null, 0, skipped,
                        List.of(Component.translatable("gui.aenpu.encode.error.neural_blank")));
            }
            StorageHelper.poweredExtraction(energy, storage, blank, 1, src);
        }
        var contents = new com.ensar.aenpu.pattern.NeuralPatternContents(entries, java.util.Optional.ofNullable(plan));
        return new NeuralEncoded(com.ensar.aenpu.item.NeuralPatternItem.create(contents), entries.size(), skipped,
                List.of());
    }

    /** Encodes all steps into the grid's storage. Patterns that do not fit go to {@code leftovers}. */
    public static Result encodeIntoNetwork(Level level, IGrid grid, IActionSource src, List<EncodeStep> steps,
            boolean skipExisting) {
        Encoded e = encode(level, grid, src, steps, skipExisting, Integer.MAX_VALUE);
        var energy = grid.getEnergyService();
        var storage = grid.getStorageService().getInventory();
        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack p : e.patterns()) {
            long in = StorageHelper.poweredInsert(energy, storage, AEItemKey.of(p), 1, src);
            if (in < 1) {
                leftovers.add(p);
            }
        }
        return new Result(e.patterns().size(), e.skipped(), e.errors(), leftovers);
    }
}
