package com.bettercontent.betterbeeswarms.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class SwarmConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue DENSITY;
    static {
        var builder = new ForgeConfigSpec.Builder();
        DENSITY = builder.defineInRange("complicatedBees.swarmDensity", 2, 0, 4);
        SPEC = builder.build();
    }
    public static int beeSwarmDensity() { return SPEC.isLoaded() ? DENSITY.get() : 2; }
}
