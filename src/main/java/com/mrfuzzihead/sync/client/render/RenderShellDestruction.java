package com.mrfuzzihead.sync.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.ThreadDownloadImageData;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.client.model.ModelPixel;
import com.mrfuzzihead.sync.mixins.early.ThreadDownloadImageDataAccessor;

public class RenderShellDestruction extends Render {

    /** Maximum number of restitched skin entries kept in each client-side cache. */
    public static final int MAX_RESTITCHED_SKINS = 16;

    /** One model shared by every destruction renderer and entity instead of one per death. */
    public static final ModelPixel SHARED_MODEL = new ModelPixel();

    public final ModelPixel model = SHARED_MODEL;

    public final LinkedHashMap<ResourceLocation, BufferedImage[]> restitchedSkins = new LinkedHashMap<>(
        16,
        0.75F,
        true);
    public final LinkedHashMap<ResourceLocation, int[]> restitchedSkinsId = new LinkedHashMap<>(16, 0.75F, true);

    private static final Set<RenderShellDestruction> INSTANCES = Collections
        .newSetFromMap(new WeakHashMap<RenderShellDestruction, Boolean>());

    public RenderShellDestruction() {
        synchronized (INSTANCES) {
            INSTANCES.add(this);
        }
    }

    protected ResourceLocation getEntityTexture(Entity entity) {
        return AbstractClientPlayer.locationStevePng;
    }

