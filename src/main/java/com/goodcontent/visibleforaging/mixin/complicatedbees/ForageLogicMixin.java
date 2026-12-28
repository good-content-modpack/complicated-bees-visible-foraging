package com.goodcontent.visibleforaging.mixin.complicatedbees;

import com.accbdd.complicated_bees.bees.*;
import com.accbdd.complicated_bees.bees.gene.GeneFlower;
import com.accbdd.complicated_bees.block.entity.ApiaryBlockEntity;
import com.accbdd.complicated_bees.util.BlockPosBoxIterator;
import com.goodcontent.visibleforaging.compat.bees.Forage;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BeeLogic.class, remap = false)
public abstract class ForageLogicMixin implements Forage.Source {
    @Shadow @Final private IBeeHousing housing;
    @Shadow abstract BlockPosBoxIterator getTerritoryIterator();
    @Unique private Forage swarm$rule;
    @Override public Forage swarmForage() { return swarm$rule; }

    @Inject(method = "setQueen(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), require = 1, allow = 1)
    private void swarm$invalidateQueenRule(ItemStack queen, CallbackInfo ci) {
        // The housing invalidates published cosmetics at the slot boundary. This native
        // setter also invalidates the observation before any new eligibility check runs.
        swarm$rule = null;
    }

    @Inject(method = "checkConditions", at = @At("RETURN"))
    private void swarm$observeRule(CallbackInfo ci) {
        swarm$rule = null;
        if (!(housing instanceof ApiaryBlockEntity)) return;
        BeeLogic logic = (BeeLogic)(Object)this;
        if (logic.getLevel() == null || logic.getLevel().isClientSide || !logic.isQueenSatisfied() || logic.getQueen().isEmpty()) return;
        if (!(GeneticHelper.getGeneValue(logic.getQueen(), GeneFlower.ID, true) instanceof ResourceLocation flower)) return;
        // Native iterator starts at the inclusive minimum and includes housing modifiers.
        var box = getTerritoryIterator();
        if (!box.hasNext()) return;
        BlockPos min = box.next(), center = logic.getPos();
        swarm$rule = Forage.visual(flower, center.getX() - min.getX(), center.getY() - min.getY());
    }
}
