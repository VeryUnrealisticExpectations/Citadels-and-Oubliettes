package dev.veryue.citaoub.mixin;

import dev.veryue.citaoub.dungeon.DungeonHost;
import dev.veryue.citaoub.dungeon.DungeonManager;
import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MinecraftServer.class)
public abstract class DungeonServerMixin implements DungeonHost {
    @Shadow @Final private Executor executor;
    @Shadow @Final protected LevelStorageSource.LevelStorageAccess storageSource;
    @Shadow @Final private Map<ResourceKey<Level>, ServerLevel> levels;
    @Unique private DungeonManager cit_a_oub$manager;


    @Override // this only exists cause i dont like the idea of an AW
    public DungeonManager cit_a_oub$dungeons() {
        if (cit_a_oub$manager == null) {
            cit_a_oub$manager = new DungeonManager((MinecraftServer) (Object) this, executor, storageSource, levels);
        }
        return cit_a_oub$manager;
    }
}
