package dev.veryue.citaoub.tomb;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public record TombSite(BlockPos entrance, Direction outward) {
    public BlockPos landing() {
        return entrance.relative(outward);
    }
}
