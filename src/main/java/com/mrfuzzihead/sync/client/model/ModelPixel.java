package com.mrfuzzihead.sync.client.model;

import java.util.Random;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

public class ModelPixel extends ModelBase {

    public Random rand = new Random();
    public ModelRenderer[] modelHead = new ModelRenderer[512];
    public ModelRenderer[] modelBody = new ModelRenderer[384];
    public ModelRenderer[] modelLimb = new ModelRenderer[192];
    public ModelRenderer[] modelLimbMirrored = new ModelRenderer[192];

    // Per-pixel shatter factors are fixed for the lifetime of this model instance so rendering does not call Random
    // for every pixel on every frame. The factors are rebuilt lazily if the public rand field is replaced with a
    // different Random instance, which keeps a seeded Random reproducible. Frame-to-frame motion still comes from
    // prog/shatterProg and the limb rotations; only the random offsets no longer change between frames.
    private float[] shatterJitterX;
    private float[] shatterBobY;
    private float[] shatterOffsetJitterX;
    private float[] shatterOffsetJitterZ;
    private float[] shatterVisibility;
    private Random shatterSourceRand;

    public ModelPixel() {
        this.textureWidth = 48;
        this.textureHeight = 24;
        this.buildPixels(8, 8, 8, this.modelHead, false);
        this.buildPixels(8, 12, 4, this.modelBody, false);
        this.buildPixels(4, 12, 4, this.modelLimb, false);
        this.buildPixels(4, 12, 4, this.modelLimbMirrored, true);
    }

