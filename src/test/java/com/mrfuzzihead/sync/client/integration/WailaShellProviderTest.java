package com.mrfuzzihead.sync.client.integration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import ichun.common.core.config.Config;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import mcp.mobius.waila.api.IWailaRegistrar;
import mcp.mobius.waila.api.impl.ConfigHandler;
import mcp.mobius.waila.api.impl.ModuleRegistrar;
import mcp.mobius.waila.cbcore.LangUtil;

/**
 * Headless tests for the WAILA body text. The provider only reads tile entity state, the config handler and the
 * translation table, so no game client is needed: {@link StatCollector} is statically mocked to echo its key, which
 * makes every assertion also pin the exact lang key that is used.
 */
public class WailaShellProviderTest {

    private WailaShellProvider provider;

    private IWailaDataAccessor accessor;

    private IWailaConfigHandler configHandler;

    private MockedStatic<StatCollector> statCollector;

    private Config previousConfig;

    private Config config;

    private HashMap<Class<? extends EntityLiving>, Integer> previousTreadmillEntityMap;

    @Before
    public void setUp() {
        this.statCollector = Mockito.mockStatic(StatCollector.class);
        this.statCollector.when(() -> StatCollector.translateToLocal(Mockito.anyString()))
            .thenAnswer(invocation -> invocation.getArgument(0));

        this.previousConfig = Sync.config;
        this.config = mock(Config.class);
        Sync.config = this.config;

        this.previousTreadmillEntityMap = new HashMap<Class<? extends EntityLiving>, Integer>(
            Sync.treadmillEntityHashMap);
        Sync.treadmillEntityHashMap.clear();

        this.provider = new WailaShellProvider();
        this.accessor = mock(IWailaDataAccessor.class);
        this.configHandler = mock(IWailaConfigHandler.class);
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.treadmillEntityHashMap.clear();
        Sync.treadmillEntityHashMap.putAll(this.previousTreadmillEntityMap);
        this.statCollector.close();
    }

    // ------------------------------------------------------------------ shell constructor

    @Test
    public void constructorBodyShowsOwnerAndProgress() {
        when(this.configHandler.getConfig("sync.showowner")).thenReturn(true);
        when(this.configHandler.getConfig("sync.showprogress")).thenReturn(true);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setPlayerName("Alice");
        constructor.constructionProgress = 24000;
        when(this.accessor.getTileEntity()).thenReturn(constructor);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(2, tip.size());
        assertEquals("sync.waila.owner: Alice", tip.get(0));
        assertEquals("sync.waila.progress: 50%", tip.get(1));
    }

    @Test
    public void constructorBodyOmitsToggledOffLines() {
        when(this.configHandler.getConfig("sync.showowner")).thenReturn(false);
        when(this.configHandler.getConfig("sync.showprogress")).thenReturn(false);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setPlayerName("Alice");
        when(this.accessor.getTileEntity()).thenReturn(constructor);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertTrue(tip.isEmpty());
    }

    // ------------------------------------------------------------------ shell storage

    @Test
    public void storageBodyShowsOwnerAndActive() {
        when(this.configHandler.getConfig("sync.showowner")).thenReturn(true);
        when(this.configHandler.getConfig("sync.showactive")).thenReturn(true);

        TileEntityShellStorage powered = new TileEntityShellStorage();
        powered.setWorldObj(poweredWorld(true, 10, 64, 10));
        powered.xCoord = 10;
        powered.yCoord = 64;
        powered.zCoord = 10;
        powered.setPlayerName("Alice");
        when(this.accessor.getTileEntity()).thenReturn(powered);

        List<String> poweredTip = this.provider
            .getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(2, poweredTip.size());
        assertEquals("sync.waila.owner: Alice", poweredTip.get(0));
        assertEquals("sync.waila.active: gui.yes", poweredTip.get(1));

        TileEntityShellStorage unpowered = new TileEntityShellStorage();
        unpowered.setWorldObj(poweredWorld(false, 20, 64, 20));
        unpowered.xCoord = 20;
        unpowered.yCoord = 64;
        unpowered.zCoord = 20;
        unpowered.setPlayerName("Alice");
        when(this.accessor.getTileEntity()).thenReturn(unpowered);

        List<String> unpoweredTip = this.provider
            .getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(2, unpoweredTip.size());
        assertEquals("sync.waila.active: gui.no", unpoweredTip.get(1));
    }

