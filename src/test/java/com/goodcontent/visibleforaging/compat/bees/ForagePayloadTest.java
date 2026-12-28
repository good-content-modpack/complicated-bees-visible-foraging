package com.goodcontent.visibleforaging.compat.bees;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class ForagePayloadTest {
    @Test void nativeFreePayloadChecksRangeBeforeATerritoryCursorCanBeCreated() {
        var flower = new ResourceLocation("fixture:flowers");
        for (var rule : new Forage[]{new Forage(flower, 0, 0), new Forage(flower, 32, 8)}) {
            var tag = new CompoundTag();
            rule.write(tag);
            assertEquals(rule, Forage.read(tag));
        }
        for (int[] radii : new int[][]{{-1, 0}, {33, 8}, {32, 9}, {Integer.MAX_VALUE, Integer.MAX_VALUE}}) {
            var rule = new CompoundTag();
            rule.putString("flower", flower.toString());
            rule.putInt("h", radii[0]); rule.putInt("v", radii[1]);
            var tag = new CompoundTag(); tag.put("visible_foraging:forage", rule);
            assertNull(Forage.read(tag));
            assertNull(Forage.visual(flower, radii[0], radii[1]));
            assertThrows(IllegalArgumentException.class, () -> new Forage(flower, radii[0], radii[1]));
        }
    }
}
