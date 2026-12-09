package com.ensar.aenpu.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.parts.PartModels;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.parts.PartModel;
import com.ensar.aenpu.AeNpu;
import com.ensar.aenpu.item.NeuralPatternItem;
import com.ensar.aenpu.registry.NpuRegistries;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Neural Encoding Terminal: same planner as the Planning Terminal, but encodes the whole plan into one Neural
 * Pattern (one Blank Neural Pattern). A Neural Pattern in the edit slot is loaded into the graph and can be encoded
 * anew. Right-click the terminal with a Neural Pattern to put it into the edit slot.
 */
public class NeuralEncodingTerminalPart extends NeuralPlanningTerminalPart {
    public static final ResourceLocation MODEL_OFF_E = AeNpu.id("part/neural_encoding_terminal_off");
    public static final ResourceLocation MODEL_ON_E = AeNpu.id("part/neural_encoding_terminal_on");
    private static final IPartModel MODELS_OFF_E = new PartModel(MODEL_BASE, MODEL_OFF_E, MODEL_STATUS_OFF);
    private static final IPartModel MODELS_ON_E = new PartModel(MODEL_BASE, MODEL_ON_E, MODEL_STATUS_ON);
    private static final IPartModel MODELS_HAS_CHANNEL_E = new PartModel(MODEL_BASE, MODEL_ON_E,
            MODEL_STATUS_HAS_CHANNEL);

    public static void registerEncodingModels() {
        PartModels.registerModels(MODEL_OFF_E, MODEL_ON_E);
    }

    private ItemStack edit = ItemStack.EMPTY;

    public NeuralEncodingTerminalPart(IPartItem<?> partItem) {
        super(partItem);
    }

    @Override
    public boolean isNeural() {
        return true;
    }

    @Override
    protected void openMenu(Player player) {
        MenuOpener.open(NpuRegistries.ENCODING_MENU.get(), player, MenuLocators.forPart(this));
    }

    @Override
    public IPartModel getStaticModels() {
        return selectModel(MODELS_OFF_E, MODELS_ON_E, MODELS_HAS_CHANNEL_E);
    }

    /** right-click with a Neural Pattern: it goes into the edit slot (the old one back to the player), then open */
    @Override
    public boolean onUseItemOn(ItemStack held, Player player, InteractionHand hand, Vec3 pos) {
        if (!(held.getItem() instanceof NeuralPatternItem)) {
            return super.onUseItemOn(held, player, hand, pos);
        }
        if (!isClientSide()) {
            ItemStack old = edit;
            setEdit(held.split(1));
            if (!old.isEmpty() && !player.getInventory().add(old)) {
                player.drop(old, false);
            }
            openMenu(player);
        }
        return true;
    }

    // ---- edit slot ---------------------------------------------------------------------------

    public ItemStack edit() {
        return edit;
    }

    public void setEdit(ItemStack stack) {
        edit = stack.copy();
        getHost().markForSave();
    }

    public ItemStack takeEdit() {
        ItemStack s = edit;
        edit = ItemStack.EMPTY;
        getHost().markForSave();
        return s;
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.writeToNBT(data, registries);
        if (!edit.isEmpty()) {
            data.put("edit", edit.save(registries));
        }
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.readFromNBT(data, registries);
        edit = data.contains("edit") ? ItemStack.parse(registries, data.getCompound("edit")).orElse(ItemStack.EMPTY)
                : ItemStack.EMPTY;
    }

    @Override
    public void addAdditionalDrops(List<ItemStack> drops, boolean wrenched) {
        super.addAdditionalDrops(drops, wrenched);
        if (!edit.isEmpty()) {
            drops.add(edit);
        }
    }

    @Override
    public void clearContent() {
        super.clearContent();
        edit = ItemStack.EMPTY;
    }
}
