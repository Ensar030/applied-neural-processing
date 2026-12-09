package com.ensar.aenpu.client.screen;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AmountFormat;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import appeng.client.gui.widgets.IconButton;
import appeng.client.gui.widgets.Scrollbar;
import appeng.client.gui.widgets.ToggleButton;
import com.ensar.aenpu.client.Highlights;
import com.ensar.aenpu.menu.SynapseBusMenu;
import com.ensar.aenpu.net.BusActionPayload.Action;
import com.ensar.aenpu.net.BusStatePayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Synapse Bus screen (mockup art/m5_mockup.py): AE2 storage bus look, sub-patterns of all Neural Cortexes grouped by
 * cortex and recipe type, "auto" subscription per type, search, waiting outputs with Clear, AE2 toolbar and upgrades.
 */
public class SynapseBusScreen extends UpgradeableScreen<SynapseBusMenu> {
    private static final Blitter SB = Blitter.texture("guis/storagebus.png");
    private static final int LIST_X = 8, LIST_Y = 43, LIST_W = 154, LIST_H = 98, STEP = 6;
    private static final int CORTEX_H = 11, TYPE_H = 13, PATTERN_H = 18;

    private final Scrollbar scrollbar;
    private final AETextField search;
    private final ToggleButton blocking;
    /** user choice per group (cortex|type); groups not in here are open when something in them is selected */
    private final Map<String, Boolean> expanded = new HashMap<>();
    private List<Row> rows = List.of();

    private enum Kind { CORTEX, TYPE, PATTERN }

    /** one visible line of the list; {@code entries} = indices into the state's entries */
    private record Row(Kind kind, BlockPos cortex, String type, List<Integer> entries, int y, int h) {
    }

    public SynapseBusScreen(SynapseBusMenu menu, Inventory inv, Component title, ScreenStyle style) {
        super(menu, inv, title, style);
        imageWidth = 176;
        imageHeight = 253;
        scrollbar = widgets.addScrollBar("scrollbar", Scrollbar.SMALL);
        search = widgets.addTextField("search");
        search.setPlaceholder(Component.translatable("gui.aenpu.bus.search"));
        search.setResponder(s -> scrollbar.setCurrentScroll(0));
        widgets.addButton("clear", Component.translatable("gui.aenpu.bus.clear"),
                () -> menu.send(Action.CLEAR_PENDING, 0, 0));

        blocking = new ToggleButton(Icon.BLOCKING_MODE_YES, Icon.BLOCKING_MODE_NO,
                on -> menu.send(Action.BLOCKING, 0, on ? 1 : 0));
        blocking.setTooltipOn(List.of(Component.translatable("gui.aenpu.bus.blocking"),
                Component.translatable("gui.aenpu.bus.blocking.on").withStyle(ChatFormatting.GRAY)));
        blocking.setTooltipOff(List.of(Component.translatable("gui.aenpu.bus.blocking"),
                Component.translatable("gui.aenpu.bus.blocking.off").withStyle(ChatFormatting.GRAY)));
        addToLeftToolbar(blocking);
        addToLeftToolbar(new FaceButton(Icon.ARROW_UP, Action.INSERT_FACE, "insert"));
        addToLeftToolbar(new FaceButton(Icon.ARROW_DOWN, Action.EXTRACT_FACE, "extract"));
        addToLeftToolbar(new HighlightButton());
    }

    // ---- state → rows ----------------------------------------------------------------------------

    private static String groupKey(BlockPos cortex, String type) {
        return cortex.asLong() + "|" + type;
    }

    private boolean subscribed(BusStatePayload s, String type) {
        return s.subscribed().contains(type) || s.subscribed().contains("*");
    }

