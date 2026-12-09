package com.ensar.aenpu.calc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Everything the player changed in the node graph. Copyable so the GUI can keep an undo history. */
public final class PlanChoices<K> {
    private final Map<K, String> recipeFor = new HashMap<>();
    private final Map<String, K> variantFor = new HashMap<>();
    private final Set<K> stopped = new HashSet<>();
    private final Set<K> forceExpand = new HashSet<>();

    public PlanChoices<K> copy() {
        PlanChoices<K> c = new PlanChoices<>();
        c.recipeFor.putAll(recipeFor);
        c.variantFor.putAll(variantFor);
        c.stopped.addAll(stopped);
        c.forceExpand.addAll(forceExpand);
        return c;
    }

    /** Use recipe {@code recipeId} to make {@code key}. */
    public PlanChoices<K> chooseRecipe(K key, String recipeId) {
        recipeFor.put(key, recipeId);
        return this;
    }

    /** For input slot {@code inputIndex} of {@code recipeId}, use {@code option}. */
    public PlanChoices<K> chooseVariant(String recipeId, int inputIndex, K option) {
        variantFor.put(slot(recipeId, inputIndex), option);
        return this;
    }

    /** Stop the tree at {@code key}: treat it as a raw material. */
    public PlanChoices<K> stopAt(K key, boolean stop) {
        if (stop) {
            stopped.add(key);
        } else {
            stopped.remove(key);
        }
        return this;
    }

    /** Plan {@code key} although it is a raw material or already has a pattern. */
    public PlanChoices<K> forceExpand(K key, boolean force) {
        if (force) {
            forceExpand.add(key);
        } else {
            forceExpand.remove(key);
        }
        return this;
    }

    public String recipeFor(K key) {
        return recipeFor.get(key);
    }

    public K variantFor(String recipeId, int inputIndex) {
        return variantFor.get(slot(recipeId, inputIndex));
    }

    public boolean isStopped(K key) {
        return stopped.contains(key);
    }

    public boolean isForced(K key) {
        return forceExpand.contains(key);
    }

    /** read-only views for saving the choices (Neural Pattern plan data) */
    public Map<K, String> recipes() {
        return java.util.Collections.unmodifiableMap(recipeFor);
    }

    /** keys are "recipeId#inputIndex" */
    public Map<String, K> variants() {
        return java.util.Collections.unmodifiableMap(variantFor);
    }

    public Set<K> stoppedKeys() {
        return java.util.Collections.unmodifiableSet(stopped);
    }

    public Set<K> forcedKeys() {
        return java.util.Collections.unmodifiableSet(forceExpand);
    }

    /** restore a variant saved with {@link #variants()} */
    public PlanChoices<K> putVariantSlot(String slot, K option) {
        variantFor.put(slot, option);
        return this;
    }

    private static String slot(String recipeId, int inputIndex) {
        return recipeId + '#' + inputIndex;
    }
}
