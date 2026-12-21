package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rejects destructive tool and item uses before they can alter dungeon terrain or start fires. */
@Mixin(ItemStack.class)
public abstract class DungeonItemMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$preventToolEdits(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (!(context.getLevel() instanceof DungeonLevel)) return;
        var item = context.getItemInHand().getItem();
        if (item instanceof FlintAndSteelItem || item instanceof FireChargeItem || item instanceof BoneMealItem
                || item instanceof AxeItem || item instanceof ShovelItem || item instanceof HoeItem
                || item instanceof HoneycombItem || item instanceof BucketItem || item instanceof SolidBucketItem)
            callback.setReturnValue(InteractionResult.FAIL);
    }
}
