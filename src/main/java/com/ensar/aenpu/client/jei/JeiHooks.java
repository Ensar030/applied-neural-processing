package com.ensar.aenpu.client.jei;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.calc.RecipeSource;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Entry points into JEI for code that must also run without JEI. Callers check {@code ModList.isLoaded("jei")}
 * first; no JEI type appears in these signatures, so callers load safely either way.
 */
public final class JeiHooks {
    private static final Map<String, String> TITLES = new HashMap<>();
    private static WeakReference<JeiRecipeSource> current = new WeakReference<>(null);

    private JeiHooks() {
    }

    public static @Nullable RecipeSource<AEKey> recipeSource() {
        JeiRecipeSource s = JeiRecipeSource.create();
        current = new WeakReference<>(s);
        return s;
    }

    /** JEI's own name of a recipe category ("Enriching"), or null. */
    public static @Nullable String categoryTitle(String type) {
        var rt = NpuJeiPlugin.runtime();
        if (rt == null) {
            return null;
        }
        return TITLES.computeIfAbsent(type, t -> {
            ResourceLocation id = ResourceLocation.tryParse(t);
            if (id == null) {
                return null;
            }
            var rm = rt.getRecipeManager();
            return rm.getRecipeType(id).map(rm::getRecipeCategory).map(c -> c.getTitle().getString()).orElse(null);
        });
    }

    /** The recipe as JEI draws it, if the last planning run saw it through JEI. */
    public static @Nullable RecipePreview preview(String recipeId) {
        JeiRecipeSource s = current.get();
        IRecipeLayoutDrawable<?> layout = s == null ? null : s.layouts.get(recipeId);
        if (layout == null) {
            return null;
        }
        return new RecipePreview() {
            @Override
            public int width() {
                return layout.getRectWithBorder().getWidth();
            }

            @Override
            public int height() {
                return layout.getRectWithBorder().getHeight();
            }

            @Override
            public void draw(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
                Rect2i r = layout.getRect(), b = layout.getRectWithBorder();
                layout.setPosition(x + (r.getX() - b.getX()), y + (r.getY() - b.getY()));
                layout.drawRecipe(g, mouseX, mouseY);
            }
        };
    }
}
