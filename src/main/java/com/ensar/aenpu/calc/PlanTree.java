package com.ensar.aenpu.calc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The plan drawn as a pure tree (PLAN.md §5): everything used in several places is shown once per use, each
 * copy with the amount its branch needs, so connectors never cross. Patterns are still encoded once per step
 * from {@link Plan#steps()}; only the picture repeats.
 * <p>
 * Layout is a tidy tree, top-down: every subtree gets its own horizontal band, a parent sits centred over its
 * children. Coordinates are in canvas units relative to the tree's top-left corner.
 */
public final class PlanTree<K> {
    /** Built nodes at most; deeper copies stay unexpanded ({@link TNode#truncated}). */
    public static final int HARD_CAP = 20_000;
    /** Visible nodes before repeats are collapsed automatically. */
    public static final int SOFT_CAP = 400;

    /** Node geometry of one zoom level. */
    public record Geom(int w, int hCrafted, int hFlat, int hgap, int vgap) {
        public int rowHeight() {
            return hCrafted + vgap;
        }
    }

    public static final Geom CARDS = new Geom(96, 32, 22, 14, 40);
    public static final Geom OVERVIEW = new Geom(18, 18, 18, 8, 26);

    public static final class TNode<K> {
        public final K key;
        /** amount this branch needs */
        public final long amount;
        public final Plan.Node<K> info;
        public final TNode<K> parent;
        public final int depth;
        /** stable id across rebuilds of the same plan: child indices from the root, e.g. "0.2.1" */
        public final String path;
        public final List<TNode<K>> children = new ArrayList<>();
        /** children were not built (hard cap or cycle guard) */
        public boolean truncated;
        /** children hidden in the current view */
        public boolean collapsed;
        public int x, y, w, h;

        TNode(K key, long amount, Plan.Node<K> info, TNode<K> parent, String path) {
            this.key = key;
            this.amount = amount;
            this.info = info;
            this.parent = parent;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.path = path;
        }

        public Plan.Status status() {
            return info == null ? Plan.Status.NO_RECIPE : info.status();
        }

        public boolean hasChildren() {
            return !children.isEmpty();
        }

        /** children drawn in the current view */
        public List<TNode<K>> visibleChildren() {
            return collapsed ? List.of() : children;
        }

        public int cx() {
            return x + w / 2;
        }

        /** nodes below this one, all levels (shown as "+n" on a collapsed node) */
        public int subtreeSize() {
            int n = 0;
            for (TNode<K> c : children) {
                n += 1 + c.subtreeSize();
            }
            return n;
        }
    }

    private final TNode<K> root;
    private final int builtCount;
    private List<TNode<K>> visible = List.of();
    private int width, height;
    private boolean autoCollapsed;

    private PlanTree(TNode<K> root, int builtCount) {
        this.root = root;
        this.builtCount = builtCount;
    }

    public TNode<K> root() {
        return root;
    }

    public int builtCount() {
        return builtCount;
    }

    /** nodes of the current view, pre-order (parents before children) */
    public List<TNode<K>> visible() {
        return visible;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** true if the last {@link #applyCollapse} hid repeats on its own */
    public boolean autoCollapsed() {
        return autoCollapsed;
    }

    // ---- build -------------------------------------------------------------------------------

    public static <K> PlanTree<K> build(Plan<K> plan) {
        return build(plan, HARD_CAP);
    }

    public static <K> PlanTree<K> build(Plan<K> plan, int hardCap) {
        Map<K, Plan.Step<K>> stepFor = new HashMap<>();
        for (Plan.Step<K> s : plan.steps()) {
            stepFor.putIfAbsent(s.output(), s);
        }
        TNode<K> root = new TNode<>(plan.target(), plan.amount(), plan.nodes().get(plan.target()), null, "0");
        int count = 1;
        // breadth-first so the cap cuts deep repeats, not whole top-level branches
        ArrayDeque<TNode<K>> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            TNode<K> t = queue.poll();
            Plan.Step<K> step = t.status() == Plan.Status.CRAFTED ? stepFor.get(t.key) : null;
            if (step == null) {
                continue;
            }
            if (onPath(t.parent, t.key) || count + step.inputs().size() > hardCap) {
                t.truncated = true;
                continue;
            }
            long perCraft = Math.max(1, step.recipe().outputPerCraft(t.key));
            long crafts = Math.max(1, ceilDiv(t.amount, perCraft));
            int i = 0;
            for (CalcRecipe.Output<K> in : step.inputs()) {
                TNode<K> c = new TNode<>(in.key(), in.amount() * crafts, plan.nodes().get(in.key()), t, t.path + "." + i++);
                t.children.add(c);
                queue.add(c);
                count++;
            }
        }
        return new PlanTree<>(root, count);
    }

    private static <K> boolean onPath(TNode<K> from, K key) {
        for (TNode<K> p = from; p != null; p = p.parent) {
            if (p.key.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static long ceilDiv(long a, long b) {
        return -Math.floorDiv(-a, b);
    }

    // ---- collapse ----------------------------------------------------------------------------

    /**
     * Decide which nodes show their children. {@code overrides} holds the player's own toggles (path → collapsed)
     * and always wins. Without overrides everything is expanded; if that exceeds {@code softCap} visible nodes,
     * repeated crafted subtrees are collapsed (the shallowest copy stays open), then whole rows from the bottom.
     */
    public void applyCollapse(Map<String, Boolean> overrides, int softCap) {
        List<TNode<K>> all = allBreadthFirst();
        for (TNode<K> t : all) {
            t.collapsed = false;
        }
        autoCollapsed = false;
        if (countVisible() > softCap) {
            autoCollapsed = true;
            Set<K> seen = new HashSet<>();
            for (TNode<K> t : all) {
                if (t.hasChildren() && !seen.add(t.key) && !isHidden(t)) {
                    t.collapsed = true;
                }
            }
            int maxDepth = all.isEmpty() ? 0 : all.get(all.size() - 1).depth;
            for (int d = maxDepth - 1; d >= 1 && countVisible() > softCap; d--) {
                for (TNode<K> t : all) {
                    if (t.depth == d && t.hasChildren()) {
                        t.collapsed = true;
                    }
                }
            }
        }
        for (TNode<K> t : all) {
            Boolean o = overrides.get(t.path);
            if (o != null && t.hasChildren()) {
                t.collapsed = o;
            }
        }
    }

    private boolean isHidden(TNode<K> t) {
        for (TNode<K> p = t.parent; p != null; p = p.parent) {
            if (p.collapsed) {
                return true;
            }
        }
        return false;
    }

    private int countVisible() {
        int n = 0;
        ArrayDeque<TNode<K>> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            TNode<K> t = stack.pop();
            n++;
            for (TNode<K> c : t.visibleChildren()) {
                stack.push(c);
            }
        }
        return n;
    }

    private List<TNode<K>> allBreadthFirst() {
        List<TNode<K>> out = new ArrayList<>(builtCount);
        ArrayDeque<TNode<K>> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            TNode<K> t = q.poll();
            out.add(t);
            q.addAll(t.children);
        }
        return out;
    }

    // ---- layout ------------------------------------------------------------------------------

    /** Tidy-tree layout of the current view. */
    public void layout(Geom g) {
        Map<TNode<K>, Integer> band = new HashMap<>();
        measure(root, g, band);
        List<TNode<K>> out = new ArrayList<>();
        place(root, 0, g, band, out);
        visible = Collections.unmodifiableList(out);
        int maxX = 0, maxY = 0, minX = Integer.MAX_VALUE;
        for (TNode<K> t : out) {
            minX = Math.min(minX, t.x);
            maxX = Math.max(maxX, t.x + t.w);
            maxY = Math.max(maxY, t.y + t.h);
        }
        if (minX != 0) {
            for (TNode<K> t : out) {
                t.x -= minX;
            }
            maxX -= minX;
        }
        width = maxX;
        height = maxY;
    }

    private int measure(TNode<K> t, Geom g, Map<TNode<K>, Integer> band) {
        t.w = g.w();
        t.h = t.hasChildren() || t.status() == Plan.Status.CRAFTED ? g.hCrafted() : g.hFlat();
        int cw = 0;
        List<TNode<K>> cs = t.visibleChildren();
        for (int i = 0; i < cs.size(); i++) {
            cw += measure(cs.get(i), g, band) + (i > 0 ? g.hgap() : 0);
        }
        int w = Math.max(t.w, cw);
        band.put(t, w);
        return w;
    }

    private void place(TNode<K> t, int left, Geom g, Map<TNode<K>, Integer> band, List<TNode<K>> out) {
        out.add(t);
        t.y = t.depth * g.rowHeight();
        List<TNode<K>> cs = t.visibleChildren();
        if (cs.isEmpty()) {
            t.x = left + (band.get(t) - t.w) / 2;
            return;
        }
        int cw = -g.hgap();
        for (TNode<K> c : cs) {
            cw += band.get(c) + g.hgap();
        }
        int x = left + (band.get(t) - cw) / 2;
        for (TNode<K> c : cs) {
            place(c, x, g, band, out);
            x += band.get(c) + g.hgap();
        }
        t.x = (cs.get(0).cx() + cs.get(cs.size() - 1).cx()) / 2 - t.w / 2;
    }

    /** topmost visible node under a canvas point, or null */
    public TNode<K> nodeAt(int x, int y) {
        for (int i = visible.size() - 1; i >= 0; i--) {
            TNode<K> t = visible.get(i);
            if (x >= t.x && x < t.x + t.w && y >= t.y && y < t.y + t.h) {
                return t;
            }
        }
        return null;
    }

    public TNode<K> findPath(String path) {
        for (TNode<K> t : allBreadthFirst()) {
            if (t.path.equals(path)) {
                return t;
            }
        }
        return null;
    }
}