    @Test
    public void storageBodyShowsTheStateLine() {
        when(this.configHandler.getConfig("sync.showstate")).thenReturn(true);

        // Idle: the resync timeline has never started, so the counter is parked at the abort marker.
        TileEntityShellStorage idle = storage(0, 64, 0);
        idle.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
        assertEquals("sync.waila.state: sync.waila.state.idle", stateTip(idle));

        TileEntityShellStorage occupied = storage(1, 64, 1);
        occupied.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
        occupied.occupied = true;
        assertEquals("sync.waila.state: sync.waila.state.occupied", stateTip(occupied));

        // Syncing always shows the counter, even before the first tick decrements it.
        TileEntityShellStorage syncing = storage(2, 64, 2);
        syncing.syncing = true;
        assertEquals("sync.waila.state: sync.waila.state.syncing", stateTip(syncing));

        // An operator can see how far the 120-tick countdown got.
        TileEntityShellStorage midCountdown = storage(3, 64, 3);
        midCountdown.syncing = true;
        midCountdown.resyncPlayer = 75;
        assertEquals("sync.waila.state: sync.waila.state.syncing (75)", stateTip(midCountdown));
    }

    @Test
    public void storageBodyOmitsStateWhenToggledOff() {
        when(this.configHandler.getConfig("sync.showstate")).thenReturn(false);

        TileEntityShellStorage storage = storage(4, 64, 4);
        storage.occupied = true;
        storage.resyncPlayer = 30;

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertTrue(tip.isEmpty());
    }

    // ------------------------------------------------------------------ treadmill

    @Test
    public void treadmillBodyShowsTheLatchedEntityAndPower() {
        when(this.configHandler.getConfig("sync.showentity")).thenReturn(true);
        when(this.configHandler.getConfig("sync.showpower.output")).thenReturn(true);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);

        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(mock(World.class));
        EntityPig pig = new EntityPig(null);
        pig.setPosition(0.0, 64.175, 0.0);
        treadmill.latchedEnt = pig;
        when(this.accessor.getTileEntity()).thenReturn(treadmill);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(2, tip.size());
        assertEquals("sync.waila.entity: " + pig.getCommandSenderName(), tip.get(0));
        assertFalse(
            "entity name should not be the empty player placeholder",
            pig.getCommandSenderName()
                .isEmpty());
        assertEquals("sync.waila.powerout: 2PW", tip.get(1));

        TileEntityTreadmill empty = new TileEntityTreadmill();
        empty.setWorldObj(mock(World.class));
        when(this.accessor.getTileEntity()).thenReturn(empty);

