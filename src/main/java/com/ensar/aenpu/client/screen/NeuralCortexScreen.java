package com.ensar.aenpu.client.screen;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AmountFormat;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.Scrollbar;
import com.ensar.aenpu.menu.NeuralCortexMenu;
import com.ensar.aenpu.net.CortexStatusPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Neural Cortex screen (mockup art/m5_mockup.py): AE2 pattern provider look, 9 Neural Pattern slots, priority tab,
 * and the list of sub-patterns with the state of their Synapse Buses.
 */
public class NeuralCortexScreen extends AEBaseScreen<NeuralCortexMenu> {
    static final int W = 176, H = 282;
    private static final Blitter PP = Blitter.texture("guis/pattern_provider.png");
    private static final int LIST_X = 7, LIST_Y = 88, LIST_W = 162, ROWS = 5, ROW_H = 18;
    private static final int READY = Gfx.GREEN, BUSY = 0xFFD9A62B, NONE = Gfx.RED, NONE_BG = 0xFFE7C7C3;

    // pyramid buttons under the 9 pattern slots: open the plan saved in that Neural Pattern
    private static final int PYR_X = 8, PYR_Y = 64, PYR_W = 16, PYR_H = 9;
    private static final String[] PYRAMID = {"...d...", "..ddd..", ".ddddd."};

    private final Scrollbar scrollbar;
    private final Inventory inv;
    private final ScreenStyle style;

    public NeuralCortexScreen(NeuralCortexMenu menu, Inventory inv, Component title, ScreenStyle style) {
        super(menu, inv, title, style);
        this.inv = inv;
        this.style = style;
        imageWidth = W;
        imageHeight = H;
        scrollbar = widgets.addScrollBar("scrollbar", Scrollbar.SMALL);
        widgets.addOpenPriorityButton();
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        scrollbar.setRange(0, Math.max(0, menu.rows().size() - ROWS), 1);
    }

    // ---- background: AE2 pattern provider pieces, stretched body in between ------------------

    @Override
    public void drawBG(GuiGraphics g, int ox, int oy, int mx, int my, float pt) {
        PP.copy().src(0, 0, W, 66).dest(ox, oy).blit(g);
        PP.copy().src(0, 75, W, 1).dest(ox, oy + 66, W, H - 97 - 66).blit(g);    // plain row of the provider
        PP.copy().src(0, 118, W, 97).dest(ox, oy + H - 97).blit(g);             // player inventory block
        // list well like AE2's config areas: white rim, slot-coloured inside
        Gfx.frame(g, ox + LIST_X, oy + LIST_Y, LIST_W, ROWS * ROW_H + 2, Gfx.HI);
        Gfx.fill(g, ox + LIST_X + 1, oy + LIST_Y + 1, LIST_W - 2, ROWS * ROW_H, Gfx.INSET);
    }

    @Override
    public void drawFG(GuiGraphics g, int ox, int oy, int mx, int my) {
        var rows = menu.rows();
        long unassigned = rows.stream().filter(r -> r.buses().isEmpty()).count();
        String summary = rows.size() + (unassigned > 0 ? ", " + unassigned + " without bus" : "");
        g.drawString(font, summary, W - 8 - font.width(summary), 78, Gfx.MUTED, false);

        for (int i = 0; i < 9; i++) {
            int bx = PYR_X + i * 18;
            boolean has = plan(i) != null;
            boolean hover = has && pyramidAt(mx, my) == i;
            Gfx.button(g, bx, PYR_Y, PYR_W, PYR_H, false, hover);
            int c = !has ? Gfx.LIP : hover ? Gfx.WHITE : Gfx.OUTL;
            Gfx.glyph(g, bx + 4, PYR_Y + 3, PYRAMID, java.util.Map.of('d', c));
        }

        int first = scrollbar.getCurrentScroll();
        for (int i = 0; i < ROWS && first + i < rows.size(); i++) {
            var r = rows.get(first + i);
            int y = LIST_Y + 1 + i * ROW_H, x = LIST_X + 1;
            int textW = LIST_W - 2 - 8 - 20;
            if (r.buses().isEmpty()) {
                Gfx.fill(g, x, y, textW + 20, ROW_H, NONE_BG);
            }
            AEKeyRendering.drawInGui(minecraft, g, x + 1, y + 1, r.output());
            String name = r.output().getDisplayName().getString();
            if (r.amount() > 1) {
                name = r.output().formatAmount(r.amount(), AmountFormat.SLOT) + " " + name;
            }
            g.drawString(font, Gfx.fit(font, name, textW - 2), x + 20, y + 1, Gfx.TEXT, false);
            String label = statusLabel(r);
            int lx = x + 20 + textW - 2 - font.width(label);
            g.drawString(font, Gfx.fit(font, PlanSession.machineName(r.type()), lx - x - 20 - 10), x + 20, y + 10,
                    Gfx.MUTED, false);
            dot(g, lx - 7, y + 11, statusColor(r));
            g.drawString(font, label, lx, y + 10, r.buses().isEmpty() ? NONE : Gfx.TEXT, false);
        }
        if (rows.isEmpty()) {
            String s = "Insert Neural Patterns above";
            g.drawString(font, s, LIST_X + (LIST_W - font.width(s)) / 2, LIST_Y + 40, Gfx.MUTED, false);
        }
    }

