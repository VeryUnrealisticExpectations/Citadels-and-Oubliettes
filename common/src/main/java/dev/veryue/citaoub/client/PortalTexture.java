package dev.veryue.citaoub.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.io.IOException;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;

public class PortalTexture extends ReloadableTexture {
    private static final Identifier VEIL = CastleTypes.id("textures/effect/dungeon_portal.png");
    private static final Identifier EDGE = CastleTypes.id("textures/effect/dungeon_portal_edge.png");
    public static final Identifier ATLAS = CastleTypes.id("dynamic/dungeon_portal");
    // The opaque beacon pipeline gives shader packs a known, unlit, single-texture draw.
    public static final RenderType RENDER_TYPE = RenderTypes.beaconBeam(ATLAS, false);
    private static final int SIZE = 16;
    private static final int FRAMES = 8;
    private static final int FRAME_TICKS = 12;
    public static final int PERIOD = FRAMES * FRAME_TICKS;
    public static final int MASKS = 16;

    public PortalTexture() {
        super(ATLAS);
    }

    @Override
    public TextureContents loadContents(ResourceManager resources) throws IOException {
        try (var veil = TextureContents.load(resources, VEIL);
             var edge = TextureContents.load(resources, EDGE)) {
            if (!isStrip(veil.image()) || !isStrip(edge.image())) return TextureContents.createMissing();
            var atlas = new NativeImage(SIZE * MASKS, SIZE * PERIOD, false);
            for (int tick = 0; tick < PERIOD; tick++) {
                bakeRow(atlas, veil.image(), edge.image(), tick);
            }
            return new TextureContents(atlas, null);
        }
    }

    private static boolean isStrip(NativeImage image) {
        return image.getWidth() == SIZE && image.getHeight() == SIZE * FRAMES;
    }

    private static void bakeRow(NativeImage atlas, NativeImage veil, NativeImage edge, int tick) {
        double phase = Math.TAU * tick / PERIOD;
        int[] rim = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE / 2; y++) {
            double distance = y / 7.0;
            double weight = 1 - distance * distance * (3 - 2 * distance);
            for (int x = 0; x < SIZE; x++) {
                double angle = Math.TAU * (x + 0.5) / SIZE;
                double shift = 1.5 * Math.sin(angle - phase) + 0.75 * Math.sin(2 * angle + phase + y * 0.5);
                int row = Math.clamp(Math.round(y + weight * shift), 0, SIZE - 1);
                rim[y * SIZE + x] = sample(edge, x, row, tick);
            }
        }

        // Rotate the same ripple around each exposed side, in clockwise compositing order.
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int base = ARGB.alphaBlend(0xff000000, sample(veil, x, y, tick));
                int right = SIZE - 1 - x;
                int bottom = SIZE - 1 - y;
                for (int mask = 0; mask < MASKS; mask++) {
                    int color = base;
                    if ((mask & 1) != 0) color = ARGB.alphaBlend(color, rim[y * SIZE + x]);
                    if ((mask & 2) != 0) color = ARGB.alphaBlend(color, rim[right * SIZE + y]);
                    if ((mask & 4) != 0) color = ARGB.alphaBlend(color, rim[bottom * SIZE + right]);
                    if ((mask & 8) != 0) color = ARGB.alphaBlend(color, rim[x * SIZE + bottom]);
                    atlas.setPixel(mask * SIZE + x, tick * SIZE + y, color);
                }
            }
        }
    }

    private static int sample(NativeImage strip, int x, int y, int tick) {
        int frame = tick / FRAME_TICKS;
        int next = (frame + 1) % FRAMES;
        return ARGB.srgbLerp((tick % FRAME_TICKS) / (float) FRAME_TICKS,
                strip.getPixel(x, frame * SIZE + y), strip.getPixel(x, next * SIZE + y));
    }
}
