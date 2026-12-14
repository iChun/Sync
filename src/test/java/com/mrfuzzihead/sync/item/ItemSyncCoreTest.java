package com.mrfuzzihead.sync.item;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

import org.junit.Test;

import com.mrfuzzihead.sync.common.item.ItemSyncCore;

/**
 * Wiring tests for the Sync Core item that is used as a crafting ingredient.
 */
public class ItemSyncCoreTest {

    @Test
    public void constructorLeavesNamingToTheModProxy() {
        ItemSyncCore syncCore = new ItemSyncCore();

        assertEquals("item.null", syncCore.getUnlocalizedName());
        assertNull(syncCore.getCreativeTab());
        assertEquals(64, syncCore.getItemStackLimit());
    }

    @Test
    public void proxyWiringSetsNameAndCreativeTab() {
        CreativeTabs tab = CreativeTabs.tabBlock;
        ItemSyncCore syncCore = new ItemSyncCore();
        syncCore.setUnlocalizedName("Sync_SyncCore");
        syncCore.setCreativeTab(tab);

        assertEquals("item.Sync_SyncCore", syncCore.getUnlocalizedName());
        assertEquals("item.Sync_SyncCore", syncCore.getUnlocalizedName(new ItemStack(syncCore)));
        assertEquals(tab, syncCore.getCreativeTab());
        assertEquals("item.Sync_SyncCore", syncCore.getUnlocalizedName(new ItemStack(syncCore, 8)));
        // REF-21: the class is the Sync core; only the Java name changed, never the item identity.
        assertEquals(
            ItemSyncCore.class,
            new ItemStack(syncCore).getItem()
                .getClass());
    }

    @Test
    public void registerIconsUsesTheSyncCoreTexture() {
        ItemSyncCore syncCore = new ItemSyncCore();
        IIconRegister register = mock(IIconRegister.class);

        syncCore.registerIcons(register);

        verify(register).registerIcon("sync:syncCore");
    }
}
