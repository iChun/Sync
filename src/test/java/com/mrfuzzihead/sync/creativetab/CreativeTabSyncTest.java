package com.mrfuzzihead.sync.creativetab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import net.minecraft.item.Item;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.creativetab.CreativeTabSync;

/**
 * Verifies the Sync creative tab wiring: label, translated label and the icon stack that points at the Sync core
 * item.
 */
public class CreativeTabSyncTest {

    private Item placeholder;

    @Before
    public void setUp() {
        placeholder = mock(Item.class);
        Sync.itemPlaceholder = placeholder;
    }

    @After
    public void tearDown() {
        Sync.itemPlaceholder = null;
    }

    @Test
    public void tabUsesSyncLabelAndTranslationPrefix() {
        CreativeTabSync tab = new CreativeTabSync();

        assertEquals("sync", tab.getTabLabel());
        assertEquals("itemGroup.sync", tab.getTranslatedTabLabel());
    }

    @Test
    public void tabIsRegisteredInCreativeTabArray() {
        CreativeTabSync tab = new CreativeTabSync();

        assertTrue("tab index should be assigned by CreativeTabs", tab.getTabIndex() >= 0);
        assertNotNull(tab.getBackgroundImageName());
    }

    @Test
    public void tabIconItemIsTheSyncCoreItem() {
        CreativeTabSync tab = new CreativeTabSync();

        assertSame(placeholder, tab.getTabIconItem());
    }

    @Test
    public void tabDoesNotTouchTheItemInstance() {
        CreativeTabSync tab = new CreativeTabSync();
        assertSame(placeholder, tab.getTabIconItem());

        verifyNoInteractions(placeholder);
    }
}
