package com.mrfuzzihead.sync.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.client.model.ModelShellConstructor;
import com.mrfuzzihead.sync.client.model.ModelShellStorage;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.MorphCompat;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import ichun.common.core.util.EventCalendar;

public class TileRendererDualVertical extends TileEntitySpecialRenderer {

    public static final ResourceLocation txShellConstructor = new ResourceLocation(
        "sync",
        "textures/model/shellConstructor.png");
    public static final ResourceLocation txShellStorage = new ResourceLocation(
        "sync",
        "textures/model/shellStorage.png");
    public static final ResourceLocation txShellConstructorAlpha = new ResourceLocation(
        "sync",
        "textures/model/shellConstructorAlpha.png");
    public static final ResourceLocation txShellStorageAlpha = new ResourceLocation(
        "sync",
        "textures/model/shellStorageAlpha.png");
    public ModelShellConstructor modelConstructor = new ModelShellConstructor();
    public ModelShellStorage modelStorage = new ModelShellStorage();

    public void renderDualVertical(TileEntityDualVertical dv, double d, double d1, double d2, float f) {
        if (!dv.top) {
            GL11.glPushMatrix();
            GL11.glTranslated(d + 0.5, d1 + 0.75, d2 + 0.5);
            GL11.glScalef(-0.5F, -0.5F, 0.5F);
            GL11.glRotatef(dv.face * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            ResourceLocation rl = dv.locationSkin;
            if (rl == null) {
                rl = AbstractClientPlayer.locationStevePng;
            }

            if (dv instanceof TileEntityShellConstructor) {
                TileEntityShellConstructor sc = (TileEntityShellConstructor) dv;
                float doorProg = MathHelper.clamp_float(
                    40 - sc.doorTime
                        + (sc.doorOpen && sc.doorTime < 40 ? -f : (!sc.doorOpen && sc.doorTime > 0 ? f : 0.0F)),
                    0.0F,
                    40.0F) / 40.0F;
                if (BlockDualVertical.renderPass == 0) {
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellConstructor);
                    float prog = Sync.config.getSessionInt("shellConstructionPowerRequirement") > 0
                        ? MathHelper.clamp_float(
                            sc.constructionProgress + (sc.isPowered() ? f * sc.powerAmount() : 0.0F),
                            0.0F,
                            Sync.config.getSessionInt("shellConstructionPowerRequirement"))
                            / Sync.config.getSessionInt("shellConstructionPowerRequirement")
                        : 1.0F;
                    this.modelConstructor.rand.setSeed(
                        sc.getPlayerName()
                            .hashCode());
                    this.modelConstructor.txBiped = rl;
                    this.modelConstructor.renderConstructionProgress(
                        prog,
                        0.0625F,
                        true,
                        !sc.getPlayerName()
                            .equalsIgnoreCase(""));
                    // Backface culling stays enabled: the frame is built from closed cuboids whose touching faces are
                    // coplanar; drawing both sides makes those seams z-fight (the alpha pass renders the glass
                    // overlay).
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellConstructor);
                    this.modelConstructor.render(doorProg, 0.0625F, false);
                } else {
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellConstructorAlpha);
                    this.modelConstructor.render(doorProg, 0.0625F, true);
                }
            } else if (dv instanceof TileEntityShellStorage) {
                TileEntityShellStorage ss = (TileEntityShellStorage) dv;
                float prog = MathHelper.clamp_float(40 - ss.occupationTime + (ss.syncing ? f : 0.0F), 0.0F, 40.0F)
                    / 40.0F;
                if (!ss.syncing && !ss.vacating) {
                    prog = 0.0F;
                }

                if (ss.vacating) {
                    prog = 1.0F - prog;
                }

                if (BlockDualVertical.renderPass == 0) {
                    this.modelStorage.txBiped = rl;
                    if (ss.playerInstance != null && ss.syncing) {
                        if (Sync.hasMorphMod) {
                            MorphCompat.allowNextPlayerRender();
                        }

                        GL11.glPushMatrix();
                        GL11.glScalef(-2.0F, -2.0F, 2.0F);
                        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                        ss.playerInstance.getDataWatcher()
                            .updateObject(
                                16,
                                (byte) (ss.playerInstance.getDataWatcher()
                                    .getWatchableObjectByte(16) | 2));
                        ss.playerInstance.ticksExisted = 35;
                        ss.playerInstance.prevRotationPitch = ss.playerInstance.rotationPitch;
                        int randSeed = Minecraft.getMinecraft().thePlayer.ticksExisted
                            - Minecraft.getMinecraft().thePlayer.ticksExisted % 100;
                        ss.playerInstance.getRNG()
                            .setSeed(randSeed);
                        if ((Minecraft.getMinecraft().thePlayer.getCommandSenderName()
                            .equalsIgnoreCase("direwolf20")
                            || Minecraft.getMinecraft().thePlayer.getCommandSenderName()
                                .equalsIgnoreCase("soaryn")
                            || EventCalendar.isNewYear()
                            || EventCalendar.isAFDay()
                            || EventCalendar.isHalloween()
                            || EventCalendar.isChristmas())
                            && ss.playerInstance.getRNG()
                                .nextFloat() < 0.5F) {
                            ss.playerInstance.prevRotationYawHead = ss.playerInstance.rotationYawHead = ss.playerInstance.rotationYaw
                                + 90.0F;
                            ss.playerInstance.setPosition(ss.xCoord + 0.5, ss.yCoord + 0.0, ss.zCoord + 0.5);
                            this.faceEntity(ss.playerInstance, Minecraft.getMinecraft().thePlayer, 0.5F, 0.5F);
                        } else {
                            ss.playerInstance.prevRotationYaw = ss.playerInstance.rotationYaw = ss.playerInstance.prevRotationYawHead = ss.playerInstance.rotationYawHead = 0.0F;
                            ss.playerInstance.rotationPitch = MathHelper
                                .clamp_float((float) Math.pow(prog, 2.0) * 3.1F, 0.0F, 1.0F)
                                * (ss.playerInstance.getCurrentArmor(3) == null ? 15.0F : 5.0F);
                        }

                        ss.playerInstance.setPosition(0.0, 500.0, 0.0);
                        ItemStack is = ss.playerInstance.getCurrentEquippedItem();
                        ss.playerInstance.setCurrentItemOrArmor(0, null);
                        Sync.proxy.tickHandlerClient.forceRender = true;
                        RenderManager.instance.getEntityRenderObject(ss.playerInstance)
                            .doRender(ss.playerInstance, 0.0, -0.72, 0.0, 1.0F, f);
                        Sync.proxy.tickHandlerClient.forceRender = false;
                        ss.playerInstance.setCurrentItemOrArmor(0, is);
                        GL11.glPopMatrix();
                    }

                    GL11.glEnable(3042);
                    GL11.glBlendFunc(770, 771);
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellStorage);
                    this.modelStorage.powered = ss.isPowered();
                    this.modelStorage.isHomeUnit = ss.isHomeUnit;
                    this.modelStorage.renderInternals(prog, 0.0625F);
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellStorage);
                    this.modelStorage.render(prog, 0.0625F, false);
                } else {
                    Minecraft.getMinecraft().renderEngine.bindTexture(txShellStorageAlpha);
                    this.modelStorage.render(prog, 0.0625F, true);
                    if (!ss.getName()
                        .equalsIgnoreCase("")) {
                        FontRenderer fontrenderer = this.func_147498_b();
                        float ff = 1.6F;
                        float f1 = 0.016666668F * ff;
                        GL11.glPushMatrix();
                        GL11.glTranslatef(0.0F, -2.475F, -1.01F);
                        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
                        GL11.glScalef(f1, f1, f1);
                        GL11.glDisable(2896);
                        GL11.glDepthMask(false);
                        GL11.glEnable(3042);
                        GL11.glBlendFunc(770, 771);
                        Tessellator tessellator = Tessellator.instance;
                        byte b0 = 0;
                        GL11.glDisable(3553);
                        tessellator.startDrawingQuads();
                        int j = fontrenderer.getStringWidth(ss.getName()) / 2;
                        tessellator.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.25F);
                        tessellator.addVertex(-j - 1, -1 + b0, 0.0);
                        tessellator.addVertex(-j - 1, 8 + b0, 0.0);
                        tessellator.addVertex(j + 1, 8 + b0, 0.0);
                        tessellator.addVertex(j + 1, -1 + b0, 0.0);
                        tessellator.draw();
                        GL11.glEnable(3553);
                        GL11.glDepthMask(true);
                        fontrenderer.drawString(ss.getName(), -fontrenderer.getStringWidth(ss.getName()) / 2, b0, -1);
                        GL11.glEnable(2896);
                        GL11.glDisable(3042);
                        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                        GL11.glPopMatrix();
                    }
                }
            }

            GL11.glDisable(3042);
            GL11.glPopMatrix();
        }
    }

    public void faceEntity(Entity ent, Entity par1Entity, float par2, float par3) {
        double d0 = par1Entity.posX - ent.posX;
        double d1 = par1Entity.posZ - ent.posZ;
        double d2;
        if (par1Entity instanceof EntityLivingBase) {
            EntityLivingBase entitylivingbase = (EntityLivingBase) par1Entity;
            d2 = entitylivingbase.posY + entitylivingbase.getEyeHeight() - (ent.posY + ent.getEyeHeight());
        } else {
            d2 = (par1Entity.boundingBox.minY + par1Entity.boundingBox.maxY) / 2.0 - (ent.posY + ent.getEyeHeight());
        }

        double d3 = MathHelper.sqrt_double(d0 * d0 + d1 * d1);
        float f2 = (float) (Math.atan2(d1, d0) * 180.0 / Math.PI) - 90.0F;
        float f3 = (float) (-(Math.atan2(d2, d3) * 180.0 / Math.PI));
        ent.rotationPitch = this.updateRotation(ent.rotationPitch, f3, par3);
        ent.rotationYaw = this.updateRotation(ent.rotationYaw, f2, par2);
    }

    private float updateRotation(float par1, float par2, float par3) {
        float f3 = MathHelper.wrapAngleTo180_float(par2 - par1);
        if (f3 > par3) {
            f3 = par3;
        }

        if (f3 < -par3) {
            f3 = -par3;
        }

        return par1 + f3;
    }

    public void renderTileEntityAt(TileEntity tileentity, double d0, double d1, double d2, float f) {
        this.renderDualVertical((TileEntityDualVertical) tileentity, d0, d1, d2, f);
    }
}