        List<String> emptyTip = this.provider
            .getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(2, emptyTip.size());
        assertEquals("sync.waila.entity: None", emptyTip.get(0));
        assertEquals("sync.waila.powerout: 0PW", emptyTip.get(1));
    }

    @Test
    public void constructorBodyShowsNoneForAnEmptyOwner() {
        when(this.configHandler.getConfig("sync.showowner")).thenReturn(true);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        when(this.accessor.getTileEntity()).thenReturn(constructor);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(1, tip.size());
        assertEquals("sync.waila.owner: None", tip.get(0));
    }

    @Test
    public void storageBodyShowsNoneForAnEmptyOwner() {
        when(this.configHandler.getConfig("sync.showowner")).thenReturn(true);

        TileEntityShellStorage storage = storage(5, 64, 5);
        when(this.accessor.getTileEntity()).thenReturn(storage);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertEquals(1, tip.size());
        assertEquals("sync.waila.owner: None", tip.get(0));
    }

    @Test
    public void treadmillBodyOmitsToggledOffLines() {
        when(this.configHandler.getConfig("sync.showentity")).thenReturn(false);
        when(this.configHandler.getConfig("sync.showpower.output")).thenReturn(false);

        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(mock(World.class));
        when(this.accessor.getTileEntity()).thenReturn(treadmill);

        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);

        assertTrue(tip.isEmpty());
    }

    @Test
    public void passThroughHooksReturnNullOrPreserveTheirInput() {
        ItemStack stack = mock(ItemStack.class);
        NBTTagCompound tag = new NBTTagCompound();

        assertNull(this.provider.getWailaStack(this.accessor, this.configHandler));
        assertNull(this.provider.getWailaHead(stack, new ArrayList<String>(), this.accessor, this.configHandler));
        assertNull(this.provider.getWailaTail(stack, new ArrayList<String>(), this.accessor, this.configHandler));
        assertSame(tag, this.provider.getNBTData(null, new TileEntity(), tag, mock(World.class), 0, 64, 0));
    }

    @Test
    public void callbackRegisterHooksTheBlockAndDeclaresEveryConfigOption() {
        IWailaRegistrar registrar = mock(IWailaRegistrar.class);

        WailaShellProvider.callbackRegister(registrar);

        verify(registrar).registerBodyProvider(any(WailaShellProvider.class), eq(BlockDualVertical.class));
        verify(registrar).addConfig("Sync", "sync.showowner", "sync.waila.showowner");
        verify(registrar).addConfig("Sync", "sync.showprogress", "sync.waila.showprogress");
        verify(registrar).addConfig("Sync", "sync.showentity", "sync.waila.showentity");
        verify(registrar).addConfig("Sync", "sync.showactive", "sync.waila.showactive");
        verify(registrar).addConfig("Sync", "sync.showpower.output", "sync.waila.showpower.output");
        verify(registrar).addConfig("Sync", "sync.showstate", "sync.waila.showstate");
    }

    @Test
    public void callbackRegisterWorksWithTheRealWailaRegistrar() {
        ModuleRegistrar registrar = ModuleRegistrar.instance();
        ArrayList<IWailaDataProvider> previous = registrar.bodyBlockProviders.remove(BlockDualVertical.class);
        try (MockedStatic<LangUtil> lang = Mockito.mockStatic(LangUtil.class);
            MockedStatic<ConfigHandler> configHandler = Mockito.mockStatic(ConfigHandler.class)) {
            lang.when(() -> LangUtil.translateG(any(String.class), any(), any()))
                .thenReturn("Translated");
            configHandler.when(ConfigHandler::instance)
                .thenReturn(mock(ConfigHandler.class));

            WailaShellProvider.callbackRegister(registrar);

            List<IWailaDataProvider> providers = registrar.bodyBlockProviders.get(BlockDualVertical.class);
            assertTrue("the real WAILA registrar did not receive the shell body provider", providers != null);
            boolean found = false;
            for (IWailaDataProvider provider : new ArrayList<>(providers)) {
                if (provider instanceof WailaShellProvider) {
                    found = true;
                }
            }
            assertTrue("WailaShellProvider was not registered on BlockDualVertical", found);
        } finally {
            if (previous == null) {
                registrar.bodyBlockProviders.remove(BlockDualVertical.class);
            } else {
                registrar.bodyBlockProviders.put(BlockDualVertical.class, previous);
            }
        }
    }

    // ------------------------------------------------------------------ everything else

    @Test
    public void otherTileEntitiesGetNoLines() {
        TileEntity plain = new TileEntity();
        when(this.accessor.getTileEntity()).thenReturn(plain);
        when(this.configHandler.getConfig(Mockito.anyString())).thenReturn(true);

        List<String> existing = new ArrayList<String>();
        existing.add("unrelated");

        List<String> tip = this.provider.getWailaBody(null, existing, this.accessor, this.configHandler);

        assertEquals(1, tip.size());
        assertEquals("unrelated", tip.get(0));
    }

    // ------------------------------------------------------------------ helpers

    private String stateTip(TileEntityShellStorage storage) {
        when(this.accessor.getTileEntity()).thenReturn(storage);
        List<String> tip = this.provider.getWailaBody(null, new ArrayList<String>(), this.accessor, this.configHandler);
        assertEquals(1, tip.size());
        return tip.get(0);
    }

    private TileEntityShellStorage storage(int x, int y, int z) {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(mock(World.class));
        storage.xCoord = x;
        storage.yCoord = y;
        storage.zCoord = z;
        return storage;
    }

    /** A world whose redstone state answers "powered" or "unpowered" for the block's own position. */
    private World poweredWorld(boolean powered, int x, int y, int z) {
        World world = mock(World.class);
        when(world.isBlockIndirectlyGettingPowered(x, y, z)).thenReturn(powered);
        when(world.isBlockIndirectlyGettingPowered(x, y + 1, z)).thenReturn(powered);
        return world;
    }
}
