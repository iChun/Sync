package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.client.core.SyncConfirmation;
import com.mrfuzzihead.sync.client.core.TickHandlerClient;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.core.EventHandler;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent;
import cpw.mods.fml.relauncher.Side;
import ichun.client.keybind.KeyBind;
import ichun.client.keybind.KeyEvent;
import ichun.common.core.config.Config;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;

/**
 * Exercises the server side decisions in {@link EventHandler}: which shell a dying player is sent to, when the death
 * sync starts, what the damage and interaction handlers cancel, and what the login/logout handlers do to an
 * interrupted sync. The client-side handlers that hold real state (connect reset, radial mouse input, crosshair
 * overlay) are covered too; handlers that need a live {@code Minecraft} or GL context are not.
 */
public class EventHandlerTest {

    private static final int REQUIRED_POWER = 48000;

    private MockedStatic<PacketHandler> packets;
    private MockedStatic<ShellHandler> shells;

    private Config config;
    private CommonProxy proxy;
    private TickHandlerClient tickHandlerClient;
    private EventHandler handler;
    private World world;

    @Before
    public void setUp() throws Exception {
        ServerTaskQueue.clear();
        config = mock(Config.class);
        Sync.config = config;

        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(1);
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIRED_POWER);
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(0);
        when(config.getSessionInt("crossDimensionalSyncingOnDeath")).thenReturn(1);
        when(config.getInt("reduceHealthOnDeathSync")).thenReturn(3);
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(0);
        when(config.getInt("allowChunkLoading")).thenReturn(1);

        EnumMap<Side, FMLEmbeddedChannel> channels = new EnumMap<>(Side.class);
        channels.put(Side.CLIENT, mock(FMLEmbeddedChannel.class));
        channels.put(Side.SERVER, mock(FMLEmbeddedChannel.class));
        Sync.channels = channels;

        tickHandlerClient = new TickHandlerClient();
        proxy = mock(CommonProxy.class);
        proxy.tickHandlerClient = tickHandlerClient;
        Sync.proxy = proxy;

        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();
        SyncConfirmation.clear();

        packets = Mockito.mockStatic(PacketHandler.class);
        shells = Mockito.mockStatic(ShellHandler.class);

