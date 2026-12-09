package com.ensar.aenpu.client.screen;

import com.ensar.aenpu.calc.Plan;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Self-drawn GUI primitives in AE2 1.21 style (PLAN.md §5, art/gui_mockup.py). Everything is axis-aligned fills,
 * so the screen needs no texture atlas and scales cleanly with the GUI scale.
 */
final class Gfx {
    // AE2 1.21 palette (same values, own drawing)
    static final int OUTL = 0xFF413F54, HI = 0xFFF2F2F2, BODY = 0xFFCBCCD4, INSET = 0xFFADB0C4, SH = 0xFF9A9FB4,
            LIP = 0xFF878FA5, DEEP = 0xFF696D88, FLAT = 0xFFBFC1CF;
    static final int TEXT = OUTL, MUTED = LIP, WHITE = 0xFFFFFFFF;
    static final int V1 = 0xFF2B1C4D, V2 = 0xFF46307F, V3 = 0xFF6C4BBD, V4 = 0xFF9A74EC, V5 = 0xFFC9ADFF, V6 = 0xFFEFE4FF;
    static final int GREEN = 0xFF3F9D4F, BLUE = 0xFF3B82D6, ORANGE = 0xFFD9862B, RED = 0xFFCE2401;
    static final int FLUID = 0xFF3FA9F5, GAS = 0xFFE3C341;
    // dark canvas theme
    static final int CANVAS = 0xFF262532, DOT = 0xFF34334A, EDGE = 0xFFB4B7C9, LABEL = 0xFFDEDFE3, MINIMAP = 0xFF1C1B26;

    static int status(Plan.Status s) {
        return switch (s) {
            case CRAFTED -> V3;
            case BASE -> LIP;
            case EXISTING_PATTERN -> GREEN;
            case FROM_STOCK -> BLUE;
            case STOPPED -> ORANGE;
            case NO_RECIPE -> RED;
        };
    }

    static String statusText(Plan.Status s) {
        return switch (s) {
            case CRAFTED -> "Crafted";
            case BASE -> "Raw material";
            case EXISTING_PATTERN -> "Has pattern";
            case FROM_STOCK -> "In stock";
            case STOPPED -> "Stopped";
            case NO_RECIPE -> "No recipe";
        };
    }

    private Gfx() {
    }

    static void fill(GuiGraphics g, int x, int y, int w, int h, int c) {
        if (w > 0 && h > 0) {
            g.fill(x, y, x + w, y + h, c);
        }
    }

    static void frame(GuiGraphics g, int x, int y, int w, int h, int c) {
        fill(g, x, y, w, 1, c);
        fill(g, x, y + h - 1, w, 1, c);
        fill(g, x, y, 1, h, c);
        fill(g, x + w - 1, y, 1, h, c);
    }

