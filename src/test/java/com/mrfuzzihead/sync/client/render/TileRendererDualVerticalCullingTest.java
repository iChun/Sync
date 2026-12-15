package com.mrfuzzihead.sync.client.render;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.World;

import org.junit.After;
import org.junit.Test;
import org.lwjgl.opengl.GL11;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import ichun.common.core.config.Config;

/**
 * Regression guard for the shell frame's z-fighting: pass 0 must leave face culling enabled. The frame is built from
 * touching cuboids whose shared seam faces are coplanar (one front-facing, one back-facing); with culling disabled both
 * are rasterized at the same depth and the corners shimmer, which is what the in-game screenshots showed.
 */
public class TileRendererDualVerticalCullingTest {

    private Config previousConfig;
    private int previousRenderPass;

    @After
    public void restoreGlobals() {
        Sync.config = this.previousConfig;
        BlockDualVertical.renderPass = this.previousRenderPass;
    }

    @Test
    public void shellFramePassKeepsBackfaceCullingEnabled() throws Exception {
        this.previousConfig = Sync.config;
        this.previousRenderPass = BlockDualVertical.renderPass;
        Sync.config = mock(Config.class);
        when(Sync.config.getSessionInt(anyString())).thenReturn(100);
        BlockDualVertical.renderPass = 0;

        Minecraft minecraft = mock(Minecraft.class);
        setField(Minecraft.class, minecraft, "renderEngine", mock(TextureManager.class));
        World world = mock(World.class);

        TileEntityShellConstructor constructor = mock(TileEntityShellConstructor.class);
        constructor.setWorldObj(world);
        constructor.face = 0;
        when(constructor.getPlayerName()).thenReturn("");
        when(constructor.isPowered()).thenReturn(false);
        when(constructor.powerAmount()).thenReturn(0.0F);

        TileEntityShellStorage storage = mock(TileEntityShellStorage.class);
        storage.setWorldObj(world);
        storage.face = 0;
        when(storage.getName()).thenReturn("");
        when(storage.isPowered()).thenReturn(false);

        TileRendererDualVertical renderer = new TileRendererDualVertical();
        try (MockedStatic<GL11> gl = Mockito.mockStatic(GL11.class);
            MockedStatic<Minecraft> minecraftStatic = Mockito.mockStatic(Minecraft.class)) {
            minecraftStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            renderer.renderDualVertical(constructor, 0.0, 0.0, 0.0, 0.0F);
            renderer.renderDualVertical(storage, 0.0, 0.0, 0.0, 0.0F);

            gl.verify(() -> GL11.glDisable(2884), Mockito.never());
            gl.verify(() -> GL11.glEnable(2884), Mockito.never());
        }
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
