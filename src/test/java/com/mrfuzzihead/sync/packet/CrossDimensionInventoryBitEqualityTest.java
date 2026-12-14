package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.InventoryEnderChest;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings.GameType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.api.SyncStartEvent;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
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

/**
 * Phase 4 cross-dimension snapshot bit-equality coverage. The transfer is driven from dimension 0 into the Nether
 * (-1) through the normal server queue path, then the carried player NBT is compared byte-for-byte with the snapshot
 * stored by the request and with the client-facing {@link PacketNBT} wire payload.
 */
public class CrossDimensionInventoryBitEqualityTest extends PacketTestSupport {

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

        when(config.getSessionInt("allowCrossDimensional")).thenReturn(2);
        when(config.getSessionInt("crossDimensionalSyncingOnDeath")).thenReturn(1);
        when(config.getSessionInt("hardMode")).thenReturn(0);
        when(config.getSessionInt("ratioRF")).thenReturn(1);
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        when(config.getSessionInt("shellStoragePowerRequirement")).thenReturn(1000);
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(1);
        when(config.getInt("keepInventoryOnSync")).thenReturn(1);
        when(config.getString("dimensionBlacklist")).thenReturn("");

        eventBus = mock(EventBus.class);
        originalEventBus = swapEventBus(eventBus);

