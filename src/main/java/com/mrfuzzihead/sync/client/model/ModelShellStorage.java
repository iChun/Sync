package com.mrfuzzihead.sync.client.model;

import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

public class ModelShellStorage extends ModelShellBase {

    public ModelRenderer backSupport1;
    public ModelRenderer bracketFeetFront;
    public ModelRenderer bracketFeetBack;
    public ModelRenderer bracketFeetRight;
    public ModelRenderer bracketFeetLeft;
    public ModelRenderer bracketFeetSupportRight;
    public ModelRenderer bracketFeetSupportLeft;
    public ModelRenderer bracketShoulderSupportL;
    public ModelRenderer bracketShoulderSupportL2;
    public ModelRenderer bracketShoulderSupportR;
    public ModelRenderer bracketShoulderSupportR2;
    public ModelRenderer headJackLeft;
    public ModelRenderer headJackTop;
    public ModelRenderer headJackBottom;
    public ModelRenderer headJackRight;
    public ModelRenderer headJackCore;
    public ModelRenderer backWall;
    public ModelRenderer backSupport2;
    public ModelRenderer backSupport3;
    public ModelRenderer backSupport4;
    public ModelRenderer indicatorBottom;
    public ModelRenderer indicatorTop;
    public ModelRenderer indicatorRight;
    public ModelRenderer indicatorLeft;
    public ModelRenderer indicator2;
    public ModelBiped modelBiped;
    public ResourceLocation txBiped;
    public boolean powered;
    public boolean isHomeUnit;

