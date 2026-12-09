package com.ensar.aenpu.client.jei;

import net.minecraft.client.gui.GuiGraphics;

/** A recipe drawn the way JEI draws it (no JEI types, so callers load without JEI). */
public interface RecipePreview {
    int width();

    int height();

    void draw(GuiGraphics g, int x, int y, int mouseX, int mouseY);
}
