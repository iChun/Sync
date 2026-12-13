package com.mrfuzzihead.sync.client.model;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.opengl.GL11;

public class ModelShellConstructor extends ModelBase {

    public ModelRenderer base;
    public ModelRenderer ceiling;
    public ModelRenderer baseSkirtBack;
    public ModelRenderer ceilingSkirtBack;
    public ModelRenderer baseSkirtLeft;
    public ModelRenderer baseSkirtRight;
    public ModelRenderer ceilingSkirtRight;
    public ModelRenderer ceilingSkirtLeft;
    public ModelRenderer backWall;
    public ModelRenderer backPillarRight;
    public ModelRenderer backPillarLeft;
    public ModelRenderer sideWallLeft;
    public ModelRenderer sideWallRight;
    public ModelRenderer baseSkirtFront;
    public ModelRenderer ceilingSkirtFront;
    public ModelRenderer frontPillarRight;
    public ModelRenderer frontPillarLeft;
    public ModelRenderer bodyPixel;
    public ModelRenderer bodyLayer;
    public ModelRenderer armLayer;
    public ModelRenderer headLayer;
    public ModelRenderer printerR;
    public ModelRenderer printerL;
    public ModelRenderer sprayGStand;
    public ModelRenderer sprayRStand;
    public ModelRenderer sprayBStand;
    public ModelRenderer sprayerG;
    public ModelRenderer sprayerR;
    public ModelRenderer sprayerB;
    public ModelRenderer doorRight;
    public ModelRenderer doorLeft;
    public ModelRenderer stencilBuffer;
    public Random rand = new Random();
    public ArrayList<int[]> bodyPixelCoords = new ArrayList<>();
    public ArrayList<int[]> armPixelCoords;
    public ArrayList<int[]> headPixelCoords;
    public ModelBiped modelBiped;
    public ResourceLocation txBiped;

