package com.mrfuzzihead.sync.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.mrfuzzihead.sync.client.model.ModelShellConstructor;
import com.mrfuzzihead.sync.client.model.ModelShellStorage;
import com.mrfuzzihead.sync.client.model.ModelTreadmill;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;

public class RenderBlockPlacerItem implements IItemRenderer {

    private ModelShellConstructor modelConstructor = new ModelShellConstructor();
    private ModelShellStorage modelStorage = new ModelShellStorage();
    private ModelTreadmill modelTreadmill = new ModelTreadmill();

    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        switch (type) {
            case ENTITY:
            case EQUIPPED_FIRST_PERSON:
            case EQUIPPED:
            case INVENTORY:
                return true;
            default:
                return false;
        }
    }

    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        switch (helper) {
            case ENTITY_ROTATION:
            case ENTITY_BOBBING:
                return true;
            default:
                return false;
        }
    }

    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        boolean isFirstPerson = false;
        int renderType = 0;
        switch (type) {
            case ENTITY:
                renderType = 2;
            case INVENTORY:
                if (renderType == 0) {
                    renderType = 1;
                }
            case EQUIPPED_FIRST_PERSON:
                if (renderType == 0) {
                    isFirstPerson = true;
                }
            case EQUIPPED:
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glPushMatrix();
                GL11.glEnable(3042);
                GL11.glBlendFunc(770, 771);
                GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                float scale = (renderType == 1 ? 6.2F : (renderType == 2 ? 0.3F : 0.55F)) * 0.5F;
                if (renderType == 0) {
                    GL11.glScalef(scale, scale, scale);
                    GL11.glRotatef(15.0F, 0.0F, 0.0F, 1.0F);
                    GL11.glTranslatef(-3.0F, 1.0F, 0.0F);
                    if (!isFirstPerson) {
                        float scale1 = 0.33F;
                        GL11.glTranslatef(-0.1F, -2.0F, 0.0F);
                        GL11.glRotatef(-135.0F, 1.0F, 0.0F, 0.0F);
                        GL11.glScalef(scale1, scale1, scale1);
                        GL11.glRotatef(-7.5F, 0.0F, 1.0F, 0.0F);
                        GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
                        GL11.glRotatef(10.0F, 1.0F, 0.0F, 1.0F);
                    }
                } else if (renderType == 1) {
                    GL11.glScalef(-scale, -scale, -scale);
                    GL11.glRotatef(35.0F, 1.0F, 0.0F, 0.0F);
                    GL11.glRotatef(-50.0F, 0.0F, 1.0F, 0.0F);
                    GL11.glTranslatef(3.08F, 5.1F, -0.4F);
                } else if (renderType == 2) {
                    GL11.glTranslatef(0.0F, -0.1F, 0.0F);
                    GL11.glScalef(scale, scale, scale);
                }

                switch (item.getItemDamage()) {
                    case BlockDualVertical.META_SHELL_CONSTRUCTOR:
                        Minecraft.getMinecraft()
                            .getTextureManager()
                            .bindTexture(TileRendererDualVertical.txShellConstructor);
                        this.modelConstructor.render(1.0F, 0.0625F, false);
                        Minecraft.getMinecraft()
                            .getTextureManager()
                            .bindTexture(TileRendererDualVertical.txShellConstructorAlpha);
                        this.modelConstructor.render(1.0F, 0.0625F, true);
                        break;
                    case BlockDualVertical.META_SHELL_STORAGE:
                        Minecraft.getMinecraft()
                            .getTextureManager()
                            .bindTexture(TileRendererDualVertical.txShellStorage);
                        this.modelStorage.render(1.0F, 0.0625F, false);
                        Minecraft.getMinecraft()
                            .getTextureManager()
                            .bindTexture(TileRendererDualVertical.txShellStorageAlpha);
                        this.modelStorage.render(1.0F, 0.0625F, true);
                        break;
                    case BlockDualVertical.META_TREADMILL:
                        if (renderType == 0) {
                            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                            GL11.glTranslatef(0.0F, -2.5F, 0.0F);
                            if (!isFirstPerson) {
                                GL11.glTranslatef(0.0F, 0.6F, 0.0F);
                            }
                        } else if (renderType == 1) {
                            GL11.glTranslatef(1.5F, 0.8F, 0.0F);
                        }

                        Minecraft.getMinecraft()
                            .getTextureManager()
                            .bindTexture(TileRendererTreadmill.txTreadmill);
                        this.modelTreadmill.render(0.0625F);
                }

                GL11.glDisable(3042);
                GL11.glPopMatrix();
        }
    }
}
