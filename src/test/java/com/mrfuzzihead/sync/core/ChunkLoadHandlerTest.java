package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.google.common.collect.ImmutableSet;
import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.Loader;
import ichun.common.core.config.Config;

/**
 * Covers the chunk ticket bookkeeping in {@link ChunkLoadHandler}: ticket acquisition, reuse, restoration from disk,
 * release and the already-loaded short circuit. Forge's chunk manager and FML's server handler are static mocks so the
 * tests observe exactly which tickets Sync keeps.
 */
public class ChunkLoadHandlerTest {

    private MockedStatic<ForgeChunkManager> chunkManager;
    private MockedStatic<FMLCommonHandler> fml;
    private MockedStatic<ShellHandler> shellHandler;

    private FMLCommonHandler commonHandler;
    private MinecraftServer server;
    private ServerConfigurationManager configurationManager;
    private Config config;

    private World world;
    private WorldProvider provider;

    private Logger originalLogger;
    private Logger logger;

    @Before
    public void setUp() throws Exception {
        ChunkLoadHandler.shellTickets.clear();

        originalLogger = Sync.logger;
        logger = mock(Logger.class);
        Sync.logger = logger;

        seedLoaderInstance();

        chunkManager = Mockito.mockStatic(ForgeChunkManager.class);
        fml = Mockito.mockStatic(FMLCommonHandler.class);
        shellHandler = Mockito.mockStatic(ShellHandler.class);

        commonHandler = mock(FMLCommonHandler.class);
        server = mock(MinecraftServer.class);
        configurationManager = mock(ServerConfigurationManager.class);
        when(commonHandler.getMinecraftServerInstance()).thenReturn(server);
        when(server.getConfigurationManager()).thenReturn(configurationManager);
        fml.when(FMLCommonHandler::instance)
            .thenReturn(commonHandler);

        config = mock(Config.class);
        Sync.config = config;
        when(config.getInt("allowChunkLoading")).thenReturn(1);

        world = mock(World.class);
        provider = mock(WorldProvider.class);
        provider.dimensionId = 0;
        setField(World.class, world, "provider", provider);
    }

    @After
    public void tearDown() {
        ChunkLoadHandler.shellTickets.clear();
        Sync.config = null;
        Sync.logger = originalLogger;

        shellHandler.close();
        fml.close();
        chunkManager.close();
    }

    // ------------------------------------------------------------------ addShellAsChunkloader

    @Test
    public void addShellIgnoresNullTileEntity() {
        ChunkLoadHandler.addShellAsChunkloader(null);

        assertEquals(0, ChunkLoadHandler.shellTickets.size());
        chunkManager.verifyNoInteractions();
    }

    @Test
    public void addShellRequestsTicketAndForcesItsChunk() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        Ticket ticket = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        chunkManager.when(() -> ForgeChunkManager.requestTicket(Sync.instance, world, Type.NORMAL))
            .thenReturn(ticket);

        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(configurationManager.func_152612_a("Alice")).thenReturn(player);

