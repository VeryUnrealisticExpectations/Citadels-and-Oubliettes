package dev.veryue.citaoub.mixin.protection;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Scopes placement permission to the exact block and any matching upper half so unrelated writes stay blocked. */
@Mixin(BlockItem.class)
public abstract class DungeonPlacementMixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void cit_a_oub$upper(Block block, Level level, BlockPos pos, BlockState state, LivingEntity visitor,
                                 ItemStack stack, Operation<Void> original) {
        if (level instanceof DungeonLevel dungeon && dungeon.beginUpper(pos, state)) {
            try {
                original.call(block, level, pos, state, visitor, stack);
            } finally {
                dungeon.endPlacement();
            }
        } else original.call(block, level, pos, state, visitor, stack);
    }

    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean cit_a_oub$place(BlockItem item, BlockPlaceContext context, BlockState state, Operation<Boolean> original) {
        if (!(context.getLevel() instanceof DungeonLevel dungeon)) return original.call(item, context, state);
        if (!dungeon.beginPlacement(context.getClickedPos(), state, context.getPlayer())) return false;
        try {
            return original.call(item, context, state);
        } finally {
            dungeon.endPlacement();
        }
    }
}
