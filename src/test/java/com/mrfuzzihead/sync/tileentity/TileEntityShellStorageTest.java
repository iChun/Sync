package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.renderer.ThreadDownloadImageData;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.ItemNameTag;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mojang.authlib.GameProfile;
import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import ichun.common.core.EntityHelperBase;
import ichun.common.core.config.Config;

/**
 * Behavior tests for the shell storage tile entity: defaults, NBT persistence, reset, power detection, the Redstone
 * Flux intake contract and the per tick occupancy bookkeeping in {@code updateEntity}.
 */
public class TileEntityShellStorageTest {

    private static final String PLAYER_NAME = "Alice";

    private Config previousConfig;

    private Logger previousLogger;

    private Config config;

    private World world;

    private MockedStatic<ShellHandler> shellHandler;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.config = mock(Config.class);
        when(this.config.getSessionInt("ratioRF")).thenReturn(2);
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(1000);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        this.shellHandler = Mockito.mockStatic(ShellHandler.class);
        ShellHandler.syncInProgress.clear();
        registerTileEntityMapping();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TileEntityShellStorage.class, "Sync_TileEntityShellStorage");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        ShellHandler.syncInProgress.clear();
        this.shellHandler.close();
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
    }

    private TileEntityShellStorage createTile(int x, int y, int z) {
        TileEntityShellStorage tile = new TileEntityShellStorage();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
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

    private static void setPowReceived(TileEntityDualVertical tile, int value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField("powReceived");
            field.setAccessible(true);
            field.setInt(tile, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set powReceived", e);
        }
    }

    /**
     * A bottom half whose resync countdown is parked below {@code -10}, so the inherited state machine is inert and
     * only the storage specific tick work runs.
     */
    private TileEntityShellStorage createIdleTile(int x, int y, int z) {
        TileEntityShellStorage tile = createTile(x, y, z);
        tile.resyncPlayer = -20;
        return tile;
    }

    @Test
    public void anEmptyStorageDoesNotPollPower() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);

        tile.updateEntity();

        verify(this.world, never()).isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt());
        this.shellHandler.verifyNoInteractions();
    }

    @Test
    public void aNamedStorageStillPollsPower() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.hasPower = false;
        tile.setPlayerName(PLAYER_NAME);
        setPowReceived(tile, 1000);

        tile.updateEntity();

        verify(this.world, atLeastOnce()).isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt());
        assertTrue("the power path still runs for a named shell", tile.hasPower);
        this.shellHandler.verify(() -> ShellHandler.addShell(PLAYER_NAME, tile, true));
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TileEntityShellStorage tile = new TileEntityShellStorage();

        assertFalse(tile.occupied);
        assertTrue(tile.hasPower);
        assertEquals(0, tile.occupationTime);
        assertFalse(tile.syncing);
        assertNull(tile.playerInstance);
        assertEquals("", tile.renderedPlayerName);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TileEntityShellStorage tile = createTile(2, 64, 9);
        tile.occupied = true;
        tile.syncing = true;
        tile.hasPower = false;
        tile.occupationTime = 33;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityShellStorage loaded = new TileEntityShellStorage();
        loaded.readFromNBT(tag);

        assertTrue(loaded.occupied);
        assertTrue("syncing round-trips while no save is pending", loaded.syncing);
        assertFalse(loaded.hasPower);
        assertEquals(33, loaded.occupationTime);
        assertTrue(loaded.resync);
        assertEquals(2, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(9, loaded.zCoord);
    }

    @Test
    public void writeToNbtKeepsSyncingFlagWhileSavingIsSuppressed() {
        TileEntityShellStorage tile = createTile(0, 64, 0);
        tile.syncing = true;
        tile.canSavePlayer = 5;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        assertTrue(tag.getBoolean("syncing"));

        TileEntityShellStorage loaded = new TileEntityShellStorage();
        loaded.readFromNBT(tag);

        assertTrue("the syncing flag round-trips while a save is pending", loaded.syncing);
    }

    @Test
    public void descriptionTagOmitsTheInventoryWhenNotSyncing() {
        TileEntityShellStorage tile = createTile(4, 64, 4);
        tile.occupied = true;
        tile.syncing = false;
        tile.hasPower = false;
        tile.occupationTime = 9;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = descriptionTag(tile);

        assertFalse("an idle storage must not ship the stored inventory", tag.hasKey("playerNBT"));
        assertTrue(tag.getBoolean("occupied"));
        assertFalse(tag.getBoolean("syncing"));
        assertFalse(tag.getBoolean("hasPower"));
        assertEquals(9, tag.getInteger("occupationTime"));
    }

    @Test
    public void descriptionTagCarriesTheInventoryWhileSyncing() {
        TileEntityShellStorage tile = createTile(4, 64, 4);
        tile.syncing = true;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = descriptionTag(tile);

        assertTrue("the entering-player animation renders this snapshot", tag.hasKey("playerNBT"));
        assertEquals(
            "kept",
            tag.getCompoundTag("playerNBT")
                .getString("Inventory"));
    }

    private static NBTTagCompound descriptionTag(TileEntityDualVertical tile) {
        return tile.createDescriptionTag();
    }

    @Test
    public void resetClearsTransientState() {
        TileEntityShellStorage tile = createTile(0, 64, 0);
        tile.occupied = true;
        tile.occupationTime = 20;
        tile.syncing = true;
        tile.vacating = true;
        tile.playerInstance = mock(net.minecraft.entity.player.EntityPlayer.class);
        tile.renderedPlayerName = "Alice";
        tile.setPlayerName("Alice");

        tile.reset();

        assertFalse(tile.occupied);
        assertEquals(0, tile.occupationTime);
        assertFalse(tile.syncing);
        assertFalse(tile.vacating);
        assertNull(tile.playerInstance);
        assertEquals("", tile.renderedPlayerName);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void isPoweredDelegatesToPairOnTopHalf() {
        TileEntityShellStorage bottom = createTile(0, 64, 0);
        bottom.pair = null;
        bottom.top = false;
        bottom.setPlayerName("");
        assertFalse("an unpowered bottom half is not powered", bottom.isPowered());

        TileEntityShellStorage top = createTile(0, 65, 0);
        top.top = true;
        top.pair = bottom;
        assertFalse("the top half mirrors the bottom half", top.isPowered());

        when(
            this.world.isBlockIndirectlyGettingPowered(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(true);
        assertTrue("the top half mirrors a powered bottom half", top.isPowered());
    }

    @Test
    public void isPoweredWithoutPairReadsRedstoneSignal() {
        TileEntityShellStorage tile = createTile(5, 64, 5);
        when(this.world.isBlockIndirectlyGettingPowered(5, 64, 5)).thenReturn(false);
        when(this.world.isBlockIndirectlyGettingPowered(5, 65, 5)).thenReturn(false);
        assertFalse(tile.isPowered());

        when(this.world.isBlockIndirectlyGettingPowered(5, 64, 5)).thenReturn(true);
        assertTrue("a signal at the bottom block powers the unit", tile.isPowered());

        when(this.world.isBlockIndirectlyGettingPowered(5, 65, 5)).thenReturn(true);
        assertTrue("a signal at the top block powers the unit", tile.isPowered());
    }

    @Test
    public void isPoweredShortCircuitsWhenPowerIsMissing() {
        TileEntityShellStorage tile = createTile(5, 64, 5);
        when(
            this.world.isBlockIndirectlyGettingPowered(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(true);
        tile.hasPower = false;

        assertFalse("redstone does not help while the shell has no stored power", tile.isPowered());
    }

    @Test
    public void receiveEnergyReturnsZeroWhenNoRequirementIsConfigured() {
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(0);
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(0, tile.receiveEnergy(ForgeDirection.UP, 500, false));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void receiveEnergyClampsToRequirementAndScalesByRatio() {
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(400, tile.receiveEnergy(ForgeDirection.UP, 400, false));
        assertEquals(800, getPowReceived(tile));

        assertEquals(
            "input above the requirement is clamped",
            1000,
            tile.receiveEnergy(ForgeDirection.UP, 5000, false));
        assertEquals(2800, getPowReceived(tile));
    }

    @Test
    public void receiveEnergySimulationDoesNotAccumulate() {
        TileEntityShellStorage tile = createTile(0, 64, 0);

        assertEquals(300, tile.receiveEnergy(ForgeDirection.UP, 300, true));
        assertEquals(0, getPowReceived(tile));
    }

    @Test
    public void energyContractIsReadOnlyAndOnlyFrontHalfConnects() {
        TileEntityShellStorage bottom = createTile(0, 64, 0);
        TileEntityShellStorage top = createTile(0, 65, 0);
        top.top = true;

        assertEquals(0, bottom.extractEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, bottom.getEnergyStored(ForgeDirection.UP));
        assertEquals(0, bottom.getMaxEnergyStored(ForgeDirection.UP));
        assertTrue(bottom.canConnectEnergy(ForgeDirection.UP));
        assertFalse(top.canConnectEnergy(ForgeDirection.UP));
    }

    // ------------------------------------------------------------------ updateEntity occupancy

    @Test
    public void updateClearsAnOccupantWhoWalkedAway() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.occupied = true;
        tile.hasPower = false;
        tile.setPlayerName(PLAYER_NAME);
        when(this.world.getPlayerEntityByName(PLAYER_NAME)).thenReturn(null);

        tile.updateEntity();

        assertFalse("an absent player releases the shell", tile.occupied);
        assertEquals("", tile.getPlayerName());
        verify(this.world, times(1)).markBlockForUpdate(4, 64, 4);
        verify(this.world, times(1)).func_147453_f(4, 64, 4, null);
        this.shellHandler.verify(() -> ShellHandler.removeShell(any(), any()), never());
    }

    @Test
    public void updateClearsAnOccupantWhoSteppedOutsideTheRadius() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.occupied = true;
        tile.hasPower = false;
        tile.setPlayerName(PLAYER_NAME);
        EntityPlayer player = mock(EntityPlayer.class);
        player.posX = 9.0D;
        player.posZ = 4.5D;
        setBoundingBox(player, AxisAlignedBB.getBoundingBox(9.0D, 64.0D, 4.0D, 10.0D, 65.0D, 5.0D));
        when(this.world.getPlayerEntityByName(PLAYER_NAME)).thenReturn(player);

        tile.updateEntity();

        assertFalse("a player beyond 0.75 blocks releases the shell", tile.occupied);
        assertEquals("", tile.getPlayerName());
        verify(this.world, times(1)).markBlockForUpdate(4, 64, 4);
    }

    @Test
    public void updateKeepsAnOccupantWhoIsStillInside() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.occupied = true;
        tile.hasPower = false;
        tile.setPlayerName(PLAYER_NAME);
        EntityPlayer player = mock(EntityPlayer.class);
        player.posX = 4.5D;
        player.posZ = 4.5D;
        setBoundingBox(player, AxisAlignedBB.getBoundingBox(4.0D, 64.0D, 4.0D, 5.0D, 65.0D, 5.0D));
        when(this.world.getPlayerEntityByName(PLAYER_NAME)).thenReturn(player);

        tile.updateEntity();

        assertTrue("a player standing in the shell keeps it claimed", tile.occupied);
        assertEquals(PLAYER_NAME, tile.getPlayerName());
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
        this.shellHandler.verify(() -> ShellHandler.removeShell(any(), any()), never());
    }

    @Test
    public void updateRegistersTheShellWhenPowerArrives() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.hasPower = false;
        tile.setPlayerName(PLAYER_NAME);
        setPowReceived(tile, 1000);

        tile.updateEntity();

        assertTrue("the shell is powered once the RF requirement is met", tile.hasPower);
        this.shellHandler.verify(() -> ShellHandler.addShell(PLAYER_NAME, tile, true));
        verify(this.world, times(1)).markBlockForUpdate(4, 64, 4);
    }

    @Test
    public void occupationCompletionRegistersTheShellWhenPowered() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.syncing = true;
        tile.occupationTime = 1;
        tile.occupied = true;
        tile.hasPower = true;
        tile.setPlayerName(PLAYER_NAME);
        setPowReceived(tile, 1000);
        when(this.world.isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt())).thenReturn(true);

        tile.updateEntity();

        assertEquals("the occupation countdown finishes in one tick", 0, tile.occupationTime);
        assertTrue("the completed occupant keeps the shell claimed", tile.occupied);
        this.shellHandler.verify(() -> ShellHandler.addShell(PLAYER_NAME, tile, true));
    }

    @Test
    public void occupationCompletionDoesNotRegisterWhenUnpowered() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.syncing = true;
        tile.occupationTime = 1;
        tile.occupied = true;
        tile.hasPower = true;
        tile.setPlayerName(PLAYER_NAME);
        when(this.world.isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt())).thenReturn(false);

        tile.updateEntity();

        assertEquals("the occupation countdown still finishes", 0, tile.occupationTime);
        this.shellHandler.verify(() -> ShellHandler.addShell(any(), any(), anyBoolean()), never());
    }

    @Test
    public void updateDeregistersWhenRedstoneIsCut() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.hasPower = true;
        tile.setPlayerName(PLAYER_NAME);
        this.shellHandler.when(() -> ShellHandler.isShellAlreadyRegistered(tile))
            .thenReturn(true);

        tile.updateEntity();

        assertFalse("losing the signal drops the stored power flag", tile.hasPower);
        this.shellHandler.verify(() -> ShellHandler.removeShell(PLAYER_NAME, tile));
        verify(this.world, times(1)).func_147453_f(4, 64, 4, null);
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void updateMirrorsTheBottomHalfOntoTheTop() {
        TileEntityShellStorage bottom = createIdleTile(4, 64, 4);
        bottom.occupied = true;
        bottom.hasPower = false;
        bottom.renderedPlayerName = PLAYER_NAME;
        bottom.setPlayerName(PLAYER_NAME);
        bottom.occupationTime = 33;
        EntityPlayer occupant = mock(EntityPlayer.class);
        bottom.playerInstance = occupant;

        TileEntityShellStorage top = createTile(4, 65, 4);
        top.top = true;
        top.pair = bottom;
        top.resyncPlayer = -20;

        top.updateEntity();

        assertTrue(top.occupied);
        assertFalse(top.hasPower);
        assertSame(occupant, top.playerInstance);
        assertEquals(PLAYER_NAME, top.renderedPlayerName);
        assertEquals(PLAYER_NAME, top.getPlayerName());
        assertEquals("a non syncing half is not counted down", 33, top.occupationTime);
        this.shellHandler.verifyNoInteractions();
    }

    @Test
    public void updateCompletesVacating() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.occupied = true;
        tile.syncing = true;
        tile.vacating = true;
        tile.hasPower = false;
        tile.occupationTime = 1;
        tile.setPlayerName(PLAYER_NAME);
        tile.setPlayerNBT(new NBTTagCompound());

        tile.updateEntity();

        assertFalse(tile.occupied);
        assertFalse(tile.syncing);
        assertFalse(tile.vacating);
        assertEquals("", tile.getPlayerName());
        assertTrue(
            "the snapshot is dropped once the player is out",
            tile.getPlayerNBT()
                .hasNoTags());
        this.shellHandler.verify(() -> ShellHandler.removeShell(PLAYER_NAME, tile));
        verify(this.world, times(1)).markBlockForUpdate(4, 64, 4);
        verify(this.world, times(1)).func_147453_f(4, 64, 4, null);
    }

    @Test
    public void resyncOnServerSkipsTheClientPreview() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.resync = true;
        tile.syncing = true;
        tile.setPlayerName(PLAYER_NAME);

        tile.updateEntity();

        assertNull(tile.playerInstance);
        assertEquals("", tile.renderedPlayerName);
        assertFalse("the resync flag is consumed", tile.resync);
    }

    @Test
    public void resyncOnClientBuildsThePreviewPlayerAndAppliesTheSnapshot() {
        this.world.isRemote = true;
        Minecraft minecraft = mock(Minecraft.class);
        TextureManager textures = mock(TextureManager.class);
        when(minecraft.getTextureManager()).thenReturn(textures);
        when(textures.getTexture(any(ResourceLocation.class))).thenReturn(mock(ThreadDownloadImageData.class));
        try (MockedStatic<Minecraft> minecraftStatic = Mockito.mockStatic(Minecraft.class);
            MockedStatic<EntityHelperBase> helper = Mockito.mockStatic(EntityHelperBase.class);
            MockedConstruction<EntityOtherPlayerMP> construction = Mockito
                .mockConstruction(EntityOtherPlayerMP.class)) {
            minecraftStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);
            helper.when(() -> EntityHelperBase.getFullGameProfileFromName(any()))
                .thenAnswer(invocation -> new GameProfile(UUID.randomUUID(), invocation.getArgument(0)));

            TileEntityShellStorage withInventory = createIdleTile(4, 64, 4);
            withInventory.resync = true;
            withInventory.syncing = true;
            withInventory.setPlayerName("Alice");
            NBTTagCompound playerNbt = new NBTTagCompound();
            playerNbt.setString("Inventory", "kept");
            withInventory.setPlayerNBT(playerNbt);
            withInventory.updateEntity();

            assertEquals(
                1,
                construction.constructed()
                    .size());
            EntityOtherPlayerMP preview = construction.constructed()
                .get(0);
            assertSame(preview, withInventory.playerInstance);
            assertEquals("Alice", withInventory.renderedPlayerName);
            verify(preview).readFromNBT(playerNbt);

            TileEntityShellStorage withoutInventory = createIdleTile(4, 64, 4);
            withoutInventory.resync = true;
            withoutInventory.syncing = true;
            withoutInventory.setPlayerName("Bob");
            withoutInventory.updateEntity();

            assertEquals(
                2,
                construction.constructed()
                    .size());
            EntityOtherPlayerMP secondPreview = construction.constructed()
                .get(1);
            assertSame(secondPreview, withoutInventory.playerInstance);
            verify(secondPreview, never()).readFromNBT(any());

            TileEntityShellStorage cached = createIdleTile(4, 64, 4);
            cached.resync = true;
            cached.syncing = true;
            cached.setPlayerName("Alice");
            cached.renderedPlayerName = "Alice";
            cached.updateEntity();
            assertEquals(
                "a cached preview name is reused",
                2,
                construction.constructed()
                    .size());

            TileEntityShellStorage notSyncing = createIdleTile(4, 64, 4);
            notSyncing.resync = true;
            notSyncing.syncing = false;
            notSyncing.setPlayerName("Alice");
            notSyncing.updateEntity();
            assertEquals(
                "a non-syncing unit has no preview",
                2,
                construction.constructed()
                    .size());

            TileEntityShellStorage unnamed = createIdleTile(4, 64, 4);
            unnamed.resync = true;
            unnamed.syncing = true;
            unnamed.setPlayerName("");
            unnamed.updateEntity();
            assertEquals(
                "an unnamed unit has no preview",
                2,
                construction.constructed()
                    .size());
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void topHalfWithoutPairDoesNotMirrorAnything() {
        TileEntityShellStorage top = createTile(4, 65, 4);
        top.top = true;
        top.occupationTime = 7;
        top.hasPower = false;

        top.updateEntity();

        assertEquals(7, top.occupationTime);
        assertFalse(top.hasPower);
    }

    @Test
    public void updateSettlesEveryNonEmptyStateInsteadOfReturningEarly() {
        TileEntityShellStorage occupied = createIdleTile(4, 64, 4);
        occupied.occupied = true;
        occupied.hasPower = false;
        setPowReceived(occupied, 5);
        when(this.world.getPlayerEntityByName("")).thenReturn(null);
        occupied.updateEntity();
        assertFalse(occupied.occupied);
        assertEquals(0, getPowReceived(occupied));

        TileEntityShellStorage syncing = createIdleTile(4, 64, 4);
        syncing.syncing = true;
        syncing.hasPower = false;
        setPowReceived(syncing, 5);
        syncing.updateEntity();
        assertEquals(0, getPowReceived(syncing));

        TileEntityShellStorage vacating = createIdleTile(4, 64, 4);
        vacating.vacating = true;
        vacating.hasPower = false;
        setPowReceived(vacating, 5);
        vacating.updateEntity();
        assertEquals(0, getPowReceived(vacating));

        TileEntityShellStorage tagged = createIdleTile(4, 64, 4);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "kept");
        tagged.setPlayerNBT(tag);
        tagged.hasPower = false;
        setPowReceived(tagged, 5);
        tagged.updateEntity();
        assertEquals(0, getPowReceived(tagged));
    }

    @Test
    public void updateOnClientDoesNotClearTheOccupant() {
        this.world.isRemote = true;
        try {
            TileEntityShellStorage tile = createIdleTile(4, 64, 4);
            tile.occupied = true;
            tile.hasPower = false;
            tile.setPlayerName(PLAYER_NAME);

            tile.updateEntity();

            assertTrue(tile.occupied);
            assertEquals(PLAYER_NAME, tile.getPlayerName());
            verify(this.world, never()).getPlayerEntityByName(any());
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void occupationCountdownHandlesZeroRunningAndClientOrTopVacating() {
        TileEntityShellStorage zero = createIdleTile(4, 64, 4);
        zero.syncing = true;
        zero.hasPower = false;
        zero.updateEntity();
        assertEquals(0, zero.occupationTime);

        TileEntityShellStorage counting = createIdleTile(4, 64, 4);
        counting.syncing = true;
        counting.occupationTime = 5;
        counting.hasPower = false;
        counting.updateEntity();
        assertEquals(4, counting.occupationTime);

        this.world.isRemote = true;
        try {
            TileEntityShellStorage client = createIdleTile(4, 64, 4);
            client.syncing = true;
            client.vacating = true;
            client.occupationTime = 1;
            client.setPlayerName(PLAYER_NAME);
            client.updateEntity();
            assertFalse(client.vacating);
            assertFalse(client.syncing);
            assertFalse(client.occupied);
            assertEquals("", client.getPlayerName());
        } finally {
            this.world.isRemote = false;
        }

        TileEntityShellStorage top = createTile(4, 65, 4);
        top.top = true;
        top.syncing = true;
        top.vacating = true;
        top.occupationTime = 1;
        top.setPlayerName(PLAYER_NAME);
        top.updateEntity();
        assertFalse(top.vacating);
        assertFalse(top.syncing);
        assertFalse(top.occupied);
        this.shellHandler.verify(() -> ShellHandler.removeShell(any(), any()), never());
    }

    @Test
    public void occupationCompletionUsesEveryGateBeforeRegistering() {
        this.world.isRemote = true;
        try {
            TileEntityShellStorage client = createIdleTile(4, 64, 4);
            client.syncing = true;
            client.occupationTime = 1;
            client.occupied = true;
            client.hasPower = true;
            client.setPlayerName(PLAYER_NAME);
            client.updateEntity();
        } finally {
            this.world.isRemote = false;
        }

        when(this.world.isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt())).thenReturn(true);

        TileEntityShellStorage unoccupied = createIdleTile(4, 64, 4);
        unoccupied.syncing = true;
        unoccupied.occupationTime = 1;
        unoccupied.occupied = false;
        unoccupied.hasPower = true;
        unoccupied.setPlayerName(PLAYER_NAME);
        unoccupied.updateEntity();

        TileEntityShellStorage unnamed = createIdleTile(4, 64, 4);
        unnamed.syncing = true;
        unnamed.occupationTime = 1;
        unnamed.occupied = true;
        unnamed.hasPower = true;
        unnamed.setPlayerName("");
        unnamed.updateEntity();

        TileEntityShellStorage top = createTile(4, 65, 4);
        top.top = true;
        top.syncing = true;
        top.occupationTime = 1;
        top.occupied = true;
        top.hasPower = true;
        top.setPlayerName(PLAYER_NAME);
        top.updateEntity();

        TileEntityShellStorage registered = createIdleTile(4, 64, 4);
        registered.syncing = true;
        registered.occupationTime = 1;
        registered.occupied = true;
        registered.hasPower = true;
        registered.setPlayerName(PLAYER_NAME);
        this.shellHandler.when(() -> ShellHandler.isShellAlreadyRegistered(registered))
            .thenReturn(true);
        registered.updateEntity();

        this.shellHandler.verify(() -> ShellHandler.addShell(any(), any(), anyBoolean()), never());
    }

    @Test
    public void inventoriedShellRegistersThroughTheElseIfWhenPowered() {
        TileEntityShellStorage tile = createIdleTile(4, 64, 4);
        tile.hasPower = true;
        tile.setPlayerName(PLAYER_NAME);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "kept");
        tile.setPlayerNBT(tag);
        setPowReceived(tile, 1000);
        when(this.world.isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt())).thenReturn(true);

        tile.updateEntity();

        assertTrue(tile.hasPower);
        this.shellHandler.verify(() -> ShellHandler.addShell(PLAYER_NAME, tile, true));
    }

    @Test
    public void inventoriedShellElseIfStopsAtEachFalseGate() {
        TileEntityShellStorage unpowered = createIdleTile(4, 64, 4);
        unpowered.hasPower = false;
        unpowered.setPlayerName(PLAYER_NAME);
        unpowered.setPlayerNBT(new NBTTagCompound());
        unpowered.getPlayerNBT()
            .setString("Inventory", "kept");
        unpowered.updateEntity();

        when(this.world.isBlockIndirectlyGettingPowered(anyInt(), anyInt(), anyInt())).thenReturn(true);

        TileEntityShellStorage unnamed = createIdleTile(4, 64, 4);
        unnamed.hasPower = true;
        unnamed.setPlayerName("");
        unnamed.setPlayerNBT(new NBTTagCompound());
        unnamed.getPlayerNBT()
            .setString("Inventory", "kept");
        unnamed.updateEntity();

        TileEntityShellStorage registered = createIdleTile(4, 64, 4);
        registered.hasPower = true;
        registered.setPlayerName(PLAYER_NAME);
        registered.setPlayerNBT(new NBTTagCompound());
        registered.getPlayerNBT()
            .setString("Inventory", "kept");
        this.shellHandler.when(() -> ShellHandler.isShellAlreadyRegistered(registered))
            .thenReturn(true);
        registered.updateEntity();

        this.shellHandler.verify(() -> ShellHandler.addShell(any(), any(), anyBoolean()), never());
    }

    @Test
    public void topHalfWithoutPairUsesItsOwnRedstoneSignal() {
        TileEntityShellStorage tile = createTile(5, 65, 5);
        tile.top = true;
        tile.pair = null;
        tile.hasPower = true;
        when(this.world.isBlockIndirectlyGettingPowered(5, 65, 5)).thenReturn(false);
        when(this.world.isBlockIndirectlyGettingPowered(5, 66, 5)).thenReturn(true);

        assertTrue(tile.isPowered());
    }

    @Test
    public void storageActivationRejectsFakePlayersAndPreservesMultipleNameTags() {
        this.world.isRemote = true;
        try {
            TileEntityShellStorage tile = createTile(4, 64, 4);
            assertFalse(tile.onActivated(this.world, 4, 64, 4, mock(FakePlayer.class), 1, 0.5F, 0.5F, 0.5F));

            EntityPlayer player = mock(EntityPlayer.class);
            player.capabilities = new PlayerCapabilities();
            player.capabilities.isCreativeMode = false;
            ItemStack tag = new ItemStack(new ItemNameTag());
            tag.setStackDisplayName("Home");
            tag.stackSize = 2;
            when(player.getCurrentEquippedItem()).thenReturn(tag);

            assertTrue(tile.onActivated(this.world, 4, 64, 4, player, 1, 0.5F, 0.5F, 0.5F));
            assertEquals("Home", tile.getName());
            assertEquals(1, tag.stackSize);
            verify(player, never()).setCurrentItemOrArmor(anyInt(), any());
        } finally {
            this.world.isRemote = false;
        }
    }

    /**
     * {@code Entity.boundingBox} is a public final field in 1.7.10, so the occupancy radius checks need it injected
     * reflectively rather than assigned.
     */
    private static void setBoundingBox(net.minecraft.entity.Entity entity, AxisAlignedBB box) {
        try {
            Field field = net.minecraft.entity.Entity.class.getDeclaredField("boundingBox");
            field.setAccessible(true);
            field.set(entity, box);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to set the entity bounding box", e);
        }
    }
}
