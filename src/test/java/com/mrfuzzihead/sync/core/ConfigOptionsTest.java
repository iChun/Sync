package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.api.SyncAPI;

import ichun.common.core.config.Config;

/**
 * Covers the FEAT-3 config helpers on {@link Sync}: the comma-separated dimension and treadmill blacklists, the
 * keep-inventory flag, and the treadmill blacklist's effect on class resolution.
 */
public class ConfigOptionsTest {

    private Config previousConfig;
    private Config config;
    private Map<Class<? extends EntityLiving>, Integer> savedTreadmillEntities;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.config = mock(Config.class);
        Sync.config = this.config;
        this.savedTreadmillEntities = new HashMap<>(Sync.treadmillEntityHashMap);
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.treadmillEntityHashMap.clear();
        Sync.treadmillEntityHashMap.putAll(this.savedTreadmillEntities);
    }

    @Test
    public void isDimensionBlacklistedParsesCommaLists() {
        when(this.config.getString("dimensionBlacklist")).thenReturn("0, -1,,abc");

        assertTrue(Sync.isDimensionBlacklisted(0));
        assertTrue(Sync.isDimensionBlacklisted(-1));
        assertFalse(Sync.isDimensionBlacklisted(2));
    }

    @Test
    public void aChangedConfigValueIsPickedUp() {
        when(this.config.getString("dimensionBlacklist")).thenReturn("0");
        assertTrue(Sync.isDimensionBlacklisted(0));
        assertFalse(Sync.isDimensionBlacklisted(1));

        when(this.config.getString("dimensionBlacklist")).thenReturn("1");
        assertFalse(Sync.isDimensionBlacklisted(0));
        assertTrue(Sync.isDimensionBlacklisted(1));
    }

    @Test
    public void aNullOrEmptyConfigBlacklistsNothing() {
        Sync.config = null;
        assertFalse(Sync.isDimensionBlacklisted(0));

        Sync.config = this.config;
        when(this.config.getString("dimensionBlacklist")).thenReturn("");
        assertFalse(Sync.isDimensionBlacklisted(0));

        when(this.config.getString("dimensionBlacklist")).thenReturn(null);
        assertFalse(Sync.isDimensionBlacklisted(0));
    }

    @Test
    public void isTreadmillEntityBlacklistedParsesCommaLists() {
        when(this.config.getString("treadmillBlacklist"))
            .thenReturn("net.minecraft.entity.passive.EntityPig, net.minecraft.entity.passive.EntityWolf,");

        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityWolf"));
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityCow"));
    }

    @Test
    public void aChangedTreadmillConfigValueIsPickedUp() {
        when(this.config.getString("treadmillBlacklist")).thenReturn("net.minecraft.entity.passive.EntityPig");
        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityWolf"));

        when(this.config.getString("treadmillBlacklist")).thenReturn("net.minecraft.entity.passive.EntityWolf");
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityWolf"));
    }

    @Test
    public void aNullOrEmptyTreadmillConfigBlacklistsNothing() {
        Sync.config = null;
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));

        Sync.config = this.config;
        when(this.config.getString("treadmillBlacklist")).thenReturn("");
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));

        when(this.config.getString("treadmillBlacklist")).thenReturn(null);
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
    }

    @Test
    public void clearingTheConfigResetsCachedBlacklists() {
        when(this.config.getString("dimensionBlacklist")).thenReturn("7");
        assertTrue(Sync.isDimensionBlacklisted(7));
        when(this.config.getString("treadmillBlacklist")).thenReturn("net.minecraft.entity.passive.EntityPig");
        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));

        Sync.config = null;

        assertFalse(Sync.isDimensionBlacklisted(7));
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
        assertFalse(Sync.isDimensionBlacklisted(7));
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
    }

    @Test
    public void treadmillBlacklistIgnoresWhitespaceAndEmptyTokens() {
        when(this.config.getString("treadmillBlacklist")).thenReturn(" , net.minecraft.entity.passive.EntityPig ,, ");

        assertTrue(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityPig"));
        assertFalse(Sync.isTreadmillEntityBlacklisted("net.minecraft.entity.passive.EntityCow"));
    }

    @Test
    public void powerForNullReturnsNull() {
        assertNull(SyncAPI.powerFor(null));
    }

    @Test
    public void keepInventoryOnSyncReadsTheIntBool() {
        when(this.config.getInt("keepInventoryOnSync")).thenReturn(1);
        assertTrue(Sync.keepInventoryOnSync());

        when(this.config.getInt("keepInventoryOnSync")).thenReturn(0);
        assertFalse(Sync.keepInventoryOnSync());

        Sync.config = null;
        assertFalse(Sync.keepInventoryOnSync());
    }

    @Test
    public void aBlacklistedTreadmillClassIsNotResolved() {
        Sync.treadmillEntityHashMap.clear();
        assertTrue(SyncAPI.registerTreadmillEntity(EntityTameable.class, 3));
        assertTrue(SyncAPI.registerTreadmillEntity(EntityPig.class, 2));

        assertEquals(Integer.valueOf(3), SyncAPI.powerFor(EntityWolf.class));

        when(this.config.getString("treadmillBlacklist")).thenReturn("net.minecraft.entity.passive.EntityTameable");

        assertNull(SyncAPI.powerFor(EntityWolf.class));
        assertEquals(Integer.valueOf(2), SyncAPI.powerFor(EntityPig.class));
    }
}
