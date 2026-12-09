package com.ensar.aenpu.calc.mc;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.ensar.aenpu.calc.PlanContext;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/** Builds a {@link PlanContext} for AE2 keys: raw-material tags, existing patterns and stock of a grid. */
public final class NpuPlanning {
    /** Default raw-material tags (becomes a config option in M7). */
    public static final List<TagKey<Item>> BASE_TAGS = List.of(
            tag("c:ores"), tag("c:raw_materials"), tag("c:ingots"), tag("c:gems"),
            tag("c:dusts/redstone"), tag("c:dusts/glowstone"));
    /** Recipes consuming these are ore processing (mining), never part of a crafting plan. */
    public static final TagKey<Item> ORES = tag("c:ores");
    public static final int MAX_STEPS = 64;

    private NpuPlanning() {
    }

    public static boolean isBase(AEKey key) {
        if (key instanceof AEItemKey item) {
            for (TagKey<Item> t : BASE_TAGS) {
                if (item.toStack().is(t)) {
                    return true;
                }
            }
            return false;
        }
        return true; // fluids, gases: raw by default (pumps, chemical plants are out of scope)
    }

    /** Context for a grid; {@code grid == null} plans without any network knowledge. */
    public static PlanContext<AEKey> context(@Nullable IGrid grid, boolean respectStock) {
        if (grid == null) {
            return new PlanContext<>(NpuPlanning::isBase, k -> false, k -> 0, false, MAX_STEPS);
        }
        var crafting = grid.getCraftingService();
        var stock = grid.getStorageService().getCachedInventory();
        return new PlanContext<>(NpuPlanning::isBase, crafting::isCraftable, stock::get, respectStock, MAX_STEPS);
    }

    private static TagKey<Item> tag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
    }
}