    private static void dot(GuiGraphics g, int x, int y, int c) {
        Gfx.fill(g, x, y, 5, 5, Gfx.OUTL);
        Gfx.fill(g, x + 1, y + 1, 3, 3, c);
    }

    static int statusColor(CortexStatusPayload.Row r) {
        return r.buses().isEmpty() ? NONE : r.ready() ? READY : BUSY;
    }

    static String statusLabel(CortexStatusPayload.Row r) {
        int n = r.buses().size();
        if (n == 0) {
            return "no bus";
        }
        long busy = r.buses().stream().filter(CortexStatusPayload.BusRef::busy).count();
        if (busy == n) {
            return "busy";
        }
        return n == 1 ? "1 bus" : n + " buses";
    }

    // ---- pyramid view ----------------------------------------------------------------------------

    private com.ensar.aenpu.pattern.@org.jetbrains.annotations.Nullable PlanSpec plan(int slot) {
        var stack = menu.pattern(slot);
        if (stack.isEmpty()) {
            return null;
        }
        return com.ensar.aenpu.item.NeuralPatternItem.contents(stack).plan().orElse(null);
    }

    /** index of the pyramid button under the mouse, or -1 */
    private int pyramidAt(int mx, int my) {
        int x = mx - leftPos - PYR_X, y = my - topPos - PYR_Y;
        if (x < 0 || y < 0 || y >= PYR_H || x % 18 >= PYR_W) {
            return -1;
        }
        int i = x / 18;
        return i < 9 ? i : -1;
    }

    private void openPlan(int slot) {
        var spec = plan(slot);
        if (spec == null) {
            return;
        }
        minecraft.setScreen(new NeuralPlanningScreen<>(menu, inv,
                Component.literal("Plan of Neural Pattern " + (slot + 1) + " (read only)"), spec,
                () -> minecraft.setScreen(new NeuralCortexScreen(menu, inv, title, style))));
    }

    // ---- tooltip -------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int pyr = pyramidAt(mx, my);
        if (pyr >= 0 && menu.getCarried().isEmpty() && !menu.pattern(pyr).isEmpty()) {
            var spec = plan(pyr);
            List<Component> lines = new ArrayList<>();
            if (spec == null) {
                lines.add(Component.literal("No plan saved in this pattern"));
                lines.add(Component.literal("Encode it in a Neural Encoding Terminal").withStyle(ChatFormatting.DARK_GRAY));
            } else {
                int steps = com.ensar.aenpu.item.NeuralPatternItem.contents(menu.pattern(pyr)).entries().size();
                lines.add(Component.literal("Show plan"));
                lines.add(Component.literal(spec.target().formatAmount(spec.amount(), AmountFormat.SLOT) + " "
                        + spec.target().getDisplayName().getString() + ", " + steps + (steps == 1 ? " step" : " steps"))
                        .withStyle(ChatFormatting.GRAY));
            }
            drawTooltip(g, mx, my, lines);
            return;
        }
        var r = rowAt(mx, my);
        if (r != null && menu.getCarried().isEmpty()) {
            List<Component> lines = new ArrayList<>();
            lines.add(r.output().getDisplayName());
            int n = r.buses().size();
            lines.add(Component.literal(PlanSession.machineName(r.type()) + ", "
                    + (n == 0 ? "no Synapse Bus" : n == 1 ? "1 Synapse Bus" : n + " Synapse Buses"))
                    .withStyle(ChatFormatting.GRAY));
            for (var b : r.buses().subList(0, Math.min(8, n))) {
                var p = b.pos();
                lines.add(Component.literal("  " + p.getX() + ", " + p.getY() + ", " + p.getZ() + "  "
                        + b.side().getName().toLowerCase(Locale.ROOT) + "   " + (b.busy() ? "busy" : "ready"))
                        .withStyle(b.busy() ? ChatFormatting.GOLD : ChatFormatting.GREEN));
            }
            if (n > 8) {
                lines.add(Component.literal("  +" + (n - 8) + " more").withStyle(ChatFormatting.GRAY));
            }
            if (n == 0) {
                lines.add(Component.literal("Select this pattern in a Synapse Bus at the machine")
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.literal("Click to highlight the buses").withStyle(ChatFormatting.DARK_GRAY));
            }
            drawTooltip(g, mx, my, lines);
        }
    }

    /** click on a row: outline its buses in the world */
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int p = pyramidAt((int) mx, (int) my);
        if (p >= 0 && button == 0) {
            openPlan(p);
            return true;
        }
        var r = rowAt((int) mx, (int) my);
        if (r != null && button == 0 && !r.buses().isEmpty()) {
            com.ensar.aenpu.client.Highlights.show(r.buses().stream().map(CortexStatusPayload.BusRef::pos).toList());
            minecraft.player.closeContainer();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private CortexStatusPayload.Row rowAt(int mx, int my) {
        int x = mx - leftPos - LIST_X - 1, y = my - topPos - LIST_Y - 1;
        if (x < 0 || x >= LIST_W - 10 || y < 0 || y >= ROWS * ROW_H) {
            return null;
        }
        int i = scrollbar.getCurrentScroll() + y / ROW_H;
        return i < menu.rows().size() ? menu.rows().get(i) : null;
    }
}
