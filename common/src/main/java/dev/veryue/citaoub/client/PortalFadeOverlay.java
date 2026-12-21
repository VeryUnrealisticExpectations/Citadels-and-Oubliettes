package dev.veryue.citaoub.client;

import dev.veryue.citaoub.dungeon.PortalFade;
import dev.veryue.citaoub.dungeon.PortalReady;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

public class PortalFadeOverlay {
    private static final long FADE_MS = PortalFade.TICKS * 50L;
    private static final long MAX_FRAME_MS = 50L;
    private static final long MESH_GRACE_MS = 250L;
    private static final long MESH_TIMEOUT_MS = 2_000L;
    private static final long TIMEOUT_MS = 15_000L;
    private static final Matrix3x2fc IDENTITY = new Matrix3x2f();
    private static @Nullable PortalFadeOverlay current;

    private final ClientPacketListener connection;
    private final int token;
    private final BlockPos.MutableBlockPos sample = new BlockPos.MutableBlockPos();
    private final long started = Util.getMillis();
    private long lastFrame = started;
    private long opacityMs;
    private boolean confirmed;
    private boolean released;
    private long meshWaitStart = -1;
    private boolean revealing;

    private PortalFadeOverlay(ClientPacketListener connection, int token) {
        this.connection = connection;
        this.token = token;
    }

    public static void receive(PortalFade fade) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        if (fade.darken()) {
            current = new PortalFadeOverlay(connection, fade.token());
        } else if (current != null && current.connection == connection && current.token == fade.token()) {
            current.released = true;
        }
    }

    public static void extract(Minecraft client, GuiRenderState gui) {
        var fade = current;
        if (fade == null) return;
        if (client.getConnection() != fade.connection || !fade.connection.getConnection().isConnected()) {
            current = null;
            return;
        }

        long now = Util.getMillis();
        boolean loading = !fade.connection.hasClientLoaded() || client.screen instanceof LevelLoadingScreen;
        boolean waitingForMeshes = fade.released && fade.confirmed && !loading && !fade.revealing
                && !fade.nearbySectionsReady(client);
        if (!fade.advance(now, loading, waitingForMeshes)) {
            current = null;
            return;
        }
        float alpha = (float) fade.opacityMs / FADE_MS;
        int color = Math.round(255 * alpha * alpha * (3 - 2 * alpha)) << 24;
        var window = client.getWindow();
        gui.nextStratum();
        gui.addGuiElement(new ColoredRectangleRenderState(RenderPipelines.GUI, TextureSetup.noTexture(),
                IDENTITY, 0, 0, window.getGuiScaledWidth(), window.getGuiScaledHeight(), color, color, null));
    }

    private boolean nearbySectionsReady(Minecraft client) {
        if (client.player == null || client.level == null) return false;
        // Vanilla waits for the player's section. A landing at a section corner can span eight.
        var feet = client.player.blockPosition();
        for (int x = -2; x <= 2; x += 4) {
            for (int y = -2; y <= 2; y += 4) {
                for (int z = -2; z <= 2; z += 4) {
                    sample.setWithOffset(feet, x, y, z);
                    if (!client.level.isOutsideBuildHeight(sample) && !client.levelRenderer.isSectionCompiledAndVisible(sample)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean advance(long now, boolean loading, boolean waitingForMeshes) {
        long elapsed = Math.min(MAX_FRAME_MS, now - lastFrame);
        lastFrame = now;
        if (now - started > TIMEOUT_MS) return false;
        if (!released) {
            opacityMs = Math.min(FADE_MS, opacityMs + elapsed);
        } else if (!loading) {
            if (revealing) {
                opacityMs = Math.max(0, opacityMs - elapsed);
            } else {
                if (meshWaitStart < 0) meshWaitStart = now;
                long waited = now - meshWaitStart;
                revealing = !confirmed || waited >= MESH_TIMEOUT_MS || (waited >= MESH_GRACE_MS && !waitingForMeshes);
            }
            return opacityMs > 0;
        }
        return true;
    }

    public static void afterRender() {
        var fade = current;
        if (fade == null || fade.confirmed || fade.released || fade.opacityMs != FADE_MS) return;
        fade.confirmed = true;
        fade.connection.send(new ServerboundCustomPayloadPacket(new PortalReady(fade.token)));
    }
}
