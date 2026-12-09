package com.ensar.aenpu.pattern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Content of a Neural Pattern: a list of ordinary encoded AE2 patterns, each tagged with the
 * recipe type it belongs to (JEI category uid such as {@code minecraft:smelting}). Synapse Buses
 * filter by that recipe type. {@code plan} lets the Neural Encoding Terminal load the graph again.
 */
public record NeuralPatternContents(List<Entry> entries, Optional<PlanSpec> plan) {
    public static final NeuralPatternContents EMPTY = new NeuralPatternContents(List.of());

    private static final Codec<NeuralPatternContents> FULL_CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("entries").forGetter(NeuralPatternContents::entries),
            PlanSpec.CODEC.optionalFieldOf("plan").forGetter(NeuralPatternContents::plan))
            .apply(i, NeuralPatternContents::new));
    /** early saves were a bare list of entries */
    public static final Codec<NeuralPatternContents> CODEC = Codec.withAlternative(FULL_CODEC,
            Entry.CODEC.listOf().xmap(NeuralPatternContents::new, NeuralPatternContents::entries));
    public static final StreamCodec<RegistryFriendlyByteBuf, NeuralPatternContents> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), NeuralPatternContents::entries,
            ByteBufCodecs.optional(PlanSpec.STREAM_CODEC), NeuralPatternContents::plan,
            NeuralPatternContents::new);

    public NeuralPatternContents {
        entries = List.copyOf(entries);
    }

    /** contents without plan data (dev commands, tests) */
    public NeuralPatternContents(List<Entry> entries) {
        this(entries, Optional.empty());
    }

    /** One sub-pattern. {@code pattern} is a normal encoded AE2 pattern item stack. */
    public record Entry(ItemStack pattern, String recipeType) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("pattern").forGetter(Entry::pattern),
                Codec.STRING.fieldOf("recipe_type").forGetter(Entry::recipeType)).apply(i, Entry::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Entry::pattern,
                ByteBufCodecs.STRING_UTF8, Entry::recipeType,
                Entry::new);

        public Entry {
            pattern = pattern.copy();
        }

        // ItemStack has identity equality; data components need value equality.
        @Override
        public boolean equals(Object o) {
            return o instanceof Entry e && recipeType.equals(e.recipeType) && ItemStack.matches(pattern, e.pattern);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ItemStack.hashItemAndComponents(pattern), pattern.getCount(), recipeType);
        }
    }
}
