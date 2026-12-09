package com.ensar.aenpu.client.jei;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.client.screen.NeuralPlanningScreen;
import com.ensar.aenpu.client.screen.PlanSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** JEI runtime for recipe reading, plus the Planning Terminal's JEI hooks (drag target, R/U on nodes). */
@JeiPlugin
public final class NpuJeiPlugin implements IModPlugin {
    private static volatile @Nullable IJeiRuntime runtime;

    public static @Nullable IJeiRuntime runtime() {
        return runtime;
    }

    @Override
    public ResourceLocation getPluginUid() {
        return AeNpu.id("main");
    }

    /** R on an encoded Neural Pattern: one entry per sub-step */
    @Override
    public void registerCategories(mezz.jei.api.registration.IRecipeCategoryRegistration reg) {
        reg.addRecipeCategories(new NeuralPatternCategory(reg.getJeiHelpers()));
    }

    @Override
    public void registerAdvanced(mezz.jei.api.registration.IAdvancedRegistration reg) {
        reg.addRecipeManagerPlugin(new NeuralPatternCategory.Plugin());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        PlanSession.invalidateRecipes();
        // like AE2's encoded patterns: no encoded Neural Pattern in the ingredient list
        var im = jeiRuntime.getIngredientManager();
        var hidden = im.getAllIngredients(VanillaTypes.ITEM_STACK).stream()
                .filter(s -> s.is(com.ensar.aenpu.registry.NpuRegistries.NEURAL_PATTERN.get()))
                .toList();
        if (!hidden.isEmpty()) {
            im.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hidden);
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration reg) {
        reg.addGuiContainerHandler(NeuralPlanningScreen.class, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(NeuralPlanningScreen screen) {
                return List.of(rect(screen.toolbarRect()));
            }

            @Override
            public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory, NeuralPlanningScreen screen, double mx, double my) {
                var hit = screen.nodeUnder(mx, my);
                if (hit == null) {
                    return Optional.empty();
                }
                return clickable(factory, hit.key(), new Rect2i(hit.x(), hit.y(), hit.w(), hit.h()));
            }
        });
        reg.addGhostIngredientHandler(NeuralPlanningScreen.class, new IGhostIngredientHandler<>() {
            @Override
            public <I> List<Target<I>> getTargetsTyped(NeuralPlanningScreen screen, ITypedIngredient<I> ing,
                    boolean doStart) {
                AEKey key = toKey(ing);
                if (key == null) {
                    return List.of();
                }
                List<Target<I>> out = new ArrayList<>();
                for (int[] r : List.of(screen.targetSlot(), screen.canvasRect())) {
                    out.add(new Target<>() {
                        @Override
                        public Rect2i getArea() {
                            return rect(r);
                        }

                        @Override
                        public void accept(I ingredient) {
                            screen.setTarget(key);
                        }
                    });
                }
                return out;
            }

            @Override
            public void onComplete() {
            }
        });
    }

    private static Rect2i rect(int[] r) {
        return new Rect2i(r[0], r[1], r[2], r[3]);
    }

    static @Nullable AEKey toKey(ITypedIngredient<?> ing) {
        Optional<ItemStack> item = ing.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) {
            return AEItemKey.of(item.get());
        }
        Optional<FluidStack> fluid = ing.getIngredient(NeoForgeTypes.FLUID_STACK);
        if (fluid.isPresent()) {
            return AEFluidKey.of(fluid.get());
        }
        if (ModList.get().isLoaded("ae2jeiintegration")) {
            GenericStack g = bridge(ing);
            return g == null ? null : g.what();
        }
        return null;
    }

    private static <T> @Nullable GenericStack bridge(ITypedIngredient<T> ing) {
        return AeJeiBridge.toGeneric(ing.getType(), ing.getIngredient());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Optional<? extends IClickableIngredient<?>> clickable(IClickableIngredientFactory f, AEKey key,
            Rect2i area) {
        if (key instanceof AEItemKey item) {
            return f.createBuilder(item.toStack()).buildWithArea(area);
        }
        if (key instanceof AEFluidKey fluid) {
            return f.createBuilder(NeoForgeTypes.FLUID_STACK, fluid.toStack(1000)).buildWithArea(area);
        }
        if (ModList.get().isLoaded("ae2jeiintegration")) {
            Object[] typed = AeJeiBridge.fromGeneric(new GenericStack(key, 1000));
            if (typed != null) {
                return f.createBuilder((IIngredientType) typed[0], typed[1]).buildWithArea(area);
            }
        }
        return Optional.empty();
    }
}
