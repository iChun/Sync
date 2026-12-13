package com.mrfuzzihead.sync.client.core;

import net.minecraftforge.client.MinecraftForgeClient;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.client.render.RenderBlockPlacerItem;
import com.mrfuzzihead.sync.client.render.RenderShellDestruction;
import com.mrfuzzihead.sync.client.render.TileRendererDualVertical;
import com.mrfuzzihead.sync.client.render.TileRendererTreadmill;
import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;

public class ClientProxy extends CommonProxy {

    @Override
    public void initMod() {
        super.initMod();
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityDualVertical.class, new TileRendererDualVertical());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityTreadmill.class, new TileRendererTreadmill());
        MinecraftForgeClient.registerItemRenderer(Sync.itemBlockPlacer, new RenderBlockPlacerItem());
        RenderingRegistry.registerEntityRenderingHandler(EntityShellDestruction.class, new RenderShellDestruction());
    }

    @Override
    public void initTickHandlers() {
        super.initTickHandlers();
        this.tickHandlerClient = new TickHandlerClient();
        FMLCommonHandler.instance()
            .bus()
            .register(this.tickHandlerClient);
    }
}