    public void doRender(Entity entity, double d, double d1, double d2, float f, float f1) {
        EntityShellDestruction sd = (EntityShellDestruction) entity;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) d, (float) d1, (float) d2);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.model.rand.setSeed(entity.hashCode());
        BufferedImage[] skins = this.getCachedSkins(sd.txLocation);
        if (skins == null) {
            ITextureObject obj = Minecraft.getMinecraft()
                .getTextureManager()
                .getTexture(sd.txLocation);
            if (obj instanceof ThreadDownloadImageData) {
                try {
                    ThreadDownloadImageData imgDat = (ThreadDownloadImageData) obj;
                    BufferedImage img = ((ThreadDownloadImageDataAccessor) imgDat).getBufferedImage();
                    if (img != null) {
                        int[] imgId = new int[4];
                        skins = new BufferedImage[4];
                        int[] dimsX = new int[] { 4, 4, 8, 8 };
                        int[] dimsZ = new int[] { 4, 4, 4, 8 };
                        int[] dimsY = new int[] { 12, 12, 12, 8 };
                        int[] startX = new int[] { 0, 40, 16, 0 };
                        int[] startY = new int[] { 16, 16, 16, 0 };

                        for (int j = 0; j < dimsX.length; j++) {
                            int[] dim = new int[] { dimsX[j], dimsY[j], dimsZ[j] };
                            int[] rots = new int[] { -90, 180, 0, 0, 90, 0, -90, 180, 90 };
                            BufferedImage tmp = new BufferedImage(48, 24, 1);
                            Graphics2D gfx = tmp.createGraphics();
                            int[] xSource = new int[] { dim[2], dim[2], dim[2] + dim[0] + dim[2], 0, dim[2] + dim[0],
                                dim[2] + dim[0], dim[2] + dim[0], dim[2] + dim[0], dim[2] };
                            int[] ySource = new int[] { 0, 0, dim[2], dim[2], 0, 0, 0, 0, 0 };
                            int[] xCoord = new int[] { dim[0], dim[0] + dim[2] + dim[0] + dim[2], 0,
                                dim[0] + dim[2] + dim[0] + dim[2] + dim[0], dim[0], dim[0] + dim[2],
                                dim[0] + dim[2] + dim[0], dim[0] + dim[2] + dim[0] + dim[2], dim[2] + dim[0] + dim[2] };
                            int[] yCoord = new int[] { 0, 0, dim[2], dim[2], dim[2] + dim[1], dim[2] + dim[1],
                                dim[2] + dim[1], dim[2] + dim[1], 0 };
                            int[] dimX = new int[] { dim[0], dim[0], dim[0], dim[2], dim[0], dim[0], dim[0], dim[0],
                                dim[0] };
                            int[] dimY = new int[] { dim[2], dim[2], dim[1], dim[1], dim[2], dim[2], dim[2], dim[2],
                                dim[2] };

                            for (int i = 0; i < rots.length; i++) {
                                if (i == rots.length - 1) {
                                    gfx.drawImage(
                                        img,
                                        dim[0],
                                        0,
                                        dim[0] + dim[2] + dim[0] + dim[2] + dim[0],
                                        dim[2] + dim[1],
                                        startX[j],
                                        startY[j],
                                        startX[j] + 2 * dim[0] + 2 * dim[2],
                                        startY[j] + dim[1] + dim[2],
                                        null);
                                }

                                BufferedImage temp = img
                                    .getSubimage(startX[j] + xSource[i], startY[j] + ySource[i], dimX[i], dimY[i]);
                                BufferedImage temp1 = new BufferedImage(dimX[i], dimY[i], 1);
                                Graphics2D gfx1 = temp1.createGraphics();
                                gfx1.rotate(Math.toRadians(rots[i]), dimX[i] / 2, dimY[i] / 2);
                                gfx1.drawImage(temp, 0, 0, dimX[i], dimY[i], 0, 0, dimX[i], dimY[i], null);
                                gfx1.dispose();
                                gfx.drawImage(
                                    temp1,
                                    xCoord[i],
                                    yCoord[i],
                                    xCoord[i] + dimX[i],
                                    yCoord[i] + dimY[i],
                                    0,
                                    0,
                                    dimX[i],
                                    dimY[i],
                                    null);
                            }

                            imgId[j] = TextureUtil.uploadTextureImage(TextureUtil.glGenTextures(), tmp);
                            skins[j] = tmp;
                        }

                        this.putCachedSkin(sd.txLocation, skins, imgId);
                    }
                } catch (Exception var36) {
                    var36.printStackTrace();
                }
            }
        }

        this.model.renderPlayer(
            sd.progress,
            sd.renderYaw,
            sd.yaw,
            sd.pitch,
            sd.limbSwingg,
            sd.limbSwinggAmount,
            0.0625F,
            f1,
            this.getCachedSkinIds(sd.txLocation));
        GL11.glPopMatrix();
    }

    /**
     * Deletes every cached restitched skin texture across active renderers. Called on client disconnect/world unload.
     */
    public static void clearSkinCaches() {
        Set<RenderShellDestruction> snapshot;
        synchronized (INSTANCES) {
            snapshot = new HashSet<>(INSTANCES);
        }

        for (RenderShellDestruction renderer : snapshot) {
            renderer.clearSkinCache();
        }
    }

    public void clearSkinCache() {
        for (int[] ids : this.restitchedSkinsId.values()) {
            this.deleteTextureIds(ids);
        }
        this.restitchedSkinsId.clear();
        this.restitchedSkins.clear();
    }

    private BufferedImage[] getCachedSkins(ResourceLocation key) {
        BufferedImage[] skins = this.restitchedSkins.get(key);
        this.restitchedSkinsId.get(key);
        return skins;
    }

    private int[] getCachedSkinIds(ResourceLocation key) {
        int[] ids = this.restitchedSkinsId.get(key);
        this.restitchedSkins.get(key);
        return ids;
    }

    void putCachedSkin(ResourceLocation key, BufferedImage[] skins, int[] ids) {
        int[] previous = this.restitchedSkinsId.put(key, ids);
        if (previous != null && previous != ids) {
            this.deleteTextureIds(previous);
        }
        this.restitchedSkins.put(key, skins);
        this.evictOverflow();
    }

    private void evictOverflow() {
        while (this.restitchedSkins.size() > MAX_RESTITCHED_SKINS) {
            ResourceLocation eldest = this.restitchedSkins.keySet()
                .iterator()
                .next();
            this.restitchedSkins.remove(eldest);
            int[] ids = this.restitchedSkinsId.remove(eldest);
            this.deleteTextureIds(ids);
        }

        while (this.restitchedSkinsId.size() > MAX_RESTITCHED_SKINS) {
            ResourceLocation eldest = this.restitchedSkinsId.keySet()
                .iterator()
                .next();
            int[] ids = this.restitchedSkinsId.remove(eldest);
            this.restitchedSkins.remove(eldest);
            this.deleteTextureIds(ids);
        }
    }

    private void deleteTextureIds(int[] ids) {
        if (ids == null) {
            return;
        }
        for (int id : ids) {
            if (id > 0) {
                this.deleteTexture(id);
            }
        }
    }

    /** Deletes one GL texture name. Overridable so headless tests can observe cache eviction without an GL context. */
    protected void deleteTexture(int textureId) {
        GL11.glDeleteTextures(textureId);
    }
}
