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

    public ModelPixel() {
        int sizeX = 8;
        int sizeY = 8;
        int sizeZ = 8;
        this.textureWidth = 48;
        this.textureHeight = 24;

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
                        if (j == sizeY - 1 && i != 0 && i != sizeX - 1 && k != 0 && k != sizeZ - 1) {
                            int var31 = sizeZ - k;
                        } else {
                            int var10000 = sizeZ + sizeY - j - 2;
                        }

                        ModelRenderer pixel = new ModelRenderer(this, x, sizeZ + sizeY - j - 2);
                        this.modelHead[i + j * sizeX + k * sizeY * sizeX] = pixel;
                        pixel.addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1);
                    }
                }
            }
        }

        int var10 = 8;
        int var12 = 12;
        int var14 = 4;

        for (int i = 0; i < var10; i++) {
            for (int j = 0; j < var12; j++) {
                for (int kx = 0; kx < var14; kx++) {
                    if (i == 0 || i == var10 - 1 || j == 0 || j == var12 - 1 || kx == 0 || kx == var14 - 1) {
                        int x = j == var12 - 1 && i != 0 && i != var10 - 1 && kx != 0 && kx != var14 - 1
                            ? var10 + var14 + i
                            : (kx == 0 ? var10 + var14 + var10 + var14 + i - 3
                                : (kx == var14 - 1 ? var10 + var14 + i - 1
                                    : (kx > 0 && i < var10 / 2 ? var10 + var14 + var10 + var14 - 3 - kx
                                        : var10 - 1 + kx)));
                        if (j == var12 - 1 && i != 0 && i != var10 - 1 && kx != 0 && kx != var14 - 1) {
                            int var33 = var14 - kx;
                        } else {
                            int var32 = var14 + var12 - j - 2;
                        }

                        ModelRenderer pixel = new ModelRenderer(this, x, var14 + var12 - j - 2);
                        this.modelBody[i + j * var10 + kx * var12 * var10] = pixel;
                        pixel.addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1);
                    }
                }
            }
        }

        var10 = 4;
        var12 = 12;
        var14 = 4;

        for (int i = 0; i < var10; i++) {
            for (int j = 0; j < var12; j++) {
                for (int kxx = 0; kxx < var14; kxx++) {
                    if (i == 0 || i == var10 - 1 || j == 0 || j == var12 - 1 || kxx == 0 || kxx == var14 - 1) {
                        int x = j == var12 - 1 && i != 0 && i != var10 - 1 && kxx != 0 && kxx != var14 - 1
                            ? var10 + var14 + i
                            : (kxx == 0 ? var10 + var14 + var10 + var14 + i - 3
                                : (kxx == var14 - 1 ? var10 + var14 + i - 1
                                    : (kxx > 0 && i < var10 / 2 ? var10 + var14 + var10 + var14 - 3 - kxx
                                        : var10 - 1 + kxx)));
                        if (j == var12 - 1 && i != 0 && i != var10 - 1 && kxx != 0 && kxx != var14 - 1) {
                            int var35 = var14 - kxx;
                        } else {
                            int var34 = var14 + var12 - j - 2;
                        }

                        ModelRenderer pixel = new ModelRenderer(this, x, var14 + var12 - j - 2);
                        this.modelLimb[i + j * var10 + kxx * var12 * var10] = pixel;
                        pixel.addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1);
                    }
                }
            }
        }

        for (int i = 0; i < var10; i++) {
            for (int j = 0; j < var12; j++) {
                for (int kxxx = 0; kxxx < var14; kxxx++) {
                    if (i == 0 || i == var10 - 1 || j == 0 || j == var12 - 1 || kxxx == 0 || kxxx == var14 - 1) {
                        int x = j == var12 - 1 && i != 0 && i != var10 - 1 && kxxx != 0 && kxxx != var14 - 1
                            ? var10 + var14 + i
                            : (kxxx == 0 ? var10 + var14 + var10 + var14 + i - 3
                                : (kxxx == var14 - 1 ? var10 + var14 + i - 1
                                    : (kxxx > 0 && i < var10 / 2 ? var10 + var14 + var10 + var14 - 3 - kxxx
                                        : var10 - 1 + kxxx)));
                        if (j == var12 - 1 && i != 0 && i != var10 - 1 && kxxx != 0 && kxxx != var14 - 1) {
                            int var37 = var14 - kxxx;
                        } else {
                            int var36 = var14 + var12 - j - 2;
                        }

                        ModelRenderer pixel = new ModelRenderer(this, x, var14 + var12 - j - 2);
                        pixel.mirror = true;
                        this.modelLimbMirrored[i + j * var10 + kxxx * var12 * var10] = pixel;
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

    public void renderLimb(int progInt, int limb, float renderYaw, float rotationYaw, float rotationPitch,
        float limbSwing, float limbSwingAmount, float f5, float renderTick) {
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

                        ModelRenderer pixel = list[sizeX / 2 + i
                            + (sizeY + j) * sizeX
                            + (sizeZ / 2 + k) * sizeX * sizeY];
                        pixel.rotationPointX = 0.0F;
                        pixel.rotationPointY = 0.0F;
                        pixel.rotationPointZ = 0.0F;
                        if (limb == 0) {
                            GL11.glTranslatef(
                                0.125F + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg,
                                0.0F,
                                0.0F);
                        } else if (limb == 1) {
                            GL11.glTranslatef(
                                -0.125F + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg,
                                0.0F,
                                0.0F);
                        } else if (limb == 2) {
                            GL11.glTranslatef(
                                0.25F + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg,
                                -0.625F * shatterProg,
                                0.0F);
                            pixel.rotationPointX = 2.0F;
                            pixel.rotationPointY = -2.0F * shatterProg;
                        } else if (limb == 3) {
                            GL11.glTranslatef(
                                -0.25F + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg,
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

                        GL11.glTranslatef(0.0F, 0.6875F * (1.0F - shatterProg) + this.rand.nextFloat() * 0.01F, 0.0F);
                        GL11.glTranslatef(
                            -(offsetX + (i + 0.5F)) / 16.0F
                                + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg,
                            -(offsetY + (j + 0.5F)) / 16.0F * shatterProg,
                            -(offsetZ + (k + 0.5F)) / 16.0F
                                + (this.rand.nextFloat() - 0.5F) * spread * properShatterProg);
                        if (prog < this.rand.nextFloat()) {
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