        world = world(0, false);
        handler = new EventHandler();
    }

    @After
    public void tearDown() {
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();
        SyncConfirmation.clear();

        shells.close();
        packets.close();

        ServerTaskQueue.clear();

        Sync.config = null;
        Sync.channels = null;
        Sync.proxy = null;
    }

    // ------------------------------------------------------------------ onClientConnect

    @Test
    public void clientConnectResetsTheClientMenuState() {
        tickHandlerClient.radialShow = true;
        tickHandlerClient.zoom = true;
        tickHandlerClient.lockTime = 42;
        tickHandlerClient.zoomTimer = 60;
        tickHandlerClient.zoomTimeout = 7;
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));
        tickHandlerClient.refusePlayerRender.put("Alice", 60);
        tickHandlerClient.lockedStorage = mock(TileEntityShellStorage.class);

        handler.onClientConnect(mock(ClientConnectedToServerEvent.class));

        assertFalse("the radial must not stay open across servers", tickHandlerClient.radialShow);
        assertFalse("a stale zoom must not survive the connection", tickHandlerClient.zoom);
        assertEquals(0, tickHandlerClient.lockTime);
        assertEquals(-10, tickHandlerClient.zoomTimer);
        assertEquals(0, tickHandlerClient.zoomTimeout);
        assertTrue("shells from the previous server must be dropped", tickHandlerClient.shells.isEmpty());
        assertTrue(
            "refusePlayerRender entries from the previous server must be dropped",
            tickHandlerClient.refusePlayerRender.isEmpty());
        assertNull("the locked storage block belongs to the previous world", tickHandlerClient.lockedStorage);
        verify(config).resetSession();
    }

    // ------------------------------------------------------------------ onMouseEvent

    @Test
    public void mouseEventAccumulatesAndClampsTheRadialDelta() {
        tickHandlerClient.radialShow = true;
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));

        MouseEvent first = mouseEvent(80, 0, 2);
        handler.onMouseEvent(first);

        assertEquals(0.8D, tickHandlerClient.radialDeltaX, 1.0E-9D);
        assertEquals(0.0D, tickHandlerClient.radialDeltaY, 1.0E-9D);

        MouseEvent second = mouseEvent(80, 0, 2);
        handler.onMouseEvent(second);

        double magnitude = Math.sqrt(
            tickHandlerClient.radialDeltaX * tickHandlerClient.radialDeltaX
                + tickHandlerClient.radialDeltaY * tickHandlerClient.radialDeltaY);
        assertEquals("a delta larger than the unit circle must be normalised", 1.0D, magnitude, 1.0E-9D);
        assertEquals("normalising must not rotate the vector", 1.0D, tickHandlerClient.radialDeltaX, 1.0E-9D);
        assertEquals("normalising must not rotate the vector", 0.0D, tickHandlerClient.radialDeltaY, 1.0E-9D);
    }

    @Test
    public void mouseEventDoesNotAccumulateWithoutShells() {
        tickHandlerClient.radialShow = true;

        handler.onMouseEvent(mouseEvent(80, 40, 2));

        assertEquals("an empty radial must ignore the mouse", 0.0D, tickHandlerClient.radialDeltaX, 1.0E-9D);
        assertEquals("an empty radial must ignore the mouse", 0.0D, tickHandlerClient.radialDeltaY, 1.0E-9D);
        assertTrue(tickHandlerClient.shells.isEmpty());
    }

    @Test
    public void mouseEventCancelsLeftAndRightClicksOnly() {
        tickHandlerClient.radialShow = true;
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));

        MouseEvent left = mouseEvent(0, 0, 0);
        handler.onMouseEvent(left);
        verify(left).setCanceled(true);

        MouseEvent right = mouseEvent(0, 0, 1);
        handler.onMouseEvent(right);
        verify(right).setCanceled(true);

        MouseEvent middle = mouseEvent(0, 0, 2);
        handler.onMouseEvent(middle);
        verify(middle, never()).setCanceled(anyBoolean());
    }

    @Test
    public void mouseEventIsInertWhenTheRadialIsClosed() {
        tickHandlerClient.radialShow = false;
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));

        MouseEvent event = mouseEvent(80, 80, 0);
        handler.onMouseEvent(event);

        assertEquals(0.0D, tickHandlerClient.radialDeltaX, 1.0E-9D);
        assertEquals(0.0D, tickHandlerClient.radialDeltaY, 1.0E-9D);
        verify(event, never()).setCanceled(anyBoolean());
    }

    // ------------------------------------------------------------------ onRenderGameOverlayPre

    @Test
    public void crosshairOverlayIsCanceledOnlyWhileTheRadialIsOpen() {
        tickHandlerClient.radialShow = true;
        RenderGameOverlayEvent.Pre openCrosshair = overlayEvent(ElementType.CROSSHAIRS);
        handler.onRenderGameOverlayPre(openCrosshair);
        verify(openCrosshair).setCanceled(true);

        tickHandlerClient.radialShow = false;
        RenderGameOverlayEvent.Pre closedCrosshair = overlayEvent(ElementType.CROSSHAIRS);
        handler.onRenderGameOverlayPre(closedCrosshair);
        verify(closedCrosshair, never()).setCanceled(anyBoolean());

        tickHandlerClient.radialShow = true;
        RenderGameOverlayEvent.Pre hotbar = overlayEvent(ElementType.HOTBAR);
        handler.onRenderGameOverlayPre(hotbar);
        verify(hotbar, never()).setCanceled(anyBoolean());
    }

    // ------------------------------------------------------------------ onServerTick

    @Test
    public void serverTickStartDrainsQueuedWorldWork() {
        AtomicBoolean startTaskRan = new AtomicBoolean(false);
        AtomicBoolean endTaskRan = new AtomicBoolean(false);

        ServerTaskQueue.enqueue(() -> startTaskRan.set(true));
        handler.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));

        assertTrue(startTaskRan.get());
        assertEquals(0, ServerTaskQueue.size());

        ServerTaskQueue.enqueue(() -> endTaskRan.set(true));
        handler.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));

        assertFalse(endTaskRan.get());
    }

    // ------------------------------------------------------------------ getClosestRespawnShell

    @Test
    public void returnsNullWhenNoShellsAreRegistered() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 0.0D, 0.0D, 0, world);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void returnsTheNearestShellInTheSameDimension() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        storage(world, 20, 64, 0, "Alice", false);
        TileEntityDualVertical near = storage(world, 3, 64, 0, "Alice", false);

        assertSame(near, EventHandler.getClosestRespawnShell(player));
        assertEquals(
            2,
            ShellHandler.playerShells.get("Alice")
                .size());
    }

    @Test
    public void prefersTheNearestHomeShellWhenConfigured() {
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(1);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        storage(world, 2, 64, 0, "Alice", false);
        TileEntityDualVertical home = storage(world, 30, 64, 0, "Alice", true);

        assertSame(home, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void ignoresTheHomePreferenceWhenItIsDisabled() {
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(0);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        TileEntityDualVertical near = storage(world, 2, 64, 0, "Alice", false);
        storage(world, 30, 64, 0, "Alice", true);

        assertSame(near, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void ignoresOtherDimensionsWhenCrossDimensionalSyncingIsDisabled() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(0);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        storage(world(-1, false), 4, 64, 4, "Alice", false);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void usesAnotherDimensionWhenCrossDimensionalSyncingIsAllowed() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityDualVertical netherShell = storage(world(-1, false), 4, 64, 4, "Alice", false);

        assertSame(netherShell, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void ignoresOtherDimensionsWhenDeathSyncingAcrossDimensionsIsOff() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getSessionInt("crossDimensionalSyncingOnDeath")).thenReturn(0);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        storage(world(-1, false), 4, 64, 4, "Alice", false);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void prefersACrossDimensionHomeShellOverANearbyStorageShell() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(1);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        storage(world, 1, 64, 0, "Alice", false);
        TileEntityDualVertical netherHome = storage(world(-1, false), 4, 64, 4, "Alice", true);

        assertSame(netherHome, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void skipsShellConstructorsWhenOnlyStorageShellsMayBeUsed() {
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(1);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        constructor(world, 1, 64, 0, "Alice", REQUIRED_POWER * 2);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void usesAFullyBuiltShellConstructorWhenOverrideAllowsAnyShell() {
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(2);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityShellConstructor built = constructor(world, 1, 64, 0, "Alice", REQUIRED_POWER);

        assertSame(built, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void skipsShellConstructorsThatAreNotBuiltYet() {
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(2);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        constructor(world, 1, 64, 0, "Alice", REQUIRED_POWER - 1.0F);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void asksThePlayerForAFreshShellListWhenATileEntityIsStale() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        TileEntityDualVertical stale = mockDualVertical(world, 1, 64, 0, "Alice", false);
        ShellHandler.playerShells.put("Alice", stale);
        when(world.getTileEntity(1, 64, 0)).thenReturn(mock(TileEntity.class));

        assertNull(EventHandler.getClosestRespawnShell(player));
        shells.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    // ------------------------------------------------------------------ onLivingDeath

    @Test
    public void deathSyncIsIgnoredWhenTheOverrideConfigIsOff() {
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(0);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);
        storage(world, 1, 64, 0, "Alice", false);

        handler.onLivingDeath(new LivingDeathEvent(player, mock(DamageSource.class)));

        verify(player, never()).setHealth(anyFloat());
        packets.verifyNoInteractions();
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void deathSyncOnlyHandlesServerSidePlayers() {
        EntityPlayer notAServerPlayer = mock(EntityPlayer.class);
        notAServerPlayer.worldObj = world;
        storage(world, 1, 64, 0, "Alice", false);

        handler.onLivingDeath(new LivingDeathEvent(notAServerPlayer, mock(DamageSource.class)));

        verify(notAServerPlayer, never()).setHealth(anyFloat());
        packets.verifyNoInteractions();
    }

    @Test
    public void deathSyncIgnoresFakePlayers() {
        FakePlayer fakePlayer = mock(FakePlayer.class);
        fakePlayer.worldObj = world;
        when(fakePlayer.getCommandSenderName()).thenReturn("Alice");
        storage(world, 1, 64, 0, "Alice", false);

        handler.onLivingDeath(new LivingDeathEvent(fakePlayer, mock(DamageSource.class)));

        verify(fakePlayer, never()).setHealth(anyFloat());
        packets.verifyNoInteractions();
    }

    @Test
    public void deathSyncIgnoresTheClientSideCopyOfThePlayer() throws Exception {
        World clientWorld = world(0, true);
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, clientWorld);
        storage(world, 1, 64, 0, "Alice", false);

        handler.onLivingDeath(new LivingDeathEvent(player, mock(DamageSource.class)));

        verify(player, never()).setHealth(anyFloat());
        packets.verifyNoInteractions();
    }

    @Test
    public void deathSyncDoesNothingWithoutAnAvailableShell() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

        handler.onLivingDeath(new LivingDeathEvent(player, mock(DamageSource.class)));

        verify(player, never()).setHealth(anyFloat());
        packets.verifyNoInteractions();
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertFalse(
            player.getEntityData()
                .getBoolean("isDeathSyncing"));
    }

    @Test
    public void deathSyncOverridesDeathAndAppliesTheHealthPenalty() {
        NBTTagCompound data = new NBTTagCompound();
        EntityPlayerMP player = player("Alice", data, 1.5D, 64.0D, 2.5D, 0, world);
        TileEntityDualVertical shell = storage(world, 9, 64, 9, "Alice", false);

        handler.onLivingDeath(new LivingDeathEvent(player, mock(DamageSource.class)));

        verify(player).setHealth(20.0F);
        assertEquals("the shell must be told to resync the player", 120, shell.resyncPlayer);
        assertTrue(data.getBoolean("isDeathSyncing"));
        assertSame(shell, ShellHandler.syncInProgress.get("Alice"));
        assertEquals(
            "the configured health penalty must be persisted",
            3,
            data.getCompoundTag("PlayerPersisted")
                .getInteger("Sync_HealthReduction"));

        ArgumentCaptor<AbstractPacket> toPlayer = ArgumentCaptor.forClass(AbstractPacket.class);
        packets
            .verify(() -> PacketHandler.sendToPlayer(any(EnumMap.class), toPlayer.capture(), any(EntityPlayer.class)));
        PacketZoomCamera zoom = (PacketZoomCamera) toPlayer.getValue();
        assertTrue(zoom.zoomDeath);
        assertEquals(1, zoom.posX);
        assertEquals(64, zoom.posY);
        assertEquals(2, zoom.posZ);
        assertEquals(0, zoom.dimID);

        ArgumentCaptor<AbstractPacket> toAll = ArgumentCaptor.forClass(AbstractPacket.class);
        packets.verify(() -> PacketHandler.sendToAll(any(EnumMap.class), toAll.capture()));
        PacketPlayerDeath death = (PacketPlayerDeath) toAll.getValue();
        assertEquals("Alice", death.playerName);
        assertTrue(death.doDeathAnim);
    }

    @Test
    public void deathSyncAccumulatesTheHealthPenaltyWhileAlreadyResyncing() {
        NBTTagCompound data = new NBTTagCompound();
        NBTTagCompound persisted = new NBTTagCompound();
        persisted.setInteger("Sync_HealthReduction", 2);
        data.setTag("PlayerPersisted", persisted);

        EntityPlayerMP player = player("Alice", data, 1.5D, 64.0D, 2.5D, 0, world);
        TileEntityDualVertical shell = storage(world, 9, 64, 9, "Alice", false);
        ShellHandler.syncInProgress.put("Alice", shell);

        handler.onLivingDeath(new LivingDeathEvent(player, mock(DamageSource.class)));

        assertEquals(5, persisted.getInteger("Sync_HealthReduction"));
        assertFalse("an ongoing sync must not be flagged again", data.getBoolean("isDeathSyncing"));
        assertSame(shell, ShellHandler.syncInProgress.get("Alice"));
    }

    @Test
    public void livingDeathIsCanceledWhenAShellIsAvailable() {
        NBTTagCompound data = new NBTTagCompound();
        EntityPlayerMP player = player("Alice", data, 1.0D, 64.0D, 1.0D, 0, world);
        TileEntityDualVertical shell = storage(world, 9, 64, 9, "Alice", false);

        LivingDeathEvent event = new CancelableLivingDeathEvent(player, mock(DamageSource.class));
        handler.onLivingDeath(event);

        assertTrue("the death must be canceled so the dying body does not drop its inventory", event.isCanceled());
        assertEquals(120, shell.resyncPlayer);
        assertSame(shell, ShellHandler.syncInProgress.get("Alice"));
        assertTrue(data.getBoolean("isDeathSyncing"));
    }

    @Test
    public void livingDeathIsNotCanceledWithoutAShell() {
        NBTTagCompound data = new NBTTagCompound();
        EntityPlayerMP player = player("Alice", data, 1.0D, 64.0D, 1.0D, 0, world);

        LivingDeathEvent event = new LivingDeathEvent(player, mock(DamageSource.class));
        handler.onLivingDeath(event);

        assertFalse(event.isCanceled());
        verify(player, never()).setHealth(anyFloat());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void livingDeathIsNotCanceledWhenTheOverrideIsDisabled() {
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(0);

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);
        storage(world, 9, 64, 9, "Alice", false);

        LivingDeathEvent event = new LivingDeathEvent(player, mock(DamageSource.class));
        handler.onLivingDeath(event);

        assertFalse(event.isCanceled());
        verify(player, never()).setHealth(anyFloat());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    // ------------------------------------------------------------------ onPlayerDrops

    @Test
    public void playerDropsAreCanceledWhileDeathSyncing() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);

        PlayerDropsEvent event = cancelablePlayerDrops(player);
        handler.onPlayerDrops(event);

        assertTrue("the dying body must not drop the inventory that the shell snapshot restores", event.isCanceled());
    }

    @Test
    public void playerDropsOnAnUntransformedEventDoNotThrow() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);

        PlayerDropsEvent event = playerDrops(player);
        handler.onPlayerDrops(event);

        assertFalse(
            "without FML's transformer the event reports itself as not cancelable, so the handler must not throw",
            event.isCanceled());
    }

    @Test
    public void playerDropsAreCanceledWhileASyncIsInProgress() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        PlayerDropsEvent event = cancelablePlayerDrops(player);
        handler.onPlayerDrops(event);

        assertTrue(event.isCanceled());
    }

    @Test
    public void playerDropsAreNotCanceledForAnUnrelatedPlayer() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        PlayerDropsEvent event = playerDrops(player);
        handler.onPlayerDrops(event);

        assertFalse(event.isCanceled());
    }

    @Test
    public void playerDropsAreNotCanceledForANonPlayerEntity() {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        when(player.getEntityData()).thenReturn(new NBTTagCompound());

        PlayerDropsEvent event = playerDrops(player);
        handler.onPlayerDrops(event);

        assertFalse(event.isCanceled());
    }

    // ------------------------------------------------------------------ onEntityHurt / onEntityAttacked

    @Test
    public void cancelsDamageWhileThePlayerIsDeathSyncing() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);

        LivingHurtEvent event = hurtEvent(player, mock(DamageSource.class));
        handler.onEntityHurt(event);

        verify(event).setCanceled(true);
    }

    @Test
    public void cancelsDamageWhileASyncIsInProgress() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        LivingHurtEvent event = hurtEvent(player, mock(DamageSource.class));
        handler.onEntityHurt(event);

        verify(event).setCanceled(true);
    }

    @Test
    public void letsVoidDamageThroughDuringASync() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        LivingHurtEvent event = hurtEvent(player, DamageSource.outOfWorld);
        handler.onEntityHurt(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void letsNormalDamageThroughWhenNoSyncIsRunning() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        LivingHurtEvent event = hurtEvent(player, mock(DamageSource.class));
        handler.onEntityHurt(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void cancelsAttacksWhileASyncIsInProgress() {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        LivingAttackEvent event = attackEvent(player, mock(DamageSource.class));
        handler.onEntityAttacked(event);

        verify(event).setCanceled(true);
    }

    @Test
    public void letsVoidAttacksThroughDuringASync() {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        LivingAttackEvent event = attackEvent(player, DamageSource.outOfWorld);
        handler.onEntityAttacked(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    // ------------------------------------------------------------------ item handling

    @Test
    public void blocksItemPickupWhileASyncIsInProgress() {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        EntityItemPickupEvent event = pickupEvent(player);
        handler.onItemPickup(event);

        verify(event).setCanceled(true);
    }

    @Test
    public void allowsItemPickupWhenNoSyncIsRunning() {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");

        EntityItemPickupEvent event = pickupEvent(player);
        handler.onItemPickup(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void blocksItemTossWhileASyncIsInProgress() throws Exception {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));

        ItemTossEvent event = mock(ItemTossEvent.class);
        setField(ItemTossEvent.class, event, "player", player);
        handler.onItemToss(event);

        verify(event).setCanceled(true);
    }

    // ------------------------------------------------------------------ onPlayerLogin

    @Test
    public void loginSendsTheSessionPacketAndRefreshesTheShellList() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        handler.onPlayerLogin(new PlayerLoggedInEvent(player));

        shells.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));

        ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
        packets.verify(() -> PacketHandler.sendToPlayer(any(EnumMap.class), sent.capture(), any(EntityPlayer.class)));
        assertTrue(
            sent.getAllValues()
                .get(0) instanceof PacketSession);
        verify(player, never()).setDead();
    }

    @Test
    public void loginWithoutAShellKillsAPlayerThatWasMidDeathSync() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);

        handler.onPlayerLogin(new PlayerLoggedInEvent(player));

        verify(player).setDead();
        verify(player).setHealth(0.0F);
        assertFalse(data.getBoolean("isDeathSyncing"));
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void loginWithAShellResumesTheInterruptedDeathSync() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.5D, 64.0D, 0.5D, 0, world);
        TileEntityDualVertical shell = storage(world, 7, 64, 7, "Alice", false);

        handler.onPlayerLogin(new PlayerLoggedInEvent(player));

        verify(player).setHealth(20.0F);
        assertEquals(120, shell.resyncPlayer);
        assertSame(shell, ShellHandler.syncInProgress.get("Alice"));

        ArgumentCaptor<AbstractPacket> toAll = ArgumentCaptor.forClass(AbstractPacket.class);
        packets.verify(() -> PacketHandler.sendToAll(any(EnumMap.class), toAll.capture()));
        assertTrue(toAll.getValue() instanceof PacketPlayerDeath);
        verify(player, never()).setDead();
    }

    // ------------------------------------------------------------------ onPlayerLogout

    @Test
    public void logoutAbortsAndResetsAShellThatIsMidResync() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityDualVertical shell = mockDualVertical(world, 3, 64, 3, "Alice", false);
        shell.resyncPlayer = 120;
        shell.resyncOrigin = mock(TileEntityDualVertical.class);
        ShellHandler.syncInProgress.put("Alice", shell);

        handler.onPlayerLogout(new PlayerLoggedOutEvent(player));

        assertEquals(-10, shell.resyncPlayer);
        verify(shell).reset();
        verify(world).markBlockForUpdate(3, 64, 3);
        verify(world).markBlockForUpdate(3, 65, 3);
        assertFalse(ShellHandler.syncInProgress.containsKey("Alice"));
    }

    @Test
    public void logoutKeepsTheShellWhenTheResyncHasNotProgressedFarEnough() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityDualVertical shell = mockDualVertical(world, 3, 64, 3, "Alice", false);
        shell.resyncPlayer = 40;
        shell.resyncOrigin = mock(TileEntityDualVertical.class);
        ShellHandler.syncInProgress.put("Alice", shell);

        handler.onPlayerLogout(new PlayerLoggedOutEvent(player));

        assertEquals(40, shell.resyncPlayer);
        verify(shell, never()).reset();
        assertFalse(ShellHandler.syncInProgress.containsKey("Alice"));
    }

    @Test
    public void logoutIgnoresPlayersThatAreNotSyncing() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        handler.onPlayerLogout(new PlayerLoggedOutEvent(player));

        assertTrue(ShellHandler.syncInProgress.isEmpty());
        verify(world, never()).markBlockForUpdate(any(int.class), any(int.class), any(int.class));
    }

    // ------------------------------------------------------------------ onEntityInteract

    @Test
    public void treadmillInteractionLaunchesTheLatchedEntity() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;
        pig.posY = 2.0D;
        pig.posZ = 3.0D;
        Sync.treadmillEntityHashMap.put(pig.getClass(), 2);

        TileEntityTreadmill treadmill = mock(TileEntityTreadmill.class);
        treadmill.latchedEnt = pig;
        treadmill.face = 0;
        treadmill.back = false;
        when(treadmill.getWorldObj()).thenReturn(world);
        when(world.getTileEntity(1, 2, 3)).thenReturn(treadmill);

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        assertEquals(1.3, pig.motionZ, 0.0D);
        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        verify(event).setCanceled(true);
    }

    @Test
    public void treadmillInteractionIgnoresEntitiesThatAreNotLatched() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;
        pig.posY = 2.0D;
        pig.posZ = 3.0D;
        Sync.treadmillEntityHashMap.put(pig.getClass(), 2);

        TileEntityTreadmill treadmill = mock(TileEntityTreadmill.class);
        treadmill.latchedEnt = mock(EntityPig.class);
        when(treadmill.getWorldObj()).thenReturn(world);
        when(world.getTileEntity(1, 2, 3)).thenReturn(treadmill);

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        assertEquals(0.0D, pig.motionZ, 0.0D);
        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void treadmillInteractionIgnoresNonTreadmillBlocks() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;
        pig.posY = 2.0D;
        pig.posZ = 3.0D;
        Sync.treadmillEntityHashMap.put(pig.getClass(), 2);
        when(world.getTileEntity(1, 2, 3)).thenReturn(mock(TileEntity.class));

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void treadmillInteractionIgnoresEntityTypesThatAreNotRegistered() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        verify(event, never()).setCanceled(anyBoolean());
        verify(world, never()).getTileEntity(any(int.class), any(int.class), any(int.class));
    }

    // ------------------------------------------------------------------ helpers

    private static PlayerDropsEvent playerDrops(EntityPlayer player) {
        return new PlayerDropsEvent(player, DamageSource.outOfWorld, new ArrayList<EntityItem>(), false);
    }

    private static PlayerDropsEvent cancelablePlayerDrops(EntityPlayer player) {
        return new CancelablePlayerDropsEvent(player);
    }

    /**
     * FML's event transformer rewrites {@code @Cancelable} event classes so {@code isCancelable()} returns true. Unit
     * tests run without that transformer, so a cancellation assertion needs a subclass that reports cancelable
     * explicitly; these two types exercise that contract.
     */
    private static final class CancelableLivingDeathEvent extends LivingDeathEvent {

        private CancelableLivingDeathEvent(net.minecraft.entity.EntityLivingBase entity, DamageSource source) {
            super(entity, source);
        }

        @Override
        public boolean isCancelable() {
            return true;
        }
    }

    private static final class CancelablePlayerDropsEvent extends PlayerDropsEvent {

        private CancelablePlayerDropsEvent(EntityPlayer player) {
            super(player, DamageSource.outOfWorld, new ArrayList<EntityItem>(), false);
        }

        @Override
        public boolean isCancelable() {
            return true;
        }
    }

    private static LivingHurtEvent hurtEvent(EntityPlayerMP player, DamageSource source) {
        LivingHurtEvent event = mock(LivingHurtEvent.class);
        setFieldQuietly(LivingEvent.class, event, "entityLiving", player);
        setFieldQuietly(LivingHurtEvent.class, event, "source", source);
        return event;
    }

    private static LivingAttackEvent attackEvent(EntityPlayer player, DamageSource source) {
        LivingAttackEvent event = mock(LivingAttackEvent.class);
        setFieldQuietly(LivingEvent.class, event, "entityLiving", player);
        setFieldQuietly(LivingAttackEvent.class, event, "source", source);
        return event;
    }

    private static EntityItemPickupEvent pickupEvent(EntityPlayer player) {
        EntityItemPickupEvent event = mock(EntityItemPickupEvent.class);
        setFieldQuietly(PlayerEvent.class, event, "entityPlayer", player);
        return event;
    }

    private static EntityInteractEvent interactEvent(EntityPig pig) {
        EntityInteractEvent event = mock(EntityInteractEvent.class);
        setFieldQuietly(EntityInteractEvent.class, event, "target", pig);
        return event;
    }

    /**
     * Stubs a mouse event: the fields the handler reads are {@code public final} on Forge's event, so reflection is the
     * only way to give a mock its payload. A mock is used because FML's event transformer does not run here, which
     * makes {@code setCanceled} throw on a real uncancelable instance.
     */
    private static MouseEvent mouseEvent(int dx, int dy, int button) {
        MouseEvent event = mock(MouseEvent.class);
        setFinalField(MouseEvent.class, event, "dx", dx);
        setFinalField(MouseEvent.class, event, "dy", dy);
        setFinalField(MouseEvent.class, event, "button", button);
        return event;
    }

    private static RenderGameOverlayEvent.Pre overlayEvent(ElementType type) {
        RenderGameOverlayEvent.Pre event = mock(RenderGameOverlayEvent.Pre.class);
        setFinalField(RenderGameOverlayEvent.class, event, "type", type);
        return event;
    }

    private static void setFinalField(Class<?> owner, Object target, String name, Object value) {
        try {
            setField(owner, target, name, value);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to set final field " + name, e);
        }
    }

    private static void setFieldQuietly(Class<?> owner, Object target, String name, Object value) {
        try {
            setField(owner, target, name, value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static World world(int dimensionId, boolean remote) throws Exception {
        World world = mock(World.class);
        world.isRemote = remote;
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        setField(World.class, world, "provider", provider);
        return world;
    }

    private EntityPlayerMP player(String name, NBTTagCompound data, double x, double y, double z, int dimension,
        World playerWorld) {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        player.worldObj = playerWorld;
        player.dimension = dimension;
        player.posX = x;
        player.posY = y;
        player.posZ = z;
        when(player.getCommandSenderName()).thenReturn(name);
        when(player.getEntityData()).thenReturn(data);
        when(player.getDistance(anyDouble(), anyDouble(), anyDouble())).thenAnswer(invocation -> {
            double dx = (Double) invocation.getArgument(0) - player.posX;
            double dy = (Double) invocation.getArgument(1) - player.posY;
            double dz = (Double) invocation.getArgument(2) - player.posZ;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        });
        return player;
    }

    private TileEntityDualVertical storage(World shellWorld, int x, int y, int z, String owner, boolean home) {
        TileEntityDualVertical dv = mockDualVertical(shellWorld, x, y, z, owner, home);
        ShellHandler.playerShells.put(owner, dv);
        return dv;
    }

    private TileEntityDualVertical mockDualVertical(World shellWorld, int x, int y, int z, String owner, boolean home) {
        TileEntityDualVertical dv = mock(TileEntityDualVertical.class);
        dv.xCoord = x;
        dv.yCoord = y;
        dv.zCoord = z;
        dv.isHomeUnit = home;
        when(dv.getWorldObj()).thenReturn(shellWorld);
        when(dv.getPlayerName()).thenReturn(owner);
        when(shellWorld.getTileEntity(x, y, z)).thenReturn(dv);
        return dv;
    }

    private TileEntityShellConstructor constructor(World shellWorld, int x, int y, int z, String owner,
        float progress) {
        TileEntityShellConstructor dv = mock(TileEntityShellConstructor.class);
        dv.xCoord = x;
        dv.yCoord = y;
        dv.zCoord = z;
        dv.constructionProgress = progress;
        when(dv.getWorldObj()).thenReturn(shellWorld);
        when(dv.getPlayerName()).thenReturn(owner);
        when(shellWorld.getTileEntity(x, y, z)).thenReturn(dv);
        ShellHandler.playerShells.put(owner, dv);
        return dv;
    }

    // ------------------------------------------------------------------ restored persisted shells

    private static WorldServer worldServer(int dimensionId) throws Exception {
        WorldServer world = mock(WorldServer.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        setField(World.class, world, "provider", provider);
        return world;
    }

    private static TileEntityDualVertical mockRestoredShell(WorldServer restoredWorld, String owner, int x, int y,
        int z) {
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;
        when(shell.getWorldObj()).thenReturn(restoredWorld);
        when(shell.getPlayerName()).thenReturn(owner);
        when(restoredWorld.getTileEntity(x, y, z)).thenReturn(shell);
        return shell;
    }

    private static ShellRegistryData.Record record(String owner, int dim, int x, int y, int z) {
        return new ShellRegistryData.Record(owner, "Backup", "storage", dim, x, y, z, false);
    }

    @Test
    public void aPersistedShellInAnUnloadedChunkIsRestoredOnDeath() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(false);
        TileEntityDualVertical restored = mockRestoredShell(restoredWorld, "Alice", 10, 64, 10);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            TileEntityDualVertical result = EventHandler.getClosestRespawnShell(player);

            assertSame(restored, result);
            verify(chunkProvider).loadChunk(0, 0);
            shells.verify(() -> ShellHandler.addShell("Alice", restored, true));
        }
    }

    @Test
    public void aPersistedShellInALoadedChunkIsRestoredWithoutLoadingIt() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);
        TileEntityDualVertical restored = mockRestoredShell(restoredWorld, "Alice", 10, 64, 10);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(restored, EventHandler.getClosestRespawnShell(player));
            verify(chunkProvider, never()).loadChunk(0, 0);
        }
    }

    @Test
    public void aPersistedShellInAnUnloadedDimensionIsSkipped() throws Exception {
        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(null);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertNull(EventHandler.getClosestRespawnShell(player));
            shells.verify(() -> ShellHandler.addShell(any(), any(), anyBoolean()), never());
        }
    }

    @Test
    public void aPersistedShellWhoseBlockIsGoneIsSkipped() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertNull(EventHandler.getClosestRespawnShell(player));
        }
    }

    @Test
    public void aPersistedShellNowOwnedBySomeoneElseIsSkipped() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);
        mockRestoredShell(restoredWorld, "Bob", 10, 64, 10);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertNull(EventHandler.getClosestRespawnShell(player));
        }
    }

    @Test
    public void aPersistedShellInABlacklistedDimensionIsNotRestored() throws Exception {
        when(config.getString("dimensionBlacklist")).thenReturn("0");

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertNull(EventHandler.getClosestRespawnShell(player));
            dimensionManager.verifyNoInteractions();
        }
    }

    @Test
    public void aLiveShellInABlacklistedDimensionIsNotChosenOnDeath() throws Exception {
        when(config.getString("dimensionBlacklist")).thenReturn("0");
        storage(world, 10, 64, 10, "Alice", false);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertNull(EventHandler.getClosestRespawnShell(player));
            dimensionManager.verifyNoInteractions();
        }
    }

    @Test
    public void aPersistedShellThatIsAlreadyLiveIsNotRestoredAgain() throws Exception {
        TileEntityDualVertical live = storage(world, 10, 64, 10, "Alice", false);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(live, EventHandler.getClosestRespawnShell(player));
            dimensionManager.verifyNoInteractions();
        }
    }

    @Test
    public void aPersistedRecordOnATopHalfResolvesToTheBottomHalf() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);

        TileEntityDualVertical bottom = mockRestoredShell(restoredWorld, "Alice", 10, 64, 10);
        TileEntityDualVertical top = mock(TileEntityDualVertical.class);
        top.top = true;
        top.pair = bottom;
        top.xCoord = 10;
        top.yCoord = 65;
        top.zCoord = 10;
        when(top.getWorldObj()).thenReturn(restoredWorld);
        when(restoredWorld.getTileEntity(10, 64, 10)).thenReturn(top);
        when(bottom.getWorldObj()).thenReturn(restoredWorld);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(bottom, EventHandler.getClosestRespawnShell(player));
        }
    }

    // ------------------------------------------------------------------ onWorldLoad

    @Test
    public void worldLoadLoadsTheRegistryForTheServerOverworld() throws Exception {
        World overworld = world(0, false);

        handler.onWorldLoad(new WorldEvent.Load(overworld));

        shells.verify(() -> ShellHandler.loadRegistry(overworld));
    }

    @Test
    public void worldLoadIgnoresNullClientAndOtherWorlds() throws Exception {
        World clientWorld = world(0, true);
        World nether = world(-1, false);
        World noProvider = mock(World.class);
        noProvider.isRemote = false;

        handler.onWorldLoad(new WorldEvent.Load(null));
        handler.onWorldLoad(new WorldEvent.Load(clientWorld));
        handler.onWorldLoad(new WorldEvent.Load(nether));
        handler.onWorldLoad(new WorldEvent.Load(noProvider));

        shells.verify(() -> ShellHandler.loadRegistry(any(World.class)), never());
    }

    // ------------------------------------------------------------------ onKeyEvent

    @Test
    public void keyEventSelectsABuiltShellAndRequestsSync() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.radialDeltaX = 1.0D;
            tickHandlerClient.radialDeltaY = 0.0D;
            ShellState state = new ShellState(4, 64, 6, 0);
            state.playerState = mock(EntityPlayer.class);
            state.buildProgress = REQUIRED_POWER;
            tickHandlerClient.shells.add(state);

            TileEntityShellStorage locked = mock(TileEntityShellStorage.class);
            locked.xCoord = 1;
            locked.yCoord = 2;
            locked.zCoord = 3;
            when(locked.getWorldObj()).thenReturn(world);
            tickHandlerClient.lockedStorage = locked;

            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToServer(any(EnumMap.class), sent.capture()));
            assertTrue(sent.getValue() instanceof PacketSyncRequest);
            PacketSyncRequest request = (PacketSyncRequest) sent.getValue();
            assertEquals(1, request.xCoord);
            assertEquals(3, request.zCoord);
            assertEquals(0, request.dimID);
            assertEquals(4, request.shellPosX);
            assertEquals(6, request.shellPosZ);
            assertEquals(0, request.shellDimID);
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);
        }
    }

    @Test
    public void keyEventSendsConfirmedWhenTheTargetWasExpected() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.radialDeltaX = 1.0D;
            tickHandlerClient.radialDeltaY = 0.0D;
            ShellState state = new ShellState(4, 64, 6, 0);
            state.playerState = mock(EntityPlayer.class);
            state.buildProgress = REQUIRED_POWER;
            tickHandlerClient.shells.add(state);

            TileEntityShellStorage locked = mock(TileEntityShellStorage.class);
            locked.xCoord = 1;
            locked.yCoord = 2;
            locked.zCoord = 3;
            when(locked.getWorldObj()).thenReturn(world);
            tickHandlerClient.lockedStorage = locked;

            SyncConfirmation.expect(4, 64, 6, 0, System.currentTimeMillis());
            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToServer(any(EnumMap.class), sent.capture()));
            PacketSyncRequest request = (PacketSyncRequest) sent.getValue();
            assertTrue(request.confirmed);
            assertEquals(4, request.shellPosX);
            assertEquals(64, request.shellPosY);
            assertEquals(6, request.shellPosZ);
            assertEquals(0, request.shellDimID);
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);
        }
    }

    @Test
    public void keyEventSendsUnconfirmedWithoutAPendingExpectation() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.radialDeltaX = 1.0D;
            tickHandlerClient.radialDeltaY = 0.0D;
            ShellState state = new ShellState(4, 64, 6, 0);
            state.playerState = mock(EntityPlayer.class);
            state.buildProgress = REQUIRED_POWER;
            tickHandlerClient.shells.add(state);

            TileEntityShellStorage locked = mock(TileEntityShellStorage.class);
            locked.xCoord = 1;
            locked.yCoord = 2;
            locked.zCoord = 3;
            when(locked.getWorldObj()).thenReturn(world);
            tickHandlerClient.lockedStorage = locked;

            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToServer(any(EnumMap.class), sent.capture()));
            PacketSyncRequest request = (PacketSyncRequest) sent.getValue();
            assertFalse(request.confirmed);
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);
        }
    }

    @Test
    public void keyEventSkipsRequestForUnbuiltShellOrMissingStorage() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.radialDeltaX = 1.0D;
            tickHandlerClient.radialDeltaY = 0.0D;
            ShellState state = new ShellState(4, 64, 6, 0);
            state.playerState = mock(EntityPlayer.class);
            state.buildProgress = REQUIRED_POWER - 1.0F;
            tickHandlerClient.shells.add(state);
            tickHandlerClient.lockedStorage = mock(TileEntityShellStorage.class);

            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            state.buildProgress = REQUIRED_POWER;
            tickHandlerClient.radialShow = true;
            tickHandlerClient.lockedStorage = null;
            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            packets.verify(() -> PacketHandler.sendToServer(any(EnumMap.class), any(AbstractPacket.class)), never());
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);
        }
    }

    @Test
    public void keyEventWithNoSelectionClosesTheRadialWithoutSending() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.radialDeltaX = 0.0D;
            tickHandlerClient.radialDeltaY = 0.0D;
            tickHandlerClient.lockedStorage = mock(TileEntityShellStorage.class);

            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));

            packets.verify(() -> PacketHandler.sendToServer(any(EnumMap.class), any(AbstractPacket.class)), never());
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);
        }
    }

    @Test
    public void keyEventCancelBindingAndInactiveInputsLeaveTheMenuAlone() throws Exception {
        WorldClient clientWorld = mockClientWorld(0);
        Minecraft mc = mock(Minecraft.class);
        mc.currentScreen = null;
        setField(Minecraft.class, mc, "theWorld", clientWorld);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            tickHandlerClient.radialShow = true;
            tickHandlerClient.lockedStorage = mock(TileEntityShellStorage.class);
            handler.onKeyEvent(new KeyEvent(keyBind(-99, true), false));
            assertFalse(tickHandlerClient.radialShow);
            assertNull(tickHandlerClient.lockedStorage);

            TileEntityShellStorage locked = mock(TileEntityShellStorage.class);
            tickHandlerClient.radialShow = true;
            tickHandlerClient.lockedStorage = locked;
            handler.onKeyEvent(new KeyEvent(keyBind(42, true), false));
            assertTrue(tickHandlerClient.radialShow);
            assertSame(locked, tickHandlerClient.lockedStorage);

            handler.onKeyEvent(new KeyEvent(keyBind(-100, false), false));
            assertTrue(tickHandlerClient.radialShow);
            assertSame(locked, tickHandlerClient.lockedStorage);

            mc.currentScreen = mock(net.minecraft.client.gui.GuiScreen.class);
            handler.onKeyEvent(new KeyEvent(keyBind(-100, true), false));
            assertTrue(tickHandlerClient.radialShow);
            assertSame(locked, tickHandlerClient.lockedStorage);
        }
    }

    // ------------------------------------------------------------------ onRenderPlayer

    @Test
    public void renderPlayerHidesDeadPlayerAndLiftsTheCorpse() throws Exception {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        when(player.isEntityAlive()).thenReturn(false);
        player.posX = 1.5D;
        player.posY = 64.0D;
        player.posZ = 2.5D;
        player.rotationYaw = 45.0F;
        player.deathTime = 9;
        tickHandlerClient.refusePlayerRender.put("Alice", 61);
        Minecraft mc = mock(Minecraft.class);
        setField(Minecraft.class, mc, "thePlayer", null);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);
            RenderPlayerEvent.Pre event = renderPre(player);

            handler.onRenderPlayer(event);

            verify(event).setCanceled(true);
            assertEquals(1.5D, player.lastTickPosX, 0.0D);
            assertEquals(1.5D, player.prevPosX, 0.0D);
            assertEquals(500.0D, player.lastTickPosY, 0.0D);
            assertEquals(500.0D, player.prevPosY, 0.0D);
            assertEquals(2.5D, player.lastTickPosZ, 0.0D);
            assertEquals(45.0F, player.renderYawOffset, 0.0F);
            assertEquals(0, player.deathTime);
            verify(player).setHealth(1.0F);
        }
    }

    @Test
    public void renderPlayerKeepsPositionForSelfAndEarlyRefusals() throws Exception {
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        when(player.isEntityAlive()).thenReturn(true);
        player.posY = 70.0D;
        tickHandlerClient.refusePlayerRender.put("Alice", 61);
        Minecraft mc = mock(Minecraft.class);
        setField(Minecraft.class, mc, "thePlayer", player);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);
            RenderPlayerEvent.Pre event = renderPre(player);

            handler.onRenderPlayer(event);

            verify(event).setCanceled(true);
            assertEquals(70.0D, player.lastTickPosY, 0.0D);
            verify(player, never()).setHealth(anyFloat());
        }
    }

    @Test
    public void renderPlayerKeepsPositionBeforeTheLiftThreshold() throws Exception {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        when(player.isEntityAlive()).thenReturn(true);
        player.posY = 70.0D;
        tickHandlerClient.refusePlayerRender.put("Alice", 60);
        Minecraft mc = mock(Minecraft.class);
        setField(Minecraft.class, mc, "thePlayer", null);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);
            RenderPlayerEvent.Pre event = renderPre(player);

            handler.onRenderPlayer(event);

            verify(event).setCanceled(true);
            assertEquals(70.0D, player.lastTickPosY, 0.0D);
            verify(player, never()).setHealth(anyFloat());
        }
    }

    @Test
    public void renderPlayerIgnoresAbsentEntriesForceRenderAndExpiredCounts() throws Exception {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        Minecraft mc = mock(Minecraft.class);
        setField(Minecraft.class, mc, "thePlayer", null);

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(mc);

            RenderPlayerEvent.Pre absent = renderPre(player);
            handler.onRenderPlayer(absent);
            verify(absent, never()).setCanceled(anyBoolean());

            tickHandlerClient.forceRender = true;
            tickHandlerClient.refusePlayerRender.put("Alice", 61);
            RenderPlayerEvent.Pre forced = renderPre(player);
            handler.onRenderPlayer(forced);
            verify(forced, never()).setCanceled(anyBoolean());

            tickHandlerClient.forceRender = false;
            tickHandlerClient.refusePlayerRender.put("Alice", 118);
            RenderPlayerEvent.Pre expired = renderPre(player);
            handler.onRenderPlayer(expired);
            verify(expired, never()).setCanceled(anyBoolean());
        }
    }

    // ------------------------------------------------------------------ remaining server/client branches

    @Test
    public void loginWithoutADeathSyncFlagLeavesThePlayerAlive() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", false);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);

        handler.onPlayerLogin(new PlayerLoggedInEvent(player));

        verify(player, never()).setDead();
        verify(player, never()).setHealth(anyFloat());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void loginResumesWithoutReplacingAnExistingSyncInProgressEntry() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", true);
        EntityPlayerMP player = player("Alice", data, 0.5D, 64.0D, 0.5D, 0, world);
        TileEntityDualVertical shell = storage(world, 7, 64, 7, "Alice", false);
        TileEntityDualVertical existing = mock(TileEntityDualVertical.class);
        ShellHandler.syncInProgress.put("Alice", existing);

        handler.onPlayerLogin(new PlayerLoggedInEvent(player));

        assertSame(existing, ShellHandler.syncInProgress.get("Alice"));
        assertEquals(120, shell.resyncPlayer);
        verify(player).setHealth(20.0F);
    }

    @Test
    public void logoutAbortsWithoutResetWhenTheResyncOriginIsMissing() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityDualVertical shell = mockDualVertical(world, 3, 64, 3, "Alice", false);
        shell.resyncPlayer = 120;
        shell.resyncOrigin = null;
        ShellHandler.syncInProgress.put("Alice", shell);

        handler.onPlayerLogout(new PlayerLoggedOutEvent(player));

        assertEquals(-10, shell.resyncPlayer);
        verify(shell, never()).reset();
        assertFalse(ShellHandler.syncInProgress.containsKey("Alice"));
    }

    @Test
    public void playerDropsIgnoresMissingPlayerAndMissingData() {
        handler.onPlayerDrops(mock(PlayerDropsEvent.class));

        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        when(player.getEntityData()).thenReturn(null);
        PlayerDropsEvent event = cancelablePlayerDrops(player);

        handler.onPlayerDrops(event);

        assertFalse(event.isCanceled());
    }

    @Test
    public void attackHandlerIgnoresNonPlayersAndUnsyncedPlayers() {
        LivingAttackEvent nonPlayer = mock(LivingAttackEvent.class);
        setFieldQuietly(LivingEvent.class, nonPlayer, "entityLiving", mock(EntityLivingBase.class));
        setFieldQuietly(LivingAttackEvent.class, nonPlayer, "source", mock(DamageSource.class));
        handler.onEntityAttacked(nonPlayer);
        verify(nonPlayer, never()).setCanceled(anyBoolean());

        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        LivingAttackEvent unsynced = attackEvent(player, mock(DamageSource.class));
        handler.onEntityAttacked(unsynced);
        verify(unsynced, never()).setCanceled(anyBoolean());
    }

    @Test
    public void hurtHandlerIgnoresNonPlayersFakePlayersAndClientCopies() throws Exception {
        LivingHurtEvent nonPlayer = mock(LivingHurtEvent.class);
        setFieldQuietly(LivingEvent.class, nonPlayer, "entityLiving", mock(EntityLivingBase.class));
        setFieldQuietly(LivingHurtEvent.class, nonPlayer, "source", mock(DamageSource.class));
        handler.onEntityHurt(nonPlayer);
        verify(nonPlayer, never()).setCanceled(anyBoolean());

        FakePlayer fake = mock(FakePlayer.class);
        fake.worldObj = world;
        when(fake.getCommandSenderName()).thenReturn("Alice");
        LivingHurtEvent fakeEvent = hurtEvent(fake, mock(DamageSource.class));
        handler.onEntityHurt(fakeEvent);
        verify(fakeEvent, never()).setCanceled(anyBoolean());

        World clientWorld = world(0, true);
        EntityPlayerMP clientPlayer = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, clientWorld);
        LivingHurtEvent clientEvent = hurtEvent(clientPlayer, mock(DamageSource.class));
        handler.onEntityHurt(clientEvent);
        verify(clientEvent, never()).setCanceled(anyBoolean());
    }

    @Test
    public void hurtHandlerIgnoresUnsyncedFlagSetToFalse() {
        NBTTagCompound data = new NBTTagCompound();
        data.setBoolean("isDeathSyncing", false);
        EntityPlayerMP player = player("Alice", data, 0.0D, 64.0D, 0.0D, 0, world);
        LivingHurtEvent event = hurtEvent(player, mock(DamageSource.class));

        handler.onEntityHurt(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void itemTossIsAllowedWithoutAnActiveSync() throws Exception {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        ItemTossEvent event = mock(ItemTossEvent.class);
        setField(ItemTossEvent.class, event, "player", player);

        handler.onItemToss(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void treadmillInteractionHandlesBackUnitsAndEveryFacing() {
        int[] faces = { 1, 2, 3 };
        for (int face : faces) {
            EntityPig pig = mock(EntityPig.class);
            pig.worldObj = world;
            pig.posX = 1.0D;
            pig.posY = 2.0D;
            pig.posZ = 3.0D;
            Sync.treadmillEntityHashMap.put(pig.getClass(), 2);

            TileEntityTreadmill active = mock(TileEntityTreadmill.class);
            active.latchedEnt = pig;
            active.face = face;
            active.back = false;
            active.xCoord = 5;
            active.yCoord = 6;
            active.zCoord = 7;
            when(active.getWorldObj()).thenReturn(world);

            TileEntityTreadmill back = mock(TileEntityTreadmill.class);
            back.back = true;
            back.pair = active;
            when(world.getTileEntity(1, 2, 3)).thenReturn(back);

            EntityInteractEvent event = interactEvent(pig);
            handler.onEntityInteract(event);

            verify(event).setCanceled(true);
            assertNull(active.latchedEnt);
            if (face == 1) {
                assertEquals(-1.3D, pig.motionX, 0.0D);
            } else if (face == 2) {
                assertEquals(-1.3D, pig.motionZ, 0.0D);
            } else {
                assertEquals(1.3D, pig.motionX, 0.0D);
            }
        }
    }

    @Test
    public void treadmillInteractionClearsTheLatchForAnUnknownFacing() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;
        pig.posY = 2.0D;
        pig.posZ = 3.0D;
        Sync.treadmillEntityHashMap.put(pig.getClass(), 2);

        TileEntityTreadmill treadmill = mock(TileEntityTreadmill.class);
        treadmill.latchedEnt = pig;
        treadmill.face = 7;
        treadmill.back = false;
        when(treadmill.getWorldObj()).thenReturn(world);
        when(world.getTileEntity(1, 2, 3)).thenReturn(treadmill);

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        assertEquals(0.0D, pig.motionX, 0.0D);
        assertEquals(0.0D, pig.motionZ, 0.0D);
        assertNull(treadmill.latchedEnt);
        verify(event).setCanceled(true);
    }

    @Test
    public void treadmillInteractionIgnoresABackUnitWithoutAPair() {
        EntityPig pig = mock(EntityPig.class);
        pig.worldObj = world;
        pig.posX = 1.0D;
        pig.posY = 2.0D;
        pig.posZ = 3.0D;
        Sync.treadmillEntityHashMap.put(pig.getClass(), 2);

        TileEntityTreadmill back = mock(TileEntityTreadmill.class);
        back.back = true;
        back.pair = null;
        when(world.getTileEntity(1, 2, 3)).thenReturn(back);

        EntityInteractEvent event = interactEvent(pig);
        handler.onEntityInteract(event);

        verify(event, never()).setCanceled(anyBoolean());
    }

    @Test
    public void ignoresShellsRegisteredUnderAnotherPlayerName() {
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        storage(world, 5, 64, 0, "Bob", false);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void isLiveShellRejectsCoordinateAndDimensionMismatches() throws Exception {
        TileEntityDualVertical live = storage(world, 10, 64, 10, "Alice", false);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(null);
            java.util.List<ShellRegistryData.Record> records = new java.util.ArrayList<>();
            records.add(new ShellRegistryData.Record("Alice", "", "storage", 0, 11, 64, 10, false));
            records.add(new ShellRegistryData.Record("Alice", "", "storage", 0, 10, 65, 10, false));
            records.add(new ShellRegistryData.Record("Alice", "", "storage", 0, 10, 64, 11, false));
            records.add(new ShellRegistryData.Record("Alice", "Home", "storage", 7, 10, 64, 10, false));
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(records);

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(live, EventHandler.getClosestRespawnShell(player));
        }
    }

    @Test
    public void isLiveShellRejectsShellsWithoutAWorldOrProvider() throws Exception {
        World shellWorld = world(0, false);
        TileEntityDualVertical live = mock(TileEntityDualVertical.class);
        live.xCoord = 10;
        live.yCoord = 64;
        live.zCoord = 10;
        when(shellWorld.getTileEntity(10, 64, 10)).thenReturn(live);
        AtomicInteger calls = new AtomicInteger();
        when(live.getWorldObj()).thenAnswer(invocation -> calls.getAndIncrement() == 1 ? null : shellWorld);

        World noProvider = mock(World.class);
        TileEntityDualVertical providerless = mock(TileEntityDualVertical.class);
        providerless.xCoord = 12;
        providerless.yCoord = 64;
        providerless.zCoord = 12;
        when(shellWorld.getTileEntity(12, 64, 12)).thenReturn(providerless);
        AtomicInteger providerCalls = new AtomicInteger();
        when(providerless.getWorldObj()).thenAnswer(invocation -> {
            int call = providerCalls.getAndIncrement();
            return call == 0 ? shellWorld : (call == 1 || call == 2 ? noProvider : shellWorld);
        });
        ShellHandler.playerShells.put("Alice", live);
        ShellHandler.playerShells.put("Alice", providerless);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(null);
            java.util.List<ShellRegistryData.Record> records = new java.util.ArrayList<>();
            records.add(new ShellRegistryData.Record("Alice", "", "storage", 0, 10, 64, 10, false));
            records.add(new ShellRegistryData.Record("Alice", "", "storage", 0, 12, 64, 12, false));
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(records);

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            TileEntityDualVertical result = EventHandler.getClosestRespawnShell(player);
            assertSame(live, result);
        }
    }

    @Test
    public void getClosestRespawnShellHandlesRestoredShellsWithoutWorldAtSelection() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);
        TileEntityDualVertical restored = mockRestoredShell(restoredWorld, "Alice", 10, 64, 10);
        AtomicInteger calls = new AtomicInteger();
        when(restored.getWorldObj()).thenAnswer(invocation -> calls.getAndIncrement() == 0 ? null : restoredWorld);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(restored, EventHandler.getClosestRespawnShell(player));
        }
    }

    @Test
    public void getClosestRespawnShellHandlesRestoredShellsWithoutProviderAtSelection() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);
        World noProvider = mock(World.class);
        TileEntityDualVertical restored = mockRestoredShell(restoredWorld, "Alice", 10, 64, 10);
        AtomicInteger calls = new AtomicInteger();
        when(restored.getWorldObj()).thenAnswer(invocation -> {
            int call = calls.getAndIncrement();
            return call == 0 || call == 1 ? noProvider : restoredWorld;
        });

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(restored, EventHandler.getClosestRespawnShell(player));
        }
    }

    @Test
    public void prefersTheNearestOfSeveralHomeShells() {
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(1);
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        storage(world, 20, 64, 0, "Alice", true);
        TileEntityDualVertical near = storage(world, 2, 64, 0, "Alice", true);
        storage(world, 30, 64, 0, "Alice", true);

        assertSame(near, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void crossDimensionalOptionOneDoesNotCrossFromTheEnd() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 1, world);
        storage(world(0, false), 4, 64, 4, "Alice", false);

        assertNull(EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void prefersTheNearestCrossDimensionalHomeAndTracksNearestCrossShell() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(1);
        World nether = world(-1, false);
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);

        storage(nether, 20, 64, 0, "Alice", true);
        TileEntityDualVertical nearHome = storage(nether, 4, 64, 0, "Alice", true);
        storage(nether, 30, 64, 0, "Alice", true);
        storage(nether, 2, 64, 0, "Alice", false);

        assertSame(nearHome, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void homePriorityFallsBackToANonHomeCrossDimensionalShell() throws Exception {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getInt("prioritizeHomeShellOnDeath")).thenReturn(1);
        EntityPlayerMP player = player("Alice", new NBTTagCompound(), 0.0D, 64.0D, 0.0D, 0, world);
        TileEntityDualVertical cross = storage(world(-1, false), 4, 64, 4, "Alice", false);

        assertSame(cross, EventHandler.getClosestRespawnShell(player));
    }

    @Test
    public void aPersistedRecordOnATopHalfWithoutADualVerticalPairStillChecksOwnership() throws Exception {
        WorldServer restoredWorld = worldServer(0);
        IChunkProvider chunkProvider = mock(IChunkProvider.class);
        when(restoredWorld.getChunkProvider()).thenReturn(chunkProvider);
        when(chunkProvider.chunkExists(0, 0)).thenReturn(true);
        TileEntityDualVertical top = mock(TileEntityDualVertical.class);
        top.top = true;
        top.pair = null;
        top.xCoord = 10;
        top.yCoord = 64;
        top.zCoord = 10;
        when(top.getWorldObj()).thenReturn(restoredWorld);
        when(top.getPlayerName()).thenReturn("Alice");
        when(restoredWorld.getTileEntity(10, 64, 10)).thenReturn(top);

        try (MockedStatic<DimensionManager> dimensionManager = Mockito.mockStatic(DimensionManager.class)) {
            dimensionManager.when(() -> DimensionManager.getWorld(0))
                .thenReturn(restoredWorld);
            shells.when(() -> ShellHandler.storedShells("Alice"))
                .thenReturn(java.util.Collections.singletonList(record("Alice", 0, 10, 64, 10)));

            EntityPlayerMP player = player("Alice", new NBTTagCompound(), 1.0D, 64.0D, 1.0D, 0, world);

            assertSame(top, EventHandler.getClosestRespawnShell(player));
        }
    }

    // ------------------------------------------------------------------ ServerTaskQueue reachable branches

    @Test
    public void serverTaskQueueIgnoresNullTasks() {
        ServerTaskQueue.enqueue(null);

        assertEquals(0, ServerTaskQueue.size());
    }

    @Test
    public void serverTaskQueueDrainIsReentrantSafe() {
        AtomicInteger runs = new AtomicInteger();
        ServerTaskQueue.enqueue(() -> {
            runs.incrementAndGet();
            ServerTaskQueue.drain();
        });
        ServerTaskQueue.enqueue(runs::incrementAndGet);

        ServerTaskQueue.drain();

        assertEquals(2, runs.get());
        assertEquals(0, ServerTaskQueue.size());
    }

    private static KeyBind keyBind(int index, boolean pressed) {
        KeyBind bind = mock(KeyBind.class);
        setFinalField(KeyBind.class, bind, "keyIndex", index);
        when(bind.isPressed()).thenReturn(pressed);
        return bind;
    }

    private static RenderPlayerEvent.Pre renderPre(EntityPlayer player) {
        RenderPlayerEvent.Pre event = mock(RenderPlayerEvent.Pre.class);
        setFieldQuietly(PlayerEvent.class, event, "entityPlayer", player);
        return event;
    }

    private static WorldClient mockClientWorld(int dimensionId) throws Exception {
        WorldClient clientWorld = mock(WorldClient.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        setField(World.class, clientWorld, "provider", provider);
        return clientWorld;
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
