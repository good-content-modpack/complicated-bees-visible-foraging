package com.bettercontent.betterbeeswarms;

import com.bettercontent.betterbeeswarms.config.SwarmConfig;
import com.bettercontent.betterbeeswarms.compat.bees.SwarmParticles;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(BetterBeeSwarms.MOD_ID)
public class BetterBeeSwarms {
    public static final String MOD_ID = "better_bee_swarms";
    public BetterBeeSwarms() {
        var compat = net.minecraftforge.fml.ModList.get().getModFileById("better_compat_fixes");
        if (compat != null && java.nio.file.Files.exists(compat.getFile().findResource(
                "com/bettercontent/bettercompatfixes/compat/bees/SwarmParticles.class"))) {
            throw new IllegalStateException("Replace Cross-Mod Fixes & Tweaks with its post-extraction build before installing Complicated Bees: Visible Foraging.");
        }
        SwarmParticles.TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SwarmConfig.SPEC);
    }
}
