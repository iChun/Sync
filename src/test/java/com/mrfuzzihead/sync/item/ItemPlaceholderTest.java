package com.mrfuzzihead.sync.item;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;

import org.junit.Test;

import com.mrfuzzihead.sync.common.item.ItemPlaceholder;

/**
 * Wiring tests for the Sync core placeholder item that is used as a crafting ingredient.
 */
public class ItemPlaceholderTest {

    @Test
    public void constructorLeavesNamingToTheModProxy() {
        ItemPlaceholder placeholder = new ItemPlaceholder();

        assertEquals("item.null", placeholder.getUnlocalizedName());
        assertNull(placeholder.getCreativeTab());
        assertEquals(64, placeholder.getItemStackLimit());
    }

    @Test
    public void proxyWiringSetsNameAndCreativeTab() {
        CreativeTabs tab = CreativeTabs.tabBlock;
        ItemPlaceholder placeholder = new ItemPlaceholder();
        placeholder.setUnlocalizedName("Sync_SyncCore");
        placeholder.setCreativeTab(tab);

        assertEquals("item.Sync_SyncCore", placeholder.getUnlocalizedName());
        assertEquals("item.Sync_SyncCore", placeholder.getUnlocalizedName(new ItemStack(placeholder)));
        assertEquals(tab, placeholder.getCreativeTab());
        assertEquals("item.Sync_SyncCore", placeholder.getUnlocalizedName(new ItemStack(placeholder, 8)));
    }

    @Test
    public void registerIconsUsesTheSyncCoreTexture() {
        ItemPlaceholder placeholder = new ItemPlaceholder();
        IIconRegister register = mock(IIconRegister.class);

        placeholder.registerIcons(register);

        verify(register).registerIcon("sync:syncCore");
    }
}