        ChunkLoadHandler.addShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.requestTicket(Sync.instance, world, Type.NORMAL));
        chunkManager.verify(() -> ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(40 >> 4, -7 >> 4)));

        NBTTagCompound modData = ticket.getModData();
        assertEquals(40, modData.getInteger("shellX"));
        assertEquals(64, modData.getInteger("shellY"));
        assertEquals(-7, modData.getInteger("shellZ"));

        assertSame(ticket, ChunkLoadHandler.shellTickets.get(dv));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShells(player, null, true));
    }

    @Test
    public void addShellReusesAnExistingTicket() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        Ticket existing = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        ChunkLoadHandler.shellTickets.put(dv, existing);

        ChunkLoadHandler.addShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.requestTicket(any(), any(World.class), any(Type.class)), never());
        chunkManager.verify(() -> ForgeChunkManager.forceChunk(existing, new ChunkCoordIntPair(40 >> 4, -7 >> 4)));
        assertSame(existing, ChunkLoadHandler.shellTickets.get(dv));
    }

    @Test
    public void addShellDoesNothingWhenTheChunkIsAlreadyHeldByAnotherTicket() throws Exception {
        TileEntityDualVertical owner = dualVertical(world, 0, 64, 0, "Bob");
        Ticket ownerTicket = ticket(
            world,
            new NBTTagCompound(),
            ImmutableSet.of(new ChunkCoordIntPair(40 >> 4, -7 >> 4)));
        ChunkLoadHandler.shellTickets.put(owner, ownerTicket);

        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");

        ChunkLoadHandler.addShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.requestTicket(any(), any(World.class), any(Type.class)), never());
        chunkManager
            .verify(() -> ForgeChunkManager.forceChunk(any(Ticket.class), any(ChunkCoordIntPair.class)), never());
        assertFalse(ChunkLoadHandler.shellTickets.containsKey(dv));
    }

    @Test
    public void shellsAreNotRegisteredWhenChunkLoadingIsDisabled() {
        when(config.getInt("allowChunkLoading")).thenReturn(0);

        TileEntityDualVertical dv = dualVertical(world, 16, 64, 16, "Alice");

        ChunkLoadHandler.addShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.requestTicket(any(), any(World.class), any(Type.class)), never());
        chunkManager
            .verify(() -> ForgeChunkManager.forceChunk(any(Ticket.class), any(ChunkCoordIntPair.class)), never());
        assertTrue(ChunkLoadHandler.shellTickets.isEmpty());
        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
    }

    @Test
    public void aNullTicketIsNotCachedAndIsRetried() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 8, 64, 8, "Alice");
        Ticket ticket = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        chunkManager.when(() -> ForgeChunkManager.requestTicket(Sync.instance, world, Type.NORMAL))
            .thenReturn(null, ticket);

        ChunkLoadHandler.addShellAsChunkloader(dv);

        assertTrue("a failed request must not be cached", ChunkLoadHandler.shellTickets.isEmpty());
        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(dv));

        ChunkLoadHandler.addShellAsChunkloader(dv);

        assertSame(ticket, ChunkLoadHandler.shellTickets.get(dv));
        assertTrue(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
        chunkManager.verify(() -> ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(8 >> 4, 8 >> 4)));
    }

    @Test
    public void aCachedTicketStillReportsLoaded() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        ChunkLoadHandler.shellTickets
            .put(dv, ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet()));

        assertTrue(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
    }

    // ------------------------------------------------------------------ removeShellAsChunkloader

    @Test
    public void removeShellReleasesTicketAndTellsTheOwner() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        Ticket ticket = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        ChunkLoadHandler.shellTickets.put(dv, ticket);

        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(configurationManager.func_152612_a("Alice")).thenReturn(player);

        ChunkLoadHandler.removeShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(ticket));
        assertFalse(ChunkLoadHandler.shellTickets.containsKey(dv));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShellRemoval(player, dv));
    }

    @Test
    public void removeShellWithoutTicketStillDropsTheMapping() {
        TileEntityDualVertical dv = dualVertical(world, 1, 64, 1, "Alice");

        ChunkLoadHandler.removeShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(any(Ticket.class)), never());
        assertFalse(ChunkLoadHandler.shellTickets.containsKey(dv));
    }

    @Test
    public void removeShellSkipsNotificationWhenTheOwnerIsOffline() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 1, 64, 1, "Alice");
        Ticket ticket = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        ChunkLoadHandler.shellTickets.put(dv, ticket);
        when(configurationManager.func_152612_a("Alice")).thenReturn(null);

        ChunkLoadHandler.removeShellAsChunkloader(dv);

        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(ticket));
        shellHandler.verify(() -> ShellHandler.updatePlayerOfShellRemoval(any(), any()), never());
    }

    // ------------------------------------------------------------------ ticketsLoaded

    @Test
    public void ticketsLoadedRebindsTicketsToTheirTileEntities() throws Exception {
        NBTTagCompound modData = new NBTTagCompound();
        modData.setInteger("shellX", 40);
        modData.setInteger("shellY", 64);
        modData.setInteger("shellZ", -7);

        Ticket ticket = ticket(world, modData, Collections.<ChunkCoordIntPair>emptySet());
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        when(world.getTileEntity(40, 64, -7)).thenReturn(dv);

        new ChunkLoadHandler().ticketsLoaded(Collections.singletonList(ticket), world);

        assertSame(ticket, ChunkLoadHandler.shellTickets.get(dv));
        chunkManager.verify(() -> ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(40 >> 4, -7 >> 4)));
        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(any(Ticket.class)), never());
    }

    @Test
    public void ticketsLoadedReleasesTicketsWhoseBlockIsGone() throws Exception {
        NBTTagCompound modData = new NBTTagCompound();
        modData.setInteger("shellX", 4);
        modData.setInteger("shellY", 65);
        modData.setInteger("shellZ", 4);

        Ticket ticket = ticket(world, modData, Collections.<ChunkCoordIntPair>emptySet());
        when(world.getTileEntity(4, 65, 4)).thenReturn(mock(TileEntity.class));

        new ChunkLoadHandler().ticketsLoaded(Collections.singletonList(ticket), world);

        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(ticket));
        assertEquals(0, ChunkLoadHandler.shellTickets.size());
    }

    @Test
    public void ticketsLoadedReleasesTheStaleTicketForTheSameShell() throws Exception {
        NBTTagCompound modData = new NBTTagCompound();
        modData.setInteger("shellX", 40);
        modData.setInteger("shellY", 64);
        modData.setInteger("shellZ", -7);

        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        when(world.getTileEntity(40, 64, -7)).thenReturn(dv);

        Ticket duplicate = ticket(world, modData, Collections.<ChunkCoordIntPair>emptySet());
        ChunkLoadHandler.shellTickets.put(dv, duplicate);

        Ticket restored = ticket(world, modData, Collections.<ChunkCoordIntPair>emptySet());

        new ChunkLoadHandler().ticketsLoaded(Collections.singletonList(restored), world);

        chunkManager.verify(() -> ForgeChunkManager.releaseTicket(duplicate));
        assertSame(restored, ChunkLoadHandler.shellTickets.get(dv));
    }

    @Test
    public void ticketsLoadedIgnoresNullTickets() {
        new ChunkLoadHandler().ticketsLoaded(Arrays.asList(null, null), world);

        chunkManager.verifyNoInteractions();
        assertEquals(0, ChunkLoadHandler.shellTickets.size());
    }

    // ------------------------------------------------------------------ isAlreadyChunkLoaded

    @Test
    public void aTrackedTileEntityIsAlreadyLoaded() throws Exception {
        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");
        ChunkLoadHandler.shellTickets
            .put(dv, ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet()));

        assertTrue(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
    }

    @Test
    public void anotherTicketInTheSameDimensionCoversTheChunk() throws Exception {
        TileEntityDualVertical owner = dualVertical(world, 0, 64, 0, "Bob");
        Ticket ownerTicket = ticket(
            world,
            new NBTTagCompound(),
            ImmutableSet.of(new ChunkCoordIntPair(40 >> 4, -7 >> 4)));
        ChunkLoadHandler.shellTickets.put(owner, ownerTicket);

        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");

        assertTrue(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
    }

    @Test
    public void ticketsInOtherDimensionsDoNotCoverTheChunk() throws Exception {
        WorldProvider otherProvider = mock(WorldProvider.class);
        otherProvider.dimensionId = -1;
        World otherWorld = mock(World.class);
        setField(World.class, otherWorld, "provider", otherProvider);

        TileEntityDualVertical owner = dualVertical(otherWorld, 0, 64, 0, "Bob");
        Ticket ownerTicket = ticket(
            otherWorld,
            new NBTTagCompound(),
            ImmutableSet.of(new ChunkCoordIntPair(40 >> 4, -7 >> 4)));
        ChunkLoadHandler.shellTickets.put(owner, ownerTicket);

        TileEntityDualVertical dv = dualVertical(world, 40, 64, -7, "Alice");

        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(dv));
    }

    @Test
    public void ticketWithNullChunkListIsIgnored() throws Exception {
        TileEntityDualVertical owner = dualVertical(world, 0, 64, 0, "Bob");
        Ticket ownerTicket = ticket(world, new NBTTagCompound(), Collections.<ChunkCoordIntPair>emptySet());
        when(ownerTicket.getChunkList()).thenReturn(null);
        ChunkLoadHandler.shellTickets.put(owner, ownerTicket);

        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(new ChunkCoordIntPair(2, 2), 0));
    }

    @Test
    public void tileEntityWithoutAWorldOrProviderIsNotLoaded() {
        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded((TileEntityDualVertical) null));

        TileEntityDualVertical noWorld = mock(TileEntityDualVertical.class);
        when(noWorld.getWorldObj()).thenReturn(null);
        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(noWorld));

        TileEntityDualVertical noProvider = mock(TileEntityDualVertical.class);
        World providerless = mock(World.class);
        when(noProvider.getWorldObj()).thenReturn(providerless);
        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(noProvider));
    }

    @Test
    public void nullTicketValuesAreIgnored() {
        TileEntityDualVertical owner = dualVertical(world, 0, 64, 0, "Bob");
        ChunkLoadHandler.shellTickets.put(owner, null);

        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(new ChunkCoordIntPair(2, 2), 0));
    }

    @Test
    public void anotherChunkInTheSameDimensionDoesNotCoverTheQuery() throws Exception {
        TileEntityDualVertical owner = dualVertical(world, 0, 64, 0, "Bob");
        Ticket ticket = ticket(world, new NBTTagCompound(), ImmutableSet.of(new ChunkCoordIntPair(1, 1)));
        ChunkLoadHandler.shellTickets.put(owner, ticket);

        assertFalse(ChunkLoadHandler.isAlreadyChunkLoaded(new ChunkCoordIntPair(2, 2), 0));
    }

    // ------------------------------------------------------------------ helpers

    /**
     * FML's static initializer builds a ModClassLoader from its own class loader, which only works inside a
     * LaunchClassLoader. Seeding Loader.instance with a mock keeps FMLCommonHandler initializable so it can be
     * statically mocked.
     */
    private static void seedLoaderInstance() throws Exception {
        Loader loader = mock(Loader.class);
        when(loader.getCallableCrashInformation()).thenReturn(mock(ICrashCallable.class));
        setField(Loader.class, null, "instance", loader);
    }

    private static TileEntityDualVertical dualVertical(World world, int x, int y, int z, String playerName) {
        TileEntityDualVertical dv = mock(TileEntityDualVertical.class);
        dv.xCoord = x;
        dv.yCoord = y;
        dv.zCoord = z;
        when(dv.getWorldObj()).thenReturn(world);
        when(dv.getPlayerName()).thenReturn(playerName);
        return dv;
    }

    private static Ticket ticket(World world, NBTTagCompound modData, java.util.Set<ChunkCoordIntPair> chunks)
        throws Exception {
        Ticket ticket = mock(Ticket.class);
        setField(Ticket.class, ticket, "world", world);
        when(ticket.getModData()).thenReturn(modData);
        when(ticket.getChunkList()).thenReturn(chunks == null ? null : ImmutableSet.copyOf(chunks));
        return ticket;
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
