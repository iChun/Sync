package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.Loader;
import ichun.common.core.config.Config;

/**
 * Behavior tests for the shell constructor tile entity: defaults, NBT persistence, reset, power detection, the
 * Redstone Flux intake contract and the construction progress arithmetic driven by {@code updateEntity}.
 */
public class TileEntityShellConstructorTest {

    private Config previousConfig;

    private Logger previousLogger;

    private Config config;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.config = mock(Config.class);
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(0);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(100);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        registerTileEntityMapping();
        // Non zero world time keeps the periodic notification branches out of the update cycle.
        when(this.world.getWorldTime()).thenReturn(1L);
        when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenReturn(null);
        ShellHandler.playerShells.clear();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TileEntityShellConstructor.class, "Sync_TileEntityShellConstructor");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
        ShellHandler.playerShells.clear();
    }

    private TileEntityShellConstructor createTile(int x, int y, int z) {
        TileEntityShellConstructor tile = new TileEntityShellConstructor();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private static void setPowReceived(TileEntityDualVertical tile, int value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("powReceived");
            field.setAccessible(true);
            field.setInt(tile, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set powReceived", e);
        }
    }

    private static int getPowReceived(TileEntityDualVertical tile) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("powReceived");
            field.setAccessible(true);
            return field.getInt(tile);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read powReceived", e);
        }
    }

    private static void setRfIntake(TileEntityDualVertical tile, int value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("rfIntake");
            field.setAccessible(true);
            field.setInt(tile, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set rfIntake", e);
        }
    }

    private static int getRfIntake(TileEntityDualVertical tile) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("rfIntake");
            field.setAccessible(true);
            return field.getInt(tile);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read rfIntake", e);
        }
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TileEntityShellConstructor tile = new TileEntityShellConstructor();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
        assertEquals(0, tile.doorTime);
        assertEquals(0, tile.rfBuffer);
        assertFalse(tile.doorOpen);
        assertEquals(0.0F, tile.prevPower, 0.0F);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TileEntityShellConstructor tile = createTile(7, 64, -3);
        tile.constructionProgress = 12.5F;
        tile.doorOpen = true;
        tile.setPlayerName("Alice");

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityShellConstructor loaded = new TileEntityShellConstructor();
        loaded.readFromNBT(tag);

        assertEquals(12.5F, loaded.constructionProgress, 0.0F);
        assertTrue(loaded.doorOpen);
        assertEquals("Alice", loaded.getPlayerName());
        assertTrue(loaded.resync);
        assertEquals(7, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(-3, loaded.zCoord);
        assertEquals(0, tag.getInteger("doorTime"));
    }

    @Test
    public void descriptionTagCarriesTheConstructionFieldsAndNoInventory() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.constructionProgress = 123.5F;
        tile.doorOpen = true;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = descriptionTag(tile);

        assertEquals(123.5F, tag.getFloat("constructionProgress"), 0.0F);
        assertTrue(tag.getBoolean("doorOpen"));
        assertFalse("a constructor has no player to render", tag.hasKey("playerNBT"));
    }

    private static NBTTagCompound descriptionTag(TileEntityDualVertical tile) {
        return tile.createDescriptionTag();
    }

    @Test
    public void resetClearsConstructionProgress() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.constructionProgress = 60.0F;
        tile.setPlayerName("Alice");

        tile.reset();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void getBuildProgressReportsConstructionProgress() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.constructionProgress = 40.0F;

        assertEquals(40.0F, tile.getBuildProgress(), 0.0F);
    }

    @Test
    public void isPoweredRequiresAPlayerName() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        assertFalse(tile.isPowered());

        tile.setPlayerName("Alice");
        assertTrue(tile.isPowered());

        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        top.pair = tile;
        assertTrue("the top half mirrors the bottom half", top.isPowered());
    }

    @Test
    public void receiveEnergyIsRejectedWithoutAPlayer() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 10, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsCappedAtTwentyFourPerTick() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");

        assertEquals(24, tile.receiveEnergy(ForgeDirection.UP, 500, false));
        assertEquals(24, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyUsesTheSyncedRatioRfNotTheLocalValue() {
        when(this.config.getInt("ratioRF")).thenReturn(999);
        when(this.config.getSessionInt("ratioRF")).thenReturn(2);
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");

        assertEquals(10, tile.receiveEnergy(ForgeDirection.UP, 10, false));
        assertEquals("the server-synced session ratio must win over the local config", 20, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsClampedToRemainingRequirement() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.constructionProgress = 92.0F;

        assertEquals(
            "only the remaining eight points are accepted",
            8,
            tile.receiveEnergy(ForgeDirection.UP, 24, false));
        assertEquals(8, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyIsRejectedWhenConstructionIsComplete() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.constructionProgress = 100.0F;

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 24, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergySimulationDoesNotAccumulate() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");

        assertEquals(10, tile.receiveEnergy(ForgeDirection.UP, 10, true));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void updateEntityAdvancesProgressByReceivedPowerAndClamps() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        // Pre-registering the shell keeps the chunk loader out of the update cycle. addShell(..., false) is the
        // registry's own path, so the identity set stays in sync with the multimap.
        ShellHandler.addShell("Alice", tile, false);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals(40.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals(80.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals("progress must not exceed the requirement", 100.0F, tile.constructionProgress, 0.0F);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals("a completed shell must stop advancing", 100.0F, tile.constructionProgress, 0.0F);
    }

    @Test
    public void updateEntityDoesNotAdvanceWithoutAPlayer() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        setPowReceived(tile, 40);

        tile.updateEntity();

        assertEquals(0.0F, tile.constructionProgress, 0.0F);
    }

    @Test
    public void updatePublishesAChangedPowerIntake() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        ShellHandler.addShell("Alice", tile, false);

        setPowReceived(tile, 40);
        tile.updateEntity();

        assertEquals("a jump from zero past the 5 % buffer threshold publishes the new intake", 40, getRfIntake(tile));
        assertEquals("the buffer is consumed by publishing", 0, tile.rfBuffer);
        verify(this.world, times(1)).markBlockForUpdate(0, 64, 0);
    }

    @Test
    public void updateDoesNotPublishAnUnchangedIntake() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        ShellHandler.addShell("Alice", tile, false);

        setPowReceived(tile, 40);
        tile.updateEntity();
        assertEquals(40, getRfIntake(tile));

        // Same power again: the buffer stays at zero and the relative delta is under 10 %, so nothing is re-sent.
        setPowReceived(tile, 40);
        tile.updateEntity();

        assertEquals(40, getRfIntake(tile));
        verify(this.world, times(1)).markBlockForUpdate(0, 64, 0);
    }

    @Test
    public void aCompletedConstructorStopsNotifyingNeighbours() {
        when(this.world.getWorldTime()).thenReturn(40L);
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        ShellHandler.addShell("Alice", tile, false);
        tile.constructionProgress = 100.0F;

        tile.updateEntity();

        verify(this.world, never()).func_147453_f(anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    public void anUnfinishedConstructorStillNotifiesNeighbours() {
        when(this.world.getWorldTime()).thenReturn(40L);
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        ShellHandler.addShell("Alice", tile, false);
        tile.constructionProgress = 50.0F;

        tile.updateEntity();

        verify(this.world, times(1)).func_147453_f(0, 64, 0, null);
    }

    @Test
    public void energyContractIsReadOnlyAndOnlyFrontHalfConnects() {
        TileEntityShellConstructor bottom = createTile(0, 64, 0);
        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;

        assertEquals(0, bottom.extractEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, bottom.getEnergyStored(ForgeDirection.UP));
        assertEquals(0, bottom.getMaxEnergyStored(ForgeDirection.UP));
        assertTrue(bottom.canConnectEnergy(ForgeDirection.UP));
        assertFalse(top.canConnectEnergy(ForgeDirection.UP));
    }

    // ------------------------------------------------------------------ door animation

    @Test
    public void anOpenDoorRaisesItsTimerAndClampsAtForty() {
        // A present entity keeps the door open, so the timer is the only thing under test here.
        stubEntities(Collections.singletonList(mock(EntityPig.class)));
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.doorOpen = true;

        tile.updateEntity();
        assertEquals(1, tile.doorTime);

        for (int i = 0; i < 40; i++) {
            tile.updateEntity();
        }
        assertEquals("the door timer stops at its forty tick limit", 40, tile.doorTime);

        for (int i = 0; i < 5; i++) {
            tile.updateEntity();
        }
        assertEquals(40, tile.doorTime);
    }

    @Test
    public void aFullyOpenDoorClosesWhenTheBoxIsEmpty() {
        stubEntities(Collections.<Entity>emptyList());
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.doorOpen = true;
        tile.doorTime = 40;

        tile.updateEntity();

        assertFalse("an empty two block box shuts the door", tile.doorOpen);
        verify(this.world, times(1)).markBlockForUpdate(0, 64, 0);
    }

    @Test
    public void aFullyOpenDoorStaysOpenWhileAnEntityIsInside() {
        stubEntities(Collections.singletonList(mock(EntityPig.class)));
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.doorOpen = true;
        tile.doorTime = 40;

        tile.updateEntity();

        assertTrue(tile.doorOpen);
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void aClosingDoorCountsBackDown() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.doorTime = 12;

        tile.updateEntity();
        assertEquals(11, tile.doorTime);

        tile.updateEntity();
        assertEquals(10, tile.doorTime);
    }

    // ------------------------------------------------------------------ registration and mirroring

    @Test
    public void anUnregisteredNamedConstructorRegistersItself() {
        // The suite keeps the real registry (no static ShellHandler mock in this class), cleared by setUp/tearDown.
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        assertFalse(ShellHandler.isShellAlreadyRegistered(tile));

        tile.updateEntity();

        assertTrue(ShellHandler.playerShells.containsEntry("Alice", tile));
        assertTrue(ShellHandler.isShellAlreadyRegistered(tile));
    }

    @Test
    public void theTopHalfMirrorsItsBottomHalf() {
        TileEntityShellConstructor bottom = createTile(0, 64, 0);
        bottom.constructionProgress = 123.0F;
        bottom.doorOpen = true;
        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        top.pair = bottom;

        top.updateEntity();

        assertEquals(123.0F, top.constructionProgress, 0.0F);
        assertTrue(top.doorOpen);
    }

    @Test
    public void isPoweredFallsBackToThePlayerNameForALonelyTopHalf() {
        TileEntityShellConstructor bottom = createTile(0, 64, 0);
        bottom.setPlayerName("Alice");

        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        assertFalse("a top half without a pair is unpowered", top.isPowered());
        top.setPlayerName("Alice");
        assertTrue("a top half without a pair uses its own player name", top.isPowered());

        top.pair = bottom;
        assertTrue("a paired top half delegates to the bottom half", top.isPowered());

        bottom.setPlayerName("");
        assertFalse("the delegated answer is the bottom half's answer", top.isPowered());
    }

    // ------------------------------------------------------------------ power watcher

    @Test
    public void thePowerWatcherRefreshesTheOwnersShellList() {
        withPowerWatcher((shellHandler, player) -> {
            TileEntityShellConstructor tile = createTile(0, 64, 0);
            tile.setPlayerName("Alice");
            setPowReceived(tile, 40);

            tile.updateEntity();

            shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), times(1));
            assertEquals(40.0F, tile.prevPower, 0.0F);
        });
    }

    @Test
    public void prevPowerIsRecordedOncePerChangeOnly() {
        withPowerWatcher((shellHandler, player) -> {
            TileEntityShellConstructor tile = createTile(0, 64, 0);
            tile.setPlayerName("Alice");

            setPowReceived(tile, 40);
            tile.updateEntity();
            assertEquals(40.0F, tile.prevPower, 0.0F);

            setPowReceived(tile, 40);
            tile.updateEntity();
            assertEquals("stable power is not re-recorded", 40.0F, tile.prevPower, 0.0F);
            shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), times(1));

            setPowReceived(tile, 0);
            tile.updateEntity();
            assertEquals("a falling power level is recorded again", 0.0F, tile.prevPower, 0.0F);
            shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), times(2));
        });
    }

    private void stubEntities(List<Entity> entities) {
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(entities);
    }

    /**
     * Runs {@code body} with FML's server handler and the shell registry static-mocked, following the recipe in
     * {@code ChunkLoadHandlerTest}: the loader singleton is seeded before the statics are installed and restored after.
     */
    private void withPowerWatcher(BiConsumer<MockedStatic<ShellHandler>, EntityPlayerMP> body) {
        Object previousLoader = readStaticField(Loader.class, "instance");
        writeStaticField(Loader.class, "instance", mockLoader());
        try (MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class);
            MockedStatic<ShellHandler> shellHandler = Mockito.mockStatic(ShellHandler.class)) {
            FMLCommonHandler handler = mock(FMLCommonHandler.class);
            MinecraftServer server = mock(MinecraftServer.class);
            ServerConfigurationManager manager = mock(ServerConfigurationManager.class);
            EntityPlayerMP player = mock(EntityPlayerMP.class);
            when(handler.getMinecraftServerInstance()).thenReturn(server);
            when(server.getConfigurationManager()).thenReturn(manager);
            when(manager.func_152612_a("Alice")).thenReturn(player);
            fml.when(FMLCommonHandler::instance)
                .thenReturn(handler);
            // A tick that is a multiple of two hundred is the only tick the watcher looks at.
            when(this.world.getWorldTime()).thenReturn(200L);

            body.accept(shellHandler, player);
        } finally {
            writeStaticField(Loader.class, "instance", previousLoader);
        }
    }

    private static Loader mockLoader() {
        Loader loader = mock(Loader.class);
        when(loader.getCallableCrashInformation()).thenReturn(mock(ICrashCallable.class));
        return loader;
    }

    private static Object readStaticField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read " + owner.getSimpleName() + "." + name, e);
        }
    }

    private static void writeStaticField(Class<?> owner, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to write " + owner.getSimpleName() + "." + name, e);
        }
    }

    @Test
    public void topHalfSkipsWatcherAndIntakePublishOnWatcherTick() {
        when(this.world.getWorldTime()).thenReturn(200L);
        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        top.setPlayerName("Alice");
        setPowReceived(top, 40);

        top.updateEntity();

        assertEquals(40.0F, top.prevPower, 0.0F);
        assertEquals(40.0F, top.constructionProgress, 0.0F);
        assertEquals("the top half must not clear the intake buffer", 40, getPowReceived(top));
    }

    @Test
    public void topHalfWithoutPairKeepsItsOwnProgressAndDoorState() {
        TileEntityShellConstructor top = createTile(0, 65, 0);
        top.top = true;
        top.constructionProgress = 12.0F;
        top.doorOpen = false;

        top.updateEntity();

        assertEquals(12.0F, top.constructionProgress, 0.0F);
        assertFalse(top.doorOpen);
    }

    @Test
    public void remoteWorldSkipsWatcherDoorCloseRegistrationAndIntakePublish() {
        this.world.isRemote = true;
        try {
            when(this.world.getWorldTime()).thenReturn(200L);
            TileEntityShellConstructor tile = createTile(0, 64, 0);
            tile.setPlayerName("Alice");
            tile.doorOpen = true;
            tile.doorTime = 40;
            setPowReceived(tile, 40);
            setRfIntake(tile, 40);

            tile.updateEntity();

            assertEquals(40.0F, tile.prevPower, 0.0F);
            assertEquals(40.0F, tile.constructionProgress, 0.0F);
            assertTrue(tile.doorOpen);
            assertEquals(40, tile.doorTime);
            assertEquals("the client skips the server intake reset", 40, getPowReceived(tile));
            assertFalse(ShellHandler.isShellAlreadyRegistered(tile));
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void powerWatcherIgnoresAnOfflinePlayer() {
        withPowerWatcher((shellHandler, player) -> {
            TileEntityShellConstructor tile = createTile(0, 64, 0);
            tile.setPlayerName("Bob");
            setPowReceived(tile, 40);

            tile.updateEntity();

            assertEquals(40.0F, tile.prevPower, 0.0F);
            shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(any(), any(), anyBoolean()), never());
        });
    }

    @Test
    public void updatePublishesWhenOnlyTheRelativeIntakeDeltaExceedsTheThreshold() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        ShellHandler.addShell("Alice", tile, false);
        setPowReceived(tile, 4);

        tile.updateEntity();

        assertEquals(4, getRfIntake(tile));
        assertEquals(0, tile.rfBuffer);
        verify(this.world, times(1)).markBlockForUpdate(0, 64, 0);
    }

    @Test
    public void activationRejectsFakePlayers() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);

        assertFalse(tile.onActivated(this.world, 0, 64, 0, mock(FakePlayer.class), 1, 0.5F, 0.5F, 0.5F));
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void energyInfoReportsBufferedIntakeAndPerTickCap() {
        TileEntityShellConstructor tile = createTile(0, 64, 0);
        setPowReceived(tile, 17);

        assertEquals(17, tile.getInfoEnergyPerTick());
        assertEquals(24, tile.getInfoMaxEnergyPerTick());
        assertEquals(0, tile.getInfoEnergyStored());
        assertEquals(0, tile.getInfoMaxEnergyStored());
    }
}
