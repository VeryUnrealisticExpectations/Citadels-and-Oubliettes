package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Disables both Enderman block goals so mobs cannot move dungeon or visitor blocks. */
@Mixin(targets = {"net.minecraft.world.entity.monster.EnderMan$EndermanTakeBlockGoal",
        "net.minecraft.world.entity.monster.EnderMan$EndermanLeaveBlockGoal"})
public abstract class DungeonEndermanMixin {
    @Shadow(remap = false) @Final private EnderMan enderman;

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$disableGriefing(CallbackInfoReturnable<Boolean> callback) {
        if (enderman.level() instanceof DungeonLevel) callback.setReturnValue(false);
    }
}