    public ModelShellStorage() {
        this.textureWidth = 256;
        this.textureHeight = 256;
        this.modelBiped = new ModelBiped();
        this.modelBiped.isChild = false;
        this.txBiped = AbstractClientPlayer.locationStevePng;
        this.buildFrame();
        this.backSupport1 = new ModelRenderer(this, 88, 128);
        this.backSupport1.addBox(-16.0F, 0.0F, 0.0F, 3, 59, 1);
        this.backSupport1.setRotationPoint(5.5F, -37.0F, 13.0F);
        this.backSupport1.setTextureSize(256, 256);
        this.backSupport1.mirror = true;
        this.setRotation(this.backSupport1, 0.0F, 0.0F, 0.0F);
        this.bracketFeetFront = new ModelRenderer(this, 70, 100);
        this.bracketFeetFront.addBox(-9.0F, 17.0F, 0.0F, 18, 3, 1);
        this.bracketFeetFront.setRotationPoint(0.0F, 0.0F, -5.0F);
        this.bracketFeetFront.setTextureSize(256, 256);
        this.bracketFeetFront.mirror = true;
        this.setRotation(this.bracketFeetFront, 0.0F, 0.0F, 0.0F);
        this.bracketFeetBack = new ModelRenderer(this, 70, 100);
        this.bracketFeetBack.addBox(-9.0F, 17.0F, 0.0F, 18, 3, 1);
        this.bracketFeetBack.setRotationPoint(0.0F, 0.0F, 4.0F);
        this.bracketFeetBack.setTextureSize(256, 256);
        this.bracketFeetBack.mirror = true;
        this.setRotation(this.bracketFeetBack, 0.0F, 0.0F, 0.0F);
        this.bracketFeetRight = new ModelRenderer(this, 70, 104);
        this.bracketFeetRight.addBox(-9.0F, 17.0F, -4.0F, 1, 3, 8);
        this.bracketFeetRight.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.bracketFeetRight.setTextureSize(256, 256);
        this.bracketFeetRight.mirror = true;
        this.setRotation(this.bracketFeetRight, 0.0F, 0.0F, 0.0F);
        this.bracketFeetLeft = new ModelRenderer(this, 70, 104);
        this.bracketFeetLeft.addBox(8.0F, 17.0F, -4.0F, 1, 3, 8);
        this.bracketFeetLeft.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.bracketFeetLeft.setTextureSize(256, 256);
        this.bracketFeetLeft.mirror = true;
        this.setRotation(this.bracketFeetLeft, 0.0F, 0.0F, 0.0F);
        this.bracketFeetSupportRight = new ModelRenderer(this, 70, 115);
        this.bracketFeetSupportRight.addBox(-9.25F, 16.75F, -1.0F, 1, 9, 2);
        this.bracketFeetSupportRight.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.bracketFeetSupportRight.setTextureSize(256, 256);
        this.bracketFeetSupportRight.mirror = true;
        this.setRotation(this.bracketFeetSupportRight, 0.0F, 0.0F, 0.0F);
        this.bracketFeetSupportLeft = new ModelRenderer(this, 70, 115);
        this.bracketFeetSupportLeft.addBox(8.25F, 16.75F, -1.0F, 1, 9, 2);
        this.bracketFeetSupportLeft.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.bracketFeetSupportLeft.setTextureSize(256, 256);
        this.bracketFeetSupportLeft.mirror = true;
        this.setRotation(this.bracketFeetSupportLeft, 0.0F, 0.0F, 0.0F);
        this.bracketShoulderSupportL = new ModelRenderer(this, 70, 107);
        this.bracketShoulderSupportL.addBox(-0.5F, -1.0F, -19.0F, 1, 1, 19);
        this.bracketShoulderSupportL.setRotationPoint(7.0F, -15.0F, 14.0F);
        this.bracketShoulderSupportL.setTextureSize(256, 256);
        this.bracketShoulderSupportL.mirror = true;
        this.setRotation(this.bracketShoulderSupportL, 0.0F, 0.0F, 0.0F);
        this.bracketShoulderSupportL2 = new ModelRenderer(this, 78, 115);
        this.bracketShoulderSupportL2.addBox(-0.5F, -4.0F, -19.0F, 1, 4, 1);
        this.bracketShoulderSupportL2.setRotationPoint(7.0F, -15.0F, 14.0F);
        this.bracketShoulderSupportL2.setTextureSize(256, 256);
        this.bracketShoulderSupportL2.mirror = true;
        this.setRotation(this.bracketShoulderSupportL2, 0.0F, 0.0F, 0.0F);
        this.bracketShoulderSupportR = new ModelRenderer(this, 70, 107);
        this.bracketShoulderSupportR.addBox(-0.5F, -1.0F, -19.0F, 1, 1, 19);
        this.bracketShoulderSupportR.setRotationPoint(-7.0F, -15.0F, 14.0F);
        this.bracketShoulderSupportR.setTextureSize(256, 256);
        this.bracketShoulderSupportR.mirror = true;
        this.setRotation(this.bracketShoulderSupportR, 0.0F, 0.0F, 0.0F);
        this.bracketShoulderSupportR2 = new ModelRenderer(this, 78, 115);
        this.bracketShoulderSupportR2.addBox(-0.5F, -4.0F, -19.0F, 1, 4, 1);
        this.bracketShoulderSupportR2.setRotationPoint(-7.0F, -15.0F, 14.0F);
        this.bracketShoulderSupportR2.setTextureSize(256, 256);
        this.bracketShoulderSupportR2.mirror = true;
        this.setRotation(this.bracketShoulderSupportR2, 0.0F, 0.0F, 0.0F);
        this.headJackLeft = new ModelRenderer(this, 70, 127);
        this.headJackLeft.addBox(0.5F, -2.0F, -6.0F, 1, 1, 6);
        this.headJackLeft.setRotationPoint(0.0F, -27.0F, 15.0F);
        this.headJackLeft.setTextureSize(256, 256);
        this.headJackLeft.mirror = true;
        this.setRotation(this.headJackLeft, 0.0F, 0.0F, 0.0F);
        this.headJackTop = new ModelRenderer(this, 70, 134);
        this.headJackTop.addBox(-1.5F, -3.0F, -6.0F, 3, 1, 6);
        this.headJackTop.setRotationPoint(0.0F, -27.0F, 15.0F);
        this.headJackTop.setTextureSize(256, 256);
        this.headJackTop.mirror = true;
        this.setRotation(this.headJackTop, 0.0F, 0.0F, 0.0F);
        this.headJackBottom = new ModelRenderer(this, 70, 134);
        this.headJackBottom.addBox(-1.5F, -1.0F, -6.0F, 3, 1, 6);
        this.headJackBottom.setRotationPoint(0.0F, -27.0F, 15.0F);
        this.headJackBottom.setTextureSize(256, 256);
        this.headJackBottom.mirror = true;
        this.setRotation(this.headJackBottom, 0.0F, 0.0F, 0.0F);
        this.headJackRight = new ModelRenderer(this, 70, 127);
        this.headJackRight.addBox(-1.5F, -2.0F, -6.0F, 1, 1, 6);
        this.headJackRight.setRotationPoint(0.0F, -27.0F, 15.0F);
        this.headJackRight.setTextureSize(256, 256);
        this.headJackRight.mirror = true;
        this.setRotation(this.headJackRight, 0.0F, 0.0F, 0.0F);
        this.headJackCore = new ModelRenderer(this, 70, 141);
        this.headJackCore.addBox(-0.5F, -2.0F, -5.0F, 1, 1, 5);
        this.headJackCore.setRotationPoint(0.0F, -27.0F, 15.0F);
        this.headJackCore.setTextureSize(256, 256);
        this.headJackCore.mirror = true;
        this.setRotation(this.headJackCore, 0.0F, 0.0F, 0.0F);
        this.backWall = new ModelRenderer(this, 96, 128);
        this.backWall.addBox(-16.0F, 0.0F, 0.0F, 26, 59, 2);
        this.backWall.setRotationPoint(3.0F, -37.0F, 14.0F);
        this.backWall.setTextureSize(256, 256);
        this.backWall.mirror = true;
        this.setRotation(this.backWall, 0.0F, 0.0F, 0.0F);
        this.backSupport2 = new ModelRenderer(this, 88, 128);
        this.backSupport2.addBox(-16.0F, 0.0F, 0.0F, 3, 59, 1);
        this.backSupport2.setRotationPoint(11.5F, -37.0F, 13.0F);
        this.backSupport2.setTextureSize(256, 256);
        this.backSupport2.mirror = true;
        this.setRotation(this.backSupport2, 0.0F, 0.0F, 0.0F);
        this.backSupport3 = new ModelRenderer(this, 88, 128);
        this.backSupport3.addBox(-16.0F, 0.0F, 0.0F, 3, 59, 1);
        this.backSupport3.setRotationPoint(17.5F, -37.0F, 13.0F);
        this.backSupport3.setTextureSize(256, 256);
        this.backSupport3.mirror = true;
        this.setRotation(this.backSupport3, 0.0F, 0.0F, 0.0F);
        this.backSupport4 = new ModelRenderer(this, 88, 128);
        this.backSupport4.addBox(-16.0F, 0.0F, 0.0F, 3, 59, 1);
        this.backSupport4.setRotationPoint(23.5F, -37.0F, 13.0F);
        this.backSupport4.setTextureSize(256, 256);
        this.backSupport4.mirror = true;
        this.setRotation(this.backSupport4, 0.0F, 0.0F, 0.0F);
        this.indicatorBottom = new ModelRenderer(this, 0, 0);
        this.indicatorBottom.addBox(-2.5F, 7.0F, 0.3F, 5, 1, 1);
        this.indicatorBottom.setRotationPoint(10.5F, 16.0F, 12.0F);
        this.indicatorBottom.setTextureSize(256, 256);
        this.indicatorBottom.mirror = true;
        this.setRotation(this.indicatorBottom, -0.4833219F, 0.0F, 0.0F);
        this.indicatorTop = new ModelRenderer(this, 0, 0);
        this.indicatorTop.addBox(-2.5F, 0.0F, 0.3F, 5, 1, 1);
        this.indicatorTop.setRotationPoint(10.5F, 16.0F, 12.0F);
        this.indicatorTop.setTextureSize(256, 256);
        this.indicatorTop.mirror = true;
        this.setRotation(this.indicatorTop, -0.4833219F, 0.0F, 0.0F);
        this.indicatorRight = new ModelRenderer(this, 0, 0);
        this.indicatorRight.addBox(-2.5F, 1.0F, 0.3F, 1, 6, 1);
        this.indicatorRight.setRotationPoint(10.5F, 16.0F, 12.0F);
        this.indicatorRight.setTextureSize(256, 256);
        this.indicatorRight.mirror = true;
        this.setRotation(this.indicatorRight, -0.4833219F, 0.0F, 0.0F);
        this.indicatorLeft = new ModelRenderer(this, 0, 0);
        this.indicatorLeft.addBox(1.5F, 1.0F, 0.3F, 1, 6, 1);
        this.indicatorLeft.setRotationPoint(10.5F, 16.0F, 12.0F);
        this.indicatorLeft.setTextureSize(256, 256);
        this.indicatorLeft.mirror = true;
        this.setRotation(this.indicatorLeft, -0.4833219F, 0.0F, 0.0F);
        this.indicator2 = new ModelRenderer(this, 0, 9);
        this.indicator2.addBox(-2.5F, 1.0F, 0.5F, 5, 8, 1);
        this.indicator2.setRotationPoint(10.5F, 16.0F, 12.0F);
        this.indicator2.setTextureSize(256, 256);
        this.indicator2.mirror = true;
        this.setRotation(this.indicator2, -0.4833219F, 0.0F, 0.0F);
    }