    public ModelShellConstructor() {
        for (int x = -7; x <= 7; x += 2) {
            for (int z = -3; z <= 3; z += 2) {
                this.bodyPixelCoords.add(new int[] { x, z });
            }
        }

        this.armPixelCoords = new ArrayList<>();

        for (int x = 9; x <= 15; x += 2) {
            for (int z = -3; z <= 3; z += 2) {
                this.armPixelCoords.add(new int[] { x, z });
            }
        }

        this.headPixelCoords = new ArrayList<>();

        for (int x = -7; x <= 7; x += 2) {
            for (int z = -7; z <= 7; z += 2) {
                this.headPixelCoords.add(new int[] { x, z });
            }
        }

        this.modelBiped = new ModelBiped();
        this.modelBiped.isChild = false;
        this.txBiped = AbstractClientPlayer.locationStevePng;
        this.textureWidth = 256;
        this.textureHeight = 256;
        this.base = new ModelRenderer(this, 64, 62);
        this.base.addBox(-16.0F, 0.0F, -16.0F, 32, 1, 32);
        this.base.setRotationPoint(0.0F, 23.0F, 0.0F);
        this.base.setTextureSize(256, 256);
        this.base.mirror = true;
        this.setRotation(this.base, 0.0F, 0.0F, 0.0F);
        this.ceiling = new ModelRenderer(this, 0, 0);
        this.ceiling.addBox(-16.0F, 0.0F, -16.0F, 32, 2, 32);
        this.ceiling.setRotationPoint(0.0F, -40.0F, 0.0F);
        this.ceiling.setTextureSize(256, 256);
        this.ceiling.mirror = true;
        this.setRotation(this.ceiling, 0.0F, 0.0F, 0.0F);
        this.baseSkirtBack = new ModelRenderer(this, 0, 34);
        this.baseSkirtBack.addBox(-16.0F, 0.0F, -1.0F, 32, 1, 3);
        this.baseSkirtBack.setRotationPoint(0.0F, 22.0F, 14.0F);
        this.baseSkirtBack.setTextureSize(256, 256);
        this.baseSkirtBack.mirror = true;
        this.setRotation(this.baseSkirtBack, 0.0F, 0.0F, 0.0F);
        this.ceilingSkirtBack = new ModelRenderer(this, 0, 34);
        this.ceilingSkirtBack.addBox(-16.0F, 0.0F, -1.0F, 32, 1, 3);
        this.ceilingSkirtBack.setRotationPoint(0.0F, -38.0F, 14.0F);
        this.ceilingSkirtBack.setTextureSize(256, 256);
        this.ceilingSkirtBack.mirror = true;
        this.setRotation(this.ceilingSkirtBack, 0.0F, 0.0F, 0.0F);
        this.baseSkirtLeft = new ModelRenderer(this, 0, 38);
        this.baseSkirtLeft.addBox(-1.0F, 0.0F, -16.0F, 3, 1, 27);
        this.baseSkirtLeft.setRotationPoint(14.0F, 22.0F, 2.0F);
        this.baseSkirtLeft.setTextureSize(256, 256);
        this.baseSkirtLeft.mirror = true;
        this.setRotation(this.baseSkirtLeft, 0.0F, 0.0F, 0.0F);
        this.baseSkirtRight = new ModelRenderer(this, 0, 38);
        this.baseSkirtRight.addBox(-1.0F, 0.0F, -16.0F, 3, 1, 27);
        this.baseSkirtRight.setRotationPoint(-15.0F, 22.0F, 2.0F);
        this.baseSkirtRight.setTextureSize(256, 256);
        this.baseSkirtRight.mirror = true;
        this.setRotation(this.baseSkirtRight, 0.0F, 0.0F, 0.0F);
        this.ceilingSkirtRight = new ModelRenderer(this, 0, 38);
        this.ceilingSkirtRight.addBox(-1.0F, 0.0F, -16.0F, 3, 1, 27);
        this.ceilingSkirtRight.setRotationPoint(-15.0F, -38.0F, 2.0F);
        this.ceilingSkirtRight.setTextureSize(256, 256);
        this.ceilingSkirtRight.mirror = true;
        this.setRotation(this.ceilingSkirtRight, 0.0F, 0.0F, 0.0F);
        this.ceilingSkirtLeft = new ModelRenderer(this, 0, 38);
        this.ceilingSkirtLeft.addBox(-1.0F, 0.0F, -16.0F, 3, 1, 27);
        this.ceilingSkirtLeft.setRotationPoint(14.0F, -38.0F, 2.0F);
        this.ceilingSkirtLeft.setTextureSize(256, 256);
        this.ceilingSkirtLeft.mirror = true;
        this.setRotation(this.ceilingSkirtLeft, 0.0F, 0.0F, 0.0F);
        this.backWall = new ModelRenderer(this, 0, 66);
        this.backWall.addBox(-16.0F, 0.0F, 0.0F, 26, 59, 1);
        this.backWall.setRotationPoint(3.0F, -37.0F, 14.0F);
        this.backWall.setTextureSize(256, 256);
        this.backWall.mirror = true;
        this.setRotation(this.backWall, 0.0F, 0.0F, 0.0F);
        this.backPillarRight = new ModelRenderer(this, 0, 126);
        this.backPillarRight.addBox(0.0F, 0.0F, 0.0F, 3, 59, 3);
        this.backPillarRight.setRotationPoint(-16.0F, -37.0F, 13.0F);
        this.backPillarRight.setTextureSize(256, 256);
        this.backPillarRight.mirror = true;
        this.setRotation(this.backPillarRight, 0.0F, 0.0F, 0.0F);
        this.backPillarLeft = new ModelRenderer(this, 0, 126);
        this.backPillarLeft.addBox(0.0F, 0.0F, 0.0F, 3, 59, 3);
        this.backPillarLeft.setRotationPoint(13.0F, -37.0F, 13.0F);
        this.backPillarLeft.setTextureSize(256, 256);
        this.backPillarLeft.mirror = true;
        this.setRotation(this.backPillarLeft, 0.0F, 0.0F, 0.0F);
        this.sideWallLeft = new ModelRenderer(this, 12, 126);
        this.sideWallLeft.addBox(0.0F, 0.0F, 0.0F, 1, 59, 27);
        this.sideWallLeft.setRotationPoint(15.05F, -37.0F, -14.0F);
        this.sideWallLeft.setTextureSize(256, 256);
        this.sideWallLeft.mirror = true;
        this.setRotation(this.sideWallLeft, 0.0F, 0.0F, 0.0F);
        this.sideWallRight = new ModelRenderer(this, 12, 126);
        this.sideWallRight.addBox(0.0F, 0.0F, 0.0F, 1, 59, 27);
        this.sideWallRight.setRotationPoint(-16.05F, -37.0F, -14.0F);
        this.sideWallRight.setTextureSize(256, 256);
        this.sideWallRight.mirror = true;
        this.setRotation(this.sideWallRight, 0.0F, 0.0F, 0.0F);
        this.baseSkirtFront = new ModelRenderer(this, 70, 34);
        this.baseSkirtFront.addBox(-16.0F, 0.0F, -1.0F, 26, 1, 3);
        this.baseSkirtFront.setRotationPoint(3.0F, 22.0F, -13.0F);
        this.baseSkirtFront.setTextureSize(256, 256);
        this.baseSkirtFront.mirror = true;
        this.setRotation(this.baseSkirtFront, 0.0F, 0.0F, 0.0F);
        this.ceilingSkirtFront = new ModelRenderer(this, 70, 34);
        this.ceilingSkirtFront.addBox(-16.0F, 0.0F, -1.0F, 26, 1, 3);
        this.ceilingSkirtFront.setRotationPoint(3.0F, -38.0F, -13.0F);
        this.ceilingSkirtFront.setTextureSize(256, 256);
        this.ceilingSkirtFront.mirror = true;
        this.setRotation(this.ceilingSkirtFront, 0.0F, 0.0F, 0.0F);
        this.frontPillarRight = new ModelRenderer(this, 60, 38);
        this.frontPillarRight.addBox(0.0F, -7.0F, 0.0F, 1, 61, 1);
        this.frontPillarRight.setRotationPoint(-16.0F, -31.0F, -15.0F);
        this.frontPillarRight.setTextureSize(256, 256);
        this.frontPillarRight.mirror = true;
        this.setRotation(this.frontPillarRight, 0.0F, 0.0F, 0.0F);
        this.frontPillarLeft = new ModelRenderer(this, 60, 38);
        this.frontPillarLeft.addBox(0.0F, -7.0F, 0.0F, 1, 61, 1);
        this.frontPillarLeft.setRotationPoint(15.0F, -31.0F, -15.0F);
        this.frontPillarLeft.setTextureSize(256, 256);
        this.frontPillarLeft.mirror = true;
        this.setRotation(this.frontPillarLeft, 0.0F, 0.0F, 0.0F);
        this.bodyPixel = new ModelRenderer(this, 192, 200);
        this.bodyPixel.addBox(-1.0F, -1.0F, -1.0F, 2, 2, 2);
        this.bodyPixel.setRotationPoint(22.0F, 0.0F, 0.0F);
        this.bodyPixel.setTextureSize(256, 256);
        this.bodyPixel.mirror = true;
        this.setRotation(this.bodyPixel, 0.0F, 0.0F, 0.0F);
        this.bodyLayer = new ModelRenderer(this, 192, 200);
        this.bodyLayer.addBox(-8.0F, -1.0F, -4.0F, 16, 2, 8);
        this.bodyLayer.setRotationPoint(35.0F, 0.0F, 0.0F);
        this.bodyLayer.setTextureSize(256, 256);
        this.bodyLayer.mirror = true;
        this.setRotation(this.bodyLayer, 0.0F, 0.0F, 0.0F);
        this.armLayer = new ModelRenderer(this, 192, 200);
        this.armLayer.addBox(-4.0F, -1.0F, -4.0F, 8, 2, 8);
        this.armLayer.setRotationPoint(49.0F, 0.0F, 0.0F);
        this.armLayer.setTextureSize(256, 256);
        this.armLayer.mirror = true;
        this.setRotation(this.armLayer, 0.0F, 0.0F, 0.0F);
        this.headLayer = new ModelRenderer(this, 192, 200);
        this.headLayer.addBox(-8.0F, -1.0F, -8.0F, 16, 2, 16);
        this.headLayer.setRotationPoint(35.0F, 8.0F, 0.0F);
        this.headLayer.setTextureSize(256, 256);
        this.headLayer.mirror = true;
        this.setRotation(this.headLayer, 0.0F, 0.0F, 0.0F);
        this.printerR = new ModelRenderer(this, 54, 66);
        this.printerR.addBox(0.0F, -1.0F, -1.0F, 1, 2, 2);
        this.printerR.setRotationPoint(-14.0F, 21.0F, 13.0F);
        this.printerR.setTextureSize(256, 256);
        this.printerR.mirror = true;
        this.setRotation(this.printerR, 0.0F, (float) (Math.PI / 4), 0.0F);
        this.printerL = new ModelRenderer(this, 54, 66);
        this.printerL.addBox(-1.0F, -1.0F, -1.0F, 1, 2, 2);
        this.printerL.setRotationPoint(14.0F, 21.0F, 13.0F);
        this.printerL.setTextureSize(256, 256);
        this.printerL.mirror = true;
        this.setRotation(this.printerL, 0.0F, (float) (-Math.PI / 4), 0.0F);
        this.sprayGStand = new ModelRenderer(this, 128, 0);
        this.sprayGStand.addBox(-0.5F, -0.5F, -0.5F, 1, 32, 1);
        this.sprayGStand.setRotationPoint(11.0F, -8.0F, -9.0F);
        this.sprayGStand.setTextureSize(256, 256);
        this.sprayGStand.mirror = true;
        this.setRotation(this.sprayGStand, 0.0F, (float) (-Math.PI / 4), 0.0F);
        this.sprayRStand = new ModelRenderer(this, 128, 0);
        this.sprayRStand.addBox(-0.5F, -0.5F, -0.5F, 1, 32, 1);
        this.sprayRStand.setRotationPoint(-11.0F, -8.0F, -9.0F);
        this.sprayRStand.setTextureSize(256, 256);
        this.sprayRStand.mirror = true;
        this.setRotation(this.sprayRStand, 0.0F, (float) (Math.PI / 4), 0.0F);
        this.sprayBStand = new ModelRenderer(this, 128, 0);
        this.sprayBStand.addBox(-0.5F, -0.5F, -0.5F, 1, 32, 1);
        this.sprayBStand.setRotationPoint(0.0F, -8.0F, 12.0F);
        this.sprayBStand.setTextureSize(256, 256);
        this.sprayBStand.mirror = true;
        this.setRotation(this.sprayBStand, 0.0F, 0.0F, 0.0F);
        this.sprayerG = new ModelRenderer(this, 132, 0);
        this.sprayerG.addBox(-1.0F, 0.0F, -0.55F, 2, 1, 2);
        this.sprayerG.setRotationPoint(11.0F, -9.0F, -9.0F);
        this.sprayerG.setTextureSize(256, 256);
        this.sprayerG.mirror = true;
        this.setRotation(this.sprayerG, 0.0F, (float) (-Math.PI / 4), 0.0F);
        this.sprayerR = new ModelRenderer(this, 132, 0);
        this.sprayerR.addBox(-1.0F, 0.0F, -0.55F, 2, 1, 2);
        this.sprayerR.setRotationPoint(-11.0F, -9.0F, -9.0F);
        this.sprayerR.setTextureSize(256, 256);
        this.sprayerR.mirror = true;
        this.setRotation(this.sprayerR, 0.0F, (float) (Math.PI / 4), 0.0F);
        this.sprayerB = new ModelRenderer(this, 132, 0);
        this.sprayerB.addBox(-1.0F, 0.0F, -1.45F, 2, 1, 2);
        this.sprayerB.setRotationPoint(0.0F, -9.0F, 12.0F);
        this.sprayerB.setTextureSize(256, 256);
        this.sprayerB.mirror = true;
        this.setRotation(this.sprayerB, 0.0F, 0.0F, 0.0F);
        this.doorRight = new ModelRenderer(this, 140, 0);
        this.doorRight.addBox(-0.5F, -30.0F, 0.0F, 15, 61, 1);
        this.doorRight.setRotationPoint(-14.5F, -8.0F, -15.0F);
        this.doorRight.setTextureSize(256, 256);
        this.doorRight.mirror = true;
        this.setRotation(this.doorRight, 0.0F, 0.0F, 0.0F);
        this.doorLeft = new ModelRenderer(this, 140, 0);
        this.doorLeft.addBox(-14.5F, -30.0F, 0.0F, 15, 61, 1);
        this.doorLeft.setRotationPoint(14.5F, -8.0F, -15.0F);
        this.doorLeft.setTextureSize(256, 256);
        this.doorLeft.mirror = true;
        this.setRotation(this.doorLeft, 0.0F, 0.0F, 0.0F);
        this.stencilBuffer = new ModelRenderer(this, 0, 0);
        this.stencilBuffer.addBox(-17.0F, 0.5F, -8.5F, 34, 60, 17);
        this.stencilBuffer.setRotationPoint(0.0F, -9.0F, 0.0F);
        this.stencilBuffer.setTextureSize(256, 256);
        this.stencilBuffer.mirror = true;
        this.setRotation(this.stencilBuffer, 0.0F, 0.0F, 0.0F);
    }

