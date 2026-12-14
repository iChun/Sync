package com.mrfuzzihead.sync.nbt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.BeforeClass;
import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

/**
 * Golden-NBT compatibility tests. Each checked-in fixture under {@code src/test/resources/golden/} was produced by
 * the current production {@code writeToNBT} code. Loading it and re-serializing it proves that the tag shape stays
 * readable across schema changes, while the absent-key and unknown-key tests pin the forward- and backward-compatible
 * edges of every tile entity's serializer.
 */
public class GoldenNbtTest {

    private static final String GOLDEN_DIR = "/golden/";

    @BeforeClass
    public static void registerTileEntityMappings() {
        // TileEntity.writeToNBT looks the class up by its production GameRegistry name; register the same names here
        // so re-serialization matches the "id" key stored in the fixtures.
        TileEntity.addMapping(TileEntityShellStorage.class, "Sync_TEShellStorage");
        TileEntity.addMapping(TileEntityShellConstructor.class, "Sync_TEShellConstructor");
        TileEntity.addMapping(TileEntityTreadmill.class, "Sync_TETreadmill");
    }

    @Test
    public void tileEntityShellStorageRoundTripsThroughTheGoldenTag() throws Exception {
        NBTTagCompound golden = readGolden("tile_entity_shell_storage.dat");

        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.readFromNBT(golden);

        assertEquals(12, storage.xCoord);
        assertEquals(64, storage.yCoord);
        assertEquals(-7, storage.zCoord);
        assertEquals(2, storage.face);
        assertFalse(storage.top);
        assertFalse(storage.vacating);
        assertTrue(storage.isHomeUnit);
        assertEquals("Alice", storage.getPlayerName());
        assertEquals("Home", storage.getName());
        assertTrue(storage.occupied);
        assertTrue(storage.syncing);
        assertFalse("hasPower is pinned false, not the fresh-instance true default", storage.hasPower);
        assertEquals(37, storage.occupationTime);
        assertEquals(240, intField(storage, "rfIntake"));
        assertEquals("powReceived is not part of the disk schema", 0, intField(storage, "powReceived"));
        assertEquals("resyncPlayer is not part of the disk schema", 0, storage.resyncPlayer);

        NBTTagCompound player = storage.getPlayerNBT();
        assertTrue(player.hasKey("Inventory"));
        assertEquals(
            1,
            player.getTagList("Inventory", 10)
                .tagCount());
        assertTrue(player.hasKey("EnderItems"));
        assertEquals(
            1,
            player.getTagList("EnderItems", 10)
                .tagCount());
        assertTrue(player.hasKey("ForgeData"));
        assertFalse(
            player.getCompoundTag("ForgeData")
                .getBoolean("isDeathSyncing"));
        assertTrue(
            player.getCompoundTag("ForgeData")
                .hasKey("PlayerPersisted"));
        assertEquals(2, player.getInteger("SelectedItemSlot"));
        assertEquals(0, player.getInteger("sync_playerGameMode"));

        NBTTagCompound reserialized = new NBTTagCompound();
        storage.writeToNBT(reserialized);
        assertEquals("storage tag must re-serialize byte-for-byte equal to the golden tag", golden, reserialized);
    }

    @Test
    public void tileEntityShellConstructorRoundTripsThroughTheGoldenTag() throws Exception {
        NBTTagCompound golden = readGolden("tile_entity_shell_constructor.dat");

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.readFromNBT(golden);

        assertEquals(-3, constructor.xCoord);
        assertEquals(70, constructor.yCoord);
        assertEquals(15, constructor.zCoord);
        assertEquals(1, constructor.face);
        assertFalse(constructor.top);
        assertFalse(constructor.isHomeUnit);
        assertEquals("Bob", constructor.getPlayerName());
        assertEquals("Builder", constructor.getName());
        assertEquals(12.5F, constructor.constructionProgress, 0.0F);
        assertTrue(constructor.doorOpen);
        assertEquals(80, intField(constructor, "rfIntake"));
        assertEquals(0, intField(constructor, "powReceived"));
        assertTrue(
            "the constructor golden carries an empty playerNBT compound",
            constructor.getPlayerNBT()
                .hasNoTags());

        NBTTagCompound reserialized = new NBTTagCompound();
        constructor.writeToNBT(reserialized);
        assertEquals("constructor tag must re-serialize equal to the golden tag", golden, reserialized);
    }

    @Test
    public void tileEntityTreadmillLoadsTheGoldenTagAndDocumentsTheLatchedIdQuirk() throws Exception {
        NBTTagCompound golden = readGolden("tile_entity_treadmill.dat");

        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.readFromNBT(golden);

        assertEquals(5, treadmill.xCoord);
        assertEquals(63, treadmill.yCoord);
        assertEquals(8, treadmill.zCoord);
        assertEquals(3, treadmill.face);
        assertFalse(treadmill.back);
        assertEquals(300, treadmill.timeRunning);
        assertEquals("latched ID is restored from the latchedID int key", 42, treadmill.latchedEntId);
        assertEquals(
            "latchedEnt is a live-world reference and is not restored by readFromNBT",
            null,
            treadmill.latchedEnt);

        NBTTagCompound reserialized = new NBTTagCompound();
        treadmill.writeToNBT(reserialized);

        // writeToNBT persists latchedEnt != null ? latchedEnt.getEntityId() : -1, never latchedEntId itself. A
        // freshly loaded treadmill has no live entity until updateEntity re-latches it, so the re-serialized tag
        // legitimately differs from the golden in latchedID (-1 instead of 42). Everything else must match.
        assertEquals(keySet(golden), keySet(reserialized));
        assertEquals(-1, reserialized.getInteger("latchedID"));
        assertNotEquals(golden, reserialized);
        for (String key : keySet(golden)) {
            if (!"latchedID".equals(key)) {
                assertEquals("key " + key + " must round-trip unchanged", golden.getTag(key), reserialized.getTag(key));
            }
        }
    }

