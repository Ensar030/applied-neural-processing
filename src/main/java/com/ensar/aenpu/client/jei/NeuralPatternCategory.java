package com.ensar.aenpu.client.jei;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.advanced.IRecipeManagerPlugin;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * JEI view of an encoded Neural Pattern: press R on one and every sub-step shows as its own entry
 * (inputs per craft, outputs, the machine of its recipe type). The recipes come from the focused stack itself,
 * so a {@link IRecipeManagerPlugin} hands them out; nothing is registered up front.
 */
final class NeuralPatternCategory implements IRecipeCategory<NeuralPatternCategory.Step> {
    static final RecipeType<Step> TYPE = RecipeType.create(AeNpu.MOD_ID, "neural_pattern", Step.class);

    private static final int COLS = 5, ROWS = 2, TOP = 11;
    private static final int ARROW_X = 5 * 18 + 4, OUT_X = ARROW_X + 28, MACHINE_X = OUT_X + 26;
    private static final int WIDTH = MACHINE_X + 18, HEIGHT = TOP + ROWS * 18;
    private static final int TEXT = 0xFF404040;

    /** one sub-step; inputs are per craft, each with its alternatives */
    record Step(ItemStack pattern, int index, int total, String recipeType, List<List<GenericStack>> inputs,
            List<GenericStack> outputs) {
    }

    private final IIngredientManager ingredients;
    private final IDrawable icon;

    NeuralPatternCategory(IJeiHelpers helpers) {
        this.ingredients = helpers.getIngredientManager();
        this.icon = helpers.getGuiHelper().createDrawableItemStack(new ItemStack(NpuRegistries.NEURAL_PATTERN.get()));
    }

