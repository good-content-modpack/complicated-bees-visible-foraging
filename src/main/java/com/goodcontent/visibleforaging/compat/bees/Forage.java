package com.goodcontent.visibleforaging.compat.bees;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** A transient description, never a list of block positions or a saved genome. */
public record Forage(ResourceLocation flower, int horizontal, int vertical) {
    private static final String KEY = "visible_foraging:forage";
    // Visual work only: do not change the upstream queen's native territory.
    static final int MAX_HORIZONTAL = 32, MAX_VERTICAL = 8;

    public Forage {
        if (!supported(flower, horizontal, vertical)) throw new IllegalArgumentException("Unsupported visual forage territory");
    }

    public static Forage visual(ResourceLocation flower, int horizontal, int vertical) {
        return supported(flower, horizontal, vertical) ? new Forage(flower, horizontal, vertical) : null;
    }

    private static boolean supported(ResourceLocation flower, int horizontal, int vertical) {
        return flower != null && !flower.getPath().isEmpty()
                && horizontal >= 0 && horizontal <= MAX_HORIZONTAL && vertical >= 0 && vertical <= MAX_VERTICAL;
    }
    public interface Source { Forage swarmForage(); }

    /** Local visual range only; wild nests have no working queen territory. */
    public static Forage wild(com.accbdd.complicated_bees.bees.Species species) {
        if (species == null || species == com.accbdd.complicated_bees.bees.Species.INVALID) return null;
        var gene = species.getDefaultChromosome().getGene(com.accbdd.complicated_bees.bees.gene.GeneFlower.ID);
        return gene != null && gene.get() instanceof ResourceLocation id ? visual(id, 5, 4) : null;
    }

    public void write(CompoundTag tag) {
        var rule = new CompoundTag();
        rule.putString("flower", flower.toString());
        rule.putInt("h", horizontal); rule.putInt("v", vertical);
        tag.put(KEY, rule);
    }
    public static Forage read(CompoundTag tag) {
        var rule = tag.getCompound(KEY);
        if (!rule.contains("h", Tag.TAG_INT) || !rule.contains("v", Tag.TAG_INT)) return null;
        var flower = ResourceLocation.tryParse(rule.getString("flower"));
        int h = rule.getInt("h"), v = rule.getInt("v");
        return rule.contains("flower", Tag.TAG_STRING) ? visual(flower, h, v) : null;
    }
}
