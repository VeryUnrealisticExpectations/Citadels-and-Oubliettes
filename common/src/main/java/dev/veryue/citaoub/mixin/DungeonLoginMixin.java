package dev.veryue.citaoub.mixin;

import dev.veryue.citaoub.dungeon.DungeonManager;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class DungeonLoginMixin {
    @Shadow @Final private MinecraftServer server;

    // so since this is called via the PrepareSpawnTask we can move the player back to their last known
    // dimension if the dungeon isn't loaded... is that the best way to do this? idk i think it might
    // be better than loading a dimension when the player logs in if they're playing on a server
    // with many people not that anyone in modded does that...
    @Inject(method = "loadPlayerData", at = @At("RETURN"), cancellable = true)
    private void cit_a_oub$restoreEntrance(NameAndId name, CallbackInfoReturnable<Optional<CompoundTag>> cir) {
        cir.setReturnValue(cir.getReturnValue().map(tag -> DungeonManager.get(server).login(name.id(), tag)));
    }
}