    @Override
    public RecipeType<Step> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.aenpu.neural_pattern");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, Step step, IFocusGroup focuses) {
        // inputs: 5 x 2 grid; more than 10 inputs cycle in the last slot
        int n = Math.min(step.inputs().size(), COLS * ROWS);
        for (int i = 0; i < n; i++) {
            var slot = b.addSlot(RecipeIngredientRole.INPUT, 1 + (i % COLS) * 18, TOP + 1 + (i / COLS) * 18)
                    .setStandardSlotBackground();
            List<List<GenericStack>> here = i == n - 1 ? step.inputs().subList(i, step.inputs().size())
                    : List.of(step.inputs().get(i));
            here.forEach(alts -> alts.forEach(s -> add(slot, s)));
        }
        // outputs: primary, then byproducts (more than two cycle in the second slot)
        int m = Math.min(step.outputs().size(), 2);
        for (int i = 0; i < m; i++) {
            var slot = b.addSlot(RecipeIngredientRole.OUTPUT, OUT_X + 1, TOP + 1 + i * 18).setOutputSlotBackground();
            List<GenericStack> here = i == m - 1 ? step.outputs().subList(i, step.outputs().size())
                    : List.of(step.outputs().get(i));
            here.forEach(s -> add(slot, s));
        }
        var machines = machines(step.recipeType());
        if (!machines.isEmpty()) {
            b.addSlot(RecipeIngredientRole.CATALYST, MACHINE_X + 1, TOP + 1).setStandardSlotBackground()
                    .addTypedIngredients(machines);
        }
        // R on the Neural Pattern itself finds this entry
        b.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(step.pattern());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder b, Step step, IFocusGroup focuses) {
        b.addRecipeArrowWidget().setPosition(ARROW_X, TOP + 1 + (step.inputs().size() > COLS ? 9 : 0));
    }

    @Override
    public void draw(Step step, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
        String name = JeiHooks.categoryTitle(step.recipeType());
        var font = Minecraft.getInstance().font;
        Component line = Component.translatable("jei.aenpu.neural_pattern.step", step.index(), step.total(),
                name != null ? name : step.recipeType());
        g.drawString(font, font.substrByWidth(line, WIDTH).getString(), 0, 0, TEXT, false);
    }

    private void add(IRecipeSlotBuilder slot, GenericStack s) {
        typed(s).ifPresent(slot::addTypedIngredient);
    }

    private Optional<ITypedIngredient<?>> typed(GenericStack s) {
        if (s.what() instanceof AEItemKey item) {
            return ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK,
                    item.toStack((int) Math.min(Integer.MAX_VALUE, s.amount())), false).map(t -> t);
        }
        if (s.what() instanceof AEFluidKey fluid) {
            return ingredients.createTypedIngredient(NeoForgeTypes.FLUID_STACK,
                    fluid.toStack((int) Math.min(Integer.MAX_VALUE, s.amount())), false).map(t -> t);
        }
        if (ModList.get().isLoaded("ae2jeiintegration")) {
            Object[] t = AeJeiBridge.fromGeneric(s);
            if (t != null) {
                return typedUnchecked(t[0], t[1]);
            }
        }
        return Optional.empty();
    }

    @SuppressWarnings("unchecked")
    private <T> Optional<ITypedIngredient<?>> typedUnchecked(Object type, Object value) {
        return ingredients.createTypedIngredient((IIngredientType<T>) type, (T) value, false).map(t -> t);
    }

    /** the machines JEI lists for the step's recipe type (its catalysts); empty if JEI does not know the type */
    private static List<ITypedIngredient<?>> machines(String recipeType) {
        var rt = NpuJeiPlugin.runtime();
        ResourceLocation id = ResourceLocation.tryParse(recipeType);
        if (rt == null || id == null) {
            return List.of();
        }
        var rm = rt.getRecipeManager();
        return rm.getRecipeType(id).map(t -> rm.createRecipeCatalystLookup(t).get().toList()).orElse(List.of());
    }

    // ---- recipes from the focused stack ---------------------------------------------------------

    /** the steps of a Neural Pattern stack, decoded on the client */
    static List<Step> steps(ItemStack pattern) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        var entries = NeuralPatternItem.contents(pattern).entries();
        ItemStack key = pattern.copyWithCount(1);
        List<Step> out = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            IPatternDetails d = PatternDetailsHelper.decodePattern(e.pattern(), level);
            if (d == null) {
                continue;
            }
            List<List<GenericStack>> ins = new ArrayList<>();
            for (var in : d.getInputs()) {
                List<GenericStack> alts = new ArrayList<>();
                for (GenericStack s : in.getPossibleInputs()) {
                    alts.add(new GenericStack(s.what(), s.amount() * in.getMultiplier()));
                }
                ins.add(alts);
            }
            out.add(new Step(key, i + 1, entries.size(), e.recipeType(), ins, d.getOutputs()));
        }
        return out;
    }

    /** answers only for an encoded Neural Pattern, for every other focus it stays out of JEI's way */
    static final class Plugin implements IRecipeManagerPlugin {
        private static @Nullable ItemStack pattern(IFocus<?> focus) {
            return focus.checkedCast(VanillaTypes.ITEM_STACK).map(f -> f.getTypedValue().getIngredient())
                    .filter(s -> s.is(NpuRegistries.NEURAL_PATTERN.get())).orElse(null);
        }

        @Override
        public <V> List<RecipeType<?>> getRecipeTypes(IFocus<V> focus) {
            ItemStack p = pattern(focus);
            return p != null && !NeuralPatternItem.contents(p).entries().isEmpty() ? List.of(TYPE) : List.of();
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T, V> List<T> getRecipes(IRecipeCategory<T> category, IFocus<V> focus) {
            ItemStack p = pattern(focus);
            if (p == null || !category.getRecipeType().equals(TYPE)) {
                return List.of();
            }
            return (List<T>) steps(p);
        }

        @Override
        public <T> List<T> getRecipes(IRecipeCategory<T> category) {
            return List.of();
        }
    }
}
