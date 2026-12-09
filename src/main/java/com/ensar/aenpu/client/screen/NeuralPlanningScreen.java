package com.ensar.aenpu.client.screen;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import com.ensar.aenpu.calc.CalcRecipe;
import com.ensar.aenpu.calc.Plan;
import com.ensar.aenpu.calc.PlanTree;
import com.ensar.aenpu.calc.PlanTree.TNode;
import com.ensar.aenpu.client.jei.JeiHooks;
import com.ensar.aenpu.client.jei.RecipePreview;
import com.ensar.aenpu.net.EncodePayload;
import com.ensar.aenpu.net.EncodeResultPayload;
import com.ensar.aenpu.net.TakeOutputPayload;
import com.ensar.aenpu.net.QueryKeysPayload;
import com.ensar.aenpu.terminal.NeuralPlanningMenu;
import com.ensar.aenpu.terminal.PatternEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Neural Planning Terminal (PLAN.md §5): the plan as a top-down tree on a dark canvas, two zoom levels,
 * sidebar with target, plan summary, raw materials, warnings and the encode button.
 */
public class NeuralPlanningScreen<M extends net.minecraft.world.inventory.AbstractContainerMenu & com.ensar.aenpu.terminal.PlanHost>
        extends AbstractContainerScreen<M> {
    private static final int TB = 22; // toolbar width left of the window
    private static final int SIDE = 96;
    private static final int REFRESH_TICKS = 60;

    final PlanSession session;
    private boolean overview;
    private @Nullable AEKey selected;
    private EditBox amountBox;

    // canvas geometry (screen coords) and pan offset (canvas coords of the tree origin)
    private int cx, cy, cw, ch;
    private int panX, panY;
    private boolean panInit;
    private boolean dragging;
    private double dragX, dragY;

    private boolean awaitingInfo;
    private int ticks;
    private @Nullable Component message;
    private int messageColor;
    private int messageTicks;
    private @Nullable VariantPopup popup;

    /** clickable regions rebuilt every frame */
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    // read-only plan view (Neural Cortex): the plan of one Neural Pattern, Back returns to the Cortex
    private final boolean view;
    private final @Nullable Runnable back;

    public NeuralPlanningScreen(M menu, Inventory inv, Component title) {
        super(menu, inv, title);
        session = PlanSession.get(menu.isNeural());
        view = false;
        back = null;
    }

    /** read-only view of {@code spec}; the menu stays open, {@code back} shows its own screen again */
    public NeuralPlanningScreen(M menu, Inventory inv, Component title, com.ensar.aenpu.pattern.PlanSpec spec,
            Runnable back) {
        super(menu, inv, title);
        session = new PlanSession();
        session.load(spec);
        view = true;
        this.back = back;
    }

    @Override
    public void onClose() {
        if (view && back != null) {
            back.run(); // Esc: back to the Cortex, the container stays open
            return;
        }
        super.onClose();
    }

    // the Cortex menu's slots exist but are not part of the plan view: hidden while it is open
    private void showMenuSlots(boolean show) {
        for (var slot : menu.slots) {
            if (slot instanceof appeng.menu.slot.AppEngSlot s) {
                s.setActive(show);
            }
        }
    }

    // setActive alone does not hide the player inventory slots: skip drawing, hovering and clicking them
    @Override
    protected void renderSlot(GuiGraphics g, net.minecraft.world.inventory.Slot slot) {
        if (!view) {
            super.renderSlot(g, slot);
        }
    }

    @Override
    protected boolean isHovering(int x, int y, int w, int h, double mx, double my) {
        return !view && super.isHovering(x, y, w, h, mx, my);
    }

    @Override
    protected void slotClicked(net.minecraft.world.inventory.Slot slot, int id, int button,
            net.minecraft.world.inventory.ClickType type) {
        if (!view) {
            super.slotClicked(slot, id, button, type);
        }
    }

    @Override
    public void removed() {
        if (view) {
            showMenuSlots(true);
        }
        super.removed();
    }

    // ---- setup -------------------------------------------------------------------------------

    @Override
    protected void init() {
        imageWidth = Math.min(480, width - TB - 8);
        imageHeight = Math.min(340, height - 8);
        super.init();
        leftPos = (width - imageWidth - TB) / 2 + TB;
        cx = leftPos + 7;
        cy = topPos + 19;
        cw = imageWidth - 114;
        ch = imageHeight - 26;
        int sx = sideX();
        amountBox = new EditBox(font, sx + 22, topPos + 22, SIDE - 24, 10, Component.literal("Amount"));
        amountBox.setBordered(false);
        amountBox.setTextColor(Gfx.HI);
        amountBox.setMaxLength(9);
        amountBox.setFilter(s -> s.chars().allMatch(Character::isDigit));
        amountBox.setValue(Long.toString(session.amount));
        amountBox.setResponder(s -> {
            long v = s.isEmpty() ? 1 : Math.max(1, Long.parseLong(s));
            if (v != session.amount) {
                session.amount = v;
                replan();
            }
        });
        if (view) {
            amountBox.setEditable(false);
            showMenuSlots(false);
        }
        addRenderableWidget(amountBox);
        panInit = false;
        replan();
        query(session.allKeys());
    }

    private int sideX() {
        return leftPos + imageWidth - SIDE - 6;
    }

    PlanTree.Geom geom() {
        return overview ? PlanTree.OVERVIEW : PlanTree.CARDS;
    }

    /** called by the target picker (search popup, JEI drag) */
    public void setTarget(AEKey key) {
        if (view) {
            return;
        }
        session.setTarget(key);
        selected = null;
        panInit = false;
        popup = null;
        replan();
    }

    void replan() {
        session.replan(geom());
        if (!panInit) {
            fit();
        }
        var unknown = session.unknownKeys();
        if (!unknown.isEmpty()) {
            query(unknown);
        }
    }

    private void query(List<AEKey> keys) {
        if (keys.isEmpty() || awaitingInfo) {
            return;
        }
        awaitingInfo = true;
        PacketDistributor.sendToServer(new QueryKeysPayload(keys.subList(0, Math.min(keys.size(), NeuralPlanningMenu.MAX_QUERY))));
    }

    /** whole tree in view if it fits, else the target top-centre */
    private void fit() {
        var t = session.tree;
        if (t == null) {
            return;
        }
        panInit = true;
        panX = t.width() <= cw - 8 ? (cw - t.width()) / 2 : cw / 2 - t.root().cx();
        panY = t.height() <= ch - 24 ? (ch - t.height()) / 2 : 12;
    }

    private void toggleZoom(double anchorX, double anchorY) {
        var t = session.tree;
        TNode<AEKey> anchor = t == null ? null : t.nodeAt((int) anchorX - cx - panX, (int) anchorY - cy - panY);
        if (anchor == null && t != null) {
            anchor = t.root();
        }
        int ax = anchor == null ? 0 : anchor.cx() + panX, ay = anchor == null ? 0 : anchor.y + panY;
        overview = !overview;
        session.relayout(geom());
        if (anchor != null) {
            panX = ax - anchor.cx();
            panY = ay - anchor.y;
        }
    }

    // ---- tick: server replies ----------------------------------------------------------------

    @Override
    protected void containerTick() {
        super.containerTick();
        var info = menu.takeInfo();
        if (info != null) {
            awaitingInfo = false;
            session.receive(info);
            replan();
        }
        if (menu.isNeural() && !view) {
            checkEditSlot();
        }
        EncodeResultPayload r = menu.takeResult();
        if (r != null && menu.isNeural()) {
            session.encodePending = false;
            if (r.encoded() == 0) {
                session.lastEncoded = List.of();
                showMessage(r.messages().isEmpty() ? Component.literal("Nothing encoded") : r.messages().get(0), Gfx.RED);
            } else {
                showMessage(Component.literal(menu.edit().isEmpty() ? "Neural Pattern encoded to output"
                        : "Loaded Neural Pattern updated"), Gfx.GREEN);
            }
            awaitingInfo = false;
            query(session.allKeys());
        } else if (r != null) {
            session.encodePending = false;
            if (r.encoded() == 0) {
                session.lastEncoded = List.of(); // nothing written: allow another try
            }
            if (r.encoded() > 0 || r.messages().isEmpty()) {
                String s = "Encoded " + r.encoded() + " pattern" + (r.encoded() == 1 ? "" : "s") + " to output"
                        + (r.skipped() > 0 ? " (" + r.skipped() + " already existed)" : "");
                showMessage(Component.literal(s), Gfx.GREEN);
            }
            if (!r.messages().isEmpty()) {
                showMessage(r.messages().get(0), Gfx.RED);
            }
            awaitingInfo = false;
            query(session.allKeys());
        }
        if (++ticks % REFRESH_TICKS == 0) {
            query(session.allKeys());
        }
        if (messageTicks > 0) {
            messageTicks--;
        }
    }

    /** a new pattern in the edit slot: load its plan into the graph */
    private void checkEditSlot() {
        ItemStack e = menu.edit();
        if (ItemStack.matches(e, session.loadedFrom)) {
            return;
        }
        session.loadedFrom = e.copy();
        if (e.isEmpty()) {
            session.lastEncoded = List.of();
            return;
        }
        var spec = com.ensar.aenpu.item.NeuralPatternItem.contents(e).plan().orElse(null);
        if (spec == null) {
            showMessage(Component.literal("This Neural Pattern has no plan data"), Gfx.RED);
            session.lastEncoded = List.of();
            return;
        }
        boolean sameTarget = spec.target().equals(session.target);
        session.load(spec);
        amountBox.setValue(Long.toString(session.amount));
        selected = null;
        popup = null;
        if (!sameTarget) {
            panInit = false;
        }
        replan();
        session.lastEncoded = session.encodeSteps(); // unchanged plan: nothing to re-encode
        query(session.allKeys());
    }

    private boolean editLoaded() {
        return menu.isNeural() && !menu.edit().isEmpty();
    }

    private void showMessage(Component c, int color) {
        message = c;
        messageColor = color;
        messageTicks = 120;
    }

    // ---- render ------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        // toolbar
        int tx = leftPos - TB;
        Gfx.panel(g, tx, topPos + 4, TB + 2, (view ? 2 : 4) * 18 + 10);
        Gfx.panel(g, leftPos, topPos, imageWidth, imageHeight);
        if (view) {
            tool(g, 0, Gfx.TOOL_FIT, false, mouseX, mouseY, this::fit);
            tool(g, 1, Gfx.TOOL_ZOOM, overview, mouseX, mouseY, () -> toggleZoom(cx + cw / 2.0, cy + ch / 2.0));
            renderCanvas(g, mouseX, mouseY);
            renderSidebar(g, mouseX, mouseY);
            return;
        }
        tool(g, 0, Gfx.TOOL_PATTERNS, session.respectPatterns, mouseX, mouseY, () -> {
            session.respectPatterns = !session.respectPatterns;
            replan();
        });
        tool(g, 1, Gfx.TOOL_STOCK, session.respectStock, mouseX, mouseY, () -> {
            session.respectStock = !session.respectStock;
            replan();
        });
        tool(g, 2, Gfx.TOOL_FIT, false, mouseX, mouseY, this::fit);
        tool(g, 3, Gfx.TOOL_ZOOM, overview, mouseX, mouseY, () -> toggleZoom(cx + cw / 2.0, cy + ch / 2.0));

        renderCanvas(g, mouseX, mouseY);
        renderSidebar(g, mouseX, mouseY);
    }

    private void tool(GuiGraphics g, int i, String[] icon, boolean on, int mx, int my, Runnable action) {
        int x = leftPos - TB + 3, y = topPos + 8 + i * 18;
        boolean hover = mx >= x && mx < x + 17 && my >= y && my < y + 17;
        Gfx.button(g, x, y, 17, 17, false, hover);
        Gfx.glyph(g, x, y, icon, Gfx.TOOL_COL);
        if (on) {
            Gfx.fill(g, x + 1, y + 15, 15, 1, Gfx.V4);
        }
        hits.add(new Hit(x, y, 17, 17, action));
    }

    private void renderCanvas(GuiGraphics g, int mx, int my) {
        Gfx.fill(g, cx - 1, cy - 1, cw + 2, ch + 2, Gfx.HI);
        Gfx.fill(g, cx, cy, cw, ch, Gfx.CANVAS);
        Gfx.fill(g, cx, cy, cw, 1, Gfx.DEEP);
        for (int y = cy + 4; y < cy + ch; y += 8) {
            for (int x = cx + 4; x < cx + cw; x += 8) {
                Gfx.fill(g, x, y, 1, 1, Gfx.DOT);
            }
        }
        var tree = session.tree;
        g.enableScissor(cx, cy, cx + cw, cy + ch);
        if (tree == null) {
            String[] lines = {"No target yet.", "Click the target slot to search,", "or drag an item here from JEI."};
            for (int i = 0; i < lines.length; i++) {
                g.drawCenteredString(font, lines[i], cx + cw / 2, cy + ch / 2 - 14 + i * 11, Gfx.LABEL);
            }
        } else {
            int ox = cx + panX, oy = cy + panY;
            renderEdges(g, tree, ox, oy);
            TNode<AEKey> first = null;
            for (TNode<AEKey> n : tree.visible()) {
                if (n.key.equals(selected) && first == null) {
                    first = n;
                }
            }
            for (TNode<AEKey> n : tree.visible()) {
                if (!visible(n, ox, oy)) {
                    continue;
                }
                if (overview) {
                    drawCompact(g, n, ox + n.x, oy + n.y, n == first);
                } else {
                    drawCard(g, n, ox + n.x, oy + n.y, n == first, mx, my);
                }
                if (n != first && n.key.equals(selected)) {
                    Gfx.frame(g, ox + n.x - 1, oy + n.y - 1, n.w + 2, n.h + 2, Gfx.V4);
                }
            }
            if (tree.width() > cw || tree.height() > ch) {
                minimap(g, tree);
            }
        }
        if (message != null && messageTicks > 0) {
            int w = font.width(message) + 8;
            Gfx.fill(g, cx + 4, cy + ch - 16, w, 12, 0xE01C1B26);
            g.drawString(font, message, cx + 8, cy + ch - 14, messageColor, false);
        }
        g.disableScissor();
    }

    private boolean visible(TNode<AEKey> n, int ox, int oy) {
        int x = ox + n.x, y = oy + n.y;
        return x + n.w + 8 > cx && x - 8 < cx + cw && y + n.h + 12 > cy && y - 12 < cy + ch;
    }

    private static int kindColor(AEKey k) {
        if (k instanceof AEFluidKey) {
            return Gfx.FLUID;
        }
        String id = k.getType().getId().getPath();
        return id.contains("chemical") || id.contains("gas") ? Gfx.GAS : 0;
    }

    /** one trunk up into each parent (arrow), one bar, one drop per child (art/gui_mockup.py draw_edges) */
    private void renderEdges(GuiGraphics g, PlanTree<AEKey> tree, int ox, int oy) {
        var geo = geom();
        List<Object[]> labels = new ArrayList<>();
        for (TNode<AEKey> p : tree.visible()) {
            var cs = p.visibleChildren();
            if (cs.isEmpty()) {
                continue;
            }
            int bar = oy + p.y + p.h + geo.vgap() / 2 - (overview ? 0 : 2);
            int pcx = ox + p.cx();
            boolean phot = p.key.equals(selected);
            int min = pcx, max = pcx;
            for (TNode<AEKey> c : cs) {
                min = Math.min(min, ox + c.cx());
                max = Math.max(max, ox + c.cx());
            }
            Gfx.fill(g, min, bar, max - min + 1, 1, Gfx.EDGE);
            boolean anyHot = phot;
            for (TNode<AEKey> c : cs) {
                boolean hot = phot || c.key.equals(selected);
                anyHot |= hot;
                int kc = kindColor(c.key);
                int col = hot ? Gfx.V5 : kc != 0 ? kc : Gfx.EDGE;
                int ccx = ox + c.cx(), top = oy + c.y;
                Gfx.fill(g, ccx, bar, 1, top - bar, col);
                if (hot || kc != 0) {
                    Gfx.fill(g, Math.min(ccx, pcx), bar, Math.abs(ccx - pcx) + 1, 1, col);
                }
                if (!overview) {
                    labels.add(new Object[] {ccx + 3, top - 10, fmt(c.key, c.amount), hot});
                }
            }
            int tcol = anyHot ? Gfx.V5 : Gfx.EDGE;
            int pb = oy + p.y + p.h;
            Gfx.fill(g, pcx, pb, 1, bar - pb + 1, tcol);
            for (int i = 0; i < 3; i++) {
                Gfx.fill(g, pcx - i, pb + i, 2 * i + 1, 1, tcol);
            }
        }
        for (Object[] l : labels) {
            g.drawString(font, (String) l[2], (int) l[0], (int) l[1], (boolean) l[3] ? Gfx.V5 : Gfx.LABEL, false);
        }
    }

    private void drawItem(GuiGraphics g, AEKey key, int x, int y) {
        AEKeyRendering.drawInGui(minecraft, g, x, y, key);
    }

    private void overlayText(GuiGraphics g, String s, int x, int y, int color, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.drawString(font, s, x, y, color, shadow);
        g.pose().popPose();
    }

    private void drawCard(GuiGraphics g, TNode<AEKey> n, int x, int y, boolean sel, int mx, int my) {
        int w = n.w, h = n.h;
        Plan.Status st = n.status();
        int sc = Gfx.status(st);
        if (h == PlanTree.CARDS.hCrafted()) {
            Gfx.fill(g, x, y, w, h, sc);
            Gfx.fill(g, x + 1, y + 1, w - 2, h - 2, Gfx.BODY);
            Gfx.fill(g, x + 1, y + 1, w - 2, 1, Gfx.HI);
            Gfx.fill(g, x + 1, y + 1, 1, h - 2, Gfx.HI);
            Gfx.fill(g, x + 1, y + h - 2, w - 2, 1, Gfx.LIP);
            Gfx.fill(g, x + 1, y + 11, w - 2, 1, Gfx.SH);
            CalcRecipe<AEKey> r = n.info == null ? null : n.info.recipe();
            String machine = r == null ? Gfx.statusText(st) : PlanSession.machineName(r.type());
            g.drawString(font, Gfx.fit(font, machine, w - 6), x + 3, y + 2, Gfx.TEXT, false);
            Gfx.slot(g, x + 2, y + 12);
            drawItem(g, n.key, x + 3, y + 13);
            if (n.depth == 0) {
                String a = fmt(n.key, n.amount);
                overlayText(g, a, x + 20 - font.width(a), y + 22, Gfx.WHITE, true);
            }
            var alts = n.info == null ? List.<CalcRecipe<AEKey>>of() : n.info.alternatives();
            if (alts.size() > 1) {
                String s = (n.info.chosen() + 1) + "/" + alts.size();
                int bx = x + 23;
                smallButton(g, bx, y + 15, 9, 11, Gfx.ARROW_L, mx, my, () -> cycleRecipe(n, -1));
                g.drawString(font, s, bx + 11, y + 17, Gfx.TEXT, false);
                smallButton(g, bx + 12 + font.width(s), y + 15, 9, 11, Gfx.ARROW_R, mx, my, () -> cycleRecipe(n, 1));
            }
            if (sel && st == Plan.Status.CRAFTED) {
                boolean variants = r != null && r.inputs().stream().anyMatch(i -> i.options().size() > 1);
                int bx = x + w - 14;
                smallButton(g, bx, y + 15, 11, 11, null, mx, my, () -> keepPlace(n, () -> {
                    if (session.choices.isForced(n.key)) {
                        session.choices.forceExpand(n.key, false); // back to "Has pattern" / raw material
                    } else {
                        session.choices.stopAt(n.key, true);
                    }
                }));
                Gfx.fill(g, bx + 3, y + 18, 5, 5, Gfx.ORANGE);
                if (variants) {
                    smallButton(g, bx - 12, y + 15, 11, 11, Gfx.MINI_VARIANT, mx, my,
                            () -> popup = new VariantPopup(n.key, r, x, y + h + 2));
                }
            }
        } else {
            Gfx.fill(g, x, y, w, h, sc);
            Gfx.fill(g, x + 1, y + 1, w - 2, h - 2, Gfx.FLAT);
            Gfx.fill(g, x + 1, y + 1, w - 2, 1, Gfx.BODY);
            Gfx.slot(g, x + 2, y + 2);
            drawItem(g, n.key, x + 3, y + 3);
            boolean expandable = sel && st != Plan.Status.NO_RECIPE && n.info != null && n.info.hasRecipes();
            g.drawString(font, Gfx.fit(font, Gfx.statusText(st), w - 26 - (expandable ? 12 : 0)), x + 23, y + 7, Gfx.MUTED,
                    false);
            if (expandable) {
                smallButton(g, x + w - 13, y + 5, 11, 11, Gfx.MINI_EXPAND, mx, my, () -> expand(n));
            }
        }
        if (st != Plan.Status.CRAFTED && st != Plan.Status.BASE) {
            chipOverlay(g, x + w - 6, y - 2, st);
        }
        collapsedMark(g, n, x, y);
        if (sel) {
            Gfx.frame(g, x - 1, y - 1, w + 2, h + 2, Gfx.V5);
        }
    }

    private void drawCompact(GuiGraphics g, TNode<AEKey> n, int x, int y, boolean sel) {
        Plan.Status st = n.status();
        Gfx.fill(g, x, y, 18, 18, Gfx.status(st));
        Gfx.fill(g, x + 1, y + 1, 16, 16, st == Plan.Status.CRAFTED ? Gfx.BODY : Gfx.FLAT);
        drawItem(g, n.key, x + 1, y + 1);
        String a = fmt(n.key, n.amount);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.drawString(font, a, x + 18 - font.width(a), y + 10, Gfx.WHITE, true);
        CalcRecipe<AEKey> r = n.info == null ? null : n.info.recipe();
        if (st == Plan.Status.CRAFTED && r != null) {
            Gfx.fill(g, x - 4, y - 4, 10, 10, Gfx.OUTL);
            Gfx.glyph(g, x - 3, y - 3, Gfx.BADGES.get(PlanSession.badge(r.type())), Gfx.BADGE_COL);
        }
        if (n.info != null && n.info.alternatives().size() > 1) {
            Gfx.fill(g, x + 14, y + 1, 3, 3, Gfx.V4);
        }
        if (st != Plan.Status.CRAFTED && st != Plan.Status.BASE) {
            Gfx.chip(g, x + 13, y - 2, st);
        }
        g.pose().popPose();
        collapsedMark(g, n, x, y);
        if (sel) {
            Gfx.frame(g, x - 1, y - 1, 20, 20, Gfx.V5);
        }
    }

    private void chipOverlay(GuiGraphics g, int x, int y, Plan.Status st) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Gfx.chip(g, x, y, st);
        g.pose().popPose();
    }

    private void collapsedMark(GuiGraphics g, TNode<AEKey> n, int x, int y) {
        if (n.collapsed && n.hasChildren()) {
            String s = "+" + n.subtreeSize();
            int cxm = x + n.w / 2;
            Gfx.fill(g, cxm, y + n.h, 1, 3, Gfx.EDGE);
            g.drawString(font, s, cxm - font.width(s) / 2, y + n.h + 4, Gfx.V5, false);
        }
    }

    private void smallButton(GuiGraphics g, int x, int y, int w, int h, String @Nullable [] icon, int mx, int my,
            Runnable action) {
        if (view) {
            return; // read only: no recipe, variant, stop or expand buttons
        }
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h && inCanvas(mx, my);
        Gfx.button(g, x, y, w, h, false, hover);
        if (icon != null) {
            Gfx.glyph(g, x + (w - icon[0].length()) / 2, y + (h - icon.length) / 2, icon, Map.of('d', Gfx.OUTL));
        }
        int x0 = Math.max(x, cx), y0 = Math.max(y, cy), x1 = Math.min(x + w, cx + cw), y1 = Math.min(y + h, cy + ch);
        if (x1 > x0 && y1 > y0) {
            hits.add(new Hit(x0, y0, x1 - x0, y1 - y0, action));
        }
    }

    private void minimap(GuiGraphics g, PlanTree<AEKey> tree) {
        int mw = 70, mh = 40, mx = cx + cw - mw - 4, my = cy + ch - mh - 4;
        double s = Math.min((mw - 4) / (double) Math.max(1, tree.width()), (mh - 4) / (double) Math.max(1, tree.height()));
        int ox = mx + 2 + ((mw - 4) - (int) (tree.width() * s)) / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        Gfx.fill(g, mx - 1, my - 1, mw + 2, mh + 2, Gfx.OUTL);
        Gfx.fill(g, mx, my, mw, mh, Gfx.MINIMAP);
        for (TNode<AEKey> n : tree.visible()) {
            Gfx.fill(g, ox + (int) (n.x * s), my + 2 + (int) (n.y * s), Math.max(2, (int) (n.w * s)),
                    Math.max(2, (int) (n.h * s)), Gfx.status(n.status()));
        }
        int vx0 = Math.max(mx, ox + (int) (-panX * s)), vy0 = Math.max(my, my + 2 + (int) (-panY * s));
        int vx1 = Math.min(mx + mw, ox + (int) ((cw - panX) * s)), vy1 = Math.min(my + mh, my + 2 + (int) ((ch - panY) * s));
        if (vx1 > vx0 && vy1 > vy0) {
            Gfx.frame(g, vx0, vy0, vx1 - vx0, vy1 - vy0, Gfx.WHITE);
        }
        g.pose().popPose();
        final double fs = s;
        final int fox = ox;
        hits.add(new Hit(mx, my, mw, mh, () -> {
            double lx = (lastMouseX - fox) / fs, ly = (lastMouseY - my - 2) / fs;
            panX = (int) (cw / 2.0 - lx);
            panY = (int) (ch / 2.0 - ly);
        }));
    }

    private double lastMouseX, lastMouseY;

    // ---- sidebar -----------------------------------------------------------------------------

    private void renderSidebar(GuiGraphics g, int mx, int my) {
        int sx = sideX(), y0 = topPos;
        g.drawString(font, "Target", sx, y0 + 6, Gfx.TEXT, false);
        Gfx.slot(g, sx, y0 + 18);
        if (session.target != null) {
            drawItem(g, session.target, sx + 1, y0 + 19);
        }
        if (!view) {
            hits.add(new Hit(sx, y0 + 18, 18, 18, this::openSearch));
        }
        Gfx.fill(g, sx + 21, y0 + 21, SIDE - 21, 12, Gfx.OUTL);
        Gfx.frame(g, sx + 21, y0 + 21, SIDE - 21, 12, Gfx.DEEP);

        int n = session.patternCount();
        boolean enoughBlanks = session.blanks >= n;
        g.drawString(font, "Plan", sx, y0 + 44, Gfx.TEXT, false);
        if (view) {
            g.drawString(font, n + (n == 1 ? " step" : " steps"), sx + 2, y0 + 55, Gfx.TEXT, false);
            g.drawString(font, Gfx.fit(font, machines(), SIDE - 2), sx + 2, y0 + 65, Gfx.MUTED, false);
        } else if (menu.isNeural()) {
            g.drawString(font, Gfx.fit(font, session.target == null ? "No target"
                    : n + (n == 1 ? " step, 1 pattern" : " steps, 1 pattern"), SIDE - 2), sx + 2, y0 + 55,
                    session.target == null ? Gfx.MUTED : Gfx.TEXT, false);
            if (editLoaded()) {
                g.drawString(font, "Updates loaded", sx + 2, y0 + 65, Gfx.MUTED, false);
            } else if (session.blanks > 0) {
                g.drawString(font, Gfx.fit(font, "Blank Neural: " + session.blanks, SIDE - 2), sx + 2, y0 + 65, Gfx.GREEN, false);
            } else {
                g.drawString(font, "No Blank Neural", sx + 2, y0 + 65, Gfx.RED, false);
            }
        } else {
            g.drawString(font, n + (n == 1 ? " pattern" : " patterns"), sx + 2, y0 + 55, Gfx.TEXT, false);
            String bl = "Blanks: " + session.blanks + (enoughBlanks ? "" : ", " + (n - session.blanks) + " missing");
            g.drawString(font, Gfx.fit(font, bl, SIDE - 2), sx + 2, y0 + 65, enoughBlanks ? Gfx.GREEN : Gfx.RED, false);
        }

        g.drawString(font, "Raw materials", sx, y0 + 82, Gfx.TEXT, false);
        var raws = session.rawMaterials();
        int rows = Math.max(1, Math.min(5, (imageHeight - 200) / 20));
        for (int i = 0; i < Math.min(rows, raws.size()); i++) {
            var r = raws.get(i);
            int yy = y0 + 93 + i * 20;
            Gfx.slot(g, sx, yy);
            drawItem(g, r.key(), sx + 1, yy + 1);
            long have = session.stock(r.key());
            g.drawString(font, Gfx.fit(font, fmt(r.key(), r.amount()) + " needed", SIDE - 22), sx + 21, yy + 1, Gfx.TEXT, false);
            g.drawString(font, Gfx.fit(font, "Stock: " + fmt(r.key(), have), SIDE - 22), sx + 21, yy + 10,
                    have >= r.amount() ? Gfx.GREEN : Gfx.RED, false);
        }
        if (raws.size() > rows) {
            g.drawString(font, "+" + (raws.size() - rows) + " more", sx + 2, y0 + 93 + rows * 20, Gfx.MUTED, false);
        }

        int wy = y0 + 93 + rows * 20 + 24;
        g.drawString(font, "Warnings", sx, wy - 11, Gfx.TEXT, false);
        var warns = warnings();
        if (warns.isEmpty()) {
            g.drawString(font, "none", sx + 2, wy, Gfx.MUTED, false);
        }
        int limit = topPos + imageHeight - (view ? 35 : menu.isNeural() ? 83 : 59);
        for (String w : warns) {
            List<FormattedCharSequence> lines = font.split(Component.literal(w), SIDE - 10);
            if (wy + lines.size() * 9 > limit) {
                break;
            }
            Gfx.glyph(g, sx, wy, Gfx.WARN, Map.of('y', 0xFFE3B341, 'k', Gfx.OUTL));
            for (var l : lines) {
                g.drawString(font, l, sx + 9, wy, Gfx.TEXT, false);
                wy += 9;
            }
            wy += 2;
        }

        int by = topPos + imageHeight;
        if (view) {
            boolean hovB = mx >= sx && mx < sx + SIDE && my >= by - 31 && my < by - 9;
            Gfx.labelButton(g, font, sx, by - 31, SIDE, 22, "Back", false, hovB, true);
            hits.add(new Hit(sx, by - 31, SIDE, 22, () -> back.run()));
            return;
        }
        renderOutput(g, sx, by - 55, mx, my);
        if (menu.isNeural()) {
            renderEditSlot(g, sx, by - 79, mx, my);
        }
        boolean ok = canEncode();
        boolean hovE = mx >= sx && mx < sx + SIDE && my >= by - 31 && my < by - 9;
        boolean done = session.patternCount() > 0 && session.encodeSteps().equals(session.lastEncoded);
        String label = !menu.isNeural() ? (done ? "Encoded" : "Encode (" + n + ")")
                : done ? "Encoded" : editLoaded() ? "Re-encode" : "Encode";
        Gfx.labelButton(g, font, sx, by - 31, SIDE, 22, label, true, hovE, ok);
        if (ok) {
            hits.add(new Hit(sx, by - 31, SIDE, 22, this::encode));
        }
    }

    /** output stack: the top pattern in a slot; take it and the next one shows */
    private void renderOutput(GuiGraphics g, int x, int y, int mx, int my) {
        var out = menu.output();
        Gfx.slot(g, x, y);
        if (!out.top().isEmpty()) {
            g.renderItem(out.top(), x + 1, y + 1);
        }
        boolean hov = mx >= x && mx < x + 18 && my >= y && my < y + 18;
        if (hov) {
            g.fill(x + 1, y + 1, x + 17, y + 17, 0x60FFFFFF);
        }
        g.drawString(font, "Output", x + 22, y, Gfx.TEXT, false);
        String n = out.count() == 0 ? "empty" : out.count() + (out.count() == 1 ? " pattern" : " patterns");
        g.drawString(font, Gfx.fit(font, n, SIDE - 24), x + 22, y + 10, out.count() == 0 ? Gfx.MUTED : Gfx.GREEN, false);
        if (out.count() > 0) {
            hits.add(new Hit(x, y, 18, 18, () -> {
                boolean shift = hasShiftDown();
                if (shift || menu.getCarried().isEmpty()) {
                    PacketDistributor.sendToServer(new TakeOutputPayload(shift));
                }
            }));
        }
    }

    /** the machines of the plan, for the view's summary */
    private String machines() {
        var plan = session.plan;
        if (plan == null) {
            return "";
        }
        java.util.LinkedHashSet<String> m = new java.util.LinkedHashSet<>();
        plan.steps().forEach(st -> m.add(PlanSession.machineName(st.recipe().type())));
        return String.join(", ", m);
    }

    private void renderEditSlot(GuiGraphics g, int x, int y, int mx, int my) {
        ItemStack e = menu.edit();
        Gfx.slot(g, x, y);
        if (!e.isEmpty()) {
            g.renderItem(e, x + 1, y + 1);
        } else {
            // faint outline: "a Neural Pattern goes here"
            g.renderItem(new ItemStack(com.ensar.aenpu.registry.NpuRegistries.NEURAL_PATTERN.get()), x + 1, y + 1);
            g.pose().pushPose();
            g.pose().translate(0, 0, 250); // above the item
            g.fill(x + 1, y + 1, x + 17, y + 17, 0xC0ADB0C4);
            g.pose().popPose();
        }
        if (mx >= x && mx < x + 18 && my >= y && my < y + 18) {
            g.fill(x + 1, y + 1, x + 17, y + 17, 0x60FFFFFF);
        }
        g.drawString(font, "Edit", x + 22, y, Gfx.TEXT, false);
        String name = e.isEmpty() ? "empty" : session.target == null ? e.getHoverName().getString()
                : session.target.getDisplayName().getString();
        g.drawString(font, Gfx.fit(font, name, SIDE - 24), x + 22, y + 10, e.isEmpty() ? Gfx.MUTED : 0xFF6C4BBD, false);
        hits.add(new Hit(x, y, 18, 18, () -> PacketDistributor.sendToServer(
                new com.ensar.aenpu.net.EditClickPayload(hasShiftDown()))));
    }

    private List<String> warnings() {
        List<String> out = new ArrayList<>();
        if (!session.online) {
            out.add("ME network is offline");
        }
        if (editLoaded() && com.ensar.aenpu.item.NeuralPatternItem.contents(menu.edit()).plan().isEmpty()) {
            out.add("Loaded pattern has no plan data: re-encoding replaces it");
        }
        var plan = session.plan;
        if (plan == null) {
            return out;
        }
        int noRecipe = 0;
        for (var n : plan.nodes().values()) {
            if (n.status() == Plan.Status.NO_RECIPE) {
                if (noRecipe++ < 3) {
                    out.add("No usable recipe: " + n.key().getDisplayName().getString());
                }
            }
        }
        if (noRecipe > 3) {
            out.add((noRecipe - 3) + " more without recipe");
        }
        long cycles = plan.warnings().stream().filter(w -> w.kind() == Plan.Warning.Kind.CYCLE_SKIPPED).count();
        if (cycles > 0) {
            out.add(cycles + " looping recipe" + (cycles == 1 ? "" : "s") + " skipped");
        }
        if (session.patternCount() > PatternEncoder.MAX_STEPS) {
            out.add("More than " + PatternEncoder.MAX_STEPS + " patterns: stop some branches");
        }
        if (session.tree != null && session.tree.autoCollapsed()) {
            out.add("Large tree: repeats are collapsed");
        }
        return out;
    }

    private boolean canEncode() {
        int n = session.patternCount();
        if (menu.isNeural()) {
            return n > 0 && n <= PatternEncoder.MAX_STEPS && session.online && session.infoReceived
                    && !session.encodePending && !session.encodeSteps().equals(session.lastEncoded)
                    && (editLoaded() || session.blanks > 0);
        }
        return n > 0 && n <= PatternEncoder.MAX_STEPS && session.blanks >= n && session.online && session.infoReceived
                && !session.encodePending && !session.encodeSteps().equals(session.lastEncoded);
    }

    private void encode() {
        // patterns we just wrote sit in storage, not in a provider, so the server cannot skip them on a second
        // click: the same plan can only be encoded once until target, amount or choices change
        var steps = session.encodeSteps();
        session.encodePending = true;
        session.lastEncoded = steps;
        PacketDistributor.sendToServer(new EncodePayload(steps, session.respectPatterns,
                menu.isNeural() ? java.util.Optional.ofNullable(session.spec()) : java.util.Optional.empty()));
    }

    void openSearch() {
        minecraft.pushGuiLayer(new TargetSearchScreen(this));
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // the part menu has no title of its own: show the terminal's name
        Component name = view ? title : title.getString().isEmpty() ? Component.translatable(menu.isNeural()
                ? "item.aenpu.neural_encoding_terminal" : "item.aenpu.neural_planning_terminal") : title;
        g.drawString(font, name, 8, 6, Gfx.TEXT, false);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mx, int my) {
        if (popup != null) {
            popup.render(g, mx, my);
            return;
        }
        var out = menu.output();
        int ox = sideX(), oy = topPos + imageHeight - 55;
        if (!view && !out.top().isEmpty() && menu.getCarried().isEmpty() && mx >= ox && mx < ox + 18 && my >= oy && my < oy + 18) {
            List<Component> lines = new ArrayList<>(getTooltipFromContainerItem(out.top()));
            lines.add(Component.literal("Click: take  ·  Shift-click: to inventory").withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        int ey = topPos + imageHeight - 79;
        if (!view && menu.isNeural() && mx >= ox && mx < ox + 18 && my >= ey && my < ey + 18) {
            List<Component> lines = new ArrayList<>();
            if (!menu.edit().isEmpty()) {
                lines.addAll(getTooltipFromContainerItem(menu.edit()));
                lines.add(Component.literal("Click: take  ·  Shift-click: to inventory").withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.literal("Edit a Neural Pattern"));
                lines.add(Component.literal("Right-click the terminal with one to edit it").withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        if (inCanvas(mx, my) && session.tree != null) {
            var n = session.tree.nodeAt(mx - cx - panX, my - cy - panY);
            if (n != null) {
                if (!jeiPreview(g, n, mx, my)) {
                    g.renderComponentTooltip(font, nodeTooltip(n), mx, my);
                }
                return;
            }
        }
        int sx = sideX();
        if (session.target != null && mx >= sx && mx < sx + 18 && my >= topPos + 18 && my < topPos + 36) {
            g.renderComponentTooltip(font, view ? List.of(session.target.getDisplayName())
                    : List.of(session.target.getDisplayName(),
                    Component.literal("Click to choose another target").withColor(Gfx.MUTED)), mx, my);
        }
        String tip = toolTip(mx, my);
        if (tip != null) {
            g.renderTooltip(font, Component.literal(tip), mx, my);
        }
    }

    private @Nullable String toolTip(int mx, int my) {
        int x = leftPos - TB + 3;
        if (mx < x || mx >= x + 17) {
            return null;
        }
        int i = (my - topPos - 8) / 18;
        if (my < topPos + 8 || i > (view ? 1 : 3)) {
            return null;
        }
        if (view) {
            i += 2; // only fit and zoom
        }
        return switch (i) {
            case 0 -> "Use existing patterns: " + (session.respectPatterns ? "on" : "off");
            case 1 -> "Take from storage: " + (session.respectStock ? "on" : "off");
            case 2 -> "Fit tree to view";
            default -> overview ? "Zoom: overview" : "Zoom: cards";
        };
    }

    /** hover card with the recipe drawn by JEI itself (PLAN.md §5); false if JEI has no layout for it */
    private boolean jeiPreview(GuiGraphics g, TNode<AEKey> n, int mx, int my) {
        CalcRecipe<AEKey> r = n.info == null ? null : n.info.recipe();
        if (r == null || !ModList.get().isLoaded("jei")) {
            return false;
        }
        RecipePreview p = JeiHooks.preview(r.id());
        if (p == null) {
            return false;
        }
        String name = n.key.getDisplayName().getString();
        String sub = n.key.formatAmount(n.amount, AmountFormat.FULL) + "  ·  " + PlanSession.machineName(r.type());
        if (n.info.alternatives().size() > 1) {
            sub += "  ·  Recipe " + (n.info.chosen() + 1) + "/" + n.info.alternatives().size();
        }
        int w = Math.max(p.width(), Math.max(font.width(name), font.width(sub))) + 8;
        int h = p.height() + 30;
        int x = mx + 12, y = my - 12;
        if (x + w > width - 4) {
            x = mx - 12 - w;
        }
        y = Math.max(4, Math.min(y, height - h - 4));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        tooltipBox(g, x, y, w, h);
        g.drawString(font, name, x + 4, y + 4, Gfx.WHITE, true);
        g.drawString(font, sub, x + 4, y + 15, Gfx.V5, true);
        p.draw(g, x + 4, y + 26, mx, my);
        g.pose().popPose();
        return true;
    }

    /** vanilla-like tooltip frame */
    private static void tooltipBox(GuiGraphics g, int x, int y, int w, int h) {
        int bg = 0xF0100010;
        Gfx.fill(g, x + 1, y, w - 2, h, bg);
        Gfx.fill(g, x, y + 1, w, h - 2, bg);
        g.fillGradient(x + 1, y + 1, x + 2, y + h - 1, 0x505000FF, 0x5028007F);
        g.fillGradient(x + w - 2, y + 1, x + w - 1, y + h - 1, 0x505000FF, 0x5028007F);
        Gfx.fill(g, x + 1, y + 1, w - 2, 1, 0x505000FF);
        Gfx.fill(g, x + 1, y + h - 2, w - 2, 1, 0x5028007F);
    }

    private List<Component> nodeTooltip(TNode<AEKey> n) {
        List<Component> l = new ArrayList<>();
        l.add(n.key.getDisplayName());
        l.add(Component.literal("Amount: " + n.key.formatAmount(n.amount, AmountFormat.FULL)).withColor(Gfx.MUTED));
        CalcRecipe<AEKey> r = n.info == null ? null : n.info.recipe();
        if (r != null) {
            String s = PlanSession.machineName(r.type());
            if (n.info.alternatives().size() > 1) {
                s += "  ·  Recipe " + (n.info.chosen() + 1) + "/" + n.info.alternatives().size();
            }
            l.add(Component.literal(s).withColor(Gfx.V4));
            for (var in : r.inputs()) {
                long per = in.amountFor(in.options().get(0));
                String name = in.options().size() > 1 ? in.options().get(0).getDisplayName().getString() + " (+"
                        + (in.options().size() - 1) + " variants)" : in.options().get(0).getDisplayName().getString();
                l.add(Component.literal(" " + in.options().get(0).formatAmount(per, AmountFormat.SLOT) + " × " + name)
                        .withColor(Gfx.LABEL));
            }
        } else {
            l.add(Component.literal(Gfx.statusText(n.status())).withColor(Gfx.status(n.status())));
        }
        if (n.hasChildren()) {
            l.add(Component.literal(n.collapsed ? "Right-click: show " + n.subtreeSize() + " hidden" : "Right-click: collapse")
                    .withColor(Gfx.MUTED));
        }
        return l;
    }

    static String fmt(AEKey key, long amount) {
        // fluids and chemicals: AE2's slot format gives ",02" for 20 mB
        if (!(key instanceof appeng.api.stacks.AEItemKey) && amount < 10_000) {
            return amount + "mB";
        }
        return key.formatAmount(amount, AmountFormat.SLOT);
    }

    // ---- input -------------------------------------------------------------------------------

    boolean inCanvas(double mx, double my) {
        return mx >= cx && mx < cx + cw && my >= cy && my < cy + ch;
    }

    private void cycleRecipe(TNode<AEKey> n, int dir) {
        var alts = n.info.alternatives();
        int i = Math.floorMod(n.info.chosen() + dir, alts.size());
        keepPlace(n, () -> session.choices.chooseRecipe(n.key, alts.get(i).id()));
    }

    private void expand(TNode<AEKey> n) {
        keepPlace(n, () -> {
            if (n.status() == Plan.Status.STOPPED) {
                session.choices.stopAt(n.key, false);
            } else {
                session.choices.forceExpand(n.key, true);
            }
        });
    }

    /** change the plan, then pan so the card {@code n} stays where it was on screen */
    private void keepPlace(TNode<AEKey> n, Runnable change) {
        String path = n.path;
        AEKey key = n.key;
        int sx = n.x + panX, sy = n.y + panY;
        change.run();
        replan();
        TNode<AEKey> same = null;
        if (session.tree != null) {
            for (var v : session.tree.visible()) {
                if (v.path.equals(path)) {
                    same = v;
                    break;
                }
                if (same == null && v.key.equals(key)) {
                    same = v;
                }
            }
        }
        if (same != null) {
            panX = sx - same.x;
            panY = sy - same.y;
        }
    }

    private @Nullable TNode<AEKey> visibleNode(AEKey key) {
        if (session.tree != null) {
            for (var v : session.tree.visible()) {
                if (v.key.equals(key)) {
                    return v;
                }
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        lastMouseX = mx;
        lastMouseY = my;
        if (popup != null) {
            if (!popup.click(mx, my)) {
                popup = null;
            }
            return true;
        }
        if (button == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (hits.get(i).contains(mx, my)) {
                    hits.get(i).action().run();
                    return true;
                }
            }
        }
        if (inCanvas(mx, my) && session.tree != null) {
            var n = session.tree.nodeAt((int) mx - cx - panX, (int) my - cy - panY);
            if (button == 1 && n != null && n.hasChildren()) {
                int sx = n.x + panX, sy = n.y + panY;
                session.collapse.put(n.path, !n.collapsed);
                session.relayout(geom());
                for (var v : session.tree.visible()) {
                    if (v.path.equals(n.path)) {
                        panX = sx - v.x; // the clicked card stays under the mouse
                        panY = sy - v.y;
                        break;
                    }
                }
                return true;
            }
            if (button == 0) {
                selected = n == null ? null : n.key;
                dragging = n == null;
                dragX = mx;
                dragY = my;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == 0) {
            panX += (int) (mx - dragX);
            panY += (int) (my - dragY);
            dragX += (int) (mx - dragX);
            dragY += (int) (my - dragY);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (inCanvas(mx, my) && session.tree != null && sy != 0) {
            if ((sy > 0) == overview) { // up = cards, down = overview
                toggleZoom(mx, my);
            }
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && popup != null) {
            popup = null;
            return true;
        }
        if (amountBox.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            amountBox.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    public record NodeHit(AEKey key, int x, int y, int w, int h) {
    }

    /** node under the mouse (screen coords), for JEI's R/U keys */
    public @Nullable NodeHit nodeUnder(double mx, double my) {
        if (popup != null || !inCanvas(mx, my) || session.tree == null) {
            return null;
        }
        var n = session.tree.nodeAt((int) mx - cx - panX, (int) my - cy - panY);
        return n == null ? null : new NodeHit(n.key, cx + panX + n.x, cy + panY + n.y, n.w, n.h);
    }

    /** rectangles JEI must not cover / drop targets */
    public int[] targetSlot() {
        return new int[] {sideX(), topPos + 18, 18, 18};
    }

    public int[] canvasRect() {
        return new int[] {cx, cy, cw, ch};
    }

    public int[] toolbarRect() {
        return new int[] {leftPos - TB, topPos + 4, TB + 2, (view ? 2 : 4) * 18 + 10};
    }

    // ---- variant popup -----------------------------------------------------------------------

    /** pick the concrete item for tag inputs of the selected recipe */
    private final class VariantPopup {
        private final AEKey node;
        private final CalcRecipe<AEKey> recipe;
        private final List<Integer> inputs = new ArrayList<>();
        private int x, y, w, h;
        private static final int MAX = 9;

        VariantPopup(AEKey node, CalcRecipe<AEKey> recipe, int x, int y) {
            this.node = node;
            this.recipe = recipe;
            for (int i = 0; i < recipe.inputs().size(); i++) {
                if (recipe.inputs().get(i).options().size() > 1) {
                    inputs.add(i);
                }
            }
            int cols = 0;
            for (int i : inputs) {
                cols = Math.max(cols, Math.min(MAX, recipe.inputs().get(i).options().size()));
            }
            w = Math.max(110, 6 + cols * 18);
            h = 16 + inputs.size() * 20;
            this.x = Math.min(x, cx + cw - w - 2);
            this.y = Math.min(y, cy + ch - h - 2);
        }

        private AEKey current(int input) {
            var opts = recipe.inputs().get(input).options();
            AEKey c = session.choices.variantFor(recipe.id(), input);
            if (c != null && opts.contains(c)) {
                return c;
            }
            for (AEKey o : opts) {
                if (session.stock(o) > 0) {
                    return o;
                }
            }
            return opts.get(0);
        }

        void render(GuiGraphics g, int mx, int my) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            Gfx.panel(g, x, y, w, h);
            g.drawString(font, "Choose variant", x + 5, y + 4, Gfx.TEXT, false);
            AEKey hover = null;
            for (int r = 0; r < inputs.size(); r++) {
                int input = inputs.get(r);
                var opts = recipe.inputs().get(input).options();
                AEKey cur = current(input);
                for (int i = 0; i < Math.min(MAX, opts.size()); i++) {
                    int sx = x + 4 + i * 18, sy = y + 14 + r * 20;
                    Gfx.slot(g, sx, sy);
                    drawItem(g, opts.get(i), sx + 1, sy + 1);
                    var ing = recipe.inputs().get(input);
                    if (!ing.perOption().isEmpty()) { // amounts differ per variant: show each one
                        String a = fmt(opts.get(i), ing.amountFor(opts.get(i)));
                        overlayText(g, a, sx + 18 - font.width(a), sy + 10, Gfx.WHITE, true);
                    }
                    if (opts.get(i).equals(cur)) {
                        Gfx.frame(g, sx, sy, 18, 18, Gfx.V3);
                    }
                    if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) {
                        hover = opts.get(i);
                    }
                }
            }
            g.pose().popPose();
            if (hover != null) {
                g.renderTooltip(font, hover.getDisplayName(), mx, my);
            }
        }

        /** @return false if the click was outside (closes the popup) */
        boolean click(double mx, double my) {
            if (mx < x || mx >= x + w || my < y || my >= y + h) {
                return false;
            }
            for (int r = 0; r < inputs.size(); r++) {
                int input = inputs.get(r);
                var opts = recipe.inputs().get(input).options();
                for (int i = 0; i < Math.min(MAX, opts.size()); i++) {
                    int sx = x + 4 + i * 18, sy = y + 14 + r * 20;
                    if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) {
                        var at = visibleNode(node);
                        var option = opts.get(i);
                        if (at != null) {
                            keepPlace(at, () -> session.choices.chooseVariant(recipe.id(), input, option));
                        } else {
                            session.choices.chooseVariant(recipe.id(), input, option);
                            replan();
                        }
                        return true;
                    }
                }
            }
            return true;
        }
    }
}
