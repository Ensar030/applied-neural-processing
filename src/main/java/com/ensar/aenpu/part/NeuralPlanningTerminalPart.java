package com.ensar.aenpu.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.api.parts.PartModels;
import appeng.parts.PartModel;
import appeng.parts.reporting.AbstractDisplayPart;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Neural Planning Terminal: picks a target, shows the recipe tree, encodes many standard AE2 patterns.
 * The plan itself lives in the screen (client). Encoded patterns wait in the terminal's output stack until the
 * player takes them out one by one; the stack is saved with the part and dropped when it is broken.
 */
public class NeuralPlanningTerminalPart extends AbstractDisplayPart {
    public static final ResourceLocation MODEL_OFF = AeNpu.id("part/neural_planning_terminal_off");
    public static final ResourceLocation MODEL_ON = AeNpu.id("part/neural_planning_terminal_on");
    public static final IPartModel MODELS_OFF = new PartModel(MODEL_BASE, MODEL_OFF, MODEL_STATUS_OFF);
    public static final IPartModel MODELS_ON = new PartModel(MODEL_BASE, MODEL_ON, MODEL_STATUS_ON);
    public static final IPartModel MODELS_HAS_CHANNEL = new PartModel(MODEL_BASE, MODEL_ON, MODEL_STATUS_HAS_CHANNEL);

    /** AE2 bakes only part models it was told about; call during mod construction */
    public static void registerModels() {
        PartModels.registerModels(MODEL_OFF, MODEL_ON);
    }

    /** most patterns the output stack holds */
    public static final int OUTPUT_MAX = 1024;

    private final List<ItemStack> output = new ArrayList<>();

    public NeuralPlanningTerminalPart(IPartItem<?> partItem) {
        super(partItem, true);
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!super.onUseWithoutItem(player, pos) && !isClientSide()) {
            openMenu(player);
        }
        return true;
    }

    protected void openMenu(Player player) {
        MenuOpener.open(NpuRegistries.PLANNING_MENU.get(), player, MenuLocators.forPart(this));
    }

    /** true for the Neural Encoding Terminal: encodes one Neural Pattern instead of many AE2 patterns */
    public boolean isNeural() {
        return false;
    }

    @Override
    public IPartModel getStaticModels() {
        return selectModel(MODELS_OFF, MODELS_ON, MODELS_HAS_CHANNEL);
    }

    // ---- output stack (first encoded, first out) -----------------------------------------------

    public List<ItemStack> output() {
        return Collections.unmodifiableList(output);
    }

    public int outputRoom() {
        return OUTPUT_MAX - output.size();
    }

    public ItemStack peekOutput() {
        return output.isEmpty() ? ItemStack.EMPTY : output.get(0);
    }

    public ItemStack popOutput() {
        if (output.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack s = output.remove(0);
        getHost().markForSave();
        return s;
    }

    public void pushOutput(List<ItemStack> patterns) {
        for (ItemStack p : patterns) {
            if (!p.isEmpty()) {
                output.add(p.copy());
            }
        }
        getHost().markForSave();
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.writeToNBT(data, registries);
        ListTag list = new ListTag();
        for (ItemStack s : output) {
            list.add(s.save(registries));
        }
        data.put("output", list);
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.readFromNBT(data, registries);
        output.clear();
        for (Tag t : data.getList("output", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, t).ifPresent(output::add);
        }
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops, boolean wrenched) {
        super.addAdditionalDrops(drops, wrenched);
        drops.addAll(output);
    }

    @Override
    public void clearContent() {
        super.clearContent();
        output.clear();
    }
}