    /**
     * Fills {@code out} with one cube per voxel on the surface of a {@code sizeX * sizeY * sizeZ} box. The texture
     * coordinate logic is shared by every pixel cloud; only the dimensions, the target array and the mirror flag
     * differ.
     */
    private void buildPixels(int sizeX, int sizeY, int sizeZ, ModelRenderer[] out, boolean mirror) {
        for (int i = 0; i < sizeX; i++) {
            for (int j = 0; j < sizeY; j++) {
                for (int k = 0; k < sizeZ; k++) {
                    if (i == 0 || i == sizeX - 1 || j == 0 || j == sizeY - 1 || k == 0 || k == sizeZ - 1) {
                        int x = j == sizeY - 1 && i != 0 && i != sizeX - 1 && k != 0 && k != sizeZ - 1
                            ? sizeX + sizeZ + i
                            : (k == 0 ? sizeX + sizeZ + sizeX + sizeZ + i - 3
                                : (k == sizeZ - 1 ? sizeX + sizeZ + i - 1
                                    : (k > 0 && i < sizeX / 2 ? sizeX + sizeZ + sizeX + sizeZ - 3 - k
                                        : sizeX - 1 + k)));
                        ModelRenderer pixel = new ModelRenderer(this, x, sizeZ + sizeY - j - 2);
                        if (mirror) {
                            pixel.mirror = true;
                        }

                        out[i + j * sizeX + k * sizeY * sizeX] = pixel;
                        pixel.addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1);
                    }
                }
            }
        }
    }

    public void renderPlayer(int prog, float renderYaw, float rotationYaw, float rotationPitch, float limbSwing,
        float limbSwingAmount, float f5, float renderTick, int[] skins) {
        GL11.glPushMatrix();
        if (skins == null) {
            GL11.glDisable(3553);
            GL11.glColor4f(0.7F, 0.7F, 0.7F, 0.8F);
        } else {
            GL11.glColor4f(0.95F, 0.95F, 0.95F, 0.9F);
        }

        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        GL11.glTranslatef(0.0F, -0.7F, 0.0F);
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);

        for (int i = 0; i < 6; i++) {
            if (skins != null) {
                if (i < 2) {
                    GL11.glBindTexture(3553, skins[0]);
                } else if (i < 4) {
                    GL11.glBindTexture(3553, skins[1]);
                } else {
                    GL11.glBindTexture(3553, skins[i - 2]);
                }
            }

            this.renderLimb(prog, i, renderYaw, rotationYaw, rotationPitch, limbSwing, limbSwingAmount, f5, renderTick);
        }

        GL11.glDisable(3042);
        if (skins == null) {
            GL11.glEnable(3553);
        }

        GL11.glPopMatrix();
    }

    private void ensureShatterFactors() {
        int slots = Math.max(
            Math.max(this.modelHead.length, this.modelBody.length),
            Math.max(this.modelLimb.length, this.modelLimbMirrored.length));
        if (this.shatterSourceRand == this.rand && this.shatterJitterX != null && this.shatterJitterX.length == slots) {
            return;
        }
        if (this.shatterJitterX == null || this.shatterJitterX.length != slots) {
            this.shatterJitterX = new float[slots];
            this.shatterBobY = new float[slots];
            this.shatterOffsetJitterX = new float[slots];
            this.shatterOffsetJitterZ = new float[slots];
            this.shatterVisibility = new float[slots];
        }
        for (int i = 0; i < slots; i++) {
            this.shatterJitterX[i] = this.rand.nextFloat();
            this.shatterBobY[i] = this.rand.nextFloat();
            this.shatterOffsetJitterX[i] = this.rand.nextFloat();
            this.shatterOffsetJitterZ[i] = this.rand.nextFloat();
            this.shatterVisibility[i] = this.rand.nextFloat();
        }
        this.shatterSourceRand = this.rand;
    }

    public void renderLimb(int progInt, int limb, float renderYaw, float rotationYaw, float rotationPitch,
        float limbSwing, float limbSwingAmount, float f5, float renderTick) {
        this.ensureShatterFactors();
        GL11.glPushMatrix();
        float prog = MathHelper.clamp_float((progInt + renderTick) / 100.0F, 0.0F, 1.0F);
        float shatterProg = MathHelper.clamp_float(
            (float) Math.pow(1.0F - MathHelper.clamp_float((prog - 0.05F) / 0.125F, 0.0F, 1.0F), 3.0),
            0.0F,
            1.0F);
        float properShatterProg = 1.0F - MathHelper.clamp_float(
            (float) Math.pow(1.0F - MathHelper.clamp_float((prog - 0.025F) / 0.2F, 0.0F, 1.0F), 2.0),
            0.0F,
            1.0F);
        rotationPitch *= shatterProg;
        if (limb != 5) {
            GL11.glRotatef(renderYaw, 0.0F, 1.0F, 0.0F);
        } else {
            GL11.glRotatef(rotationYaw, 0.0F, 1.0F, 0.0F);
        }

        float f8 = limbSwing - limbSwingAmount;
        int sizeX = 4;
        int sizeY = 12;
        int sizeZ = 4;
        float offsetX = 0.0F;
        float offsetY = 0.0F;
        float offsetZ = 0.0F;
        float spread = 0.7F;
        if (limb == 4) {
            sizeX = 8;
        } else if (limb == 5) {
            sizeX = 8;
            sizeY = 8;
            sizeZ = 8;
        }

        for (int i = -(sizeX / 2); i < sizeX / 2; i++) {
            for (int j = -sizeY; j < 0; j++) {
                for (int k = -(sizeZ / 2); k < sizeZ / 2; k++) {
                    if (i == -(sizeX / 2) || i == sizeX / 2 - 1
                        || j == -sizeY
                        || j == -1
                        || k == -(sizeZ / 2)
                        || k == sizeZ / 2 - 1) {
                        GL11.glPushMatrix();
                        ModelRenderer[] list;
                        if (limb < 4) {
                            list = limb % 2 == 0 ? this.modelLimbMirrored : this.modelLimb;
                        } else if (limb == 4) {
                            list = this.modelBody;
                        } else {
                            list = this.modelHead;
                        }

                        int pixelIndex = sizeX / 2 + i + (sizeY + j) * sizeX + (sizeZ / 2 + k) * sizeX * sizeY;
                        ModelRenderer pixel = list[pixelIndex];
                        pixel.rotationPointX = 0.0F;
                        pixel.rotationPointY = 0.0F;
                        pixel.rotationPointZ = 0.0F;
                        if (limb == 0) {
                            GL11.glTranslatef(
                                0.125F + (this.shatterJitterX[pixelIndex] - 0.5F) * spread * properShatterProg,
                                0.0F,
                                0.0F);
                        } else if (limb == 1) {
                            GL11.glTranslatef(
                                -0.125F + (this.shatterJitterX[pixelIndex] - 0.5F) * spread * properShatterProg,
                                0.0F,
                                0.0F);
                        } else if (limb == 2) {
                            GL11.glTranslatef(
                                0.25F + (this.shatterJitterX[pixelIndex] - 0.5F) * spread * properShatterProg,
                                -0.625F * shatterProg,
                                0.0F);
                            pixel.rotationPointX = 2.0F;
                            pixel.rotationPointY = -2.0F * shatterProg;
                        } else if (limb == 3) {
                            GL11.glTranslatef(
                                -0.25F + (this.shatterJitterX[pixelIndex] - 0.5F) * spread * properShatterProg,
                                -0.625F * shatterProg,
                                0.0F);
                            pixel.rotationPointX = -2.0F;
                            pixel.rotationPointY = -2.0F * shatterProg;
                        } else if (limb == 4) {
                            sizeX = 8;
                            GL11.glTranslatef(0.0F, -0.75F * shatterProg, 0.0F);
                        } else if (limb == 5) {
                            sizeX = 8;
                            sizeY = 8;
                            sizeZ = 8;
                            GL11.glTranslatef(0.0F, -0.75F * shatterProg, 0.0F);
                            GL11.glRotatef(rotationPitch, 1.0F, 0.0F, 0.0F);
                            pixel.rotationPointY = -8.0F * shatterProg;
                        }

                        if (limb < 4) {
                            if (limb == 0 || limb == 3) {
                                GL11.glRotated(
                                    Math.toDegrees(Math.cos(f8 * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount)
                                        * shatterProg,
                                    1.0,
                                    0.0,
                                    0.0);
                            }

                            if (limb == 1 || limb == 2) {
                                GL11.glRotated(
                                    Math.toDegrees(Math.cos(f8 * 0.6662F) * 1.4F * limbSwingAmount) * shatterProg,
                                    1.0,
                                    0.0,
                                    0.0);
                            }
                        }

                        GL11.glTranslatef(
                            0.0F,
                            0.6875F * (1.0F - shatterProg) + this.shatterBobY[pixelIndex] * 0.01F,
                            0.0F);
                        GL11.glTranslatef(
                            -(offsetX + (i + 0.5F)) / 16.0F
                                + (this.shatterOffsetJitterX[pixelIndex] - 0.5F) * spread * properShatterProg,
                            -(offsetY + (j + 0.5F)) / 16.0F * shatterProg,
                            -(offsetZ + (k + 0.5F)) / 16.0F
                                + (this.shatterOffsetJitterZ[pixelIndex] - 0.5F) * spread * properShatterProg);
                        if (prog < this.shatterVisibility[pixelIndex]) {
                            pixel.render(f5);
                        }

                        GL11.glPopMatrix();
                    }
                }
            }
        }

        GL11.glPopMatrix();
    }
}
