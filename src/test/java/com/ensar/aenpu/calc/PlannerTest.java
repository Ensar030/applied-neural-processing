package com.ensar.aenpu.calc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ensar.aenpu.calc.CalcRecipe.Ingredient;
import com.ensar.aenpu.calc.CalcRecipe.Output;
import com.ensar.aenpu.calc.Plan.Status;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Planner with plain string keys and hand-made recipe books. */
class PlannerTest {

    /** Small recipe book: recipes are registered per output key. */
    static final class Book implements RecipeSource<String> {
        final Map<String, List<CalcRecipe<String>>> byOutput = new HashMap<>();

        Book add(String id, String type, boolean crafting, List<Ingredient<String>> in, List<Output<String>> out) {
            CalcRecipe<String> r = new CalcRecipe<>(id, type, in, out, List.of(), crafting);
            for (Output<String> o : out) {
                byOutput.computeIfAbsent(o.key(), k -> new ArrayList<>()).add(r);
            }
            return this;
        }

        Book craft(String id, String out, long outN, Object... in) {
            return add(id, "minecraft:crafting", true, ingredients(in), List.of(new Output<>(out, outN)));
        }

        Book machine(String id, String type, String out, long outN, Object... in) {
            return add(id, type, false, ingredients(in), List.of(new Output<>(out, outN)));
        }

        @Override
        public List<CalcRecipe<String>> recipesFor(String output) {
            return byOutput.getOrDefault(output, List.of());
        }

        static List<Ingredient<String>> ingredients(Object... pairs) {
            List<Ingredient<String>> l = new ArrayList<>();
            for (int i = 0; i < pairs.length; i += 2) {
                Object k = pairs[i];
                long n = ((Number) pairs[i + 1]).longValue();
                l.add(k instanceof List<?> opts
                        ? new Ingredient<>(opts.stream().map(String.class::cast).toList(), n)
                        : Ingredient.of((String) k, n));
            }
            return l;
        }
    }

    static Planner<String> planner(Book book, PlanContext<String> ctx) {
        return new Planner<>(book, ctx);
    }

    static PlanContext<String> ctx(Set<String> base, Set<String> patterns, Map<String, Long> stock) {
        return new PlanContext<>(base::contains, patterns::contains, k -> stock.getOrDefault(k, 0L), false, 64);
    }

