package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents players from collecting or releasing fluids in dungeons. */
@Mixin(BucketItem.class)
public abstract class DungeonBucketMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$bucket(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        if (level instanceof DungeonLevel) callback.setReturnValue(InteractionResult.FAIL);
    }
}
