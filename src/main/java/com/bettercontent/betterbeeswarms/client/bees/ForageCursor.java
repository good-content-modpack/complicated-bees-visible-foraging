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
    BlockPos next(BlockPos center, Forage rule, Predicate<BlockPos> accepted) {
        if (!rule.equals(previous) || positions == null || !positions.hasNext()) {
            previous = rule;
            positions = new BlockPosBoxIterator(center, rule.horizontal(), rule.vertical());
        }
        for (int i = 0; i < BUDGET && positions.hasNext(); i++) {
            var pos = positions.next();
            if (accepted.test(pos)) return pos;
        }
        return null;
    }
}