    static Plan.Step<String> step(Plan<String> p, String recipeId) {
        return p.steps().stream().filter(s -> s.recipe().id().equals(recipeId)).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------------------------------

    /** Mekanism infusing: 20 mB redstone chemical, or 2 redstone dust instead */
    @Test
    void variantWithOwnAmount() {
        Book b = new Book().add("circuit", "mekanism:metallurgic_infusing", false,
                List.of(Ingredient.of("osmium", 1),
                        new Ingredient<>(List.of("chem_redstone", "redstone"), 20, Map.of("redstone", 2L))),
                List.of(new Output<>("circuit", 1)));
        var ctx = ctx(Set.of("osmium", "chem_redstone", "redstone"), Set.of(), Map.of());
        Plan<String> p = planner(b, ctx).plan("circuit", 3, new PlanChoices<>());
        assertEquals(60, p.nodes().get("chem_redstone").amount());
        p = planner(b, ctx).plan("circuit", 3, new PlanChoices<String>().chooseVariant("circuit", 1, "redstone"));
        assertEquals(6, p.nodes().get("redstone").amount());
        assertEquals(null, p.nodes().get("chem_redstone"));
        assertEquals(2, step(p, "circuit").inputs().stream().filter(o -> o.key().equals("redstone")).findFirst()
                .orElseThrow().amount());
    }

    /** user report 2026-12-09: expanded "Has pattern" node, collapsed again, must not become "Stopped" */
    @Test
    void expandThenCollapseBackToPattern() {
        Book b = new Book()
                .craft("inscribe", "processor", 1, "printed", 1, "silicon", 1)
                .craft("press", "printed", 1, "gold", 1);
        var ctx = ctx(Set.of("gold", "silicon"), Set.of("printed"), Map.of());
        var c = new PlanChoices<String>();
        assertEquals(Status.EXISTING_PATTERN, planner(b, ctx).plan("processor", 1, c).nodes().get("printed").status());
        c.forceExpand("printed", true);
        assertEquals(Status.CRAFTED, planner(b, ctx).plan("processor", 1, c).nodes().get("printed").status());
        c.forceExpand("printed", false); // the screen's collapse button on a forced node
        Plan<String> p = planner(b, ctx).plan("processor", 1, c);
        assertEquals(Status.EXISTING_PATTERN, p.nodes().get("printed").status());
        assertEquals(null, p.nodes().get("gold"));
        // the expand arrow needs a recipe: printed has one, gold (raw, no recipe) not
        assertEquals(true, p.nodes().get("printed").hasRecipes());
        assertEquals(false, planner(b, ctx).plan("printed", 1, new PlanChoices<>()).nodes().get("gold").hasRecipes());
    }

    @Test
    void chainAmountsRoundUp() {
        Book b = new Book()
                .craft("planks", "planks", 4, "log", 1)
                .craft("stick", "stick", 4, "planks", 2);
        Plan<String> p = planner(b, PlanContext.empty()).plan("stick", 8, new PlanChoices<>());

        assertEquals(2, step(p, "stick").crafts());
        assertEquals(1, step(p, "planks").crafts()); // 4 planks needed, one craft gives 4
        assertEquals(4, p.nodes().get("planks").amount());
        assertEquals(Status.BASE, p.nodes().get("log").status());
        assertEquals(1, p.nodes().get("log").amount());
        // leaves first
        assertEquals("planks", p.steps().get(0).recipe().id());
        assertEquals("stick", p.steps().get(1).recipe().id());
        assertEquals(2, p.nodes().get("log").depth());
    }

    @Test
    void sharedIntermediateIsSummed() {
        Book b = new Book()
                .craft("a", "a", 1, "x", 2, "y", 1)
                .craft("y", "y", 1, "x", 3);
        Plan<String> p = planner(b, PlanContext.empty()).plan("a", 1, new PlanChoices<>());
        assertEquals(5, p.nodes().get("x").amount()); // 2 direct + 3 via y
        assertEquals(1, p.steps().stream().filter(s -> s.recipe().id().equals("y")).count());
    }

    @Test
    void prefersRecipeWithSettledInputs() {
        // ingot from ore (raw) vs from block (needs further steps)
        Book b = new Book()
                .machine("smelt", "minecraft:smelting", "ingot", 1, "ore", 1)
                .craft("from_block", "ingot", 9, "block", 1)
                .craft("block", "block", 1, "ingot", 9);
        Plan<String> p = planner(b, ctx(Set.of("ore"), Set.of(), Map.of())).plan("ingot", 9, new PlanChoices<>());
        assertEquals("smelt", p.nodes().get("ingot").recipe().id());
        assertEquals(2, p.nodes().get("ingot").alternatives().size());
        assertEquals(9, step(p, "smelt").crafts());
    }

    @Test
    void storageBlockLoopMakesRawMaterial() {
        // diamond's only recipe is "from block", the block's only recipe is 9 diamonds
        Book b = new Book()
                .craft("diamond_from_block", "diamond", 9, "diamond_block", 1)
                .craft("diamond_block", "diamond_block", 1, "diamond", 9)
                .craft("tool", "tool", 1, "diamond", 3, "stick", 2);
        Plan<String> p = planner(b, PlanContext.empty()).plan("tool", 1, new PlanChoices<>());
        Plan.Node<String> diamond = p.nodes().get("diamond");
        assertEquals(Status.BASE, diamond.status());
        assertEquals(1, diamond.alternatives().size()); // still offered in the GUI
        assertFalse(p.nodes().containsKey("diamond_block"));
        assertTrue(p.warnings().isEmpty());
    }

    @Test
    void conversionIsListedLastAndOnlyUsedWhenChosen() {
        Book b = new Book()
                .craft("ingot_from_nuggets", "ingot", 1, "nugget", 9)
                .craft("nuggets", "nugget", 9, "ingot", 1)
                .machine("smelt", "minecraft:smelting", "ingot", 1, "ore", 1);
        Plan<String> p = planner(b, ctx(Set.of("ore"), Set.of(), Map.of())).plan("ingot", 1, new PlanChoices<>());
        Plan.Node<String> ingot = p.nodes().get("ingot");
        assertEquals("smelt", ingot.recipe().id());
        assertEquals("ingot_from_nuggets", ingot.alternatives().get(1).id());
    }

    @Test
    void forcedChoiceIntoCycleIsCutAndWarned() {
        Book b = new Book()
                .machine("smelt", "minecraft:smelting", "ingot", 1, "ore", 1)
                .craft("from_block", "ingot", 9, "block", 1)
                .craft("block", "block", 1, "ingot", 9);
        PlanChoices<String> c = new PlanChoices<String>().chooseRecipe("ingot", "from_block");
        Plan<String> p = planner(b, ctx(Set.of("ore"), Set.of(), Map.of())).plan("ingot", 9, c);

        assertEquals("from_block", p.nodes().get("ingot").recipe().id());
        // block's only recipe needs ingot (on the path) → skipped, block becomes NO_RECIPE
        assertEquals(Status.NO_RECIPE, p.nodes().get("block").status());
        assertTrue(p.warnings().stream().anyMatch(w -> w.kind() == Plan.Warning.Kind.CYCLE_SKIPPED
                && w.detail().equals("block")));
        assertNull(step(p, "block"));
    }

    @Test
    void selfLoopRecipeIsNeverUsed() {
        Book b = new Book().machine("dupe", "x:dupe", "seed", 2, "seed", 1);
        Plan<String> p = planner(b, PlanContext.empty()).plan("seed", 4, new PlanChoices<>());
        assertEquals(Status.NO_RECIPE, p.nodes().get("seed").status());
        assertTrue(p.steps().isEmpty());
    }

    @Test
    void variantsDefaultToStockAndFollowChoice() {
        Book b = new Book().craft("planks", "planks", 4, List.of("oak_log", "birch_log"), 1);
        PlanContext<String> withBirch = ctx(Set.of(), Set.of(), Map.of("birch_log", 10L));

        Plan<String> p = planner(b, withBirch).plan("planks", 4, new PlanChoices<>());
        assertTrue(p.nodes().containsKey("birch_log"));
        assertFalse(p.nodes().containsKey("oak_log"));

        PlanChoices<String> c = new PlanChoices<String>().chooseVariant("planks", 0, "oak_log");
        Plan<String> p2 = planner(b, withBirch).plan("planks", 4, c);
        assertTrue(p2.nodes().containsKey("oak_log"));
        assertEquals("oak_log", step(p2, "planks").inputs().get(0).key());
    }

    @Test
    void existingPatternStopsTreeUnlessForced() {
        Book b = new Book()
                .craft("planks", "planks", 4, "log", 1)
                .craft("stick", "stick", 4, "planks", 2);
        PlanContext<String> c = ctx(Set.of(), Set.of("planks"), Map.of());

        Plan<String> p = planner(b, c).plan("stick", 4, new PlanChoices<>());
        assertEquals(Status.EXISTING_PATTERN, p.nodes().get("planks").status());
        assertNull(step(p, "planks"));
        assertFalse(p.nodes().containsKey("log"));

        Plan<String> forced = planner(b, c).plan("stick", 4, new PlanChoices<String>().forceExpand("planks", true));
        assertEquals(Status.CRAFTED, forced.nodes().get("planks").status());
    }

    @Test
    void stopAtTurnsNodeIntoRawMaterial() {
        Book b = new Book()
                .craft("planks", "planks", 4, "log", 1)
                .craft("stick", "stick", 4, "planks", 2);
        Plan<String> p = planner(b, PlanContext.empty()).plan("stick", 4, new PlanChoices<String>().stopAt("planks", true));
        assertEquals(Status.STOPPED, p.nodes().get("planks").status());
        assertEquals(1, p.steps().size());
    }

    @Test
    void switchingRecipeDropsOldBranch() {
        Book b = new Book()
                .machine("smelt", "minecraft:smelting", "glass", 1, "sand", 1)
                .machine("melt", "x:melter", "glass", 1, "shard", 4)
                .craft("shard", "shard", 4, "pebble", 1);
        Planner<String> pl = planner(b, PlanContext.empty());
        Plan<String> p = pl.plan("glass", 2, new PlanChoices<>());
        assertEquals("smelt", p.nodes().get("glass").recipe().id());

        Plan<String> p2 = pl.plan("glass", 2, new PlanChoices<String>().chooseRecipe("glass", "melt"));
        assertFalse(p2.nodes().containsKey("sand"));
        assertEquals(8, p2.nodes().get("shard").amount());
        assertEquals(2, step(p2, "shard").crafts());
    }

    @Test
    void byproductsDoNotChangeCraftCount() {
        Book b = new Book().add("sep", "x:separator", false, Book.ingredients("ore", 1),
                List.of(new Output<>("dust", 2), new Output<>("slag", 1)));
        Plan<String> p = planner(b, PlanContext.empty()).plan("dust", 3, new PlanChoices<>());
        assertEquals(2, step(p, "sep").crafts());
    }

    @Test
    void respectStockTakesCoveredIntermediateFromStorage() {
        Book b = new Book()
                .craft("planks", "planks", 4, "log", 1)
                .craft("stick", "stick", 4, "planks", 2);
        PlanContext<String> c = new PlanContext<>(k -> false, k -> false, k -> k.equals("planks") ? 64 : 0, true, 64);
        Plan<String> p = planner(b, c).plan("stick", 4, new PlanChoices<>());
        assertEquals(Status.FROM_STOCK, p.nodes().get("planks").status());
        assertEquals(1, p.steps().size());
    }

    @Test
    void tooManyStepsWarns() {
        Book b = new Book();
        for (int i = 0; i < 5; i++) {
            b.craft("r" + i, "m" + i, 1, "m" + (i + 1), 1);
        }
        PlanContext<String> c = new PlanContext<>(k -> false, k -> false, k -> 0, false, 3);
        Plan<String> p = planner(b, c).plan("m0", 1, new PlanChoices<>());
        assertEquals(5, p.steps().size());
        assertTrue(p.warnings().stream().anyMatch(w -> w.kind() == Plan.Warning.Kind.TOO_MANY_STEPS));
    }

    @Test
    void diamondShapedGraphGetsLongestDepth() {
        // a ← b ← c and a ← c directly: c must sit in column 2, not 1
        Book b = new Book()
                .craft("a", "a", 1, "b", 1, "c", 1)
                .craft("b", "b", 1, "c", 1);
        Plan<String> p = planner(b, PlanContext.empty()).plan("a", 1, new PlanChoices<>());
        assertEquals(2, p.nodes().get("c").depth());
        assertEquals(2, p.nodes().get("c").amount());
    }
}
