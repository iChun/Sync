package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.world.World;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketUpdatePlayerOnZoomFinishTest extends PacketTestSupport {

    private static final String PLAYER_NAME = "Alice";

    private MockedStatic<FMLCommonHandler> fml;
    private MockedStatic<ShellHandler> shellHandler;

    private MinecraftServer server;
    private ServerConfigurationManager configurationManager;

    @Before
    public void openStaticEntryPoints() throws Exception {
        seedLoaderInstance();

        fml = Mockito.mockStatic(FMLCommonHandler.class);
        shellHandler = Mockito.mockStatic(ShellHandler.class);

        FMLCommonHandler commonHandler = mock(FMLCommonHandler.class);
        server = mock(MinecraftServer.class);
        configurationManager = mock(ServerConfigurationManager.class);
        when(commonHandler.getMinecraftServerInstance()).thenReturn(server);
        when(server.getConfigurationManager()).thenReturn(configurationManager);
        fml.when(FMLCommonHandler::instance)
            .thenReturn(commonHandler);
    }

    @After
    public void closeStaticEntryPoints() {
        ServerTaskQueue.clear();
        shellHandler.close();
        fml.close();
    }

    @Test
    public void roundTripsPositionAndRotation() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketUpdatePlayerOnZoomFinish(1.5D, 64.25D, -300.75D, 90.5F, -45.25F).writeTo(buffer, Side.CLIENT);
        assertEquals(32, buffer.readableBytes());

        PacketUpdatePlayerOnZoomFinish decoded = new PacketUpdatePlayerOnZoomFinish();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(1.5D, decoded.posX, 0.0D);
        assertEquals(64.25D, decoded.posY, 0.0D);
        assertEquals(-300.75D, decoded.posZ, 0.0D);
        assertEquals(90.5F, decoded.rotationYaw, 0.0F);
        assertEquals(-45.25F, decoded.rotationPitch, 0.0F);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsLargeAndZeroValues() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketUpdatePlayerOnZoomFinish(3.0E7D, 0.0D, -3.0E7D, 0.0F, 0.0F).writeTo(buffer, Side.CLIENT);

        PacketUpdatePlayerOnZoomFinish decoded = new PacketUpdatePlayerOnZoomFinish();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(3.0E7D, decoded.posX, 0.0D);
        assertEquals(0.0D, decoded.posY, 0.0D);
        assertEquals(-3.0E7D, decoded.posZ, 0.0D);
        assertEquals(0.0F, decoded.rotationYaw, 0.0F);
        assertEquals(0.0F, decoded.rotationPitch, 0.0F);
    }

    @Test
    public void nullPlayerIsIgnored() {
        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, null);
        ServerTaskQueue.drain();

        verify(configurationManager, never()).syncPlayerInventory(any(EntityPlayerMP.class));
    }

    @Test
    public void nonServerPlayerIsIgnored() {
        EntityPlayer player = mock(EntityPlayer.class);
        ShellHandler.syncInProgress.put(PLAYER_NAME, mock(TileEntityDualVertical.class));

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verifyNoInteractions(player);
        verify(configurationManager, never()).syncPlayerInventory(any(EntityPlayerMP.class));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), never());
    }

    @Test
    public void packetWithNoSyncInProgressIsIgnored() {
        EntityPlayerMP player = mockPlayer();

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        verify(configurationManager, never()).syncPlayerInventory(any(EntityPlayerMP.class));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), never());
    }

    @Test
    public void clientCoordinatesAreIgnoredInFavourOfTheOriginShell() {
        EntityPlayerMP player = mockPlayer();
        player.fallDistance = 5.0F;

        TileEntityDualVertical origin = mockOrigin(mockWorld(0, "Overworld"), 10, 64, 20, 2);
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = origin;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player).setLocationAndAngles(10.5D, 64.0D, 20.5D, 0.0F, 0.0F);
        verify(player, never()).setLocationAndAngles(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F);
        assertEquals(0.0F, player.fallDistance, 0.0F);
        verify(configurationManager).syncPlayerInventory(player);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void deathSyncWithoutOriginDoesNotMoveThePlayer() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = null;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        verify(configurationManager).syncPlayerInventory(player);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void originWithoutAWorldDoesNotMoveThePlayer() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical origin = mockOrigin(null, 10, 64, 20, 2);
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = origin;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        verify(configurationManager).syncPlayerInventory(player);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void originFromAnotherWorldStillUsesTheOriginCoordinates() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical origin = mockOrigin(mockWorld(-1, "Nether"), 3, 40, 7, 3);
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = origin;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);
        ServerTaskQueue.drain();

        // The origin's world is only null-checked; its coordinates still win over the packet.
        verify(player).setLocationAndAngles(3.5D, 40.0D, 7.5D, 90.0F, 0.0F);
        verify(player, never()).setLocationAndAngles(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F);
        verify(configurationManager).syncPlayerInventory(player);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void serverBoundPacketIsQueuedAndRunsOnDrain() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical origin = mockOrigin(mockWorld(0, "Overworld"), 10, 64, 20, 2);
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = origin;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.SERVER, player);

        // No position change before the drain: the teleport waits for the server tick.
        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        verify(configurationManager, never()).syncPlayerInventory(any(EntityPlayerMP.class));

        ServerTaskQueue.drain();

        verify(player).setLocationAndAngles(10.5D, 64.0D, 20.5D, 0.0F, 0.0F);
        verify(configurationManager).syncPlayerInventory(player);
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void clientSideExecutionIsInert() {
        EntityPlayerMP player = mockPlayer();
        TileEntityDualVertical origin = mockOrigin(mockWorld(0, "Overworld"), 10, 64, 20, 2);
        TileEntityDualVertical target = mock(TileEntityDualVertical.class);
        target.resyncOrigin = origin;
        ShellHandler.syncInProgress.put(PLAYER_NAME, target);

        packet(9999.0D, 9999.0D, 9999.0D, 12.0F, 34.0F).execute(Side.CLIENT, player);
        // Draining proves nothing was queued: a queued task would apply the teleport here.
        ServerTaskQueue.drain();

        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        verify(configurationManager, never()).syncPlayerInventory(any(EntityPlayerMP.class));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true), never());
    }

    private PacketUpdatePlayerOnZoomFinish packet(double posX, double posY, double posZ, float yaw, float pitch) {
        return new PacketUpdatePlayerOnZoomFinish(posX, posY, posZ, yaw, pitch);
    }

    private EntityPlayerMP mockPlayer() {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn(PLAYER_NAME);
        return player;
    }

    private TileEntityDualVertical mockOrigin(World world, int x, int y, int z, int face) {
        TileEntityDualVertical origin = mock(TileEntityDualVertical.class);
        origin.xCoord = x;
        origin.yCoord = y;
        origin.zCoord = z;
        origin.face = face;
        when(origin.getWorldObj()).thenReturn(world);
        return origin;
    }

    /**
     * FML's static initializer builds a ModClassLoader from its own class loader, which only works inside a
     * LaunchClassLoader. Seeding Loader.instance with a mock keeps FMLCommonHandler initializable so it can be
     * statically mocked.
     */
    private static void seedLoaderInstance() throws Exception {
        Loader loader = mock(Loader.class);
        when(loader.getCallableCrashInformation()).thenReturn(mock(ICrashCallable.class));
        Field field = Loader.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, loader);
    }
}