    /** AE2-style window: dark outline, light rim, 2px bottom lip. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        fill(g, x, y, w, h, OUTL);
        fill(g, x + 1, y + 1, w - 2, h - 2, HI);
        fill(g, x + 2, y + 2, w - 4, h - 6, BODY);
        fill(g, x + 1, y + h - 3, w - 2, 2, LIP);
    }

    static void slot(GuiGraphics g, int x, int y) {
        frame(g, x, y, 18, 18, HI);
        fill(g, x + 1, y + 1, 16, 16, INSET);
        fill(g, x + 1, y + 1, 16, 1, SH);
    }

    static void button(GuiGraphics g, int x, int y, int w, int h, boolean primary, boolean hover) {
        int top = primary ? V4 : HI, body = primary ? (hover ? V4 : V3) : (hover ? HI : BODY), bot = primary ? V1 : LIP;
        fill(g, x, y, w, h, OUTL);
        fill(g, x + 1, y + 1, w - 2, h - 2, body);
        fill(g, x + 1, y + 1, w - 2, 1, top);
        fill(g, x + 1, y + 1, 1, h - 2, top);
        fill(g, x + 1, y + h - 2, w - 2, 1, bot);
        fill(g, x + w - 2, y + 1, 1, h - 2, bot);
    }

    static void disabledButton(GuiGraphics g, int x, int y, int w, int h) {
        fill(g, x, y, w, h, LIP);
        fill(g, x + 1, y + 1, w - 2, h - 2, INSET);
    }

    static void labelButton(GuiGraphics g, Font f, int x, int y, int w, int h, String s, boolean primary, boolean hover,
            boolean enabled) {
        if (enabled) {
            button(g, x, y, w, h, primary, hover);
        } else {
            disabledButton(g, x, y, w, h);
        }
        int c = !enabled ? MUTED : primary ? WHITE : TEXT;
        g.drawString(f, s, x + (w - f.width(s)) / 2, y + (h - 8) / 2 + 1, c, primary && enabled);
    }

    static String fit(Font f, String s, int maxW) {
        if (f.width(s) <= maxW) {
            return s;
        }
        return f.plainSubstrByWidth(s, maxW - f.width("…")).stripTrailing() + "…";
    }

    /** Pixel glyph from rows of characters; same-coloured runs become one fill. */
    static void glyph(GuiGraphics g, int x, int y, String[] rows, Map<Character, Integer> colors) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int i = 0;
            while (i < row.length()) {
                char ch = row.charAt(i);
                int j = i;
                while (j < row.length() && row.charAt(j) == ch) {
                    j++;
                }
                Integer c = colors.get(ch);
                if (c != null) {
                    fill(g, x + i, y + r, j - i, 1, c);
                }
                i = j;
            }
        }
    }

    // ---- glyphs ------------------------------------------------------------------------------

    static final Map<Character, Integer> BADGE_COL = Map.of('d', OUTL, 'l', V3, 'm', V4, 'w', V6);
    static final Map<String, String[]> BADGES = Map.of(
            "crafting", new String[] {"dddddddd", "dlldlldd", "dlldlldd", "dddddddd", "dlldlldd", "dlldlldd", "dddddddd"},
            "smelting", new String[] {"...l....", "...ll...", "..lmll..", "..lmml..", ".lmmmml.", ".lmwwml.", "ddddddd."},
            "inscriber", new String[] {"dddddddd", "dllllld.", "d.....d.", "d.mmm.d.", "d.....d.", "dllllld.", "ddddddd."},
            "charger", new String[] {"....ll..", "...ll...", "..ll....", ".lllll..", "...ll...", "..ll....", ".ll....."},
            "reaction", new String[] {".d...d..", ".dl.ld..", "..dld...", "..dmd...", ".dmmmd..", ".dmmmd..", "..ddd..."},
            "machine", new String[] {"..dddd..", ".dllllld", "dlmmmmld", "dlm..mld", "dlm..mld", "dlmmmmld", ".dllllld"});

    static final Map<Plan.Status, String[]> STATUS_ICON = Map.of(
            Plan.Status.EXISTING_PATTERN, new String[] {"....w", "...w.", "w.w..", ".w...", "....."},
            Plan.Status.FROM_STOCK, new String[] {"wwwww", "w...w", "wwwww", "w...w", "wwwww"},
            Plan.Status.STOPPED, new String[] {"wwwww", "wwwww", "wwwww", "wwwww", "wwwww"},
            Plan.Status.NO_RECIPE, new String[] {"..w..", "..w..", "..w..", ".....", "..w.."},
            Plan.Status.BASE, new String[] {".....", ".www.", ".www.", ".www.", "....."});

    static final String[] ARROW_L = {"..d", ".dd", "ddd", ".dd", "..d"};
    static final String[] ARROW_R = {"d..", "dd.", "ddd", "dd.", "d.."};
    static final String[] MINI_STOP = {".....", ".....", ".....", ".....", "....."};
    static final String[] MINI_VARIANT = {"....d..", "ddddddd", "....d..", ".......", "..d....", "ddddddd", "..d...."};
    static final String[] MINI_EXPAND = {"...d...", "...d...", "...d...", "ddddddd", ".ddddd.", "..ddd..", "...d..."};
    static final String[] WARN = {"...y...", "..yky..", "..yky..", ".yykyy.", ".yyyyy.", "yyykyyy", "yyyyyyy"};

    static final String[] TOOL_PATTERNS = {"................", "..dddddddddd....", "..dFFFFFFFFd....",
            "..dFlllllFFd....", "..dFlFFFlFFd....", "..dFlllllFFd....", "..dFFFFFFFFd....", "..dFlllllFFd.gg.",
            "..dFFFFFFFFd.gg.", "..dddddddddd....", "..........gg....", ".........gg.....", "...gg...gg......",
            "....gg.gg.......", ".....ggg........", "................"};
    static final String[] TOOL_STOCK = {"................", "................", "...dddddddddd...", "...dFFFFFFFFd...",
            "...dFFFFFFFFd...", "...dddddddddd...", "...dFFFFFFFFd...", "...dFFbbbFFFd...", "...dFFFFFFFFd...",
            "...dddddddddd...", "...dFFFFFFFFd...", "...dFFbbbFFFd...", "...dFFFFFFFFd...", "...dddddddddd...",
            "................", "................"};
    static final String[] TOOL_FIT = {"................", ".dddd......dddd.", ".d..........d...", ".d..........d...",
            ".d...vvvvvv.d...", ".....v....v.....", ".....v.vv.v.....", ".....v.vv.v.....", ".....v....v.....",
            ".....vvvvvv.....", "................", ".d..........d...", ".d..........d...", ".dddd......dddd.",
            "................", "................"};
    static final String[] TOOL_ZOOM = {"................", "....dddd........", "...d....d.......", "..d.vv...d......",
            "..d.v.v..d......", "..d..vv..d......", "..d......d......", "...d....d.......", "....ddddd.......",
            "........dd......", ".........dd.....", "..........dd....", "...........dd...", "................",
            "................", "................"};
    static final Map<Character, Integer> TOOL_COL = Map.of('d', OUTL, 'F', HI, 'l', V3, 'g', GREEN, 'b', BLUE, 'v', V3);

    static void chip(GuiGraphics g, int x, int y, Plan.Status s) {
        fill(g, x, y, 7, 7, status(s));
        frame(g, x, y, 7, 7, OUTL);
        glyph(g, x + 1, y + 1, STATUS_ICON.getOrDefault(s, new String[0]), Map.of('w', WHITE));
    }
}