        originWorld = mock(WorldServer.class);
        shellWorld = mock(WorldServer.class);
        IChunkProvider originChunks = mock(IChunkProvider.class);
        IChunkProvider shellChunks = mock(IChunkProvider.class);
        when(originWorld.getChunkProvider()).thenReturn(originChunks);
        when(shellWorld.getChunkProvider()).thenReturn(shellChunks);
        when(originChunks.chunkExists(anyInt(), anyInt())).thenReturn(true);
        when(shellChunks.chunkExists(anyInt(), anyInt())).thenReturn(true);
        dimensionManager.when(() -> DimensionManager.getWorld(0))
            .thenReturn(originWorld);
        dimensionManager.when(() -> DimensionManager.getWorld(-1))
            .thenReturn(shellWorld);
    }

    @After
    public void closeStaticEntryPoints() {
        ServerTaskQueue.clear();
        swapEventBus(originalEventBus);
        shellHandler.close();
        packetHandler.close();
        dimensionManager.close();
        ShellHandler.clear();
        ShellHandler.unloadRegistry();
    }

    @Test
    public void crossDimensionRequestStoresTheCarriedInventoryBitForBit() throws Exception {
        NBTTagCompound carried = richPlayerSnapshot();
        EntityPlayerMP player = playerWithCarriedSnapshot(carried);

        TileEntityShellStorage origin = storageShell(1, 2, 3, 2, originWorld);
        origin.setPlayerNBT(variantRichSnapshot("stale-origin", 5));
        TileEntityShellStorage target = storageShell(4, 5, 6, 0, shellWorld);
        target.syncing = true;
        target.setPlayerNBT(variantRichSnapshot("destination", 7));
        NBTTagCompound targetBefore = (NBTTagCompound) target.getPlayerNBT()
            .copy();

        driveCrossDimensionRequest(player, origin, target);

        assertEquals(TileEntityDualVertical.RESYNC_START, target.resyncPlayer);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertSame(origin, target.resyncOrigin);
        assertTrue(origin.occupied);
        assertEquals(40, origin.occupationTime);
        assertTrue(origin.syncing);
        assertEquals(-1, origin.canSavePlayer);
        assertEquals(1, sentToPlayer.size());
        assertTrue(sentToPlayer.get(0) instanceof PacketZoomCamera);
        assertEquals(1, sentToAll.size());
        assertTrue(sentToAll.get(0) instanceof PacketPlayerDeath);
        verify(eventBus).post(any(SyncStartEvent.class));

        NBTTagCompound stored = origin.getPlayerNBT();
        NBTTagCompound expected = expectedStoredSnapshot(carried);

        // The only transformation is the extra sync_playerGameMode key added by PacketSyncRequest; the inventory
        // payload and its custom item tags must survive unchanged.
        assertEquals(expected, stored);
        assertEquals("carried", stored.getString("sync_test_marker"));
        assertEquals(0, stored.getInteger("sync_playerGameMode"));
        assertArrayEquals(serialize(expected), serialize(stored));
        assertInventoryBitEqual(carried.getTagList("Inventory", 10), stored.getTagList("Inventory", 10));
        assertItemPayload(stored.getTagList("Inventory", 10));

        // PacketSyncRequest captures the live player into the origin shell; the target shell's stored snapshot is not
        // overwritten during this request.
        assertEquals(targetBefore, target.getPlayerNBT());
        assertEquals(
            "destination",
            target.getPlayerNBT()
                .getString("sync_test_marker"));
    }

    @Test
    public void storedSnapshotRoundTripsThroughPacketNbtWithIdenticalSerializedBytes() throws Exception {
        NBTTagCompound carried = richPlayerSnapshot();
        EntityPlayerMP player = playerWithCarriedSnapshot(carried);

        TileEntityShellStorage origin = storageShell(1, 2, 3, 2, originWorld);
        origin.setPlayerNBT(variantRichSnapshot("stale-origin", 5));
        TileEntityShellStorage target = storageShell(4, 5, 6, 0, shellWorld);
        target.syncing = true;
        target.setPlayerNBT(variantRichSnapshot("destination", 7));

        driveCrossDimensionRequest(player, origin, target);

        NBTTagCompound snapshot = origin.getPlayerNBT();
        assertTrue(snapshot.hasKey("Inventory"));

        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(snapshot).writeTo(buffer, Side.CLIENT);
        byte[] wire = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), wire);

        PacketNBT decoded = new PacketNBT();
        decoded.readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        assertNotNull(decoded.tag);

        assertEquals(snapshot, decoded.tag);
        assertArrayEquals(serialize(snapshot), serialize(decoded.tag));
        assertArrayEquals(wire, encodePacketNbt(decoded.tag));
        assertInventoryBitEqual(snapshot.getTagList("Inventory", 10), decoded.tag.getTagList("Inventory", 10));
        assertItemPayload(decoded.tag.getTagList("Inventory", 10));
    }

    @Test
    public void constructorTargetKeepsItsInventoryFreeSnapshotAndOriginStillStoresTheCarriedInventory()
        throws Exception {
        NBTTagCompound carried = richPlayerSnapshot();
        EntityPlayerMP player = playerWithCarriedSnapshot(carried);

        TileEntityShellStorage origin = storageShell(1, 2, 3, 2, originWorld);
        origin.setPlayerNBT(variantRichSnapshot("stale-origin", 5));
        TileEntityShellConstructor target = new TileEntityShellConstructor();
        target.xCoord = 4;
        target.yCoord = 5;
        target.zCoord = 6;
        target.face = 0;
        setField(target, "worldObj", shellWorld);
        target.setPlayerName(PLAYER_NAME);
        target.constructionProgress = REQUIREMENT;
        target.setPlayerNBT(constructorSnapshot());
        NBTTagCompound targetBefore = (NBTTagCompound) target.getPlayerNBT()
            .copy();

        driveCrossDimensionRequest(player, origin, target);

        assertEquals(TileEntityDualVertical.RESYNC_START, target.resyncPlayer);
        assertSame(target, ShellHandler.syncInProgress.get(PLAYER_NAME));
        assertSame(origin, target.resyncOrigin);
        assertEquals(1, sentToPlayer.size());
        assertEquals(1, sentToAll.size());

        // The constructor target has no Inventory snapshot, and PacketSyncRequest does not synthesize one into it; the
        // carried inventory is captured in the origin shell for the later resync snapshot stage.
        assertEquals(targetBefore, target.getPlayerNBT());
        assertFalse(
            target.getPlayerNBT()
                .hasKey("Inventory"));
        NBTTagCompound stored = origin.getPlayerNBT();
        assertEquals(expectedStoredSnapshot(carried), stored);
        assertArrayEquals(serialize(expectedStoredSnapshot(carried)), serialize(stored));
        assertInventoryBitEqual(carried.getTagList("Inventory", 10), stored.getTagList("Inventory", 10));
        assertItemPayload(stored.getTagList("Inventory", 10));
    }

    private void driveCrossDimensionRequest(EntityPlayerMP player, TileEntityDualVertical origin,
        TileEntityDualVertical target) {
        when(originWorld.getTileEntity(1, 2, 3)).thenReturn(origin);
        when(shellWorld.getTileEntity(4, 5, 6)).thenReturn(target);
        new PacketSyncRequest(1, 2, 3, 0, 4, 5, 6, -1).execute(Side.SERVER, player);
        ServerTaskQueue.drain();
    }

    private TileEntityShellStorage storageShell(int x, int y, int z, int face, WorldServer world) {
        TileEntityShellStorage shell = new TileEntityShellStorage();
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;
        shell.face = face;
        setField(shell, "worldObj", world);
        shell.setPlayerName(PLAYER_NAME);
        return shell;
    }

    private EntityPlayerMP playerWithCarriedSnapshot(NBTTagCompound carried) {
        EntityPlayerMP player = mock(EntityPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn(PLAYER_NAME);
        player.dimension = 0;
        ItemInWorldManager itemInWorldManager = mock(ItemInWorldManager.class);
        when(itemInWorldManager.getGameType()).thenReturn(GameType.SURVIVAL);
        setField(player, "theItemInWorldManager", itemInWorldManager);
        when(player.getEntityData()).thenReturn(new NBTTagCompound());
        player.inventory = mock(InventoryPlayer.class);
        when(player.getInventoryEnderChest()).thenReturn(mock(InventoryEnderChest.class));
        doAnswer(invocation -> {
            NBTTagCompound target = invocation.getArgument(0);
            copyInto(target, carried);
            return null;
        }).when(player)
            .writeToNBT(any(NBTTagCompound.class));
        return player;
    }

    private static NBTTagCompound expectedStoredSnapshot(NBTTagCompound carried) {
        NBTTagCompound expected = new NBTTagCompound();
        copyInto(expected, carried);
        expected.setInteger("sync_playerGameMode", 0);
        return expected;
    }

    private static void copyInto(NBTTagCompound target, NBTTagCompound source) {
        for (String key : source.func_150296_c()) {
            target.setTag(
                key,
                source.getTag(key)
                    .copy());
        }
    }

    private static NBTTagCompound richPlayerSnapshot() {
        NBTTagCompound tag = new NBTTagCompound();

        NBTTagList inventory = new NBTTagList();
        inventory.appendTag(itemEntry(0, 276, 1, 7, enchantedSwordTag()));
        inventory.appendTag(itemEntry(1, 264, 3, 2, displayNameTag("Diamonds")));
        inventory.appendTag(itemEntry(2, 256, 1, 13, repairTag()));
        inventory.appendTag(itemEntry(3, 1, 64, 0, null));
        inventory.appendTag(itemEntry(4, 322, 2, 1, displayNameTag("Golden Apple")));
        tag.setTag("Inventory", inventory);

        NBTTagList ender = new NBTTagList();
        ender.appendTag(itemEntry(0, 368, 2, 0, displayNameTag("Ender Pearl")));
        tag.setTag("EnderItems", ender);

        NBTTagCompound forgeData = new NBTTagCompound();
        NBTTagCompound persisted = new NBTTagCompound();
        persisted.setInteger("Sync_HealthReduction", 4);
        persisted.setString("customPersisted", "kept");
        forgeData.setTag("PlayerPersisted", persisted);
        forgeData.setBoolean("isDeathSyncing", false);
        tag.setTag("ForgeData", forgeData);

        tag.setInteger("SelectedItemSlot", 4);
        tag.setInteger("XpLevel", 17);
        tag.setInteger("XpTotal", 1234);
        tag.setFloat("XpP", 0.5F);
        tag.setFloat("Health", 17.0F);
        tag.setInteger("FoodLevel", 15);
        tag.setFloat("foodSaturationLevel", 2.5F);
        tag.setInteger("Score", 42);
        tag.setInteger("Dimension", 0);
        tag.setInteger("playerGameType", 0);
        tag.setByte("OnGround", (byte) 1);
        tag.setIntArray("customInts", new int[] { 1, 2, 3 });
        tag.setByteArray("customBytes", new byte[] { 4, 5, 6 });
        tag.setString("sync_test_marker", "carried");
        return tag;
    }

    private static NBTTagCompound variantRichSnapshot(String marker, int replacementItemId) {
        NBTTagCompound tag = richPlayerSnapshot();
        tag.setString("sync_test_marker", marker);
        NBTTagCompound first = tag.getTagList("Inventory", 10)
            .getCompoundTagAt(0);
        first.setShort("id", (short) replacementItemId);
        first.removeTag("tag");
        return tag;
    }

    private static NBTTagCompound constructorSnapshot() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("sync_test_marker", "constructor-empty");
        tag.setInteger("Legacy", 1);
        return tag;
    }

    private static NBTTagCompound itemEntry(int slot, int id, int count, int damage, NBTTagCompound stackTag) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setByte("Slot", (byte) slot);
        entry.setShort("id", (short) id);
        entry.setByte("Count", (byte) count);
        entry.setShort("Damage", (short) damage);
        if (stackTag != null) {
            entry.setTag("tag", stackTag);
        }
        return entry;
    }

    private static NBTTagCompound displayNameTag(String name) {
        NBTTagCompound stackTag = new NBTTagCompound();
        NBTTagCompound display = new NBTTagCompound();
        display.setString("Name", name);
        stackTag.setTag("display", display);
        return stackTag;
    }

    private static NBTTagCompound enchantedSwordTag() {
        NBTTagCompound stackTag = displayNameTag("Excalibur");
        NBTTagList enchantments = new NBTTagList();
        NBTTagCompound sharpness = new NBTTagCompound();
        sharpness.setShort("id", (short) 16);
        sharpness.setShort("lvl", (short) 5);
        enchantments.appendTag(sharpness);
        NBTTagCompound unbreaking = new NBTTagCompound();
        unbreaking.setShort("id", (short) 34);
        unbreaking.setShort("lvl", (short) 3);
        enchantments.appendTag(unbreaking);
        stackTag.setTag("ench", enchantments);
        return stackTag;
    }

    private static NBTTagCompound repairTag() {
        NBTTagCompound stackTag = new NBTTagCompound();
        stackTag.setInteger("RepairCost", 12);
        stackTag.setIntArray("UpgradeSlots", new int[] { 3, 1, 4 });
        return stackTag;
    }

    private static void assertInventoryBitEqual(NBTTagList expected, NBTTagList actual) throws IOException {
        assertEquals(expected.tagCount(), actual.tagCount());
        NBTTagCompound expectedWrapper = new NBTTagCompound();
        expectedWrapper.setTag("Inventory", expected);
        NBTTagCompound actualWrapper = new NBTTagCompound();
        actualWrapper.setTag("Inventory", actual);
        assertArrayEquals(serialize(expectedWrapper), serialize(actualWrapper));

        for (int i = 0; i < expected.tagCount(); i++) {
            NBTTagCompound expectedEntry = expected.getCompoundTagAt(i);
            NBTTagCompound actualEntry = actual.getCompoundTagAt(i);
            assertEquals(expectedEntry, actualEntry);
            assertArrayEquals(serializeEntry(expectedEntry), serializeEntry(actualEntry));
        }
    }

    private static void assertItemPayload(NBTTagList inventory) {
        assertEquals(5, inventory.tagCount());

        NBTTagCompound sword = inventory.getCompoundTagAt(0);
        assertEquals(
            "Excalibur",
            sword.getCompoundTag("tag")
                .getCompoundTag("display")
                .getString("Name"));
        assertEquals(
            2,
            sword.getCompoundTag("tag")
                .getTagList("ench", 10)
                .tagCount());

        NBTTagCompound diamonds = inventory.getCompoundTagAt(1);
        assertEquals(3, diamonds.getByte("Count"));
        assertEquals(2, diamonds.getShort("Damage"));

        NBTTagCompound shovel = inventory.getCompoundTagAt(2);
        assertEquals(13, shovel.getShort("Damage"));
        assertEquals(
            12,
            shovel.getCompoundTag("tag")
                .getInteger("RepairCost"));

        NBTTagCompound goldenApple = inventory.getCompoundTagAt(4);
        assertEquals(2, goldenApple.getByte("Count"));
        assertEquals(1, goldenApple.getShort("Damage"));
    }

    private static byte[] serialize(NBTTagCompound tag) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(tag, output);
        return output.toByteArray();
    }

    private static byte[] serializeEntry(NBTTagCompound entry) throws IOException {
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("Entry", entry);
        return serialize(wrapper);
    }

    private static byte[] encodePacketNbt(NBTTagCompound tag) {
        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(tag).writeTo(buffer, Side.CLIENT);
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }

    /**
     * Replaces the static Forge event bus so packets can post without initializing FML's mod loader (which is not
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
