package com.mrfuzzihead.sync.common.core;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.client.core.TickHandlerClient;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.creativetab.CreativeTabSync;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.item.ItemSyncCore;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.packet.PacketSyncConfirm;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.registry.GameRegistry;
import ichun.common.core.network.ChannelHandler;

public class CommonProxy {

    // DO NOT RENAME - save/registry identifier. These strings are written into world saves and
    // matched by Forge against existing worlds; changing any value orphans existing blocks, items
    // and tile entities. The values are pinned by CommonProxyTest.registryNamesAreFrozen.
    public static final String BLOCK_NAME = "Sync_ShellConstructor";
    public static final String ITEM_BLOCK_PLACER = "Sync_BlockPlacer";
    public static final String ITEM_PLACEHOLDER = "Sync_ItemPlaceholder";
    public static final String TE_SHELL_CONSTRUCTOR = "Sync_TEShellConstructor";
    public static final String TE_SHELL_STORAGE = "Sync_TEShellStorage";
    public static final String TE_TREADMILL = "Sync_TETreadmill";
    /** Mod network channel name; part of the on-the-wire handshake and of saved channel registrations. */
    public static final String NETWORK_CHANNEL = "Sync";

    public TickHandlerClient tickHandlerClient;

    public void initMod() {
        Sync.creativeTabSync = new CreativeTabSync();
        Sync.blockDualVertical = new BlockDualVertical().setLightLevel(0.5F)
            .setHardness(2.0F)
            .setBlockName("Sync_ShellConstructor");
        Sync.itemBlockPlacer = new ItemSyncBlockPlacer().setFull3D()
            .setUnlocalizedName("Sync_BlockPlacer")
            .setCreativeTab(Sync.creativeTabSync);
        Sync.itemSyncCore = new ItemSyncCore().setUnlocalizedName("Sync_SyncCore")
            .setCreativeTab(Sync.creativeTabSync);
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, BlockDualVertical.META_SHELL_CONSTRUCTOR),
            new Object[] { "OCO", "GGG", "ORO", 'O', Blocks.obsidian, 'C', Sync.itemSyncCore, 'G', Blocks.glass_pane,
                'R', Items.redstone });
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, BlockDualVertical.META_SHELL_STORAGE),
            new Object[] { "OCO", "GIG", "OPO", 'O', Blocks.obsidian, 'C', Sync.itemSyncCore, 'G', Blocks.glass_pane,
                'R', Items.redstone, 'I', Blocks.iron_block, 'P', Blocks.heavy_weighted_pressure_plate });
        GameRegistry.addRecipe(
            new ItemStack(Sync.itemBlockPlacer, 1, BlockDualVertical.META_TREADMILL),
            new Object[] { "  D", "CCI", "OOR", 'O', Blocks.obsidian, 'C', new ItemStack(Blocks.carpet, 1, 15), 'I',
                Blocks.iron_bars, 'D', Blocks.daylight_detector, 'R', Items.redstone });
        GameRegistry.registerBlock(Sync.blockDualVertical, BLOCK_NAME);
        GameRegistry.registerItem(Sync.itemBlockPlacer, ITEM_BLOCK_PLACER);
        GameRegistry.registerItem(Sync.itemSyncCore, ITEM_PLACEHOLDER);
        GameRegistry.registerTileEntity(TileEntityShellConstructor.class, TE_SHELL_CONSTRUCTOR);
        GameRegistry.registerTileEntity(TileEntityShellStorage.class, TE_SHELL_STORAGE);
        GameRegistry.registerTileEntity(TileEntityTreadmill.class, TE_TREADMILL);
        // ARCH-7 / DO NOT REORDER: the packet discriminator id written to the wire is the INDEX of
        // each class in this array. Appending a new packet at the end is safe; inserting, removing or
        // reordering any entry renumbers the protocol and breaks compatibility with existing clients
        // and worlds (matching mod versions do not protect existing worlds). The order is pinned by
        // CommonProxyTest.packetDiscriminatorOrderIsFrozen.
        Sync.channels = ChannelHandler.getChannelHandlers(
            NETWORK_CHANNEL,
            new Class[] { PacketSyncRequest.class, PacketZoomCamera.class, PacketPlayerDeath.class,
                PacketUpdatePlayerOnZoomFinish.class, PacketPlayerEnterStorage.class, PacketShellDeath.class,
                PacketSession.class, PacketClearShellList.class, PacketShellState.class, PacketNBT.class,
                PacketShellList.class, PacketSyncConfirm.class });
    }

    public void initTickHandlers() {}
}
