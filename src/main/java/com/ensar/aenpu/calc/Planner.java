package com.ensar.aenpu.calc;

import com.ensar.aenpu.calc.Plan.Status;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the recipe tree for a target. Pure Java (no Minecraft), so it is unit-tested directly.
 *
 * <p>Two phases:
 * <ol>
 * <li><b>Expansion</b> (DFS): pick one recipe per material. A recipe whose input is already on the
 * current path would close a cycle and is skipped. Because back edges are never taken, the chosen
 * graph is acyclic.</li>
 * <li><b>Demand</b>: walk the materials in topological order (reverse DFS post-order) and push the
 * needed amounts down: crafts = ⌈need / output per craft⌉.</li>
 * </ol>
 */
public final class Planner<K> {
    private final RecipeSource<K> source;
    private final PlanContext<K> ctx;

    public Planner(RecipeSource<K> source, PlanContext<K> ctx) {
        this.source = source;
        this.ctx = ctx;
    }

    public Plan<K> plan(K target, long amount, PlanChoices<K> choices) {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        return new Run(target, choices).run(amount);
    }

    private final class Run {
        final K target;
        final PlanChoices<K> choices;
        /** decided status + alternatives + chosen index, per key */
        final Map<K, Decision> decided = new HashMap<>();
        final List<K> postOrder = new ArrayList<>();
        final Map<K, List<CalcRecipe<K>>> recipeCache = new HashMap<>();
        final Set<Plan.Warning> warnings = new LinkedHashSet<>();

        Run(K target, PlanChoices<K> choices) {
            this.target = target;
            this.choices = choices;
        }

        Plan<K> run(long amount) {
            expand(target, new ArrayDeque<>());
            return demand(amount);
        }

        // ---- phase 1: expansion --------------------------------------------------------------

        void expand(K key, Deque<K> path) {
            if (decided.containsKey(key)) {
                return;
            }
            Decision d = decide(key, path);
            decided.put(key, d);
            if (d.status == Status.CRAFTED) {
                CalcRecipe<K> r = d.alternatives.get(d.chosen);
                path.push(key);
                for (int i = 0; i < r.inputs().size(); i++) {
                    expand(resolve(r, i), path);
                }
                path.pop();
            }
            postOrder.add(key);
        }

        Decision decide(K key, Deque<K> path) {
            boolean isTarget = key.equals(target);
            if (choices.isStopped(key) && !isTarget) {
                return new Decision(Status.STOPPED, List.of(), -1);
            }
            boolean forced = choices.isForced(key) || isTarget;
            if (!forced && ctx.hasPattern().test(key)) {
                return new Decision(Status.EXISTING_PATTERN, List.of(), -1);
            }
            if (!forced && ctx.isBase().test(key)) {
                return new Decision(Status.BASE, List.of(), -1);
            }
            List<CalcRecipe<K>> all = recipes(key);
            List<CalcRecipe<K>> usable = new ArrayList<>();
            for (CalcRecipe<K> r : all) {
                if (closesCycle(r, key, path)) {
                    warnings.add(new Plan.Warning(Plan.Warning.Kind.CYCLE_SKIPPED, r.id()));
                } else {
                    usable.add(r);
                }
            }
            if (usable.isEmpty()) {
                if (!all.isEmpty() || isTarget) {
                    warnings.add(new Plan.Warning(Plan.Warning.Kind.NO_RECIPE, String.valueOf(key)));
                }
                return new Decision(all.isEmpty() ? Status.BASE : Status.NO_RECIPE, List.of(), -1);
            }
            // Conversions (ingot ← block ← ingot, nugget ↔ ingot) are listed but never the default:
            // they only move the material around.
            List<CalcRecipe<K>> good = new ArrayList<>();
            List<CalcRecipe<K>> conversions = new ArrayList<>();
            for (CalcRecipe<K> r : usable) {
                (isConversion(r, key) ? conversions : good).add(r);
            }
            Comparator<CalcRecipe<K>> rank = Comparator.<CalcRecipe<K>>comparingInt(this::openInputs)
                    .thenComparing(r -> r.crafting() ? 0 : 1)
                    .thenComparingInt(usable::indexOf);
            good.sort(rank);
            conversions.sort(rank);
            List<CalcRecipe<K>> ranked = new ArrayList<>(good);
            ranked.addAll(conversions);

            int chosen = good.isEmpty() ? -1 : 0;
            String wanted = choices.recipeFor(key);
            if (wanted != null) {
                for (int i = 0; i < ranked.size(); i++) {
                    if (ranked.get(i).id().equals(wanted)) {
                        chosen = i;
                    }
                }
            }
            if (chosen < 0) {
                // only conversions: a raw material unless the player picks one (◀ ▶ still offers them)
                return new Decision(Status.BASE, List.copyOf(ranked), -1);
            }
            return new Decision(Status.CRAFTED, List.copyOf(ranked), chosen);
        }

        List<CalcRecipe<K>> recipes(K key) {
            return recipeCache.computeIfAbsent(key, k -> {
                List<CalcRecipe<K>> out = new ArrayList<>();
                for (CalcRecipe<K> r : source.recipesFor(k)) {
                    if (r.outputPerCraft(k) > 0) {
                        out.add(r);
                    }
                }
                return out;
            });
        }

