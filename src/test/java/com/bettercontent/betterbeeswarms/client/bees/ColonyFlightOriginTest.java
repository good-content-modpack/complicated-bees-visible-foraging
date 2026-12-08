package com.bettercontent.betterbeeswarms.client.bees;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class ColonyFlightOriginTest {
    private final BlockPos nest = new BlockPos(-16, 72, 31);
    private final Vec3 viewer = Vec3.atCenterOf(nest.west(5));

    @Test void uncoveredApiaryStartsAboveHousing() {
        assertEquals(nest.above(), BlockPos.containing(ColonySwarms.flightOrigin(nest, viewer, p -> true)));
    }

    @Test void coveredNestPrefersNearestExposedSide() {
        var openings = Set.of(nest.north(), nest.west(), nest.east());
        assertEquals(Vec3.atCenterOf(nest.west()), ColonySwarms.flightOrigin(nest, viewer, openings::contains));
    }

    @Test void hangingAndFullyEnclosedNests() {
        assertEquals(Vec3.atCenterOf(nest.below()), ColonySwarms.flightOrigin(nest, viewer, nest.below()::equals));
        assertNull(ColonySwarms.flightOrigin(nest, viewer, p -> false));
    }
}
