package com.ensar.aenpu.pattern;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.calc.PlanChoices;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The plan behind a Neural Pattern: target, amount and every choice the player made in the graph. Stored in the
 * pattern so the Neural Encoding Terminal can load it again, change it and encode it anew.
 */
public record PlanSpec(AEKey target, long amount, List<RecipeChoice> recipes, List<VariantChoice> variants,
        List<AEKey> stopped, List<AEKey> forced, boolean respectPatterns, boolean respectStock) {

    public static final int MAX_LIST = 1024;

    /** make {@code key} with recipe {@code recipe} */
    public record RecipeChoice(AEKey key, String recipe) {
        static final Codec<RecipeChoice> CODEC = RecordCodecBuilder.create(i -> i.group(
                AEKey.CODEC.fieldOf("key").forGetter(RecipeChoice::key),
                Codec.STRING.fieldOf("recipe").forGetter(RecipeChoice::recipe)).apply(i, RecipeChoice::new));
        static final StreamCodec<RegistryFriendlyByteBuf, RecipeChoice> STREAM_CODEC = StreamCodec.composite(
                AEKey.STREAM_CODEC, RecipeChoice::key, ByteBufCodecs.STRING_UTF8, RecipeChoice::recipe,
                RecipeChoice::new);
    }

    /** input slot {@code slot} ("recipeId#index") uses {@code option} */
    public record VariantChoice(String slot, AEKey option) {
        static final Codec<VariantChoice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("slot").forGetter(VariantChoice::slot),
                AEKey.CODEC.fieldOf("option").forGetter(VariantChoice::option)).apply(i, VariantChoice::new));
        static final StreamCodec<RegistryFriendlyByteBuf, VariantChoice> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, VariantChoice::slot, AEKey.STREAM_CODEC, VariantChoice::option,
                VariantChoice::new);
    }

    public static final Codec<PlanSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            AEKey.CODEC.fieldOf("target").forGetter(PlanSpec::target),
            Codec.LONG.fieldOf("amount").forGetter(PlanSpec::amount),
            RecipeChoice.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(PlanSpec::recipes),
            VariantChoice.CODEC.listOf().optionalFieldOf("variants", List.of()).forGetter(PlanSpec::variants),
            AEKey.CODEC.listOf().optionalFieldOf("stopped", List.of()).forGetter(PlanSpec::stopped),
            AEKey.CODEC.listOf().optionalFieldOf("forced", List.of()).forGetter(PlanSpec::forced),
            Codec.BOOL.optionalFieldOf("respect_patterns", true).forGetter(PlanSpec::respectPatterns),
            Codec.BOOL.optionalFieldOf("respect_stock", false).forGetter(PlanSpec::respectStock))
            .apply(i, PlanSpec::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlanSpec> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                AEKey.STREAM_CODEC.encode(buf, s.target);
                buf.writeVarLong(s.amount);
                RecipeChoice.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).encode(buf, s.recipes);
                VariantChoice.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).encode(buf, s.variants);
                AEKey.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).encode(buf, s.stopped);
                AEKey.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).encode(buf, s.forced);
                buf.writeBoolean(s.respectPatterns);
                buf.writeBoolean(s.respectStock);
            },
            buf -> new PlanSpec(AEKey.STREAM_CODEC.decode(buf), buf.readVarLong(),
                    RecipeChoice.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).decode(buf),
                    VariantChoice.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).decode(buf),
                    AEKey.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).decode(buf),
                    AEKey.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LIST)).decode(buf),
                    buf.readBoolean(), buf.readBoolean()));

    public PlanSpec {
        recipes = List.copyOf(recipes);
        variants = List.copyOf(variants);
        stopped = List.copyOf(stopped);
        forced = List.copyOf(forced);
    }

    public static PlanSpec of(AEKey target, long amount, PlanChoices<AEKey> c, boolean respectPatterns,
            boolean respectStock) {
        List<RecipeChoice> r = new ArrayList<>();
        c.recipes().forEach((k, v) -> r.add(new RecipeChoice(k, v)));
        List<VariantChoice> v = new ArrayList<>();
        c.variants().forEach((slot, opt) -> v.add(new VariantChoice(slot, opt)));
        return new PlanSpec(target, amount, cap(r), cap(v), cap(new ArrayList<>(c.stoppedKeys())),
                cap(new ArrayList<>(c.forcedKeys())), respectPatterns, respectStock);
    }

    private static <T> List<T> cap(List<T> l) {
        return l.size() > MAX_LIST ? l.subList(0, MAX_LIST) : l;
    }

    /** the player's choices, ready for the planner (recipes that no longer exist simply fall back to the default) */
    public PlanChoices<AEKey> choices() {
        PlanChoices<AEKey> c = new PlanChoices<>();
        recipes.forEach(r -> c.chooseRecipe(r.key(), r.recipe()));
        variants.forEach(v -> c.putVariantSlot(v.slot(), v.option()));
        stopped.forEach(k -> c.stopAt(k, true));
        forced.forEach(k -> c.forceExpand(k, true));
        return c;
    }
}
