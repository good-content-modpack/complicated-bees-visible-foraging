package com.goodcontent.visibleforaging.client.bees;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class ColonyBeeFadeTest {
    @Test void newlyCreatedParticleStartsInvisibleAndKeepsOriginalFadeCurve() {
        int life = ColonyBeeParticle.LIFETIME;
        assertEquals(0.0F, ColonyBeeParticle.fade(0, life));
        assertEquals(0.2F, ColonyBeeParticle.fade(1, life));
        assertEquals(1.0F, ColonyBeeParticle.fade(5, life));
        assertEquals(0.5F, ColonyBeeParticle.fade(life - 5, life));
    }
}
