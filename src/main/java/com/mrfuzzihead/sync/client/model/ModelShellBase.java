package com.mrfuzzihead.sync.client.model;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.MathHelper;

/**
 * Shared shell frame for {@link ModelShellConstructor} and {@link ModelShellStorage}.
 * <p>
 * Both shells build the same cuboid frame: a base, a ceiling, six skirts, four pillars, two side walls and the two
 * sliding doors. The renderers are declared here so subclasses keep referring to them by the same names, the frame
 * construction lives in {@link #buildFrame()} and the door animation lives in {@link #renderDoors(float, float)}.
 * </p>
 */
public abstract class ModelShellBase extends ModelBase {

    public ModelRenderer base;
    public ModelRenderer ceiling;
    public ModelRenderer baseSkirtBack;
    public ModelRenderer ceilingSkirtBack;
    public ModelRenderer baseSkirtLeft;
    public ModelRenderer baseSkirtRight;
    public ModelRenderer ceilingSkirtRight;
    public ModelRenderer ceilingSkirtLeft;
    public ModelRenderer backPillarRight;
    public ModelRenderer backPillarLeft;
    public ModelRenderer sideWallLeft;
    public ModelRenderer sideWallRight;
    public ModelRenderer baseSkirtFront;
    public ModelRenderer ceilingSkirtFront;
    public ModelRenderer frontPillarRight;
    public ModelRenderer frontPillarLeft;
    public ModelRenderer doorRight;
    public ModelRenderer doorLeft;

    /** Builds the frame cuboids shared by every shell. Call once from the subclass constructor. */
    protected final void buildFrame() {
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
    }

    /** Applies the swing/retract animation to both doors and draws them. */
    protected final void renderDoors(float doorProg, float f5) {
        float retractProg = MathHelper.clamp_float(doorProg / 0.4F, 0.0F, 1.0F);
        float swingProg = MathHelper.clamp_float((doorProg - 0.3F) / 0.4F, 0.0F, 1.0F);
        this.doorLeft.rotateAngleY = (float) Math.toRadians(-90.0) - (float) Math.toRadians(-90.0) * swingProg;
        this.doorRight.rotateAngleY = (float) Math.toRadians(90.0) - (float) Math.toRadians(90.0) * swingProg;
        this.doorLeft.rotationPointZ = this.doorRight.rotationPointZ = -1.0F + -14.0F * retractProg;
        this.doorRight.render(f5);
        this.doorLeft.render(f5);
    }

    protected final void setRotation(ModelRenderer model, float x, float y, float z) {
        model.rotateAngleX = x;
        model.rotateAngleY = y;
        model.rotateAngleZ = z;
    }
}
