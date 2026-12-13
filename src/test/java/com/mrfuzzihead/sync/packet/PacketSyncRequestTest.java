package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings.GameType;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.api.SyncStartEvent;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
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
        dimensionManager.when(() -> DimensionManager.getWorld(0))
            .thenReturn(originWorld);
        dimensionManager.when(() -> DimensionManager.getWorld(1))
            .thenReturn(shellWorld);
    }

    @After
    public void closeStaticEntryPoints() {
        swapEventBus(originalEventBus);
        shellHandler.close();
        packetHandler.close();
        dimensionManager.close();
    }

    @Test
    public void roundTripsAllEightCoordinates() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 1).writeTo(buffer, Side.SERVER);
        assertEquals(32, buffer.readableBytes());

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

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void nonDualVerticalTilesRefreshPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(null);
        when(shellWorld.getTileEntity(4, 5, 6)).thenReturn(null);

        request().execute(Side.SERVER, player);

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
    }

    @Test
    public void originShellOwnedByAnotherPlayerRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell("Somebody Else");
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void targetShellOwnedByAnotherPlayerRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell("Somebody Else");
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
    }

    @Test
    public void unfinishedConstructorRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellConstructor target = mockConstructionTarget(REQUIREMENT - 1);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void storageTargetThatIsNotSyncingRefreshesPlayerShells() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellStorage target = mock(TileEntityShellStorage.class);
        when(target.getPlayerName()).thenReturn(PLAYER_NAME);
        target.xCoord = 4;
        target.yCoord = 5;
        target.zCoord = 6;
        target.syncing = false;
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        verifyShellRefresh(player);
        assertTrue(sentToPlayer.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
    }

    @Test
    public void constructorThatReachedRequirementIsAccepted() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityShellConstructor target = mockConstructionTarget(REQUIREMENT);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
        assertEquals(1, sentToPlayer.size());
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
    }

    @Test
    public void validRequestStartsTheTransfer() {
        EntityPlayerMP player = mockPlayer();
        TileEntityShellStorage origin = mockOriginShell(PLAYER_NAME);
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        NBTTagCompound previewTag = new NBTTagCompound();
        previewTag.setInteger("Preview", 1);
        when(origin.getPlayerNBT()).thenReturn(previewTag);
        when(target.getPlayerNBT()).thenReturn(new NBTTagCompound());

        request().execute(Side.SERVER, player);

        ArgumentCaptor<SyncStartEvent> eventCaptor = ArgumentCaptor.forClass(SyncStartEvent.class);
        verify(eventBus).post(eventCaptor.capture());
        SyncStartEvent event = eventCaptor.getValue();

        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), Mockito.times(0));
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

        assertSame(previewTag, event.prevPlayerTag);
        assertEquals(4, event.x);
        assertEquals(5, event.y);
        assertEquals(6, event.z);
        assertSame(player, event.entityPlayer);
    }

    @Test
    public void originThatIsNotStorageSkipsThePlayerSnapshot() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical origin = mock(TileEntityDualVertical.class);
        when(origin.getPlayerName()).thenReturn(PLAYER_NAME);
        origin.xCoord = 1;
        origin.yCoord = 2;
        origin.zCoord = 3;
        origin.face = 1;
        TileEntityDualVertical target = mockTargetShell(PLAYER_NAME);
        wireTiles(origin, target);

        request().execute(Side.SERVER, player);

        verify(player, Mockito.never()).writeToNBT(any(NBTTagCompound.class));
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertEquals(1, ((PacketZoomCamera) sentToPlayer.get(0)).zoomFace);
    }

    private PacketSyncRequest request() {
        return new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, 1);
    }

    private EntityPlayerMP mockPlayer() {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn(PLAYER_NAME);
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
