package com.ensar.aenpu.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ensar.aenpu.calc.PlanTree.TNode;
import com.ensar.aenpu.calc.PlannerTest.Book;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlanTreeTest {

    static PlanTree<String> tree(Book b, String target, long n) {
        Plan<String> p = new Planner<>(b, PlanContext.empty()).plan(target, n, new PlanChoices<>());
        PlanTree<String> t = PlanTree.build(p);
        t.applyCollapse(Map.of(), PlanTree.SOFT_CAP);
        t.layout(PlanTree.CARDS);
        return t;
    }

    /** processor-like book: two intermediates both use the same raw materials */
    static Book shared() {
        return new Book()
                .craft("cpu", "cpu", 1, "board", 2, "chip", 1, "silicon", 3)
                .craft("board", "board", 1, "silicon", 2, "copper", 1)
                .craft("chip", "chip", 2, "silicon", 1, "gold", 1);
    }

    static List<TNode<String>> withKey(PlanTree<String> t, String key) {
        return t.visible().stream().filter(n -> n.key.equals(key)).toList();
    }

    @Test
    void sharedMaterialsAreDuplicatedWithBranchAmounts() {
        PlanTree<String> t = tree(shared(), "cpu", 1);
        List<TNode<String>> si = withKey(t, "silicon");
        assertEquals(3, si.size());
        Map<String, Long> byParent = new HashMap<>();
        si.forEach(n -> byParent.put(n.parent.key, n.amount));
        assertEquals(3, byParent.get("cpu"));
        assertEquals(4, byParent.get("board")); // 2 boards × 2
        assertEquals(1, byParent.get("chip")); // 1 craft gives 2 chips
        assertEquals(8, t.visible().size());
    }

    @Test
    void parentsAreCentredAndRowsDoNotOverlap() {
        PlanTree<String> t = tree(shared(), "cpu", 4);
        for (TNode<String> n : t.visible()) {
            List<TNode<String>> cs = n.visibleChildren();
            if (!cs.isEmpty()) {
                int mid = (cs.get(0).cx() + cs.get(cs.size() - 1).cx()) / 2;
                assertTrue(Math.abs(n.cx() - mid) <= 1, "parent centred: " + n.key);
                for (TNode<String> c : cs) {
                    assertTrue(c.y >= n.y + n.h, "child below parent");
                }
            }
        }
        Map<Integer, List<TNode<String>>> rows = new HashMap<>();
        t.visible().forEach(n -> rows.computeIfAbsent(n.y, k -> new ArrayList<>()).add(n));
        for (List<TNode<String>> row : rows.values()) {
            row.sort((a, b) -> Integer.compare(a.x, b.x));
            for (int i = 1; i < row.size(); i++) {
                assertTrue(row.get(i).x >= row.get(i - 1).x + row.get(i - 1).w, "no overlap in a row");
            }
        }
    }

    @Test
    void subtreeBandsAreDisjointSoConnectorsCannotCross() {
        PlanTree<String> t = tree(shared(), "cpu", 1);
        for (TNode<String> n : t.visible()) {
            List<TNode<String>> cs = n.visibleChildren();
            for (int i = 1; i < cs.size(); i++) {
                assertTrue(maxX(cs.get(i - 1)) < minX(cs.get(i)), "sibling subtrees ordered left to right");
            }
        }
        assertEquals(0, t.visible().stream().mapToInt(n -> n.x).min().orElseThrow());
    }

    @Test
    void largeTreesCollapseRepeatsAndPlayerTogglesWin() {
        // binary tree of depth 10 where every level reuses the same intermediate: 2^11 - 1 nodes
        Book b = new Book();
        for (int i = 0; i < 10; i++) {
            b.craft("l" + i, "l" + i, 1, "l" + (i + 1), 1, "m" + i, 1)
                    .craft("m" + i, "m" + i, 1, "l" + (i + 1), 1, "raw", 1);
        }
        Plan<String> p = new Planner<>(b, PlanContext.empty()).plan("l0", 1, new PlanChoices<>());
        PlanTree<String> t = PlanTree.build(p);
        assertTrue(t.builtCount() > PlanTree.SOFT_CAP);
        t.applyCollapse(Map.of(), PlanTree.SOFT_CAP);
        t.layout(PlanTree.OVERVIEW);
        assertTrue(t.autoCollapsed());
        assertTrue(t.visible().size() <= PlanTree.SOFT_CAP, "visible " + t.visible().size());
        // first copy of a repeated key stays open
        TNode<String> firstL1 = t.root().children.get(0);
        assertEquals("l1", firstL1.key);
        assertFalse(firstL1.collapsed);

        // the player can still open a collapsed copy
        TNode<String> closed = t.visible().stream().filter(n -> n.collapsed).findFirst().orElseThrow();
        t.applyCollapse(Map.of(closed.path, false), PlanTree.SOFT_CAP);
        t.layout(PlanTree.OVERVIEW);
        assertFalse(t.findPath(closed.path).collapsed);
        // and close anything, including the root
        t.applyCollapse(Map.of("0", true), PlanTree.SOFT_CAP);
        t.layout(PlanTree.OVERVIEW);
        assertEquals(1, t.visible().size());
    }

    @Test
    void hardCapTruncatesInsteadOfExploding() {
        Book b = new Book();
        for (int i = 0; i < 20; i++) {
            b.craft("l" + i, "l" + i, 1, "l" + (i + 1), 1, "m" + i, 1)
                    .craft("m" + i, "m" + i, 1, "l" + (i + 1), 1);
        }
        Plan<String> p = new Planner<>(b, PlanContext.empty()).plan("l0", 1, new PlanChoices<>());
        PlanTree<String> t = PlanTree.build(p, 5000);
        assertTrue(t.builtCount() <= 5000);
        t.applyCollapse(Map.of(), PlanTree.SOFT_CAP);
        t.layout(PlanTree.CARDS);
        assertTrue(t.visible().size() <= PlanTree.SOFT_CAP);
    }

    private static int minX(TNode<String> n) {
        int m = n.x;
        for (TNode<String> c : n.visibleChildren()) {
            m = Math.min(m, minX(c));
        }
        return m;
    }

    private static int maxX(TNode<String> n) {
        int m = n.x + n.w;
        for (TNode<String> c : n.visibleChildren()) {
            m = Math.max(m, maxX(c));
        }
        return m;
    }
}
