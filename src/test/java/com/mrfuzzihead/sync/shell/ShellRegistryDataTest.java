package com.mrfuzzihead.sync.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.Test;

import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData.Record;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

/**
 * Unit tests for the save-file shell registry: record identity, player lookup and the versioned NBT round trip.
 */
public class ShellRegistryDataTest {

    private static Record record(String player, int dim, int x, int y, int z) {
        return new Record(player, "Home", "storage", dim, x, y, z, false);
    }

    @Test
    public void addKeepsOneRecordPerBlockAndOwner() {
        ShellRegistryData data = new ShellRegistryData();

        assertTrue(data.add(record("Alice", 0, 10, 64, 10)));
        assertFalse("an identical record must not mark the data dirty", data.add(record("Alice", 0, 10, 64, 10)));
        assertEquals(1, data.size());

        assertTrue(data.add(new Record("Alice", "Renamed", "storage", 0, 10, 64, 10, true)));
        assertEquals(1, data.size());
        assertTrue(
            data.forPlayer("Alice")
                .get(0).home);
    }

    @Test
    public void theSameBlockInAnotherDimensionIsADifferentRecord() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(record("Alice", 0, 10, 64, 10));
        data.add(record("Alice", -1, 10, 64, 10));

        assertEquals(2, data.size());
    }

    @Test
    public void removeMatchesPlayerAndCoordinatesCaseInsensitively() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(record("Alice", 0, 10, 64, 10));

        assertFalse(data.remove("Bob", 0, 10, 64, 10));
        assertTrue(data.remove("alice", 0, 10, 64, 10));
        assertEquals(0, data.size());
        assertFalse("removing twice must not report a change", data.remove("alice", 0, 10, 64, 10));
    }

    @Test
    public void forPlayerIsCaseInsensitiveAndIsASnapshot() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(record("Alice", 0, 1, 2, 3));
        data.add(record("Bob", 0, 4, 5, 6));

        List<Record> owned = data.forPlayer("ALICE");
        assertEquals(1, owned.size());
        owned.clear();
        assertEquals("the caller must not be able to mutate the registry", 2, data.size());
    }

    @Test
    public void nbtRoundTripPreservesEveryField() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(new Record("Alice", "Home", "storage", -1, 10, 64, -3, true));
        data.add(new Record("Bob", "", "constructor", 0, 4, 60, 8, false));

        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);

        ShellRegistryData loaded = new ShellRegistryData();
        loaded.readFromNBT(tag);

        assertEquals(data.size(), loaded.size());
        assertEquals(
            data.forPlayer("Alice")
                .get(0),
            loaded.forPlayer("Alice")
                .get(0));
        assertEquals(
            data.forPlayer("Bob")
                .get(0),
            loaded.forPlayer("Bob")
                .get(0));
        assertEquals(ShellRegistryData.FORMAT_VERSION, tag.getInteger("version"));
    }

    @Test
    public void aTagWithoutAVersionReadsAsEmpty() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(record("Alice", 0, 1, 2, 3));

        data.readFromNBT(new NBTTagCompound());

        assertEquals("no legacy layout exists, so an unversioned tag must not be guessed at", 0, data.size());
    }

    @Test
    public void anUnknownFutureVersionStillReadsTheKnownKeys() {
        ShellRegistryData source = new ShellRegistryData();
        source.add(record("Alice", 0, 1, 2, 3));

        NBTTagCompound tag = new NBTTagCompound();
        source.writeToNBT(tag);
        tag.setInteger("version", 99);
        tag.setString("futureKey", "ignored");

        ShellRegistryData loaded = new ShellRegistryData();
        loaded.readFromNBT(tag);

        assertEquals(1, loaded.size());
        assertEquals("ignored", tag.getString("futureKey"));
    }

    @Test
    public void recordOfReadsTheLiveUnit() throws Exception {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(world(2));
        storage.xCoord = 7;
        storage.yCoord = 65;
        storage.zCoord = -9;
        storage.setPlayerName("Alice");
        storage.setName("Home");
        storage.isHomeUnit = true;

        Record record = Record.of(storage);

        assertEquals("Alice", record.playerName);
        assertEquals("Home", record.name);
        assertEquals("storage", record.type);
        assertEquals(2, record.dimension);
        assertEquals(7, record.x);
        assertEquals(65, record.y);
        assertEquals(-9, record.z);
        assertTrue(record.home);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(world(0));
        constructor.setPlayerName("Bob");
        assertEquals("constructor", Record.of(constructor).type);
    }

    @Test
    public void recordsWithDifferentOwnersAreNotEqual() {
        assertNotEquals(record("Alice", 0, 1, 2, 3), record("Bob", 0, 1, 2, 3));
        assertEquals(record("Alice", 0, 1, 2, 3), record("Alice", 0, 1, 2, 3));
    }

    @Test
    public void mutationsMarkTheRegistryDirty() {
        ShellRegistryData data = new ShellRegistryData();

        assertTrue(data.add(record("Alice", 0, 1, 2, 3)));
        assertTrue("adding a new record must mark the data dirty", data.isDirty());

        data.setDirty(false);
        assertTrue(data.add(new Record("Alice", "Renamed", "storage", 0, 1, 2, 3, false)));
        assertTrue("replacing a record must mark the data dirty", data.isDirty());

        data.setDirty(false);
        assertFalse(data.add(new Record("Alice", "Renamed", "storage", 0, 1, 2, 3, false)));
        assertFalse("a no-op mutation must not mark the data dirty", data.isDirty());

        assertTrue(data.remove("Alice", 0, 1, 2, 3));
        assertTrue("removing a record must mark the data dirty", data.isDirty());
    }

    @Test
    public void aZeroVersionTagIsIgnoredEvenWhenShellsArePresent() {
        ShellRegistryData source = new ShellRegistryData();
        source.add(record("Alice", 0, 1, 2, 3));

        NBTTagCompound tag = new NBTTagCompound();
        source.writeToNBT(tag);
        tag.setInteger("version", 0);

        ShellRegistryData loaded = new ShellRegistryData();
        loaded.readFromNBT(tag);

        assertEquals("version 0 must be treated as empty even with a shells list", 0, loaded.size());
    }

    @Test
    public void addRejectsNullAndOwnerlessRecords() {
        ShellRegistryData data = new ShellRegistryData();
        assertFalse(data.add(null));
        assertFalse(data.add(new Record("", "", "storage", 0, 1, 2, 3, false)));
        assertEquals(0, data.size());
    }

    @Test
    public void removeByRecordUsesTheRecordIdentity() {
        ShellRegistryData data = new ShellRegistryData();
        Record record = record("Alice", 0, 1, 2, 3);
        data.add(record);

        assertFalse(data.remove((Record) null));
        assertTrue(data.remove(record));
        assertFalse(data.remove(record));
        assertEquals(0, data.size());
    }

    @Test
    public void allAndSizeExposeASnapshot() {
        ShellRegistryData data = new ShellRegistryData();
        data.add(record("Alice", 0, 1, 2, 3));
        data.add(record("Bob", 0, 4, 5, 6));

        assertEquals(2, data.size());
        assertEquals(
            2,
            data.all()
                .size());
        try {
            data.all()
                .clear();
            org.junit.Assert.fail("all() must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }
    }

    @Test
    public void forPlayerHandlesNull() {
        assertTrue(
            new ShellRegistryData().forPlayer(null)
                .isEmpty());
    }

    @Test
    public void aRecordWithoutAnOwnerIsSkippedOnLoad() {
        ShellRegistryData source = new ShellRegistryData();
        source.add(record("Alice", 0, 1, 2, 3));
        NBTTagCompound tag = new NBTTagCompound();
        source.writeToNBT(tag);

        // Corrupt the owner to exercise the load-time skip.
        tag.getTagList("shells", 10)
            .getCompoundTagAt(0)
            .setString("player", "");

        ShellRegistryData loaded = new ShellRegistryData();
        loaded.readFromNBT(tag);
        assertEquals(0, loaded.size());
    }

    @Test
    public void recordConstructorDefaultsNullStringsToEmpty() {
        Record record = new Record(null, null, null, 0, 1, 2, 3, false);

        assertEquals("", record.playerName);
        assertEquals("", record.name);
        assertEquals("", record.type);
    }

    @Test
    public void matchesChecksEveryCoordinateAndTheOwner() {
        Record record = record("Alice", 0, 1, 2, 3);

        assertTrue(record.matches("alice", 0, 1, 2, 3));
        assertFalse(record.matches("Alice", 1, 1, 2, 3));
        assertFalse(record.matches("Alice", 0, 9, 2, 3));
        assertFalse(record.matches("Alice", 0, 1, 9, 3));
        assertFalse(record.matches("Alice", 0, 1, 2, 9));
        assertFalse(record.matches("Bob", 0, 1, 2, 3));
    }

    @Test
    public void recordEqualityComparesEveryField() {
        Record base = record("Alice", 0, 1, 2, 3);

        assertNotEquals(base, new Record("Alice", "Home", "storage", 1, 1, 2, 3, false));
        assertNotEquals(base, new Record("Alice", "Home", "storage", 0, 9, 2, 3, false));
        assertNotEquals(base, new Record("Alice", "Home", "storage", 0, 1, 9, 3, false));
        assertNotEquals(base, new Record("Alice", "Home", "storage", 0, 1, 2, 9, false));
        assertNotEquals(base, new Record("Alice", "Home", "storage", 0, 1, 2, 3, true));
        assertNotEquals(base, new Record("Bob", "Home", "storage", 0, 1, 2, 3, false));
        assertNotEquals(base, new Record("Alice", "Other", "storage", 0, 1, 2, 3, false));
        assertNotEquals(base, new Record("Alice", "Home", "constructor", 0, 1, 2, 3, false));
    }

    @Test
    public void namedConstructorCreatesAnEmptyRegistry() {
        ShellRegistryData data = new ShellRegistryData("sync_shells_custom");

        assertEquals(0, data.size());
    }

    @Test
    public void removeRejectsANullPlayerName() {
        assertFalse(new ShellRegistryData().remove(null, 0, 1, 2, 3));
    }

    @Test
    public void recordEqualityRejectsForeignTypes() {
        Record record = record("Alice", 0, 1, 2, 3);
        assertFalse(record.equals("not a record"));
        assertEquals(record, record);
        assertEquals(record.hashCode(), record.hashCode());
        assertTrue(
            record.toString()
                .contains("Alice"));
    }

    private static World world(int dimensionId) throws Exception {
        World world = org.mockito.Mockito.mock(World.class);
        WorldProvider provider = org.mockito.Mockito.mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        Field field = World.class.getField("provider");
        field.setAccessible(true);
        field.set(world, provider);
        return world;
    }
}