    public void render(float doorProg, float f5, boolean alpha) {
        if (!alpha) {
            this.base.render(f5);
            this.ceiling.render(f5);
            this.baseSkirtBack.render(f5);
            this.baseSkirtLeft.render(f5);
            this.baseSkirtRight.render(f5);
            this.baseSkirtFront.render(f5);
            this.ceilingSkirtBack.render(f5);
            this.ceilingSkirtLeft.render(f5);
            this.ceilingSkirtRight.render(f5);
            this.ceilingSkirtFront.render(f5);
            this.backPillarRight.render(f5);
            this.backPillarLeft.render(f5);
            this.frontPillarRight.render(f5);
            this.frontPillarLeft.render(f5);
        }

        this.backWall.render(f5);
        this.sideWallLeft.render(f5);
        this.sideWallRight.render(f5);
        float retractProg = MathHelper.clamp_float(doorProg / 0.4F, 0.0F, 1.0F);
        float swingProg = MathHelper.clamp_float((doorProg - 0.3F) / 0.4F, 0.0F, 1.0F);
        this.doorLeft.rotateAngleY = (float) Math.toRadians(-90.0) - (float) Math.toRadians(-90.0) * swingProg;
        this.doorRight.rotateAngleY = (float) Math.toRadians(90.0) - (float) Math.toRadians(90.0) * swingProg;
        this.doorLeft.rotationPointZ = this.doorRight.rotationPointZ = -1.0F + -14.0F * retractProg;
        this.doorRight.render(f5);
        this.doorLeft.render(f5);
    }