    private List<Row> buildRows(BusStatePayload s) {
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        // cortex → type → entry indices, keeping server order
        Map<BlockPos, Map<String, List<Integer>>> tree = new LinkedHashMap<>();
        for (int i = 0; i < s.entries().size(); i++) {
            var e = s.entries().get(i);
            String type = PlanSession.machineName(e.type()).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !type.contains(q)
                    && !e.output().getDisplayName().getString().toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            tree.computeIfAbsent(e.cortex(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(e.type(), k -> new ArrayList<>()).add(i);
        }
        List<Row> out = new ArrayList<>();
        int y = 0;
        for (var c : tree.entrySet()) {
            out.add(new Row(Kind.CORTEX, c.getKey(), "", List.of(), y, CORTEX_H));
            y += CORTEX_H;
            for (var t : c.getValue().entrySet()) {
                List<Integer> idx = t.getValue();
                out.add(new Row(Kind.TYPE, c.getKey(), t.getKey(), idx, y, TYPE_H));
                y += TYPE_H;
                if (isExpanded(s, c.getKey(), t.getKey(), idx) || !q.isEmpty()) {
                    for (int i : idx) {
                        out.add(new Row(Kind.PATTERN, c.getKey(), t.getKey(), List.of(i), y, PATTERN_H));
                        y += PATTERN_H;
                    }
                }
            }
        }
        return out;
    }

    private boolean isExpanded(BusStatePayload s, BlockPos cortex, String type, List<Integer> idx) {
        Boolean user = expanded.get(groupKey(cortex, type));
        if (user != null) {
            return user;
        }
        return !subscribed(s, type) && idx.stream().anyMatch(i -> s.entries().get(i).selected());
    }

    private static int contentHeight(List<Row> rows) {
        return rows.isEmpty() ? 0 : rows.getLast().y() + rows.getLast().h();
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        var s = menu.state();
        rows = s == null ? List.of() : buildRows(s);
        int over = contentHeight(rows) - LIST_H;
        scrollbar.setRange(0, Math.max(0, (over + STEP - 1) / STEP), LIST_H / STEP);
        if (s != null) {
            blocking.setState(s.blocking());
        }
    }

    // ---- drawing -----------------------------------------------------------------------------------

    @Override
    public void drawBG(GuiGraphics g, int ox, int oy, int mx, int my, float pt) {
        SB.copy().src(0, 0, 176, 253).dest(ox, oy).blit(g);
        Gfx.fill(g, ox + 2, oy + 26, 172, 132, Gfx.BODY);           // the bus has no filter grid
        Gfx.frame(g, ox + LIST_X - 1, oy + LIST_Y - 1, LIST_W + 8, LIST_H + 2, Gfx.HI);
        Gfx.fill(g, ox + LIST_X, oy + LIST_Y, LIST_W + 6, LIST_H, Gfx.INSET);

        var s = menu.state();
        if (s == null) {
            return;
        }
        int top = scrollbar.getCurrentScroll() * STEP;
        g.enableScissor(ox + LIST_X, oy + LIST_Y, ox + LIST_X + LIST_W, oy + LIST_Y + LIST_H);
        for (Row r : rows) {
            int y = oy + LIST_Y + r.y() - top;
            if (y + r.h() <= oy + LIST_Y || y >= oy + LIST_Y + LIST_H) {
                continue;
            }
            int x = ox + LIST_X;
            boolean hover = mx >= x && mx < x + LIST_W && my >= y && my < y + r.h()
                    && my >= oy + LIST_Y && my < oy + LIST_Y + LIST_H;
            switch (r.kind()) {
                case CORTEX -> drawCortexRow(g, r, x, y);
                case TYPE -> drawTypeRow(g, s, r, x, y, mx, hover);
                case PATTERN -> drawPatternRow(g, s, r, x, y, hover);
            }
        }
        g.disableScissor();
        if (s.cortexConflict()) {
            drawConflict(g, s, ox + LIST_X, oy + LIST_Y);
        } else if (rows.isEmpty()) {
            String msg = s.cortexes() == 0 ? "Not behind a Neural Cortex"
                    : s.entries().isEmpty() ? "Neural Cortex has no patterns" : "Nothing found";
            g.drawString(font, msg, ox + LIST_X + (LIST_W - font.width(msg)) / 2, oy + LIST_Y + 44, Gfx.MUTED, false);
        }
    }

    /** more than one Neural Cortex on the network: the list is covered by the reason the bus stopped */
    private void drawConflict(GuiGraphics g, BusStatePayload s, int x, int y) {
        Gfx.fill(g, x, y, LIST_W, LIST_H, 0xFFE7C7C3);
        Gfx.frame(g, x, y, LIST_W, LIST_H, Gfx.RED);
        String[] lines = {"Cables lead to " + s.cortexes() + " Neural Cortexes", "", "A Synapse Bus belongs to one",
                "Neural Cortex only. Separate", "the cable branches of the", "Cortexes to start this bus."};
        int ty = y + (LIST_H - lines.length * 10) / 2;
        for (int i = 0; i < lines.length; i++) {
            g.drawString(font, lines[i], x + (LIST_W - font.width(lines[i])) / 2, ty + i * 10,
                    i == 0 ? Gfx.RED : Gfx.TEXT, false);
        }
    }

    private void drawCortexRow(GuiGraphics g, Row r, int x, int y) {
        Gfx.fill(g, x, y, LIST_W, CORTEX_H, Gfx.SH);
        var p = r.cortex();
        g.drawString(font, "Neural Cortex  " + p.getX() + ", " + p.getY() + ", " + p.getZ(), x + 2, y + 2, Gfx.WHITE,
                false);
    }

    private void drawTypeRow(GuiGraphics g, BusStatePayload s, Row r, int x, int y, int mx, boolean hover) {
        boolean auto = subscribed(s, r.type());
        long sel = r.entries().stream().filter(i -> s.entries().get(i).selected()).count();
        checkbox(g, x + 2, y + 2, sel == r.entries().size() ? 2 : sel > 0 ? 1 : 0, auto);
        Gfx.glyph(g, x + 14, y + 3, Gfx.BADGES.get(PlanSession.badge(r.type())), Gfx.BADGE_COL);
        int px = x + LIST_W - 40;
        String label = PlanSession.machineName(r.type()) + " (" + r.entries().size() + ")";
        g.drawString(font, Gfx.fit(font, label, px - x - 27), x + 25, y + 2, Gfx.TEXT, false);
        // "auto" pill: new patterns of this type are taken automatically
        boolean pillHover = hover && mx >= px && mx < px + 26;
        Gfx.fill(g, px, y + 1, 26, 10, Gfx.OUTL);
        Gfx.fill(g, px + 1, y + 2, 24, 8, auto ? (pillHover ? Gfx.V4 : Gfx.V3) : (pillHover ? Gfx.WHITE : Gfx.HI));
        g.drawString(font, "auto", px + 3, y + 2, auto ? Gfx.WHITE : Gfx.MUTED, false);
        boolean open = isExpanded(s, r.cortex(), r.type(), r.entries()) || !search.getValue().isBlank();
        Gfx.glyph(g, x + LIST_W - 8, y + (open ? 5 : 4), open ? new String[] {"ddddd", ".ddd.", "..d.."}
                : new String[] {"d..", "dd.", "ddd", "dd.", "d.."}, Gfx.BADGE_COL);
    }

    private void drawPatternRow(GuiGraphics g, BusStatePayload s, Row r, int x, int y, boolean hover) {
        var e = s.entries().get(r.entries().getFirst());
        if (hover) {
            Gfx.fill(g, x, y, LIST_W, PATTERN_H, 0x30FFFFFF);
        }
        checkbox(g, x + 12, y + 4, e.selected() ? 2 : 0, subscribed(s, e.type()));
        AEKeyRendering.drawInGui(minecraft, g, x + 24, y + 1, e.output());
        String name = e.output().getDisplayName().getString();
        if (e.amount() > 1) {
            name = e.output().formatAmount(e.amount(), AmountFormat.SLOT) + " " + name;
        }
        g.drawString(font, Gfx.fit(font, name, LIST_W - 46), x + 43, y + 5, Gfx.TEXT, false);
    }

    /** 9x9 checkbox in AE2 colours: 0 off, 1 some, 2 on; {@code locked} = taken through "auto" */
    private static void checkbox(GuiGraphics g, int x, int y, int state, boolean locked) {
        Gfx.fill(g, x, y, 9, 9, locked ? Gfx.LIP : Gfx.OUTL);
        if (locked) {
            state = 2;
        }
        Gfx.fill(g, x + 1, y + 1, 7, 7, state == 0 ? Gfx.HI : locked ? Gfx.V4 : Gfx.V3);
        if (state == 2) {
            int[][] tick = {{1, 4}, {2, 5}, {3, 6}, {4, 5}, {5, 4}, {6, 3}, {7, 2}};
            for (int[] t : tick) {
                Gfx.fill(g, x + t[0], y + t[1] - 1, 1, 2, Gfx.WHITE);
            }
        } else if (state == 1) {
            Gfx.fill(g, x + 2, y + 4, 5, 1, Gfx.WHITE);
        }
    }

    @Override
    public void drawFG(GuiGraphics g, int ox, int oy, int mx, int my) {
        super.drawFG(g, ox, oy, mx, my);
        var s = menu.state();
        if (s == null) {
            return;
        }
        g.drawString(font, Gfx.fit(font, "Machine: " + s.machine().getString(), 160), 8, 17, Gfx.MUTED, false);
        long sel = s.entries().stream().filter(BusStatePayload.Entry::selected).count();
        String count = sel + "/" + s.entries().size();
        g.drawString(font, count, 168 - font.width(count), 30, Gfx.MUTED, false);
        String waiting;
        if (s.cortexConflict()) {
            waiting = "Stopped: " + s.cortexes() + " Neural Cortexes";
        } else if (s.waiting().isEmpty()) {
            waiting = "Idle";
        } else {
            var w = s.waiting().getFirst();
            waiting = "Waiting for: " + w.key().formatAmount(w.amount(), AmountFormat.SLOT) + "x "
                    + w.key().getDisplayName().getString()
                    + (s.waiting().size() > 1 ? " +" + (s.waiting().size() - 1) : "");
        }
        g.drawString(font, Gfx.fit(font, waiting, 124), 8, 146,
                s.cortexConflict() ? Gfx.RED : s.waiting().isEmpty() ? Gfx.MUTED : Gfx.TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        var s = menu.state();
        if (s == null || !menu.getCarried().isEmpty()) {
            return;
        }
        if (s.waiting().size() > 0 && mx >= leftPos + 8 && mx < leftPos + 132 && my >= topPos + 144 && my < topPos + 156) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Waiting for"));
            for (var w : s.waiting()) {
                lines.add(Component.literal("  " + w.key().formatAmount(w.amount(), AmountFormat.SLOT) + "x "
                        + w.key().getDisplayName().getString()).withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.literal("Clear forgets them (missing byproduct)").withStyle(ChatFormatting.DARK_GRAY));
            drawTooltip(g, mx, my, lines);
            return;
        }
        Row r = rowAt(mx, my);
        if (r == null) {
            return;
        }
        boolean auto = subscribed(s, r.type());
        if (r.kind() == Kind.PATTERN) {
            var e = s.entries().get(r.entries().getFirst());
            List<Component> lines = new ArrayList<>();
            lines.add(e.output().getDisplayName());
            lines.add(Component.literal(PlanSession.machineName(e.type())).withStyle(ChatFormatting.GRAY));
            if (auto) {
                lines.add(Component.literal("Taken automatically (auto)").withStyle(ChatFormatting.DARK_GRAY));
            }
            drawTooltip(g, mx, my, lines);
        } else if (r.kind() == Kind.TYPE && mx >= leftPos + LIST_X + LIST_W - 40 && mx < leftPos + LIST_X + LIST_W - 14) {
            drawTooltip(g, mx, my, List.of(Component.literal("Auto: " + (auto ? "on" : "off")),
                    Component.literal("Takes every " + PlanSession.machineName(r.type()) + " pattern,")
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal("also ones added later").withStyle(ChatFormatting.GRAY)));
        }
    }

    // ---- input -------------------------------------------------------------------------------------

    private Row rowAt(double mx, double my) {
        if (menu.state() != null && menu.state().cortexConflict()) {
            return null; // list covered by the conflict notice
        }
        int x = (int) mx - leftPos - LIST_X, y = (int) my - topPos - LIST_Y;
        if (x < 0 || x >= LIST_W || y < 0 || y >= LIST_H) {
            return null;
        }
        int cy = y + scrollbar.getCurrentScroll() * STEP;
        for (Row r : rows) {
            if (cy >= r.y() && cy < r.y() + r.h()) {
                return r;
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        var s = menu.state();
        Row r = s == null || button != 0 ? null : rowAt(mx, my);
        if (r == null) {
            return super.mouseClicked(mx, my, button);
        }
        int x = (int) mx - leftPos - LIST_X;
        boolean auto = subscribed(s, r.type());
        switch (r.kind()) {
            case TYPE -> {
                int first = r.entries().getFirst();
                if (x >= LIST_W - 40 && x < LIST_W - 14) {
                    menu.send(Action.SUBSCRIBE, first, auto ? 0 : 1);
                } else if (x < 12 && !auto) {
                    boolean all = r.entries().stream().allMatch(i -> s.entries().get(i).selected());
                    menu.send(Action.SELECT_GROUP, first, all ? 0 : 1);
                } else {
                    String k = groupKey(r.cortex(), r.type());
                    expanded.put(k, !isExpanded(s, r.cortex(), r.type(), r.entries()));
                }
            }
            case PATTERN -> {
                int i = r.entries().getFirst();
                if (!auto) {
                    menu.send(Action.SELECT, i, s.entries().get(i).selected() ? 0 : 1);
                }
            }
            case CORTEX -> Highlights.show(List.of(r.cortex()));
        }
        playClick();
        return true;
    }

    private void playClick() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (rowAt(mx, my) != null || (mx >= leftPos + LIST_X && mx < leftPos + LIST_X + LIST_W + 7
                && my >= topPos + LIST_Y && my < topPos + LIST_Y + LIST_H)) {
            scrollbar.setCurrentScroll(scrollbar.getCurrentScroll() - (int) Math.signum(dy) * 3);
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    // ---- toolbar -------------------------------------------------------------------------------------

    /** cycles the machine side used to insert / extract; right-click goes back */
    private final class FaceButton extends IconButton {
        private final Icon icon;
        private final Action action;
        private final String what;
        private int lastButton;

        FaceButton(Icon icon, Action action, String what) {
            super(b -> {
            });
            this.icon = icon;
            this.action = action;
            this.what = what;
        }

        @Override
        protected boolean isValidClickButton(int button) {
            lastButton = button;
            return button == 0 || button == 1;
        }

        @Override
        public void onPress() {
            menu.send(action, 0, lastButton == 1 ? -1 : 1);
        }

        @Override
        protected Icon getIcon() {
            return icon;
        }

        @Override
        public List<Component> getTooltipMessage() {
            var s = menu.state();
            int id = s == null ? -1 : action == Action.INSERT_FACE ? s.insertFace() : s.extractFace();
            String side = id < 0 ? "side touching the bus"
                    : Direction.from3DDataValue(id).getName().substring(0, 1).toUpperCase(Locale.ROOT)
                            + Direction.from3DDataValue(id).getName().substring(1) + " side";
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.aenpu.bus." + what, side));
            if (id >= 0) {
                lines.add(Component.translatable("gui.aenpu.bus.side.default").withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.translatable("gui.aenpu.bus.side.cycle").withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }
    }

    /** outlines the machine and the cortexes in the world */
    private final class HighlightButton extends IconButton {
        HighlightButton() {
            super(b -> {
                var s = menu.state();
                if (s != null) {
                    Set<BlockPos> pos = new LinkedHashSet<>();
                    pos.add(s.machinePos());
                    s.entries().forEach(e -> pos.add(e.cortex()));
                    Highlights.show(pos);
                    minecraft.player.closeContainer();
                }
            });
        }

        @Override
        protected Icon getIcon() {
            return Icon.SORT_BY_MOD;
        }

        @Override
        public List<Component> getTooltipMessage() {
            return List.of(Component.translatable("gui.aenpu.bus.highlight"),
                    Component.translatable("gui.aenpu.bus.highlight.hint").withStyle(ChatFormatting.GRAY));
        }
    }
}