        boolean closesCycle(CalcRecipe<K> r, K key, Deque<K> path) {
            for (int i = 0; i < r.inputs().size(); i++) {
                K in = resolve(r, i);
                if (in.equals(key) || path.contains(in)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * True if some input can only be made from {@code key} itself (and is not available otherwise),
         * e.g. diamond ← diamond block whose only recipe is 9 diamonds.
         */
        boolean isConversion(CalcRecipe<K> r, K key) {
            for (int i = 0; i < r.inputs().size(); i++) {
                K in = resolve(r, i);
                if (ctx.isBase().test(in) || ctx.hasPattern().test(in) || ctx.stock().applyAsLong(in) > 0) {
                    continue;
                }
                List<CalcRecipe<K>> ways = recipes(in);
                if (!ways.isEmpty() && ways.stream().allMatch(w -> usesKey(w, key))) {
                    return true;
                }
            }
            return false;
        }

        boolean usesKey(CalcRecipe<K> r, K key) {
            return r.inputs().stream().anyMatch(ing -> ing.options().contains(key));
        }

        /** Inputs that would need further steps: neither raw, nor patterned, nor in stock. Fewer is better. */
        int openInputs(CalcRecipe<K> r) {
            int open = 0;
            for (int i = 0; i < r.inputs().size(); i++) {
                K in = resolve(r, i);
                boolean settled = ctx.isBase().test(in) || ctx.hasPattern().test(in) || ctx.stock().applyAsLong(in) > 0
                        || recipes(in).isEmpty();
                if (!settled) {
                    open++;
                }
            }
            return open;
        }

        /** The concrete key for input {@code i}: player's choice, else first option in stock, else first. */
        K resolve(CalcRecipe<K> r, int i) {
            List<K> options = r.inputs().get(i).options();
            K chosen = choices.variantFor(r.id(), i);
            if (chosen != null && options.contains(chosen)) {
                return chosen;
            }
            for (K o : options) {
                if (ctx.stock().applyAsLong(o) > 0) {
                    return o;
                }
            }
            return options.get(0);
        }

        // ---- phase 2: demand -----------------------------------------------------------------

        Plan<K> demand(long amount) {
            List<K> topo = new ArrayList<>(postOrder);
            Collections.reverse(topo); // target first
            Map<K, Long> need = new HashMap<>();
            Map<K, Integer> depth = new HashMap<>();
            need.put(target, amount);
            depth.put(target, 0);

            Map<K, Plan.Node<K>> nodes = new LinkedHashMap<>();
            List<Plan.Edge<K>> edges = new ArrayList<>();
            List<Plan.Step<K>> steps = new ArrayList<>();
            Set<K> seen = new HashSet<>();

            for (K key : topo) {
                long n = need.getOrDefault(key, 0L);
                if (n <= 0 || !seen.add(key)) {
                    continue; // branch no longer used
                }
                Decision d = decided.get(key);
                Status status = d.status;
                int dep = depth.getOrDefault(key, 0);
                if (status == Status.CRAFTED && ctx.respectStock() && !key.equals(target)
                        && ctx.stock().applyAsLong(key) >= n) {
                    status = Status.FROM_STOCK;
                }
                nodes.put(key, new Plan.Node<>(key, n, status, d.alternatives, d.chosen, dep,
                        !recipes(key).isEmpty()));
                if (status != Status.CRAFTED) {
                    continue;
                }
                CalcRecipe<K> r = d.alternatives.get(d.chosen);
                long crafts = ceilDiv(n, r.outputPerCraft(key));
                List<CalcRecipe.Output<K>> resolved = new ArrayList<>();
                for (int i = 0; i < r.inputs().size(); i++) {
                    K in = resolve(r, i);
                    long per = r.inputs().get(i).amountFor(in);
                    resolved.add(new CalcRecipe.Output<>(in, per));
                    need.merge(in, per * crafts, Long::sum);
                    depth.merge(in, dep + 1, Math::max);
                    edges.add(new Plan.Edge<>(in, key, per * crafts));
                }
                steps.add(new Plan.Step<>(key, r, mergeSame(resolved), crafts));
            }
            Collections.reverse(steps); // leaves first
            // depths may have grown after a node was emitted: rebuild with final depth
            Map<K, Plan.Node<K>> finalNodes = new LinkedHashMap<>();
            nodes.forEach((k, v) -> finalNodes.put(k,
                    new Plan.Node<>(k, v.amount(), v.status(), v.alternatives(), v.chosen(), depth.getOrDefault(k, 0),
                            v.hasRecipes())));
            if (steps.size() > ctx.maxSteps()) {
                warnings.add(new Plan.Warning(Plan.Warning.Kind.TOO_MANY_STEPS, steps.size() + "/" + ctx.maxSteps()));
            }
            return new Plan<>(target, amount, Collections.unmodifiableMap(finalNodes), List.copyOf(mergeEdges(edges)),
                    List.copyOf(steps), List.copyOf(warnings));
        }

        List<CalcRecipe.Output<K>> mergeSame(List<CalcRecipe.Output<K>> in) {
            Map<K, Long> m = new LinkedHashMap<>();
            in.forEach(o -> m.merge(o.key(), o.amount(), Long::sum));
            List<CalcRecipe.Output<K>> out = new ArrayList<>();
            m.forEach((k, v) -> out.add(new CalcRecipe.Output<>(k, v)));
            return out;
        }

        List<Plan.Edge<K>> mergeEdges(List<Plan.Edge<K>> in) {
            Map<List<K>, Long> m = new LinkedHashMap<>();
            in.forEach(e -> m.merge(List.of(e.from(), e.to()), e.amount(), Long::sum));
            List<Plan.Edge<K>> out = new ArrayList<>();
            m.forEach((k, v) -> out.add(new Plan.Edge<>(k.get(0), k.get(1), v)));
            return out;
        }
    }

    private static long ceilDiv(long a, long b) {
        return (a + b - 1) / b;
    }

    private final class Decision {
        final Status status;
        final List<CalcRecipe<K>> alternatives;
        final int chosen;

        Decision(Status status, List<CalcRecipe<K>> alternatives, int chosen) {
            this.status = status;
            this.alternatives = alternatives;
            this.chosen = chosen;
        }
    }
}