    public void renderConstructionProgress(float prog, float f5, boolean renderMachineParts, boolean renderPlayer) {
        float printProg = -54.0F;
        if (renderMachineParts) {
            boolean renderSprayStand = false;
            if (prog <= 0.95F) {
                if (prog >= 0.94F) {
                    renderSprayStand = 22.0F
                        + -55.0F * MathHelper.clamp_float((float) Math.pow((prog - 0.94F) / 0.005F, 0.5), 0.0F, 1.0F)
                        < -8.0F;
                }
            } else {
                renderSprayStand = 22.0F + -55.0F * (1.0F - prog) / 0.05F < -8.0F;
            }

            if (renderSprayStand) {
                this.sprayRStand.rotationPointY = this.sprayGStand.rotationPointY = this.sprayBStand.rotationPointY = -8.0F;
                this.sprayGStand.render(f5);
                this.sprayRStand.render(f5);
                this.sprayBStand.render(f5);
            }

            if (prog <= 0.95F) {
                if (prog >= 0.75F) {
                    this.printerL.rotationPointY = this.printerR.rotationPointY = 21.0F + printProg * prog / 0.95F
                        - printProg * ((prog - 0.75F) / 0.3F);
                    this.printerR.render(f5);
                    this.printerL.render(f5);
                }

                this.printerL.rotationPointY = this.printerR.rotationPointY = 21.0F + printProg * prog / 0.95F;
                if (prog >= 0.94F) {
                    this.sprayRStand.rotationPointY = this.sprayGStand.rotationPointY = this.sprayBStand.rotationPointY = 22.0F
                        + -58.0F * MathHelper.clamp_float((float) Math.pow((prog - 0.94F) / 0.005F, 0.5), 0.0F, 1.0F);
                    this.sprayerR.rotationPointY = this.sprayerG.rotationPointY = this.sprayerB.rotationPointY = 21.0F
                        + -58.0F * MathHelper.clamp_float((float) Math.pow((prog - 0.94F) / 0.005F, 0.5), 0.0F, 1.0F);
                } else {
                    this.sprayRStand.rotationPointY = this.sprayGStand.rotationPointY = this.sprayBStand.rotationPointY = 22.0F;
                    this.sprayerR.rotationPointY = this.sprayerG.rotationPointY = this.sprayerB.rotationPointY = 21.0F;
                }
            } else {
                this.printerL.rotationPointY = this.printerR.rotationPointY = 21.0F
                    + (printProg + 36.0F) * (1.0F - prog) / 0.05F;
                this.printerR.render(f5);
                this.printerL.render(f5);
                this.printerL.rotationPointY = this.printerR.rotationPointY = 21.0F + printProg * (1.0F - prog) / 0.05F;
                this.sprayRStand.rotationPointY = this.sprayGStand.rotationPointY = this.sprayBStand.rotationPointY = 22.0F
                    + -58.0F * (1.0F - prog) / 0.05F;
                this.sprayerR.rotationPointY = this.sprayerG.rotationPointY = this.sprayerB.rotationPointY = 21.0F
                    + -58.0F * (1.0F - prog) / 0.05F;
            }

            this.printerR.render(f5);
            this.printerL.render(f5);
            this.sprayGStand.render(f5);
            this.sprayRStand.render(f5);
            this.sprayBStand.render(f5);
            this.sprayerG.render(f5);
            this.sprayerR.render(f5);
            this.sprayerB.render(f5);
        }

        if (renderPlayer) {
            GL11.glPushMatrix();
            float scale = 0.9375F;
            GL11.glScalef(scale, scale, scale);
            float brightness = 0.7F;
            GL11.glColor4f(brightness, brightness, brightness, 1.0F);
            GL11.glDisable(3553);
            this.bodyLayer.rotationPointX = this.armLayer.rotationPointX = this.headLayer.rotationPointX = 0.0F;
            if (prog < 0.75F) {
                ArrayList<int[]> bodyPix = new ArrayList<>(this.bodyPixelCoords);
                float progPerLayer = 0.03125F;
                float pixProg = prog % progPerLayer;
                int pixelCount = 0;
                int level = 0;

                for (float f = 0.03125F; f < prog; f += 0.03125F) {
                    this.rand.nextInt();
                    level++;
                }

                for (float f = 0.0F; f < pixProg; f += progPerLayer / 32.0F) {
                    pixelCount++;
                }

                while (bodyPix.size() > pixelCount) {
                    bodyPix.remove(this.rand.nextInt(bodyPix.size()));
                }

                for (int[] coord : bodyPix) {
                    this.bodyPixel.rotationPointX = coord[0];
                    this.bodyPixel.rotationPointZ = coord[1];
                    this.bodyPixel.rotationPointY = 24.0F + -2 * level;
                    this.bodyPixel.render(f5);
                }
            } else if (prog < 0.95F) {
                ArrayList<int[]> armPix = new ArrayList<>(this.armPixelCoords);
                float progPerArmLayer = 0.016666668F;
                float pixArmProg = (prog - 0.75F) % progPerArmLayer;
                int pixelArmCount = 0;

                for (float f = 0.0F; f < pixArmProg; f += progPerArmLayer / 16.0F) {
                    pixelArmCount++;
                }

                int armLevel = 0;

                for (float f = 0.76666665F; f < prog; f += 0.016666668F) {
                    this.rand.nextInt();
                    armLevel++;
                }

                while (armPix.size() > pixelArmCount) {
                    armPix.remove(armLevel == 0 ? armPix.size() - 1 : this.rand.nextInt(armPix.size()));
                }

                for (int[] coord : armPix) {
                    this.bodyPixel.rotationPointX = coord[0];
                    this.bodyPixel.rotationPointZ = coord[1];
                    this.bodyPixel.rotationPointY = -22.0F + 2 * armLevel;
                    this.bodyPixel.render(f5);
                    this.bodyPixel.rotationPointX = -coord[0];
                    this.bodyPixel.rotationPointZ = -coord[1];
                    this.bodyPixel.render(f5);
                }

                this.rand.setSeed("headConstructor".hashCode());
                ArrayList<int[]> headPix = new ArrayList<>(this.headPixelCoords);
                float progPerHeadLayer = 0.025F;
                float pixHeadProg = (prog - 0.75F) % progPerHeadLayer;
                int pixelHeadCount = 0;

                for (float f = 0.0F; f < pixHeadProg; f += progPerHeadLayer / 64.0F) {
                    pixelHeadCount++;
                }

                int headLevel = 0;

                for (float f = 0.775F; f < prog; f += 0.025F) {
                    headLevel++;
                }

                while (headPix.size() > pixelHeadCount) {
                    headPix.remove(headLevel == 0 ? headPix.size() - 1 : this.rand.nextInt(headPix.size()));
                }

                for (int[] coord : headPix) {
                    this.bodyPixel.rotationPointX = coord[0];
                    this.bodyPixel.rotationPointZ = coord[1];
                    this.bodyPixel.rotationPointY = -24.0F + -2 * headLevel;
                    this.bodyPixel.render(f5);
                }
            }

            if (prog < 0.95F) {
                for (float f = 0.03125F; f < prog && !(f > 0.75F); f += 0.03125F) {
                    this.bodyLayer.rotationPointY = 26.0F + -2.0F * f / 0.03125F;
                    this.bodyLayer.render(f5);
                }

                for (float f = 0.775F; f < prog && !(f > 0.95F); f += 0.025F) {
                    this.headLayer.rotationPointY = 38.0F + -2.0F * f / 0.025F;
                    this.headLayer.render(f5);
                }

                for (float f = 0.76666665F; f < prog && !(f > 0.95F); f += 0.016666668F) {
                    this.armLayer.rotationPointX = 12.0F;
                    this.armLayer.rotationPointY = -24.0F + 2.0F * (f - 0.75F) / 0.016666668F;
                    this.armLayer.render(f5);
                    this.armLayer.rotationPointX = -12.0F;
                    this.armLayer.render(f5);
                }

                GL11.glEnable(3553);
            } else {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glScalef(2.0F, 2.0F, 2.0F);
                GL11.glTranslated(0.0, -0.72, 0.0);
                int stencilBit = MinecraftForgeClient.reserveStencilBit();
                if (stencilBit >= 0 && prog < 1.0F) {
                    GL11.glDepthMask(false);
                    GL11.glEnable(2960);
                    GL11.glColorMask(false, false, false, false);
                    int stencilMask = 1 << stencilBit;
                    GL11.glStencilMask(stencilMask);
                    GL11.glClear(1024);
                    GL11.glStencilFunc(519, 0, stencilMask);
                    GL11.glStencilOp(7680, 7680, 7681);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    this.modelBiped.bipedHead.render(f5);
                    this.modelBiped.bipedHeadwear.render(f5);
                    this.modelBiped.bipedBody.render(f5);
                    this.modelBiped.bipedRightArm.render(f5);
                    this.modelBiped.bipedLeftArm.render(f5);
                    this.modelBiped.bipedRightLeg.render(f5);
                    this.modelBiped.bipedLeftLeg.render(f5);
                    GL11.glStencilFunc(519, stencilMask, stencilMask);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    GL11.glPushMatrix();
                    GL11.glScalef(0.5F, 0.5F, 0.5F);
                    this.stencilBuffer.rotationPointY = 48.0F + -64.0F * (1.0F - prog) / 0.05F;
                    this.stencilBuffer.render(f5);
                    GL11.glPopMatrix();
                    GL11.glStencilMask(0);
                    GL11.glStencilFunc(514, stencilMask, stencilMask);
                    GL11.glColorMask(true, true, true, true);
                    GL11.glDepthMask(true);
                    if (prog < 1.0F) {
                        this.modelBiped.bipedHead.render(f5);
                        this.modelBiped.bipedHeadwear.render(f5);
                        this.modelBiped.bipedBody.render(f5);
                        this.modelBiped.bipedRightArm.render(f5);
                        this.modelBiped.bipedLeftArm.render(f5);
                        this.modelBiped.bipedRightLeg.render(f5);
                        this.modelBiped.bipedLeftLeg.render(f5);
                    }

                    GL11.glDepthMask(false);
                    GL11.glColorMask(false, false, false, false);
                    GL11.glStencilFunc(519, stencilMask, stencilMask);
                    GL11.glStencilOp(7680, 7680, 7681);
                    GL11.glStencilMask(stencilMask);
                    GL11.glClear(1024);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    this.modelBiped.bipedHead.render(f5);
                    this.modelBiped.bipedHeadwear.render(f5);
                    this.modelBiped.bipedBody.render(f5);
                    this.modelBiped.bipedRightArm.render(f5);
                    this.modelBiped.bipedLeftArm.render(f5);
                    this.modelBiped.bipedRightLeg.render(f5);
                    this.modelBiped.bipedLeftLeg.render(f5);
                    GL11.glStencilFunc(519, 0, stencilMask);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    GL11.glPushMatrix();
                    GL11.glScalef(0.5F, 0.5F, 0.5F);
                    this.stencilBuffer.rotationPointY = 48.0F + -64.0F * (1.0F - prog) / 0.05F;
                    this.stencilBuffer.render(f5);
                    GL11.glPopMatrix();
                    GL11.glStencilMask(0);
                    GL11.glStencilFunc(514, stencilMask, stencilMask);
                    GL11.glColorMask(true, true, true, true);
                    GL11.glDepthMask(true);
                    GL11.glEnable(3553);
                    Minecraft.getMinecraft().renderEngine.bindTexture(this.txBiped);
                    GL11.glScalef(1.001F, 1.001F, 1.001F);
                    GL11.glTranslated(0.0, -5.0E-5, 0.0);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    this.modelBiped.bipedHead.render(f5);
                    this.modelBiped.bipedHeadwear.render(f5);
                    this.modelBiped.bipedBody.render(f5);
                    this.modelBiped.bipedRightArm.render(f5);
                    this.modelBiped.bipedLeftArm.render(f5);
                    this.modelBiped.bipedRightLeg.render(f5);
                    this.modelBiped.bipedLeftLeg.render(f5);
                    GL11.glStencilMask(0);
                    GL11.glDisable(2960);
                } else {
                    if (prog < 1.0F) {
                        this.modelBiped.bipedHead.render(f5);
                        this.modelBiped.bipedHeadwear.render(f5);
                        this.modelBiped.bipedBody.render(f5);
                        this.modelBiped.bipedRightArm.render(f5);
                        this.modelBiped.bipedLeftArm.render(f5);
                        this.modelBiped.bipedRightLeg.render(f5);
                        this.modelBiped.bipedLeftLeg.render(f5);
                    }

                    GL11.glEnable(3553);
                    Minecraft.getMinecraft().renderEngine.bindTexture(this.txBiped);
                    GL11.glScalef(1.001F, 1.001F, 1.001F);
                    GL11.glTranslated(0.0, -5.0E-5, 0.0);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, (prog - 0.95F) / 0.05F);
                    this.modelBiped.bipedHead.render(f5);
                    this.modelBiped.bipedHeadwear.render(f5);
                    this.modelBiped.bipedBody.render(f5);
                    this.modelBiped.bipedRightArm.render(f5);
                    this.modelBiped.bipedLeftArm.render(f5);
                    this.modelBiped.bipedRightLeg.render(f5);
                    this.modelBiped.bipedLeftLeg.render(f5);
                }

                MinecraftForgeClient.releaseStencilBit(stencilBit);
            }

            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    private void setRotation(ModelRenderer model, float x, float y, float z) {
        model.rotateAngleX = x;
        model.rotateAngleY = y;
        model.rotateAngleZ = z;
    }
}
