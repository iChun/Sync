package com.mrfuzzihead.sync.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.mrfuzzihead.sync.client.model.ModelTreadmill;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

public class TileRendererTreadmill extends TileEntitySpecialRenderer {

    public static final ResourceLocation txTreadmill = new ResourceLocation("sync", "textures/model/treadmill.png");
    public ModelTreadmill modelTreadmill = new ModelTreadmill();

    public void renderTreadmill(TileEntityTreadmill tm, double d, double d1, double d2, float f) {
        if (!tm.back) {
            GL11.glPushMatrix();
            GL11.glTranslated(d + 0.5, d1 + 0.75, d2 + 0.5);
            GL11.glScalef(-0.5F, -0.5F, 0.5F);
            GL11.glRotatef(tm.face * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            Minecraft.getMinecraft().renderEngine.bindTexture(txTreadmill);
            this.modelTreadmill.render(0.0625F);
            if (tm.latchedEnt != null) {
                tm.latchedEnt.prevRenderYawOffset = tm.latchedEnt.renderYawOffset = (tm.face - 2) * 90.0F;
                tm.latchedEnt.limbSwingAmount = 1.5F
                    + 3.5F * MathHelper.clamp_float(tm.timeRunning / 12000.0F, 0.0F, 1.0F);
            }

            GL11.glDisable(3042);
            GL11.glPopMatrix();
        }
    }

    public void renderTileEntityAt(TileEntity tileentity, double d0, double d1, double d2, float f) {
        this.renderTreadmill((TileEntityTreadmill) tileentity, d0, d1, d2, f);
    }
}
