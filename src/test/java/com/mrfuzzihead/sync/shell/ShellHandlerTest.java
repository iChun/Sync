package com.mrfuzzihead.sync.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.EnumMap;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;

/**
 * Unit tests for the static shell registry: registration de-duplication, chunk-loader bookkeeping, removal
 * side effects and the client synchronization paths.
 */
public class ShellHandlerTest {

    private static final String PLAYER_NAME = "Steve";

    private Logger originalLogger;
    private EnumMap<Side, FMLEmbeddedChannel> originalChannels;
    private Logger logger;

    @Before
    public void setUp() {
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();

        originalLogger = Sync.logger;
        originalChannels = Sync.channels;

        logger = mock(Logger.class);
        Sync.logger = logger;
        Sync.channels = new EnumMap<Side, FMLEmbeddedChannel>(Side.class);
    }

    @After
    public void tearDown() {
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();

        Sync.logger = originalLogger;
        Sync.channels = originalChannels;
    }

    @Test
    public void addShellRegistersAndChunkLoadsWhenNotLoaded() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(false);

            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell));
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
        assertTrue(ShellHandler.isShellAlreadyRegistered(shell));
    }

    @Test
    public void addShellSkipsChunkLoadWhenChunkAlreadyLoaded() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(true);

            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
    }

    @Test
    public void addShellSkipsChunkLoadWhenNotRequested() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.addShell(PLAYER_NAME, shell, false);

            chunkLoader.verify(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell), never());
            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
    }

    @Test
    public void addShellDeduplicatesRegistrations() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            chunkLoader.when(() -> ChunkLoadHandler.isAlreadyChunkLoaded(shell))
                .thenReturn(false);

            ShellHandler.addShell(PLAYER_NAME, shell, true);
            ShellHandler.addShell(PLAYER_NAME, shell, true);

            chunkLoader.verify(() -> ChunkLoadHandler.addShellAsChunkloader(shell), times(1));
        }

        assertEquals(
            1,
            ShellHandler.playerShells.get(PLAYER_NAME)
                .size());
    }

    @Test
    public void isShellAlreadyRegisteredIgnoresUnknownTiles() {
        TileEntityDualVertical registered = newShell(4, 60, 8);
        TileEntityDualVertical other = newShell(9, 60, 8);

        ShellHandler.addShell(PLAYER_NAME, registered, false);

        assertTrue(ShellHandler.isShellAlreadyRegistered(registered));
        assertFalse(ShellHandler.isShellAlreadyRegistered(other));
    }

    @Test
    public void removeShellReleasesChunkLoaderResetsAndMarksBothBlocks() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        World world = shell.getWorldObj();

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.addShell(PLAYER_NAME, shell, false);

            ShellHandler.removeShell(PLAYER_NAME, shell);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(shell));
        }

        assertFalse(ShellHandler.playerShells.containsEntry(PLAYER_NAME, shell));
        verify(shell).reset();
        verify(world).markBlockForUpdate(4, 60, 8);
        verify(world).markBlockForUpdate(4, 61, 8);
    }

    @Test
    public void removeShellWarnsAndDoesNothingWhenArgumentsAreNull() {
        TileEntityDualVertical shell = newShell(4, 60, 8);

        try (MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.removeShell(null, shell);
            ShellHandler.removeShell(PLAYER_NAME, null);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(any()), never());
        }

        verify(shell, never()).reset();

        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
        verify(logger, times(2)).log(eq(Level.WARN), messages.capture());
        for (String message : messages.getAllValues()) {
            assertTrue(message.contains("Attempted to remove a shell but something was null for"));
        }
    }

    @Test
    public void updateAllSendsClearPacketThenRegisteredShellStates() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, shell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(2));

            List<AbstractPacket> all = sent.getAllValues();
            assertTrue(all.get(0) instanceof PacketClearShellList);
            assertTrue(all.get(1) instanceof PacketShellState);
            assertFalse(((PacketShellState) all.get(1)).remove);
        }
    }

    @Test
    public void updateAllFiltersByNameIgnoringCase() {
        TileEntityDualVertical ownShell = newShell(4, 60, 8);
        TileEntityDualVertical otherShell = newShell(20, 60, 40);
        EntityPlayer player = newPlayer("sTeVe");

        ShellHandler.addShell(PLAYER_NAME, ownShell, false);
        ShellHandler.addShell("Alex", otherShell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(2));

            PacketShellState statePacket = (PacketShellState) sent.getAllValues()
                .get(1);
            assertEquals(ownShell, statePacket.dv);
        }
    }

    @Test
    public void updateAllSkipsTopShells() {
        TileEntityDualVertical topShell = newShell(4, 60, 8);
        topShell.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, topShell, false);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, true);

            packets
                .verify(() -> PacketHandler.sendToPlayer(any(), any(PacketClearShellList.class), eq(player)), times(1));
            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(PacketShellState.class), eq(player)), never());
        }
    }

    @Test
    public void updateAllRemovesStaleTileEntities() {
        TileEntityDualVertical stale = newShell(4, 60, 8);
        World world = stale.getWorldObj();
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, stale, false);

        when(world.getTileEntity(4, 60, 8)).thenReturn(null);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {

            ShellHandler.updatePlayerOfShells(player, null, true);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(PacketShellState.class), eq(player)), never());
            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(stale));
        }

        assertFalse(ShellHandler.playerShells.containsEntry(PLAYER_NAME, stale));
        verify(stale).reset();
        verify(world).markBlockForUpdate(4, 60, 8);
        verify(world).markBlockForUpdate(4, 61, 8);
    }

    @Test
    public void updateAllKeepsLiveTileEntities() {
        TileEntityDualVertical live = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);
        ShellHandler.addShell(PLAYER_NAME, live, false);

        when(
            live.getWorldObj()
                .getTileEntity(4, 60, 8)).thenReturn(live);
        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class);
            MockedStatic<ChunkLoadHandler> chunkLoader = mockStatic(ChunkLoadHandler.class)) {

            ShellHandler.updatePlayerOfShells(player, null, true);

            chunkLoader.verify(() -> ChunkLoadHandler.removeShellAsChunkloader(live), never());
        }

        assertTrue(ShellHandler.playerShells.containsEntry(PLAYER_NAME, live));
        verify(live, never()).reset();
    }

    @Test
    public void updateSingleShellSendsStateWithoutClearPacket() {
        TileEntityDualVertical shell = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, shell, false);

            packets
                .verify(() -> PacketHandler.sendToPlayer(any(), any(PacketClearShellList.class), eq(player)), never());

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));
            assertEquals(shell, ((PacketShellState) sent.getValue()).dv);
        }
    }

    @Test
    public void updateSingleShellDoesNothingWhenShellIsNull() {
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, null, false);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void updateSingleShellSkipsTopShell() {
        TileEntityDualVertical topShell = newShell(4, 60, 8);
        topShell.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShells(player, topShell, false);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    @Test
    public void updatePlayerOfShellRemovalSendsRemovalPacketOnlyForBottomShell() {
        TileEntityDualVertical bottom = newShell(4, 60, 8);
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShellRemoval(player, bottom);

            ArgumentCaptor<AbstractPacket> sent = ArgumentCaptor.forClass(AbstractPacket.class);
            packets.verify(() -> PacketHandler.sendToPlayer(any(), sent.capture(), eq(player)), times(1));
            assertTrue(((PacketShellState) sent.getValue()).remove);
        }
    }

    @Test
    public void updatePlayerOfShellRemovalSkipsTopShell() {
        TileEntityDualVertical top = newShell(4, 60, 8);
        top.top = true;
        EntityPlayer player = newPlayer(PLAYER_NAME);

        try (MockedStatic<PacketHandler> packets = mockStatic(PacketHandler.class)) {
            ShellHandler.updatePlayerOfShellRemoval(player, top);

            packets.verify(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), eq(player)), never());
        }
    }

    private static EntityPlayer newPlayer(String name) {
        EntityPlayer player = mock(EntityPlayer.class);
        when(player.getCommandSenderName()).thenReturn(name);
        return player;
    }

    private static TileEntityDualVertical newShell(int x, int y, int z) {
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;

        World world = mock(World.class);
        when(world.getTileEntity(x, y, z)).thenReturn(shell);
        when(shell.getWorldObj()).thenReturn(world);
        when(shell.getPlayerName()).thenReturn(PLAYER_NAME);
        return shell;
    }
}
