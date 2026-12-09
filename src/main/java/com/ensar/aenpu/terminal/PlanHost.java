package com.ensar.aenpu.terminal;

import appeng.api.stacks.AEKey;
import com.ensar.aenpu.net.EncodeResultPayload;
import com.ensar.aenpu.net.KeyInfoPayload;
import com.ensar.aenpu.net.OutputStatePayload;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * What the plan screen needs from its menu: the planning terminals, and the Neural Cortex for the read-only
 * plan view of an inserted Neural Pattern.
 */
public interface PlanHost {
    /** one Neural Pattern per encode (Encoding Terminal) */
    boolean isNeural();

    /** read-only plan view: no encoding, no editing */
    default boolean viewOnly() {
        return false;
    }

    /** server: stock and pattern state of {@code keys} for the plan */
    void handleQuery(ServerPlayer player, List<AEKey> keys);

    void clientReceive(KeyInfoPayload p);

    @Nullable
    KeyInfoPayload takeInfo();

    @Nullable
    EncodeResultPayload takeResult();

    ItemStack edit();

    OutputStatePayload output();
}
