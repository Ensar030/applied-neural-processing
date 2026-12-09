package com.ensar.aenpu.terminal;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.ensar.aenpu.calc.Plan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One planned recipe sent from the terminal to the server for encoding.
 *
 * @param recipeId recipe id (crafting and stonecutting are rebuilt from it on the server)
 * @param type     recipe type / JEI category id
 * @param crafting true for crafting-table recipes
 * @param inputs   resolved inputs for one craft (chosen variants), catalysts excluded
 * @param output   primary output of one craft
 */
public record EncodeStep(String recipeId, String type, boolean crafting, List<GenericStack> inputs, GenericStack output) {
    public static final StreamCodec<RegistryFriendlyByteBuf, EncodeStep> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, EncodeStep::recipeId,
            ByteBufCodecs.STRING_UTF8, EncodeStep::type,
            ByteBufCodecs.BOOL, EncodeStep::crafting,
            GenericStack.STREAM_CODEC.apply(ByteBufCodecs.list(PatternEncoder.MAX_INPUTS)), EncodeStep::inputs,
            GenericStack.STREAM_CODEC, EncodeStep::output,
            EncodeStep::new);

    /** The encodable steps of a plan (one per recipe). */
    public static List<EncodeStep> of(Plan<AEKey> plan) {
        List<EncodeStep> out = new ArrayList<>();
        for (Plan.Step<AEKey> s : plan.steps()) {
            List<GenericStack> ins = new ArrayList<>();
            s.inputs().forEach(i -> ins.add(new GenericStack(i.key(), i.amount())));
            long per = s.recipe().outputPerCraft(s.output());
            out.add(new EncodeStep(s.recipe().id(), s.recipe().type(), s.recipe().crafting(), ins,
                    new GenericStack(s.output(), per)));
        }
        return out;
    }
}
