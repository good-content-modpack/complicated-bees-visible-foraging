package com.goodcontent.visibleforaging.gametest;

import com.accbdd.complicated_bees.block.entity.ApiaryBlockEntity;
import com.accbdd.complicated_bees.block.entity.BeeNestBlockEntity;
import com.accbdd.complicated_bees.bees.Species;
import com.accbdd.complicated_bees.registry.BlocksRegistration;
import com.accbdd.complicated_bees.registry.SpeciesRegistration;
import com.goodcontent.visibleforaging.BetterBeeSwarms;
import com.goodcontent.visibleforaging.compat.bees.ColonyActivity;
import com.goodcontent.visibleforaging.compat.bees.Forage;
import com.goodcontent.visibleforaging.compat.bees.TintedBeeOptions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BetterBeeSwarms.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ColonyActivityGameTests {
    @SubscribeEvent public static void register(RegisterGameTestsEvent event) {
        if (net.minecraftforge.fml.ModList.get().isLoaded("complicated_bees")) event.register(ColonyActivityGameTests.class);
    }

    @GameTest(templateNamespace = BetterBeeSwarms.MOD_ID, template = "empty")
    public static void nativeEmptyApiaryActivityAndMinimalPacketDoNotMutateProduction(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlocksRegistration.APIARY.get());
        ApiaryBlockEntity apiary = (ApiaryBlockEntity) helper.getBlockEntity(new net.minecraft.core.BlockPos(1, 1, 1));
        helper.assertTrue(apiary instanceof ColonyActivity, "Native housing must actually receive required mixin");
        var before = apiary.saveWithoutMetadata();
        helper.assertTrue(!((ColonyActivity) apiary).betterCompat$colonyActive(), "Empty apiary cannot advertise work");
        var tag = apiary.getUpdateTag();
        helper.assertTrue(minimalInactiveCosmeticPacket(tag), "Only exact legacy/typed cosmetics may be synchronized, never native inventory/genetics");
        helper.assertTrue(!tag.getBoolean("cross_mod_fixes:colony_active"), "Inactive packet bit");
        helper.assertTrue(apiary.getUpdatePacket() != null, "Native block update packet must exist");
        helper.assertTrue(before.equals(apiary.saveWithoutMetadata()), "Cosmetic observation must not change production state");
        checkParticleMetadata(helper);
        helper.succeed();
    }

    @GameTest(templateNamespace = BetterBeeSwarms.MOD_ID, template = "empty", timeoutTicks = 180)
    public static void workingApiaryPublishesNativeForageButDoesNotSaveIt(GameTestHelper helper) {
        helper.setDayTime(6000);
        var pos = new net.minecraft.core.BlockPos(3, 2, 3);
        helper.setBlock(pos, BlocksRegistration.APIARY.get());
        helper.setBlock(pos.west().below(), net.minecraft.world.level.block.Blocks.DIRT);
        helper.setBlock(pos.west(), net.minecraft.world.level.block.Blocks.DANDELION);
        var apiary = (ApiaryBlockEntity) helper.getBlockEntity(pos);
        apiary.getLogic().setLevel(helper.getLevel());
        Species forest = SpeciesRegistration.getFromResourceLocation(ResourceLocation.parse("complicated_bees:forest"));
        apiary.getBeeItems().setStackInSlot(0, forest.toStack(com.accbdd.complicated_bees.registry.ItemsRegistration.QUEEN.get()));
        helper.startSequence().thenWaitUntil(() -> {
            // Re-evaluate after fixture sky lighting settles, using the native eligibility check.
            apiary.getLogic().checkConditions();
            var rule = Forage.read(apiary.getUpdateTag());
            helper.assertTrue(rule != null, "Expected a working apiary; native errors=" + apiary.getErrors()
                    + ", biome=" + helper.getLevel().getBiome(apiary.getBlockPos()).unwrapKey()
                    + ", satisfied=" + apiary.getLogic().isQueenSatisfied() + ", packet=" + apiary.getUpdateTag());
            var flower = helper.getLevel().registryAccess().registryOrThrow(com.accbdd.complicated_bees.registry.FlowerRegistration.FLOWER_REGISTRY_KEY).get(rule.flower());
            helper.assertTrue(rule.horizontal() >= 1 && flower != null && flower.isAcceptable(helper.getLevel().getBlockState(helper.absolutePos(pos.west()))), "Published rule must accept the actual forage");
            helper.assertTrue(!apiary.saveWithoutMetadata().contains("visible_foraging:forage"), "Forage must never be persisted");
        }).thenExecute(() -> {
            var newFlower = new ResourceLocation("complicated_bees", "calcite");
            helper.setBlock(pos.west(), net.minecraft.world.level.block.Blocks.CALCITE);
            var chromosome = forest.getDefaultChromosome().copy().setGene(com.accbdd.complicated_bees.bees.gene.GeneFlower.ID,
                    new com.accbdd.complicated_bees.bees.gene.GeneFlower(newFlower, true));
            var queen = com.accbdd.complicated_bees.bees.GeneticHelper.setGenome(
                    forest.toStack(com.accbdd.complicated_bees.registry.ItemsRegistration.QUEEN.get()), chromosome);
            apiary.getLogic().setQueen(queen);
            helper.assertTrue(((Forage.Source)apiary.getLogic()).swarmForage() == null,
                    "Native queen setter must invalidate observations before reevaluating conditions");
            apiary.getBeeItems().setStackInSlot(0, queen);
            var rule = Forage.read(apiary.getUpdateTag());
            helper.assertTrue(rule == null || rule.flower().equals(newFlower), "Immediate packet cannot retain the old queen's rule");
        }).thenWaitUntil(() -> {
            var rule = Forage.read(apiary.getUpdateTag());
            helper.assertTrue(rule != null && rule.flower().equals(new ResourceLocation("complicated_bees", "calcite")),
                    "Ordinary server ticks publish the replacement queen's target");
        }).thenSucceed();
    }

    private static void checkParticleMetadata(GameTestHelper helper) {
        var color = new TintedBeeOptions(0xA02AC1);
        var packet = new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(42, java.util.List.of(
                new net.minecraft.network.syncher.SynchedEntityData.DataValue<>(0, net.minecraft.network.syncher.EntityDataSerializers.PARTICLE, color),
                new net.minecraft.network.syncher.SynchedEntityData.DataValue<>(1, net.minecraft.network.syncher.EntityDataSerializers.INT, 123456)));
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            packet.write(buffer);
            var read = new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(buffer);
            helper.assertTrue(read.packedItems().size() == 2 && read.packedItems().get(0).value().equals(color)
                    && read.packedItems().get(1).value().equals(123456) && !buffer.isReadable(),
                    "The typed particle must leave the following native metadata field and terminator intact");
        } finally { buffer.release(); }
    }

    private static boolean minimalInactiveCosmeticPacket(net.minecraft.nbt.CompoundTag tag) {
        if (!tag.getAllKeys().equals(java.util.Set.of("cross_mod_fixes:colony_active", "cross_mod_fixes:colony_appearance_v1"))
                || !tag.contains("cross_mod_fixes:colony_active", net.minecraft.nbt.Tag.TAG_BYTE)
                || tag.getByte("cross_mod_fixes:colony_active") != 0
                || !tag.contains("cross_mod_fixes:colony_appearance_v1", net.minecraft.nbt.Tag.TAG_COMPOUND)) return false;
        var data = tag.getCompound("cross_mod_fixes:colony_appearance_v1");
        return data.getAllKeys().equals(java.util.Set.of("version", "active", "known", "rgb"))
                && data.contains("version", net.minecraft.nbt.Tag.TAG_INT) && data.getInt("version") == 1
                && data.contains("active", net.minecraft.nbt.Tag.TAG_BYTE) && data.getByte("active") == 0
                && data.contains("known", net.minecraft.nbt.Tag.TAG_BYTE) && data.getByte("known") == 0
                && data.contains("rgb", net.minecraft.nbt.Tag.TAG_INT) && data.getInt("rgb") == 0;
    }

    @GameTest(templateNamespace = BetterBeeSwarms.MOD_ID, template = "empty")
    public static void nativeNestSpeciesDistinguishesOccupiedAndInvalid(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, BlocksRegistration.BEE_NEST.get());
        BeeNestBlockEntity nest = (BeeNestBlockEntity) helper.getBlockEntity(new net.minecraft.core.BlockPos(1, 1, 1));
        nest.setSpecies(Species.INVALID);
        helper.assertTrue(nest.getSpecies() == Species.INVALID, "Invalid nest has no colony");
        Species forest = SpeciesRegistration.getFromResourceLocation(new ResourceLocation("complicated_bees", "forest"));
        helper.assertTrue(forest != null && forest != Species.INVALID, "Pinned native species is registered");
        nest.setSpecies(forest);
        helper.assertTrue(nest.getSpecies() == forest, "Occupied nest is native species state");
        var rule = com.goodcontent.visibleforaging.compat.bees.Forage.wild(nest.getSpecies());
        helper.assertTrue(rule != null, "Forest nest has a default forage gene");
        var flower = helper.getLevel().registryAccess().registryOrThrow(com.accbdd.complicated_bees.registry.FlowerRegistration.FLOWER_REGISTRY_KEY).get(rule.flower());
        helper.assertTrue(flower != null && flower.isAcceptable(net.minecraft.world.level.block.Blocks.DANDELION.defaultBlockState()), "Forest nest accepts dandelions");
        helper.assertTrue(!flower.isAcceptable(net.minecraft.world.level.block.Blocks.CALCITE.defaultBlockState()), "Forest nest rejects calcite");
        helper.assertTrue(nest.getUpdateTag().getString("species").equals("complicated_bees:forest"), "Native nest packet already carries occupancy");
        helper.succeed();
    }
}
