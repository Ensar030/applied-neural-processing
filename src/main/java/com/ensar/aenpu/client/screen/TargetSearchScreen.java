package com.ensar.aenpu.client.screen;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.lwjgl.glfw.GLFW;

/** Search popup for the planning target: type a name, click an item or fluid. */
public class TargetSearchScreen extends Screen {
    private static final int COLS = 9, ROWS = 6, W = 9 * 18 + 14, H = 6 * 18 + 40;
    private static List<AEKey> all;

    private final NeuralPlanningScreen<?> parent;
    private final List<AEKey> results = new ArrayList<>();
    private EditBox search;
    private int scroll;
    private int x, y;

    public TargetSearchScreen(NeuralPlanningScreen parent) {
        super(Component.literal("Choose target"));
        this.parent = parent;
    }

    private static List<AEKey> all() {
        if (all == null) {
            all = new ArrayList<>();
            for (var item : BuiltInRegistries.ITEM) {
                if (item != Items.AIR) {
                    all.add(AEItemKey.of(item));
                }
            }
            for (Fluid f : BuiltInRegistries.FLUID) {
                if (f != Fluids.EMPTY && f.isSource(f.defaultFluidState())) {
                    all.add(AEFluidKey.of(f));
                }
            }
        }
        return all;
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = (height - H) / 2;
        search = new EditBox(font, x + 8, y + 18, W - 16, 12, Component.literal("Search"));
        search.setResponder(s -> update());
        addRenderableWidget(search);
        setInitialFocus(search);
        update();
    }

    private void update() {
        String q = search.getValue().toLowerCase(Locale.ROOT).trim();
        results.clear();
        for (AEKey k : all()) {
            if (q.isEmpty() || k.getDisplayName().getString().toLowerCase(Locale.ROOT).contains(q)
                    || k.getId().toString().contains(q)) {
                results.add(k);
            }
        }
        scroll = 0;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // keep the terminal visible behind, dimmed
        g.fill(0, 0, width, height, 0x80101018);
        Gfx.panel(g, x, y, W, H);
        g.drawString(font, title, x + 7, y + 6, Gfx.TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); // background, then the search box
        AEKey hover = null;
        int gy = y + 34;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int i = (scroll + r) * COLS + c;
                int sx = x + 7 + c * 18, sy = gy + r * 18;
                Gfx.slot(g, sx, sy);
                if (i < results.size()) {
                    AEKeyRendering.drawInGui(minecraft, g, sx + 1, sy + 1, results.get(i));
                    if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) {
                        hover = results.get(i);
                        g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x60FFFFFF);
                    }
                }
            }
        }
        if (hover != null) {
            g.renderTooltip(font, hover.getDisplayName(), mx, my);
        }
    }

    private int maxScroll() {
        return Math.max(0, (results.size() + COLS - 1) / COLS - ROWS);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(sy)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int gy = y + 34;
        if (mx >= x + 7 && mx < x + 7 + COLS * 18 && my >= gy && my < gy + ROWS * 18) {
            int i = (scroll + (int) (my - gy) / 18) * COLS + (int) (mx - x - 7) / 18;
            if (i < results.size()) {
                parent.setTarget(results.get(i));
                onClose();
                return true;
            }
        }
        if (mx < x || mx >= x + W || my < y || my >= y + H) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER && !results.isEmpty()) {
            parent.setTarget(results.get(0));
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        minecraft.popGuiLayer();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
