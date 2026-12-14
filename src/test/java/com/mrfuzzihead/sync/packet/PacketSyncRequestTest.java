package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings.GameType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.api.SyncStartEvent;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketSyncConfirm;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketSyncRequestTest extends PacketTestSupport {

    private static final String PLAYER_NAME = "Alice";
    private static final int REQUIREMENT = 100;

    private MockedStatic<DimensionManager> dimensionManager;
    private MockedStatic<PacketHandler> packetHandler;
    private MockedStatic<ShellHandler> shellHandler;

    private List<AbstractPacket> sentToPlayer;
    private List<AbstractPacket> sentToAll;

    private WorldServer originWorld;
    private WorldServer shellWorld;
    private IChunkProvider shellChunkProvider;

    private EventBus eventBus;
    private EventBus originalEventBus;

    @Before
    public void openStaticEntryPoints() {
        dimensionManager = Mockito.mockStatic(DimensionManager.class);
        packetHandler = Mockito.mockStatic(PacketHandler.class);
        shellHandler = Mockito.mockStatic(ShellHandler.class);

        sentToPlayer = new ArrayList<>();
        sentToAll = new ArrayList<>();

        packetHandler.when(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), any(EntityPlayer.class)))
            .thenAnswer(invocation -> {
                sentToPlayer.add(invocation.getArgument(1, AbstractPacket.class));
                return null;
            });
        packetHandler.when(() -> PacketHandler.sendToAll(any(), any(AbstractPacket.class)))
            .thenAnswer(invocation -> {
                sentToAll.add(invocation.getArgument(1, AbstractPacket.class));
                return null;
            });

        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);

        eventBus = mock(EventBus.class);
        originalEventBus = swapEventBus(eventBus);

        originWorld = mock(WorldServer.class);
        shellWorld = mock(WorldServer.class);
        shellChunkProvider = mock(IChunkProvider.class);
        when(shellWorld.getChunkProvider()).thenReturn(shellChunkProvider);
        when(shellChunkProvider.chunkExists(Mockito.anyInt(), Mockito.anyInt())).thenReturn(true);
        dimensionManager.when(() -> DimensionManager.getWorld(0))
            .thenReturn(originWorld);
        dimensionManager.when(() -> DimensionManager.getWorld(1))
            .thenReturn(shellWorld);
    }

    @After
    public void closeStaticEntryPoints() {
        ServerTaskQueue.clear();
        swapEventBus(originalEventBus);
        shellHandler.close();
        packetHandler.close();
        dimensionManager.close();
    }

    @Test
    public void roundTripsAllEightCoordinates() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 1).writeTo(buffer, Side.SERVER);
        assertEquals(33, buffer.readableBytes());

        PacketSyncRequest decoded = new PacketSyncRequest();
        decoded.readFrom(buffer, Side.SERVER);

        assertEquals(1, decoded.xCoord);
        assertEquals(2, decoded.yCoord);
        assertEquals(3, decoded.zCoord);
        assertEquals(0, decoded.dimID);
        assertEquals(4, decoded.shellPosX);
        assertEquals(5, decoded.shellPosY);
        assertEquals(6, decoded.shellPosZ);
        assertEquals(1, decoded.shellDimID);
        assertFalse(decoded.confirmed);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsTheConfirmedFlag() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 1, true).writeTo(buffer, Side.SERVER);
        assertEquals(33, buffer.readableBytes());

        PacketSyncRequest decoded = new PacketSyncRequest();
        decoded.readFrom(buffer, Side.SERVER);

        assertTrue(decoded.confirmed);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsNegativeCoordinates() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketSyncRequest(-1, -64, -300, -1, -4, -5, -6, -7).writeTo(buffer, Side.SERVER);

        PacketSyncRequest decoded = new PacketSyncRequest();
        decoded.readFrom(buffer, Side.SERVER);

        assertEquals(-64, decoded.yCoord);
        assertEquals(-300, decoded.zCoord);
        assertEquals(-1, decoded.dimID);
        assertEquals(-7, decoded.shellDimID);
    }

    @Test
    public void missingOriginWorldRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        dimensionManager.when(() -> DimensionManager.getWorld(0))
            .thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void missingTargetWorldRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        dimensionManager.when(() -> DimensionManager.getWorld(1))
            .thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aNonPlayerMPRequestIsIgnoredWithoutMutation() {
        EntityPlayer player = mock(EntityPlayer.class);
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertEquals(0, target.resyncPlayer);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aNonPlayerMPUnconfirmedUnloadedChunkRefreshesWithoutAConfirmPacket() {
        EntityPlayer player = mock(EntityPlayer.class);
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);
        when(shellChunkProvider.chunkExists(4 >> 4, 6 >> 4)).thenReturn(false);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
        assertTrue(sentToPlayer.isEmpty());
        assertFalse(origin.occupied);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aNonPlayerMPMissingTargetWorldRefreshesWithoutAWarning() {
        EntityPlayer player = mock(EntityPlayer.class);
        dimensionManager.when(() -> DimensionManager.getWorld(1))
            .thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aMissingTargetWorldWarnsThePlayer() {
        EntityPlayerMP player = mockPlayer();
        dimensionManager.when(() -> DimensionManager.getWorld(1))
            .thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        assertEquals("chat.sync.targetUnavailable", singleChatMessage(player));
        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aMissingTargetShellWarnsThePlayer() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(origin);
        when(shellWorld.getTileEntity(4, 5, 6)).thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        assertEquals("chat.sync.targetUnavailable", singleChatMessage(player));
        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void unconfirmedUnloadedTargetChunkRequestsConfirmationWithoutSyncing() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);
        when(shellChunkProvider.chunkExists(4 >> 4, 6 >> 4)).thenReturn(false);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player, Mockito.never()).addChatMessage(any(ChatComponentTranslation.class));
        assertEquals(1, sentToPlayer.size());
        PacketSyncConfirm confirm = (PacketSyncConfirm) sentToPlayer.get(0);
        assertEquals(4, confirm.x);
        assertEquals(5, confirm.y);
        assertEquals(6, confirm.z);
        assertEquals(1, confirm.dim);
        verifyShellRefresh(player);
        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertEquals(0, origin.occupationTime);
        assertEquals(0, target.resyncPlayer);
        assertNull(target.resyncOrigin);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertTrue(sentToAll.isEmpty());
    }

    @Test
    public void confirmedUnloadedTargetChunkWarnsAndStillSyncs() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);
        when(shellChunkProvider.chunkExists(4 >> 4, 6 >> 4)).thenReturn(false);

        request(true).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        assertEquals("chat.sync.targetChunkUnloaded", singleChatMessage(player));
        assertTrue(origin.occupied);
        assertTrue(origin.syncing);
        assertEquals(40, origin.occupationTime);
        assertEquals(TileEntityDualVertical.RESYNC_START, target.resyncPlayer);
        assertSame(origin, target.resyncOrigin);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertEquals(1, sentToPlayer.size());
        assertTrue(sentToPlayer.get(0) instanceof PacketZoomCamera);
        assertEquals(1, sentToAll.size());
    }

    @Test
    public void loadedTargetChunkSyncsWithoutConfirmation() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player, Mockito.never()).addChatMessage(any(ChatComponentTranslation.class));
        assertEquals(1, sentToPlayer.size());
        assertTrue(sentToPlayer.get(0) instanceof PacketZoomCamera);
        assertTrue(origin.occupied);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertEquals(1, sentToAll.size());
    }

    @Test
    public void nonDualVerticalTilesRefreshPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(null);
        when(shellWorld.getTileEntity(4, 5, 6)).thenReturn(null);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
    }

    @Test
    public void originShellOwnedByAnotherPlayerRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell("Somebody Else");
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void targetShellOwnedByAnotherPlayerRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell("Somebody Else");
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
    }

    @Test
    public void unfinishedConstructorRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellConstructor target = mockConstructionTarget(REQUIREMENT - 1);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void storageTargetThatIsNotSyncingRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellStorage target = mock(TileEntityShellStorage.class);
        when(target.getPlayerName()).thenReturn(PLAYER_NAME);
        target.xCoord = 4;
        target.yCoord = 5;
        target.zCoord = 6;
        target.syncing = false;
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void constructorThatReachedRequirementIsAccepted() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellConstructor target = mockConstructionTarget(REQUIREMENT);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(1, sentToPlayer.size());
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void validRequestStartsTheTransfer() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        NBTTagCompound previewTag = new NBTTagCompound();
        previewTag.setInteger("Preview", 1);
        when(origin.getPlayerNBT()).thenReturn(previewTag);
        when(target.getPlayerNBT()).thenReturn(new NBTTagCompound());

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        ArgumentCaptor<SyncStartEvent> eventCaptor = ArgumentCaptor.forClass(SyncStartEvent.class);
        verify(eventBus).post(eventCaptor.capture());
        SyncStartEvent event = eventCaptor.getValue();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        verify(player).getDistanceSq(1.5D, 2.0D, 3.5D);
        verify(player).extinguish();
        verify(player).writeToNBT(any(NBTTagCompound.class));

        assertEquals(PLAYER_NAME, origin.getPlayerName());
        assertTrue(origin.occupied);
        assertEquals(40, origin.occupationTime);
        assertTrue(origin.syncing);

        ArgumentCaptor<NBTTagCompound> tagCaptor = ArgumentCaptor.forClass(NBTTagCompound.class);
        verify(origin).setPlayerNBT(tagCaptor.capture());
        assertEquals(
            0,
            tagCaptor.getValue()
                .getInteger("sync_playerGameMode"));
        verify(originWorld).markBlockForUpdate(1, 2, 3);
        verify(originWorld).markBlockForUpdate(1, 3, 3);

        assertEquals(120, target.resyncPlayer);
        assertEquals(-1, origin.canSavePlayer);
        assertSame(origin, target.resyncOrigin);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));

        assertEquals(1, sentToPlayer.size());
        PacketZoomCamera zoom = (PacketZoomCamera) sentToPlayer.get(0);
        assertEquals(1, zoom.posX);
        assertEquals(2, zoom.posY);
        assertEquals(3, zoom.posZ);
        assertEquals(0, zoom.dimID);
        assertEquals(2, zoom.zoomFace);
        assertFalse(zoom.zoom);
        assertFalse(zoom.zoomDeath);

        assertEquals(1, sentToAll.size());
        PacketPlayerDeath death = (PacketPlayerDeath) sentToAll.get(0);
        assertEquals(PLAYER_NAME, death.playerName);
        assertFalse(death.doDeathAnim);

        // The event now fires before any mutation, so it carries copies of the shell tags.
        assertNotSame(previewTag, event.prevPlayerTag);
        assertEquals(1, event.prevPlayerTag.getInteger("Preview"));
        assertSame(target, event.getShell());
        assertEquals(4, event.x);
        assertEquals(5, event.y);
        assertEquals(6, event.z);
        assertSame(player, event.entityPlayer);
    }

    @Test
    public void canceledSyncStartEventAbortsBeforeAnyStateChange() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        when(eventBus.post(any())).thenReturn(true);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertEquals(0, origin.occupationTime);
        assertEquals(0, origin.canSavePlayer);
        assertEquals(0, target.resyncPlayer);
        assertNull(target.resyncOrigin);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());

        verify(origin, Mockito.never()).setPlayerName(anyString());
        verify(origin, Mockito.never()).setPlayerNBT(any(NBTTagCompound.class));
        verify(player, Mockito.never()).extinguish();
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));

        verifyShellRefresh(player);
    }

    @Test
    public void theEventIsPostedBeforeTheTargetIsMutated() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        List<SyncStartEvent> posted = new ArrayList<>();
        Mockito.doAnswer(invocation -> {
            posted.add(invocation.getArgument(0, SyncStartEvent.class));
            assertFalse("origin must not be occupied at post time", origin.occupied);
            assertEquals(0, target.resyncPlayer);
            assertEquals(0, origin.canSavePlayer);
            assertTrue(ShellHandler.syncInProgress.isEmpty());
            return false;
        })
            .when(eventBus)
            .post(any());

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        assertEquals(1, posted.size());
        SyncStartEvent event = posted.get(0);
        assertSame(target, event.getShell());
        assertSame(player, event.entityPlayer);

        // The transfer still completes once the event is not canceled.
        assertEquals(TileEntityDualVertical.RESYNC_START, target.resyncPlayer);
        assertTrue(origin.occupied);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void originThatIsNotStorageIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityDualVertical origin = mock(TileEntityDualVertical.class);
        when(origin.getPlayerName()).thenReturn(PLAYER_NAME);
        origin.xCoord = 1;
        origin.yCoord = 2;
        origin.zCoord = 3;
        origin.face = 1;
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void playerOutsideTheOriginDimensionIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        player.dimension = 1;
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void playerTooFarFromTheOriginIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        when(player.getDistanceSq(anyDouble(), anyDouble(), anyDouble())).thenReturn(25.0D);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void playerAtTheOriginBoundaryIsAccepted() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        when(player.getDistanceSq(anyDouble(), anyDouble(), anyDouble())).thenReturn(1.0D);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player).getDistanceSq(1.5D, 2.0D, 3.5D);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
        assertEquals(120, target.resyncPlayer);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void topHalfOriginIsResolvedToItsPair() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage originBottom = mockOriginShell(PLAYER_NAME);
        TileEntityShellStorage originTop = mock(TileEntityShellStorage.class);
        when(originTop.getPlayerName()).thenReturn(PLAYER_NAME);
        originTop.xCoord = 1;
        originTop.yCoord = 3;
        originTop.zCoord = 3;
        originTop.face = 2;
        originTop.top = true;
        originTop.pair = originBottom;
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(originTop, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        verify(originBottom).setPlayerName(PLAYER_NAME);
        verify(originTop, Mockito.never()).setPlayerName(anyString());
        assertTrue(originBottom.occupied);
        assertEquals(40, originBottom.occupationTime);
        assertTrue(originBottom.syncing);
        verify(originBottom).setPlayerNBT(any(NBTTagCompound.class));
        verify(originTop, Mockito.never()).setPlayerNBT(any(NBTTagCompound.class));
        verify(originWorld).markBlockForUpdate(1, 2, 3);
        verify(originWorld).markBlockForUpdate(1, 3, 3);
        assertEquals(-1, originBottom.canSavePlayer);
        assertEquals(0, originTop.canSavePlayer);
        assertSame(originBottom, target.resyncOrigin);
        assertEquals(120, target.resyncPlayer);
        assertEquals(1, sentToPlayer.size());
        assertEquals(2, ((PacketZoomCamera) sentToPlayer.get(0)).zoomFace);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void topHalfTargetIsResolvedToItsPair() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical targetBottom = mockTargetShell(PLAYER_NAME);
        TileEntityDualVertical targetTop = mock(TileEntityDualVertical.class);
        when(targetTop.getPlayerName()).thenReturn(PLAYER_NAME);
        targetTop.xCoord = 4;
        targetTop.yCoord = 6;
        targetTop.zCoord = 6;
        targetTop.top = true;
        targetTop.pair = targetBottom;
        wireTiles(origin, targetTop);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(120, targetBottom.resyncPlayer);
        assertEquals(0, targetTop.resyncPlayer);
        assertSame(origin, targetBottom.resyncOrigin);
        assertNull(targetTop.resyncOrigin);
        assertSame(targetBottom, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
    }

    @Test
    public void topHalfWithoutAPairIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage originTop = mock(TileEntityShellStorage.class);
        when(originTop.getPlayerName()).thenReturn(PLAYER_NAME);
        originTop.xCoord = 1;
        originTop.yCoord = 3;
        originTop.zCoord = 3;
        originTop.top = true;
        originTop.pair = null;
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(originTop, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertEquals(0, originTop.canSavePlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void selfSyncIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(0);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(origin);
        when(originWorld.getTileEntity(4, 5, 6)).thenReturn(origin);

        sameDimensionRequest().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, origin.resyncPlayer);
        assertEquals(0, origin.canSavePlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void crossDimensionalIsRejectedWhenTheConfigForbidsIt() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(0);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void crossDimensionalIntoTheEndIsRejectedWhenTheConfigIsAllowButNotTheEnd() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(1);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aBlacklistedOriginDimensionIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        when(config.getString("dimensionBlacklist")).thenReturn("0");
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void aBlacklistedTargetDimensionIsRejected() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        when(config.getString("dimensionBlacklist")).thenReturn("1");
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyShellRefresh(player);
        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertEquals(0, target.resyncPlayer);
        assertFalse(origin.occupied);
        assertFalse(origin.syncing);
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void crossDimensionalIntoTheEndIsAcceptedWhenTheConfigAllowsTheEnd() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
        assertEquals(120, target.resyncPlayer);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void sameDimensionSyncDoesNotRequireCrossDimensionPermission() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(0);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(origin);
        when(originWorld.getTileEntity(4, 5, 6)).thenReturn(target);

        sameDimensionRequest().execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
        assertEquals(120, target.resyncPlayer);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void serverBoundRequestIsQueuedAndRunsOnDrain() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        // Nothing has happened yet: the world writes are waiting for the server tick.
        assertEquals(0, target.resyncPlayer);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());

        ServerTaskQueue.drain();

        assertEquals(120, target.resyncPlayer);
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void clientSideExecutionIsInert() {
        EntityPlayerMP player = mockPlayer();
        allowCrossDimensional(2);
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.CLIENT, player);
        // Draining proves nothing was queued: a queued task would apply the transfer here.
        ServerTaskQueue.drain();

        assertEquals(0, target.resyncPlayer);
        assertEquals(0, origin.canSavePlayer);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(sentToAll.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
    }

    private PacketSyncRequest request() {
        return request(false);
    }

    private PacketSyncRequest request(boolean confirmed) {
        return new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 1, confirmed);
    }

    private PacketSyncRequest sameDimensionRequest() {
        return new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 0);
    }

    private void allowCrossDimensional(int allow) {
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(allow);
    }

    private EntityPlayerMP mockPlayer() {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn(PLAYER_NAME);
        player.dimension = 0;
        ItemInWorldManager itemInWorldManager = mock(ItemInWorldManager.class);
        when(itemInWorldManager.getGameType()).thenReturn(GameType.SURVIVAL);
        setField(player, "theItemInWorldManager", itemInWorldManager);
        return player;
    }

    private TileEntityShellStorage mockOriginShell(String owner) {
        TileEntityShellStorage origin = mock(TileEntityShellStorage.class);
        when(origin.getPlayerName()).thenReturn(owner);
        origin.xCoord = 1;
        origin.yCoord = 2;
        origin.zCoord = 3;
        origin.face = 2;
        when(origin.getPlayerNBT()).thenReturn(new NBTTagCompound());
        return origin;
    }

    private TileEntityDualVertical mockTargetShell(String owner) {
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        when(target.getPlayerName()).thenReturn(owner);
        target.xCoord = 4;
        target.yCoord = 5;
        target.zCoord = 6;
        when(target.getPlayerNBT()).thenReturn(new NBTTagCompound());
        return target;
    }

    private TileEntityShellConstructor mockConstructionTarget(float progress) {
        TileEntityShellConstructor target = mock(TileEntityShellConstructor.class);
        when(target.getPlayerName()).thenReturn(PLAYER_NAME);
        target.xCoord = 4;
        target.yCoord = 5;
        target.zCoord = 6;
        target.constructionProgress = progress;
        when(target.getPlayerNBT()).thenReturn(new NBTTagCompound());
        return target;
    }

    private void wireTiles(TileEntityDualVertical origin, TileEntityDualVertical target) {
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(origin);
        when(shellWorld.getTileEntity(4, 5, 6)).thenReturn(target);
    }

    private void verifyShellRefresh(EntityPlayerMP player) {
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    private static String singleChatMessage(EntityPlayerMP player) {
        ArgumentCaptor<ChatComponentTranslation> message = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(player).addChatMessage(message.capture());
        return message.getValue()
            .getKey();
    }

    /**
     * Replaces the static Forge event bus so packets can post without initialising FML's mod loader (which is not
     * available outside a Minecraft launch).
     */
    private static EventBus swapEventBus(EventBus replacement) {
        try {
            Field field = MinecraftForge.class.getDeclaredField("EVENT_BUS");
            field.setAccessible(true);
            Field modifiers = Field.class.getDeclaredField("modifiers");
            modifiers.setAccessible(true);
            modifiers.setInt(field, field.getModifiers() & ~Modifier.FINAL);
            EventBus previous = (EventBus) field.get(null);
            field.set(null, replacement);
            return previous;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to swap the Forge event bus", e);
        }
    }
}
