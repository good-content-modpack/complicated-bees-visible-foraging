package com.bettercontent.betterbeeswarms.client.bees;

import com.accbdd.complicated_bees.util.BlockPosBoxIterator;
import com.bettercontent.betterbeeswarms.compat.bees.Forage;
import net.minecraft.core.BlockPos;
import java.util.function.Predicate;

/** Client-local progress. At most BUDGET loaded-state probes per eligible emission. */
final class ForageCursor {
    static final int BUDGET = 64;
    private Forage previous;
    private BlockPosBoxIterator positions;
    private BlockPos lastWildTarget;

    // Keep sparse forage visible between scan hits, but never revisit a removed/unloaded block.
    BlockPos nextWild(BlockPos center, Forage rule, Predicate<BlockPos> accepted) {
        if (!rule.equals(previous)) lastWildTarget = null;
        var hit = scan(center, rule, accepted, lastWildTarget == null ? BUDGET : BUDGET - 1);
        if (hit != null) lastWildTarget = hit.immutable();
        else if (lastWildTarget != null && !accepted.test(lastWildTarget)) lastWildTarget = null;
        return lastWildTarget;
    }

    BlockPos next(BlockPos center, Forage rule, Predicate<BlockPos> accepted) {
        return scan(center, rule, accepted, BUDGET);
    }

    private BlockPos scan(BlockPos center, Forage rule, Predicate<BlockPos> accepted, int budget) {
        if (!rule.equals(previous) || positions == null || !positions.hasNext()) {
            previous = rule;
            positions = new BlockPosBoxIterator(center, rule.horizontal(), rule.vertical());
        }
        for (int i = 0; i < budget && positions.hasNext(); i++) {
            var pos = positions.next();
            if (accepted.test(pos)) return pos;
        }
        return null;
    }
}
