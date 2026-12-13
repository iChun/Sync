package com.mrfuzzihead.sync.common.core;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.mrfuzzihead.sync.client.core.TickHandlerClient;
import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.creativetab.CreativeTabSync;
import com.mrfuzzihead.sync.common.item.ItemPlaceholder;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.registry.GameRegistry;
import ichun.common.core.network.ChannelHandler;

public class CommonProxy {

    public TickHandlerClient tickHandlerClient;

    public void initMod() {
        Sync.creativeTabSync = new CreativeTabSync();
        Sync.blockDualVertical = new BlockDualVertical().setLightLevel(0.5F)
            .setHardness(2.0F)
            .setBlockName("Sync_ShellConstructor");
        Sync.itemBlockPlacer = new ItemSyncBlockPlacer().setFull3D()
            .setUnlocalizedName("Sync_BlockPlacer")
            .setCreativeTab(Sync.creativeTabSync);
        Sync.itemPlaceholder = new ItemPlaceholder().setUnlocalizedName("Sync_SyncCore")
            .setCreativeTab(Sync.creativeTabSync);
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, 0),
            new Object[] { "OCO", "GGG", "ORO", 'O', Blocks.obsidian, 'C', Sync.itemPlaceholder, 'G', Blocks.glass_pane,
                'R', Items.redstone });
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, 1),
            new Object[] { "OCO", "GIG", "OPO", 'O', Blocks.obsidian, 'C', Sync.itemPlaceholder, 'G', Blocks.glass_pane,
                'R', Items.redstone, 'I', Blocks.iron_block, 'P', Blocks.heavy_weighted_pressure_plate });
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, 2),
            new Object[] { "  D", "CCI", "OOR", 'O', Blocks.obsidian, 'C', new ItemStack(Blocks.carpet, 1, 15), 'I',
                Blocks.iron_bars, 'D', Blocks.daylight_detector, 'R', Items.redstone });
        GameRegistry.registerBlock(Sync.blockDualVertical, "Sync_ShellConstructor");
        GameRegistry.registerItem(Sync.itemBlockPlacer, "Sync_BlockPlacer");
        GameRegistry.registerItem(Sync.itemPlaceholder, "Sync_ItemPlaceholder");
        GameRegistry.registerTileEntity(TileEntityShellConstructor.class, "Sync_TEShellConstructor");
        GameRegistry.registerTileEntity(TileEntityShellStorage.class, "Sync_TEShellStorage");
        GameRegistry.registerTileEntity(TileEntityTreadmill.class, "Sync_TETreadmill");
        Sync.channels = ChannelHandler.getChannelHandlers(
            "Sync",
            new Class[] { PacketSyncRequest.class, PacketZoomCamera.class, PacketPlayerDeath.class,
                PacketUpdatePlayerOnZoomFinish.class, PacketPlayerEnterStorage.class, PacketShellDeath.class,
                PacketSession.class, PacketClearShellList.class, PacketShellState.class, PacketNBT.class });
    }

    public void initTickHandlers() {}
}
