package com.mrfuzzihead.sync.common.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;

/**
 * Save-file registry of every shell a player owns, independent of whether its chunk is loaded.
 * <p>
 * The live registry in {@link ShellHandler} is rebuilt from ticking tile entities, so a shell in an unloaded chunk is
 * invisible to it and disappears from the operator's view after a restart. This data object persists one record per
 * placed shell and is kept in sync by {@link ShellHandler#addShell} and {@link ShellHandler#removeShell}.
 * </p>
 * <p>
 * The format is versioned from day one: {@code version} is written on every save and a tag without it is treated as
 * empty rather than being half-parsed. Unknown keys and future versions are tolerated by reading only the known keys.
 * </p>
 */
public class ShellRegistryData extends WorldSavedData {

    /** Storage key; renaming it orphans the registry in existing worlds. */
    public static final String DATA_NAME = "sync_shells";

    public static final int FORMAT_VERSION = 1;

    /** One placed shell. Coordinates plus dimension identify the block; the player name is the owner. */
    public static final class Record {

        public final String playerName;
        public final String name;
        public final String type;
        public final int dimension;
        public final int x;
        public final int y;
        public final int z;
        public final boolean home;

        public Record(String playerName, String name, String type, int dimension, int x, int y, int z, boolean home) {
            this.playerName = playerName == null ? "" : playerName;
            this.name = name == null ? "" : name;
            this.type = type == null ? "" : type;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.home = home;
        }

        /** Builds a record from a live unit. The caller must have checked that the world and provider exist. */
        public static Record of(TileEntityDualVertical shell) {
            String type = shell instanceof TileEntityShellConstructor ? "constructor" : "storage";
            return new Record(
                shell.getPlayerName(),
                shell.getName(),
                type,
                shell.getWorldObj().provider.dimensionId,
                shell.xCoord,
                shell.yCoord,
                shell.zCoord,
                shell.isHomeUnit);
        }

        public boolean matches(String player, int dim, int xCoord, int yCoord, int zCoord) {
            return this.dimension == dim && this.x == xCoord
                && this.y == yCoord
                && this.z == zCoord
                && this.playerName.equalsIgnoreCase(player);
        }

        NBTTagCompound toNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("player", this.playerName);
            tag.setString("name", this.name);
            tag.setString("type", this.type);
            tag.setInteger("dim", this.dimension);
            tag.setInteger("x", this.x);
            tag.setInteger("y", this.y);
            tag.setInteger("z", this.z);
            tag.setBoolean("home", this.home);
            return tag;
        }

        static Record fromNBT(NBTTagCompound tag) {
            return new Record(
                tag.getString("player"),
                tag.getString("name"),
                tag.getString("type"),
                tag.getInteger("dim"),
                tag.getInteger("x"),
                tag.getInteger("y"),
                tag.getInteger("z"),
                tag.getBoolean("home"));
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Record)) {
                return false;
            }
            Record record = (Record) other;
            return this.dimension == record.dimension && this.x == record.x
                && this.y == record.y
                && this.z == record.z
                && this.home == record.home
                && this.playerName.equals(record.playerName)
                && this.name.equals(record.name)
                && this.type.equals(record.type);
        }

        @Override
        public int hashCode() {
            return Objects
                .hash(this.playerName, this.name, this.type, this.dimension, this.x, this.y, this.z, this.home);
        }

        @Override
        public String toString() {
            return this.playerName + "@" + this.dimension + ":" + this.x + "," + this.y + "," + this.z;
        }
    }

    private final List<Record> records = new ArrayList<>();

    /** Required by {@code MapStorage}, which instantiates the class by name when a save file exists. */
    public ShellRegistryData() {
        super(DATA_NAME);
    }

    public ShellRegistryData(String name) {
        super(name);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        this.records.clear();

        // No legacy format exists, so a missing version means "nothing recorded" rather than a half-known layout.
        if (tag.getInteger("version") < 1) {
            return;
        }

        NBTTagList shells = tag.getTagList("shells", 10);
        for (int i = 0; i < shells.tagCount(); i++) {
            NBTTagCompound entry = shells.getCompoundTagAt(i);
            Record record = Record.fromNBT(entry);
            if (!record.playerName.isEmpty()) {
                this.records.add(record);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setInteger("version", FORMAT_VERSION);

        NBTTagList shells = new NBTTagList();
        for (Record record : this.records) {
            shells.appendTag(record.toNBT());
        }
        tag.setTag("shells", shells);
    }

    /**
     * Records a shell, replacing any previous record for the same block and owner.
     *
     * @return true when the registry changed (and was marked dirty)
     */
    public boolean add(Record record) {
        if (record == null || record.playerName.isEmpty()) {
            return false;
        }

        for (int i = 0; i < this.records.size(); i++) {
            Record existing = this.records.get(i);
            if (existing.matches(record.playerName, record.dimension, record.x, record.y, record.z)) {
                if (existing.equals(record)) {
                    return false;
                }

                this.records.set(i, record);
                markDirty();
                return true;
            }
        }

        this.records.add(record);
        markDirty();
        return true;
    }

    /**
     * Removes the record for the given block and owner.
     *
     * @return true when a record was removed
     */
    public boolean remove(String playerName, int dimension, int x, int y, int z) {
        if (playerName == null) {
            return false;
        }

        for (int i = 0; i < this.records.size(); i++) {
            if (this.records.get(i)
                .matches(playerName, dimension, x, y, z)) {
                this.records.remove(i);
                markDirty();
                return true;
            }
        }

        return false;
    }

    /** Removes the exact record (same owner, block and dimension). */
    public boolean remove(Record record) {
        return record != null && remove(record.playerName, record.dimension, record.x, record.y, record.z);
    }

    /** Records owned by the given player, case-insensitively. The returned list is a snapshot. */
    public List<Record> forPlayer(String playerName) {
        List<Record> owned = new ArrayList<>();
        if (playerName == null) {
            return owned;
        }

        for (Record record : this.records) {
            if (record.playerName.equalsIgnoreCase(playerName)) {
                owned.add(record);
            }
        }
        return owned;
    }

    /** Every recorded shell. Unmodifiable snapshot. */
    public List<Record> all() {
        return Collections.unmodifiableList(new ArrayList<>(this.records));
    }

    public int size() {
        return this.records.size();
    }
}