    @Test
    public void shellRegistryRoundTripsThroughTheGoldenTag() throws Exception {
        NBTTagCompound golden = readGolden("shell_registry.dat");

        ShellRegistryData registry = new ShellRegistryData();
        registry.readFromNBT(golden);

        assertEquals(ShellRegistryData.FORMAT_VERSION, golden.getInteger("version"));
        assertEquals(2, registry.size());

        List<ShellRegistryData.Record> all = registry.all();
        ShellRegistryData.Record storage = all.get(0);
        assertEquals("Alice", storage.playerName);
        assertEquals("Home", storage.name);
        assertEquals("storage", storage.type);
        assertEquals(0, storage.dimension);
        assertEquals(12, storage.x);
        assertEquals(64, storage.y);
        assertEquals(-7, storage.z);
        assertTrue(storage.home);

        ShellRegistryData.Record constructor = all.get(1);
        assertEquals("Bob", constructor.playerName);
        assertEquals("Builder", constructor.name);
        assertEquals("constructor", constructor.type);
        assertEquals(-1, constructor.dimension);
        assertEquals(-3, constructor.x);
        assertEquals(70, constructor.y);
        assertEquals(15, constructor.z);
        assertFalse(constructor.home);

        NBTTagCompound reserialized = new NBTTagCompound();
        registry.writeToNBT(reserialized);
        assertEquals("registry tag must re-serialize equal to the golden tag", golden, reserialized);
    }

    @Test
    public void absentKeysReadAsDefaultsForEveryTileEntity() throws Exception {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.readFromNBT(new NBTTagCompound());
        assertDualVerticalDefaults(storage);
        assertFalse(storage.occupied);
        assertFalse(storage.syncing);
        assertFalse(
            "an absent hasPower key reads as false even though a fresh storage defaults to true",
            storage.hasPower);
        assertEquals(0, storage.occupationTime);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.readFromNBT(new NBTTagCompound());
        assertDualVerticalDefaults(constructor);
        assertEquals(0.0F, constructor.constructionProgress, 0.0F);
        assertFalse(constructor.doorOpen);

        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.readFromNBT(new NBTTagCompound());
        assertEquals(0, treadmill.xCoord);
        assertEquals(0, treadmill.yCoord);
        assertEquals(0, treadmill.zCoord);
        assertEquals(0, treadmill.face);
        assertFalse(treadmill.back);
        assertEquals(0, treadmill.timeRunning);
        assertEquals("an absent latchedID reads as 0, not the write-side sentinel -1", 0, treadmill.latchedEntId);
    }

    @Test
    public void unknownKeysAreIgnoredForEveryTileEntity() throws Exception {
        NBTTagCompound storageTag = withUnknownKeys(readGolden("tile_entity_shell_storage.dat"));
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.readFromNBT(storageTag);
        assertEquals(12, storage.xCoord);
        assertEquals("Alice", storage.getPlayerName());
        assertTrue(storage.isHomeUnit);
        assertEquals(37, storage.occupationTime);

        NBTTagCompound constructorTag = withUnknownKeys(readGolden("tile_entity_shell_constructor.dat"));
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.readFromNBT(constructorTag);
        assertEquals(-3, constructor.xCoord);
        assertEquals("Bob", constructor.getPlayerName());
        assertEquals(12.5F, constructor.constructionProgress, 0.0F);

        NBTTagCompound treadmillTag = withUnknownKeys(readGolden("tile_entity_treadmill.dat"));
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.readFromNBT(treadmillTag);
        assertEquals(5, treadmill.xCoord);
        assertEquals(3, treadmill.face);
        assertEquals(300, treadmill.timeRunning);
        assertEquals(42, treadmill.latchedEntId);
    }

    private static void assertDualVerticalDefaults(TileEntityDualVertical tile) throws Exception {
        assertEquals(0, tile.xCoord);
        assertEquals(0, tile.yCoord);
        assertEquals(0, tile.zCoord);
        assertEquals(0, tile.face);
        assertFalse(tile.top);
        assertFalse(tile.vacating);
        assertFalse(tile.isHomeUnit);
        assertEquals("", tile.getPlayerName());
        assertEquals("", tile.getName());
        assertEquals(0, tile.resyncPlayer);
        assertEquals(0, intField(tile, "rfIntake"));
        assertEquals(0, intField(tile, "powReceived"));
    }

    private static NBTTagCompound withUnknownKeys(NBTTagCompound tag) {
        tag.setInteger("SyncFutureKey", 12345);
        tag.setString("SyncFutureString", "from-a-future-version");
        return tag;
    }

    private static NBTTagCompound readGolden(String name) {
        String path = GOLDEN_DIR + name;
        InputStream stream = GoldenNbtTest.class.getResourceAsStream(path);
        assertNotNull(
            "Missing classpath resource " + path + " - the test run needs build/resources/test on the classpath",
            stream);
        try {
            return CompressedStreamTools.readCompressed(stream);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read golden NBT " + path, e);
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // Reading a classpath resource; nothing useful to do on close failure.
            }
        }
    }

    private static Set<String> keySet(NBTTagCompound tag) {
        Set<String> keys = new TreeSet<>();
        for (Object key : tag.func_150296_c()) {
            keys.add((String) key);
        }
        return keys;
    }

    private static int intField(Object owner, String fieldName) throws Exception {
        Field field = TileEntityDualVertical.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(owner);
    }
}
