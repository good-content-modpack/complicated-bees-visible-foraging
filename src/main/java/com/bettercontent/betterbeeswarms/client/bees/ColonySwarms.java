package com.bettercontent.betterbeeswarms.client.bees;

import com.bettercontent.betterbeeswarms.BetterBeeSwarms;
import com.bettercontent.betterbeeswarms.compat.bees.ColonyActivity;
import com.bettercontent.betterbeeswarms.compat.bees.FairColonyScan;
import com.bettercontent.betterbeeswarms.compat.bees.Forage;
import com.bettercontent.betterbeeswarms.compat.bees.DecodedColorScope;
import com.bettercontent.betterbeeswarms.compat.bees.TintedBeeOptions;
import com.bettercontent.betterbeeswarms.config.SwarmConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@Mod.EventBusSubscriber(modid = BetterBeeSwarms.MOD_ID, value = Dist.CLIENT)
public final class ColonySwarms {
    public static final int RANGE = 24, MAX_ALIVE = 128, MAX_BURST = 8, SCAN_LIMIT = 512;
    private static final ArrayDeque<Long> expiry = new ArrayDeque<>();
    private static final FairColonyScan<Long, BlockEntity> scan = new FairColonyScan<>();
    private static final Map<BlockEntity, ForageCursor> forageCursors = new java.util.WeakHashMap<>();
    private static ClientLevel lastLevel;
    private static long emissions;
    private static long ticks;
    private ColonySwarms() {}

    /** Emission requests only; engine acceptance/rendering requires native observation. */
    public static long emittedCount() { return emissions; }

    public static boolean occupied(BlockEntity entity) {
        return ModList.get().isLoaded("complicated_bees") && NativeColonies.occupied(entity);
    }

    /** Primitive native body appearance only; unknown never falls back to invented yellow/nest tint. */
    public static DecodedColorScope.Sample bodyColor(BlockEntity entity) {
        return ModList.get().isLoaded("complicated_bees") ? NativeColonies.bodyColor(entity) : DecodedColorScope.Sample.UNKNOWN;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (lastLevel != mc.level) { expiry.clear(); scan.clear(); forageCursors.clear(); ticks = 0; lastLevel = mc.level; }
        if (mc.level == null || mc.player == null || !ModList.get().isLoaded("complicated_bees")) return;
        long time = ++ticks; // native unpaused client ticks, independent of server clock changes
        int density = SwarmConfig.beeSwarmDensity();
        ParticleStatus particles = mc.options.particles().get();
        if (density == 0 || particles == ParticleStatus.MINIMAL) { scan.clear(); return; }
        while (!expiry.isEmpty() && expiry.peekFirst() <= time) expiry.removeFirst();
        if (time % 10 != 0) return;
        int budget = Math.min(MAX_BURST, density * (particles == ParticleStatus.DECREASED ? 1 : 2));
        BlockPos center = mc.player.blockPosition();
        Map<Long, Iterable<BlockEntity>> loaded = new LinkedHashMap<>();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            LevelChunk chunk = mc.level.getChunkSource().getChunk((center.getX() >> 4) + dx, (center.getZ() >> 4) + dz, false);
            if (chunk != null) loaded.put(chunk.getPos().toLong(), chunk.getBlockEntities().values());
        }
        List<BlockEntity> sources = scan.scan(loaded, SCAN_LIMIT,
                entity -> !entity.isRemoved() && entity.getBlockPos().distToCenterSqr(mc.player.position()) <= RANGE * RANGE && occupied(entity),
                Math.min(budget, MAX_ALIVE - expiry.size()));
        for (BlockEntity entity : sources) {
            DecodedColorScope.Sample appearance = bodyColor(entity);
            if (!appearance.known()) continue;
            BlockPos pos = entity.getBlockPos();
            Vec3 origin = flightOrigin(pos, mc.player.position(), p -> mc.level.hasChunkAt(p) && mc.level.isEmptyBlock(p));
            if (origin == null) continue;
            var target = NativeColonies.target(mc.level, entity);
            if (target == null && entity instanceof Forage.Source) continue;
            Vec3 trip = target == null ? Vec3.ZERO : Vec3.atCenterOf(target).add(0, 0.4, 0).subtract(origin);
            mc.level.addParticle(new TintedBeeOptions(appearance.rgb()), origin.x, origin.y, origin.z, trip.x, trip.y, trip.z);
            expiry.addLast(time + ColonyBeeParticle.LIFETIME + 1);
            emissions++;
        }
    }

    /** Tree nests can hang immediately below leaves. Start in air, not inside the canopy. */
    static Vec3 flightOrigin(BlockPos pos, Vec3 viewer, java.util.function.Predicate<BlockPos> open) {
        Vec3 center = Vec3.atCenterOf(pos);
        if (open.test(pos.above())) return center.add(0, 0.65, 0);
        Vec3 nearest = null;
        for (Direction face : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(face);
            if (!open.test(side)) continue;
            Vec3 candidate = Vec3.atCenterOf(side);
            if (nearest == null || candidate.distanceToSqr(viewer) < nearest.distanceToSqr(viewer)) nearest = candidate;
        }
        if (nearest != null) return nearest;
        return open.test(pos.below()) ? Vec3.atCenterOf(pos.below()) : null;
    }

    /** Loaded only after optional-mod admission; absence never links native bee classes. */
    private static final class NativeColonies {
        static BlockPos target(ClientLevel level, BlockEntity entity) {
            Forage rule;
            if (entity instanceof Forage.Source source) rule = source.swarmForage();
            else if (entity instanceof com.accbdd.complicated_bees.block.entity.BeeNestBlockEntity nest)
                rule = Forage.wild(nest.getSpecies());
            else return null;
            if (rule == null) return null;
            var flower = level.registryAccess().registryOrThrow(com.accbdd.complicated_bees.registry.FlowerRegistration.FLOWER_REGISTRY_KEY).get(rule.flower());
            if (flower == null) return null;
            var cursor = forageCursors.computeIfAbsent(entity, unused -> new ForageCursor());
            java.util.function.Predicate<BlockPos> accepted = p -> level.hasChunkAt(p) && flower.isAcceptable(level.getBlockState(p));
            return entity instanceof Forage.Source ? cursor.next(entity.getBlockPos(), rule, accepted)
                    : cursor.nextWild(entity.getBlockPos(), rule, accepted);
        }

        static DecodedColorScope.Sample bodyColor(BlockEntity entity) {
            if (entity instanceof com.accbdd.complicated_bees.block.entity.BeeNestBlockEntity nest)
                return com.bettercontent.betterbeeswarms.compat.bees.NativeBeeColors.fromSpecies(nest.getSpecies());
            if (entity instanceof com.accbdd.complicated_bees.block.entity.ApiaryBlockEntity && entity instanceof ColonyActivity activity
                    && activity.betterCompat$colonyActive() && activity.betterCompat$colonyColorKnown())
                return new DecodedColorScope.Sample(true, activity.betterCompat$colonyColor());
            return DecodedColorScope.Sample.UNKNOWN;
        }
        static boolean occupied(BlockEntity entity) {
            if (entity instanceof com.accbdd.complicated_bees.block.entity.BeeNestBlockEntity nest) {
                return nest.getSpecies() != com.accbdd.complicated_bees.bees.Species.INVALID;
            }
            return entity instanceof com.accbdd.complicated_bees.block.entity.ApiaryBlockEntity
                    && entity instanceof ColonyActivity activity && activity.betterCompat$colonyActive();
        }
    }
}