    public void renderInternals(float prog, float f5) {
        GL11.glPushMatrix();
        float legClampProg = MathHelper.clamp_float(prog / 0.6F, 0.0F, 1.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glScalef(0.9375F, 0.9375F, 0.9375F);
        this.bracketFeetFront.rotationPointY = this.bracketFeetBack.rotationPointY = this.bracketFeetRight.rotationPointY = this.bracketFeetLeft.rotationPointY = this.bracketFeetSupportRight.rotationPointY = this.bracketFeetSupportLeft.rotationPointY = 6.0F
            - 6.0F * legClampProg;
        this.bracketFeetFront.render(f5);
        this.bracketFeetBack.render(f5);
        this.bracketFeetRight.render(f5);
        this.bracketFeetLeft.render(f5);
        this.bracketFeetSupportRight.render(f5);
        this.bracketFeetSupportLeft.render(f5);
        GL11.glPopMatrix();
        float armClampProg = MathHelper.clamp_float(prog / 0.4F, 0.0F, 1.0F);
        this.bracketShoulderSupportL.rotateAngleX = this.bracketShoulderSupportL2.rotateAngleX = (float) Math
            .toRadians(90.0) - (float) Math.toRadians(90.0) * armClampProg;
        this.bracketShoulderSupportR.rotateAngleX = this.bracketShoulderSupportR2.rotateAngleX = (float) Math
            .toRadians(90.0) - (float) Math.toRadians(90.0) * armClampProg;
        this.bracketShoulderSupportL.rotateAngleY = this.bracketShoulderSupportL2.rotateAngleY = (float) Math
            .toRadians(-2.0) * armClampProg;
        this.bracketShoulderSupportR.rotateAngleY = this.bracketShoulderSupportR2.rotateAngleY = (float) Math
            .toRadians(2.0) * armClampProg;
        this.bracketShoulderSupportL.renderWithRotation(f5);
        this.bracketShoulderSupportL2.renderWithRotation(f5);
        this.bracketShoulderSupportR.renderWithRotation(f5);
        this.bracketShoulderSupportR2.renderWithRotation(f5);
        float headClampProg = MathHelper.clamp_float((prog - 0.5F) / 0.3F, 0.0F, 1.0F);
        this.headJackLeft.rotateAngleX = this.headJackTop.rotateAngleX = this.headJackBottom.rotateAngleX = this.headJackRight.rotateAngleX = this.headJackCore.rotateAngleX = (float) Math
            .toRadians(90.0) - (float) Math.toRadians(90.0) * headClampProg;
        float headJackProg = MathHelper.clamp_float((prog - 0.8F) / 0.2F, 0.0F, 1.0F);
        this.headJackCore.rotationPointZ = 14.0F + -5.0F * headJackProg;
        this.headJackLeft.render(f5);
        this.headJackTop.render(f5);
        this.headJackBottom.render(f5);
        this.headJackRight.render(f5);
        this.headJackCore.render(f5);
        this.indicatorBottom.render(f5);
        this.indicatorTop.render(f5);
        this.indicatorRight.render(f5);
        this.indicatorLeft.render(f5);
        if (this.powered) {
            if (this.isHomeUnit) {
                GL11.glColor4f(0.0F, 1.0F, 1.0F, 1.0F);
            } else {
                GL11.glColor4f(0.0F, 1.0F, 0.0F, 1.0F);
            }
        } else {
            GL11.glColor4f(1.0F, 0.0F, 0.0F, 1.0F);
        }

        this.indicator2.render(f5);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public void render(float prog, float f5, boolean alpha) {
        if (!alpha) {
            this.base.render(f5);
            this.ceiling.render(f5);
            this.baseSkirtBack.render(f5);
            this.ceilingSkirtBack.render(f5);
            this.baseSkirtLeft.render(f5);
            this.baseSkirtRight.render(f5);
            this.ceilingSkirtRight.render(f5);
            this.ceilingSkirtLeft.render(f5);
            this.backSupport1.render(f5);
            this.backSupport2.render(f5);
            this.backSupport3.render(f5);
            this.backSupport4.render(f5);
            this.backPillarRight.render(f5);
            this.backPillarLeft.render(f5);
            this.baseSkirtFront.render(f5);
            this.ceilingSkirtFront.render(f5);
            this.frontPillarRight.render(f5);
            this.frontPillarLeft.render(f5);
        }

        this.backWall.render(f5);
        this.sideWallLeft.render(f5);
        this.sideWallRight.render(f5);
        this.renderDoors(prog, f5);
    }
}
