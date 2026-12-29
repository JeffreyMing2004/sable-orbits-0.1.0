package dev.sableorbits;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;

final class PhotoRenderer implements BlockEntityRenderer<PhotoPrint.Print> {
    // Bound the number of live GPU textures even when a gallery is unloaded and revisited.
    private static final LinkedHashMap<byte[], ResourceLocation> textures = new LinkedHashMap<>(64, 0.75f, true);

    private static ResourceLocation texture(byte[] pixels) {
        var existing = textures.get(pixels);
        if (existing != null) return existing;
        var manager = Minecraft.getInstance().getTextureManager();
        var image = new DynamicTexture(CameraFrame.PRINT_WIDTH, CameraFrame.PRINT_HEIGHT, false);
        int i = 0;
        for (int y = 0; y < CameraFrame.PRINT_HEIGHT; y++) {
            for (int x = 0; x < CameraFrame.PRINT_WIDTH; x++) {
                int red = pixels[i++] & 255, green = pixels[i++] & 255, blue = pixels[i++] & 255;
                image.getPixels().setPixelRGBA(x, y, 0xff000000 | blue << 16 | green << 8 | red);
            }
        }
        image.upload();
        if (textures.size() == 64) manager.release(textures.pollFirstEntry().getValue());
        var id = manager.register("sable_orbits_photo", image);
        textures.put(pixels, id);
        return id;
    }

    @Override
    public void render(PhotoPrint.Print print, float partial, PoseStack stack, MultiBufferSource buffers,
                       int light, int overlay) {
        if (print.pixels == null) return;
        var face = print.getBlockState().getValue(PhotoPrint.FACING);
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(texture(print.pixels)));
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        var pose = stack.last();
        float width = 14f / 16, height = width * CameraFrame.PRINT_HEIGHT / CameraFrame.PRINT_WIDTH;
        for (int i = 0; i < 4; i++) {
            float u = i == 1 || i == 2 ? 1 : 0;
            float v = i < 2 ? 1 : 0;
            vertices.addVertex(pose, (u - 0.5f) * width, (0.5f - v) * height, -0.436f)
                    .setColor(0xffffffff).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        }
        stack.popPose();
    }
}
