package com.bettercontent.betterbeeswarms.client.bees;

import com.bettercontent.betterbeeswarms.compat.bees.Forage;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ForageCursorTest {
    @Test void clientsIndependentlyVisitBothAndRespectRemovalAndReplacement() {
        var center = BlockPos.ZERO;
        var a = center.west(); var b = center.east();
        var valid = new HashSet<>(Set.of(a, b));
        var rule = new Forage(ResourceLocation.parse("test:flowers"), 1, 0);
        for (var client : List.of(new ForageCursor(), new ForageCursor())) {
            valid.add(a);
            assertEquals(a, client.next(center, rule, valid::contains));
            assertEquals(b, client.next(center, rule, valid::contains));
            valid.remove(a);
            assertNull(client.next(center, rule, valid::contains));
            assertEquals(b, client.next(center, rule, valid::contains));
            var changed = new Forage(ResourceLocation.parse("test:stone"), 0, 0);
            assertEquals(center, client.next(center, changed, center::equals));
        }
    }
    @Test void spendsFixedBudgetAndResumesWithoutRescanning() {
        var seen = new HashSet<BlockPos>();
        var client = new ForageCursor(); var rule = new Forage(ResourceLocation.parse("test:ore"), 32, 8);
        for (int i=0; i<2; i++) assertNull(client.next(BlockPos.ZERO, rule, p -> { assertTrue(seen.add(p)); return false; }));
        assertEquals(ForageCursor.BUDGET * 2, seen.size());
    }
}
