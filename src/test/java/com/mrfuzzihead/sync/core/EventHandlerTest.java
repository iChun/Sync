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
import java.util.EnumMap;

import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.EventHandler;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.config.Config;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;

/**
 * Exercises the server side decisions in {@link EventHandler}: which shell a dying player is sent to, when the death
 * sync starts, what the damage and interaction handlers cancel, and what the login/logout handlers do to an
 * interrupted sync. Client-only handlers are not covered.
 */
public class EventHandlerTest {

    private static final int REQUIRED_POWER = 48000;

    private MockedStatic<PacketHandler> packets;
    private MockedStatic<ShellHandler> shells;

    private Config config;
    private EventHandler handler;
    private World world;

    @Before
    public void setUp() throws Exception {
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

        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();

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

        shells.close();
        packets.close();

        Sync.config = null;
        Sync.channels = null;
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

    private static void setField(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
