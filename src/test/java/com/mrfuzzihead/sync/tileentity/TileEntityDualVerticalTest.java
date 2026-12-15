package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.relauncher.Side;
import ichun.common.core.config.Config;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * Behavior tests for the shared dual vertical base tile entity: defaults, null tolerant accessors, reset and
 * NBT persistence (including the intentional blanks written while a player is being saved).
 */
public class TileEntityDualVerticalTest {

    /** Minimal concrete subclass; the base class leaves the CoFH energy contract to its subclasses. */
    private static class TestDualVertical extends TileEntityDualVertical {

        @Override
        public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ForgeDirection from) {
            return 0;
        }

        @Override
        public int getMaxEnergyStored(ForgeDirection from) {
            return 0;
        }

        @Override
        public boolean canConnectEnergy(ForgeDirection from) {
            return true;
        }

        void invokeBroadcastShellDeath() {
            broadcastShellDeath(this.getWorldObj(), this.xCoord, this.yCoord, this.zCoord, this);
        }
    }

    private Config previousConfig;

    private Logger previousLogger;

    private Block previousBlock;

    private Config config;

    private World world;

    /** Throwaway item the equip-preview tests register, so item NBT survives a headless round trip. */
    private static Item previewItem;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousLogger = Sync.logger;
        this.previousBlock = Sync.blockDualVertical;
        this.config = mock(Config.class);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(0);
        Sync.config = this.config;
        Sync.logger = mock(Logger.class);
        this.world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = 0;
        when(provider.getDimensionName()).thenReturn("Overworld");
        setWorldField(this.world, "provider", provider);
        registerTileEntityMapping();
    }

    private void registerTileEntityMapping() {
        try {
            TileEntity.addMapping(TestDualVertical.class, "Sync_TestDualVertical");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered this tile entity under the same id; the mapping is module wide.
        }
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.logger = this.previousLogger;
        Sync.blockDualVertical = this.previousBlock;
    }

    private TestDualVertical createTile(int x, int y, int z) {
        TestDualVertical tile = new TestDualVertical();
        tile.setWorldObj(this.world);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        return tile;
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set field " + name, e);
        }
    }

    private static void setMinecraftField(Minecraft target, String name, Object value) {
        try {
            Field field = Minecraft.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to set Minecraft field " + name, e);
        }
    }

    private static int getIntField(Object target, String name) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read field " + name, e);
        }
    }

    private static NBTTagCompound getTagField(Object target, String name) {
        try {
            Field field = TileEntityDualVertical.class.getDeclaredField(name);
            field.setAccessible(true);
            return (NBTTagCompound) field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to read field " + name, e);
        }
    }

    /** Assigns a {@link World} field, walking up the hierarchy since {@code provider} lives on the base class. */
    private static void setWorldField(World target, String name, Object value) {
        Class<?> type = World.class;
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new AssertionError("unable to set world field " + name, e);
            }
        }
        throw new AssertionError("unknown world field " + name);
    }

    /**
     * Returns the item the preview tests use, registering it on first use. A headless test JVM never boots the game, so
     * the vanilla item registry is empty and any stack written to NBT would decode back to {@code null}.
     */
    private static Item previewItem() {
        if (previewItem == null) {
            Item item = new Item().setUnlocalizedName("sync_test_preview");
            try {
                Method register = Item.itemRegistry.getClass()
                    .getDeclaredMethod("addObjectRaw", int.class, String.class, Object.class);
                register.setAccessible(true);
                register.invoke(Item.itemRegistry, 8801, "sync:test_preview", item);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("unable to register the test preview item", e);
            }
            previewItem = item;
        }

        return previewItem;
    }

    /** Builds one inventory entry the way {@code InventoryPlayer} does: a stack tag with a {@code Slot} byte. */
    private static NBTTagCompound equipEntry(int slot, int damage) {
        NBTTagCompound entry = new ItemStack(previewItem(), 1, damage).writeToNBT(new NBTTagCompound());
        entry.setByte("Slot", (byte) slot);
        return entry;
    }

    private static NBTTagCompound playerTag(int selectedSlot, NBTTagCompound... entries) {
        NBTTagList inventory = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            inventory.appendTag(entry);
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("SelectedItemSlot", selectedSlot);
        tag.setTag("Inventory", inventory);
        return tag;
    }

    private static String previewSlots(NBTTagList preview) {
        StringBuilder slots = new StringBuilder();
        int count = preview == null ? 0 : preview.tagCount();
        for (int i = 0; i < count; i++) {
            int slot = preview.getCompoundTagAt(i)
                .getByte("Slot") & 255;
            slots.append(slot)
                .append(';');
        }
        return slots.toString();
    }

    /** Writes the shell state into a fresh buffer and reads it back, the way the client receives it. */
    private static PacketShellState roundTripShellState(TileEntityDualVertical tile) {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellState(tile, false).writeTo(buffer, Side.CLIENT);
        PacketShellState decoded = new PacketShellState();
        decoded.readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        return decoded;
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TestDualVertical tile = new TestDualVertical();

        assertEquals(0, tile.face);
        assertFalse(tile.top);
        assertFalse(tile.vacating);
        assertFalse(tile.isHomeUnit);
        assertFalse(tile.resync);
        assertEquals(0, getIntField(tile, "powReceived"));
        assertEquals(0, getIntField(tile, "rfIntake"));
        assertNotNull(getTagField(tile, "playerNBT"));
        assertTrue(getTagField(tile, "playerNBT").hasNoTags());
        assertEquals(0, tile.resyncPlayer);
        assertEquals(0, tile.canSavePlayer);
        assertNull(tile.pair);
        assertNull(tile.resyncOrigin);
        assertEquals("", tile.getPlayerName());
        assertEquals("", tile.getName());
    }

    @Test
    public void setupStoresPairTopAndFace() {
        TestDualVertical bottom = createTile(1, 64, 1);
        TestDualVertical top = createTile(1, 65, 1);

        top.setup(bottom, true, 3);

        assertSame(bottom, top.pair);
        assertTrue(top.top);
        assertEquals(3, top.face);
        assertFalse(bottom.top);
    }

    @Test
    public void setPlayerNameTreatsNullAsEmpty() {
        TestDualVertical tile = createTile(0, 0, 0);

        tile.setPlayerName("Alice");
        assertEquals("Alice", tile.getPlayerName());

        tile.setPlayerName(null);
        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void setNameTreatsNullAsEmpty() {
        TestDualVertical tile = createTile(0, 0, 0);

        tile.setName("Storage Unit");
        assertEquals("Storage Unit", tile.getName());

        tile.setName(null);
        assertEquals("", tile.getName());
    }

    @Test
    public void setPlayerNbtTreatsNullAsEmptyTag() {
        TestDualVertical tile = createTile(0, 0, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "data");

        tile.setPlayerNBT(tag);
        assertSame(tag, tile.getPlayerNBT());

        tile.setPlayerNBT(null);
        assertNotNull(tile.getPlayerNBT());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
    }

    @Test
    public void accessorsRepairExternallyNulledFields() {
        TestDualVertical tile = createTile(0, 0, 0);
        setField(tile, "playerName", null);
        setField(tile, "name", null);
        setField(tile, "playerNBT", null);

        assertEquals("", tile.getPlayerName());
        assertEquals("", tile.getName());
        assertNotNull(tile.getPlayerNBT());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
    }

    @Test
    public void resetClearsPlayerState() {
        TestDualVertical tile = createTile(0, 0, 0);
        TestDualVertical origin = createTile(0, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Inventory", "data");
        tile.setPlayerName("Alice");
        tile.setPlayerNBT(tag);
        tile.resyncOrigin = origin;

        tile.reset();

        assertEquals("", tile.getPlayerName());
        assertTrue(
            tile.getPlayerNBT()
                .hasNoTags());
        assertNull(tile.resyncOrigin);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TestDualVertical tile = createTile(4, 65, -7);
        tile.top = true;
        tile.face = 2;
        tile.vacating = true;
        tile.isHomeUnit = true;
        tile.setPlayerName("Alice");
        tile.setName("Home");
        setField(tile, "rfIntake", 321);
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        playerNbt.setInteger("XpLevel", 12);
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TestDualVertical loaded = new TestDualVertical();
        loaded.readFromNBT(tag);

        assertTrue(loaded.top);
        assertEquals(2, loaded.face);
        assertTrue(loaded.vacating);
        assertTrue(loaded.isHomeUnit);
        assertEquals("Alice", loaded.getPlayerName());
        assertEquals("Home", loaded.getName());
        assertEquals(321, getIntField(loaded, "rfIntake"));
        assertEquals(
            "kept",
            loaded.getPlayerNBT()
                .getString("Inventory"));
        assertEquals(
            12,
            loaded.getPlayerNBT()
                .getInteger("XpLevel"));
        assertTrue("reading NBT must request a resync", loaded.resync);
        assertEquals(4, loaded.xCoord);
        assertEquals(65, loaded.yCoord);
        assertEquals(-7, loaded.zCoord);
    }

    @Test
    public void writeToNbtKeepsOwnerAndInventoryWhileSavingIsSuppressed() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.setName("Home");
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);
        tile.canSavePlayer = 5;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        assertEquals("Alice", tag.getString("playerName"));
        assertEquals(
            "kept",
            tag.getCompoundTag("playerNBT")
                .getString("Inventory"));
        assertEquals("Home", tag.getString("name"));
    }

    @Test
    public void nbtRoundTripPreservesOwnerAndInventoryWithASavePending() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.setName("Home");
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);
        tile.canSavePlayer = 5;

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TestDualVertical loaded = new TestDualVertical();
        loaded.readFromNBT(tag);

        assertEquals("Alice", loaded.getPlayerName());
        assertEquals(
            "kept",
            loaded.getPlayerNBT()
                .getString("Inventory"));
        assertEquals("Home", loaded.getName());
    }

    @Test
    public void descriptionTagOmitsPlayerNbtAndKeepsTheRenderedFields() {
        TestDualVertical tile = createTile(3, 64, -5);
        tile.setPlayerName("Alice");
        tile.setName("Home");
        tile.top = true;
        tile.face = 2;
        tile.vacating = true;
        tile.isHomeUnit = true;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound tag = descriptionTag(tile);

        assertFalse("the description tag must not ship the stored inventory", tag.hasKey("playerNBT"));
        assertEquals("Alice", tag.getString("playerName"));
        assertEquals("Home", tag.getString("name"));
        assertTrue(tag.getBoolean("top"));
        assertEquals(2, tag.getInteger("face"));
        assertTrue(tag.getBoolean("vacating"));
        assertTrue(tag.getBoolean("isHomeUnit"));
    }

    @Test
    public void descriptionTagKeepsTheBaseKeysTheClientRebuildsFrom() {
        TestDualVertical tile = createTile(3, 64, -5);

        NBTTagCompound tag = descriptionTag(tile);

        // TileEntity.readFromNBT restores x/y/z and createAndLoadEntity needs the id, so the slim tag cannot drop them.
        assertEquals(3, tag.getInteger("x"));
        assertEquals(64, tag.getInteger("y"));
        assertEquals(-5, tag.getInteger("z"));
        assertEquals("Sync_TestDualVertical", tag.getString("id"));
    }

    @Test
    public void descriptionTagDecodesWithoutAnInventory() {
        TestDualVertical source = createTile(3, 64, -5);
        source.setPlayerName("Alice");

        TestDualVertical decoded = new TestDualVertical();
        decoded.readFromNBT(descriptionTag(source));

        assertEquals("Alice", decoded.getPlayerName());
        assertTrue(
            "the client must end up with an empty inventory, not a stale one",
            decoded.getPlayerNBT()
                .hasNoTags());
        assertEquals("the coordinates come back from the base keys", 3, decoded.xCoord);
        assertEquals(64, decoded.yCoord);
        assertEquals(-5, decoded.zCoord);
    }

    @Test
    public void diskTagKeepsTheInventoryWhileTheDescriptionTagDropsIt() {
        TestDualVertical tile = createTile(0, 64, 0);
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        tile.setPlayerNBT(playerNbt);

        NBTTagCompound disk = new NBTTagCompound();
        tile.writeToNBT(disk);

        assertEquals(
            "a save must still persist the stored inventory",
            "kept",
            disk.getCompoundTag("playerNBT")
                .getString("Inventory"));
        assertFalse(descriptionTag(tile).hasKey("playerNBT"));
    }

    private static NBTTagCompound descriptionTag(TileEntityDualVertical tile) {
        return tile.createDescriptionTag();
    }

    @Test
    public void powerAmountWithoutAWorldReturnsTheStoredContribution() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setWorldObj(null);
        setField(tile, "powReceived", 42);

        assertEquals(42.0F, tile.powerAmount(), 0.0F);
    }

    @Test
    public void shouldRenderInPassRecordsThePass() {
        TestDualVertical tile = createTile(0, 64, 0);
        int previousPass = BlockDualVertical.renderPass;
        try {
            assertTrue(tile.shouldRenderInPass(0));
            assertEquals(0, BlockDualVertical.renderPass);
            assertTrue(tile.shouldRenderInPass(1));
            assertEquals(1, BlockDualVertical.renderPass);
            assertFalse(tile.shouldRenderInPass(2));
            assertEquals(2, BlockDualVertical.renderPass);
        } finally {
            BlockDualVertical.renderPass = previousPass;
        }
    }

    @Test
    public void getBlockTypeReturnsTheRegisteredBlock() {
        TestDualVertical tile = createTile(0, 64, 0);
        Block registered = mock(Block.class);
        Sync.blockDualVertical = registered;

        assertSame(registered, tile.getBlockType());
    }

    @Test
    public void getRenderBoundingBoxCoversBothHalves() {
        TestDualVertical tile = createTile(3, 64, -5);

        AxisAlignedBB box = tile.getRenderBoundingBox();

        assertEquals(3.0D, box.minX, 0.0D);
        assertEquals(4.0D, box.maxX, 0.0D);
        assertEquals(64.0D, box.minY, 0.0D);
        assertEquals(66.0D, box.maxY, 0.0D);
        assertEquals(-5.0D, box.minZ, 0.0D);
        assertEquals(-4.0D, box.maxZ, 0.0D);
    }

    @Test
    public void onDataPacketAppliesTheTag() {
        TestDualVertical tile = createTile(0, 64, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("top", true);
        tag.setInteger("face", 3);
        tag.setString("playerName", "Alice");
        S35PacketUpdateTileEntity packet = mock(S35PacketUpdateTileEntity.class);
        when(packet.func_148857_g()).thenReturn(tag);

        tile.onDataPacket(null, packet);

        assertTrue(tile.top);
        assertEquals(3, tile.face);
        assertEquals("Alice", tile.getPlayerName());
        assertTrue("onDataPacket must request a resync", tile.resync);
    }

    @Test
    public void descriptionTagForAStorageIncludesTheStorageFields() {
        try {
            TileEntity.addMapping(TileEntityShellStorage.class, "Sync_TestShellStorage");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another suite registered this mapping; it is module wide.
        }

        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.xCoord = 3;
        storage.yCoord = 64;
        storage.zCoord = -5;
        storage.occupied = true;
        storage.syncing = false;
        storage.hasPower = false;
        storage.occupationTime = 42;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("Inventory", "kept");
        storage.setPlayerNBT(playerNbt);

        NBTTagCompound tag = storage.createDescriptionTag();

        assertTrue(tag.getBoolean("occupied"));
        assertFalse(tag.getBoolean("syncing"));
        assertFalse(tag.getBoolean("hasPower"));
        assertEquals(42, tag.getInteger("occupationTime"));
        assertFalse("a non-syncing storage must not ship the stored inventory", tag.hasKey("playerNBT"));
    }

    @Test
    public void facingYawMatchesThePlacementFaces() {
        assertEquals(-180.0F, TileEntityDualVertical.facingYaw(0), 0.0F);
        assertEquals(-90.0F, TileEntityDualVertical.facingYaw(1), 0.0F);
        assertEquals(0.0F, TileEntityDualVertical.facingYaw(2), 0.0F);
        assertEquals(90.0F, TileEntityDualVertical.facingYaw(3), 0.0F);

        TestDualVertical tile = createTile(0, 64, 0);
        tile.face = 3;
        assertEquals(90.0F, tile.getFacingYaw(), 0.0F);
    }

    @Test
    public void markPairForUpdateMarksBothHalves() {
        TestDualVertical bottom = createTile(4, 64, 4);
        bottom.markPairForUpdate();
        verify(this.world, times(1)).markBlockForUpdate(4, 64, 4);
        verify(this.world, times(1)).markBlockForUpdate(4, 65, 4);

        TestDualVertical top = createTile(4, 65, 4);
        World topWorld = mock(World.class);
        top.setWorldObj(topWorld);
        top.top = true;
        top.markPairForUpdate();
        verify(topWorld, times(1)).markBlockForUpdate(4, 65, 4);
        verify(topWorld, times(1)).markBlockForUpdate(4, 64, 4);
    }

    @Test
    public void updateHelpersTolerateANullWorld() {
        TestDualVertical tile = createTile(4, 64, 4);
        tile.setWorldObj(null);

        tile.markPairForUpdate();
        tile.notifyBlockUpdate();
        TileEntityDualVertical.markPairForUpdate((TileEntityDualVertical) null);
        TileEntityDualVertical.markPairForUpdate((net.minecraft.world.World) null, 0, 0, 0, false);
    }

    @Test
    public void notifyBlockUpdateNotifiesTheBlockState() {
        TestDualVertical tile = createTile(4, 64, 4);

        tile.notifyBlockUpdate();

        verify(this.world, times(1)).func_147453_f(4, 64, 4, null);
    }

    @Test
    public void getBuildProgressIsZeroWithoutPlayerAndConfigValueOtherwise() {
        TestDualVertical tile = createTile(0, 0, 0);

        assertEquals(0.0F, tile.getBuildProgress(), 0.0F);

        tile.setPlayerName("Alice");
        assertEquals(48000.0F, tile.getBuildProgress(), 0.0F);
    }

    @Test
    public void baseOnActivatedDefaultsToFalse() {
        TestDualVertical tile = createTile(0, 64, 0);

        assertFalse(tile.onActivated(this.world, 0, 64, 0, mock(EntityPlayer.class), 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void baseBroadcastShellDeathIsANoOp() {
        TestDualVertical tile = createTile(0, 64, 0);

        tile.invokeBroadcastShellDeath();

        assertEquals("", tile.getPlayerName());
    }

    @Test
    public void keepInventoryIsRestoredWhenTheSnapshotThrows() {
        GameRules rules = mock(GameRules.class);
        when(rules.getGameRuleBooleanValue("keepInventory")).thenReturn(true);
        when(this.world.getGameRules()).thenReturn(rules);

        try {
            withKeepInventoryDisabled(this.world, () -> { throw new IllegalStateException("boom"); });
            fail("the action exception must propagate");
        } catch (IllegalStateException e) {
            assertEquals("boom", e.getMessage());
        }

        verify(rules).setOrCreateGameRule("keepInventory", "false");
        verify(rules).setOrCreateGameRule("keepInventory", "true");
    }

    @Test
    public void keepInventoryIsRestoredOnTheHappyPath() {
        GameRules rules = mock(GameRules.class);
        when(rules.getGameRuleBooleanValue("keepInventory")).thenReturn(true);
        when(this.world.getGameRules()).thenReturn(rules);
        final boolean[] ran = { false };

        withKeepInventoryDisabled(this.world, () -> ran[0] = true);

        assertTrue("the wrapped action must run", ran[0]);
        InOrder order = inOrder(rules);
        order.verify(rules)
            .setOrCreateGameRule("keepInventory", "false");
        order.verify(rules)
            .setOrCreateGameRule("keepInventory", "true");
    }

    @Test
    public void keepInventoryStaysFalseWhenItWasAlreadyFalse() {
        GameRules rules = mock(GameRules.class);
        when(rules.getGameRuleBooleanValue("keepInventory")).thenReturn(false);
        when(this.world.getGameRules()).thenReturn(rules);
        final boolean[] ran = { false };

        withKeepInventoryDisabled(this.world, () -> ran[0] = true);

        assertTrue(ran[0]);
        InOrder order = inOrder(rules);
        // Already false, so the seam sets it false and restores false: two identical calls, never "true".
        order.verify(rules, times(2))
            .setOrCreateGameRule("keepInventory", "false");
        verify(rules, never()).setOrCreateGameRule("keepInventory", "true");
    }

    @Test
    public void showableEquipTagsAreCachedWhileTheTagIsUnchanged() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerNBT(playerTag(2, equipEntry(2, 0), equipEntry(100, 0)));

        NBTTagList first = tile.getShowableEquipTags();
        NBTTagList second = tile.getShowableEquipTags();

        assertSame("an unchanged tag must reuse the cached preview", first, second);
        assertEquals("the selected item and the armor piece both survive", 2, first.tagCount());
        int heldSlot = first.getCompoundTagAt(0)
            .getByte("Slot") & 255;
        int bootsSlot = first.getCompoundTagAt(1)
            .getByte("Slot") & 255;
        assertEquals(0, heldSlot);
        assertEquals(1, bootsSlot);
    }

    @Test
    public void showableEquipTagsAreRebuiltWhenTheTagIsReplaced() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerNBT(playerTag(2, equipEntry(2, 0), equipEntry(100, 0)));
        NBTTagList before = tile.getShowableEquipTags();

        tile.setPlayerNBT(playerTag(5, equipEntry(5, 7)));
        NBTTagList after = tile.getShowableEquipTags();

        assertNotSame("a replaced tag must drop the cached preview", before, after);
        assertEquals(1, after.tagCount());
        int heldSlot = after.getCompoundTagAt(0)
            .getByte("Slot") & 255;
        int damage = after.getCompoundTagAt(0)
            .getShort("Damage");
        assertEquals(0, heldSlot);
        assertEquals(7, damage);
    }

    @Test
    public void invalidateShowableEquipTagsForcesARebuild() {
        TestDualVertical tile = createTile(0, 64, 0);
        NBTTagCompound tag = playerTag(2, equipEntry(2, 0));
        tile.setPlayerNBT(tag);
        NBTTagList before = tile.getShowableEquipTags();

        tile.invalidateShowableEquipTags();
        tag.getTagList("Inventory", 10)
            .appendTag(equipEntry(101, 0));
        NBTTagList after = tile.getShowableEquipTags();

        assertNotSame("an invalidated cache must be rebuilt", before, after);
        assertEquals("the in-place inventory edit must show up", 2, after.tagCount());
        int bootsSlot = after.getCompoundTagAt(1)
            .getByte("Slot") & 255;
        assertEquals(2, bootsSlot);
    }

    @Test
    public void writeShellStateDataUsesTheCachedPreview() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerName("Alice");
        tile.setName("Home");
        tile.setPlayerNBT(playerTag(2, equipEntry(2, 0), equipEntry(100, 0)));

        PacketShellState first = roundTripShellState(tile);
        PacketShellState second = roundTripShellState(tile);
        String firstSlots = previewSlots(first.tag.getTagList("Inventory", 10));
        String secondSlots = previewSlots(second.tag.getTagList("Inventory", 10));

        assertEquals("0;1;", firstSlots);
        assertEquals("both packets must carry the same slots while the tag is unchanged", firstSlots, secondSlots);

        tile.setPlayerNBT(playerTag(2, equipEntry(101, 0)));
        PacketShellState third = roundTripShellState(tile);
        String thirdSlots = previewSlots(third.tag.getTagList("Inventory", 10));

        assertEquals("2;", thirdSlots);
        assertNotEquals("a replaced tag must change the written payload", firstSlots, thirdSlots);
    }

    @Test
    public void resyncAdoptsAMatchingPartnerAndIgnoresNullOrDifferentTiles() {
        TestDualVertical bottom = createTile(0, 64, 0);
        TestDualVertical top = createTile(0, 65, 0);
        bottom.resync = true;
        bottom.resyncPlayer = -20;
        when(this.world.getTileEntity(0, 65, 0)).thenReturn(top);

        bottom.updateEntity();

        assertSame(top, bottom.pair);
        assertSame(bottom, top.pair);
        assertFalse(bottom.resync);

        TestDualVertical empty = createTile(2, 64, 0);
        empty.resync = true;
        empty.resyncPlayer = -20;
        when(this.world.getTileEntity(2, 65, 0)).thenReturn(null);
        empty.updateEntity();
        assertNull(empty.pair);

        TestDualVertical mismatched = createTile(3, 64, 0);
        mismatched.resync = true;
        mismatched.resyncPlayer = -20;
        TileEntityShellStorage other = new TileEntityShellStorage();
        other.setWorldObj(this.world);
        when(this.world.getTileEntity(3, 65, 0)).thenReturn(other);
        mismatched.updateEntity();
        assertNull(mismatched.pair);
    }

    @Test
    public void resyncOnTopHalfLooksBelowForItsPartner() {
        TestDualVertical top = createTile(0, 65, 0);
        TestDualVertical bottom = createTile(0, 64, 0);
        top.top = true;
        top.resync = true;
        top.resyncPlayer = -20;
        when(this.world.getTileEntity(0, 64, 0)).thenReturn(bottom);

        top.updateEntity();

        assertSame(bottom, top.pair);
        assertSame(top, bottom.pair);
    }

    @Test
    public void resyncOnClientUsesTheLocalPlayersSkinWithoutLegacyDownload() {
        this.world.isRemote = true;
        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP localPlayer = mock(EntityClientPlayerMP.class);
        ResourceLocation localSkin = new ResourceLocation("skins/local-hash");
        when(localPlayer.getCommandSenderName()).thenReturn("Alice");
        when(localPlayer.getLocationSkin()).thenReturn(localSkin);
        setMinecraftField(minecraft, "thePlayer", localPlayer);
        try (MockedStatic<Minecraft> minecraftStatic = Mockito.mockStatic(Minecraft.class);
            MockedStatic<AbstractClientPlayer> abstractClientPlayerStatic = Mockito
                .mockStatic(AbstractClientPlayer.class)) {
            minecraftStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            TestDualVertical tile = createTile(0, 64, 0);
            tile.setPlayerName("Alice");
            tile.resync = true;
            tile.resyncPlayer = -20;

            tile.updateEntity();

            assertSame(localSkin, tile.locationSkin);
            abstractClientPlayerStatic
                .verify(() -> AbstractClientPlayer.getDownloadImageSkin(any(), anyString()), never());
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void resyncOnClientFallsBackToSteveForAnotherOwnerWithoutLegacyDownload() {
        this.world.isRemote = true;
        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP localPlayer = mock(EntityClientPlayerMP.class);
        when(localPlayer.getCommandSenderName()).thenReturn("Bob");
        when(localPlayer.getLocationSkin()).thenReturn(new ResourceLocation("skins/bob-hash"));
        setMinecraftField(minecraft, "thePlayer", localPlayer);
        try (MockedStatic<Minecraft> minecraftStatic = Mockito.mockStatic(Minecraft.class);
            MockedStatic<AbstractClientPlayer> abstractClientPlayerStatic = Mockito
                .mockStatic(AbstractClientPlayer.class)) {
            minecraftStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            TestDualVertical tile = createTile(0, 64, 0);
            tile.setPlayerName("Alice");
            tile.resync = true;
            tile.resyncPlayer = -20;

            tile.updateEntity();

            assertSame(AbstractClientPlayer.locationStevePng, tile.locationSkin);
            abstractClientPlayerStatic
                .verify(() -> AbstractClientPlayer.getDownloadImageSkin(any(), anyString()), never());
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void topHalfWithoutPairKeepsItsOwnFields() {
        TestDualVertical top = createTile(0, 65, 0);
        top.top = true;
        top.pair = null;
        top.setPlayerName("Alice");
        top.setName("Home");
        top.vacating = true;
        top.resyncPlayer = -20;

        top.updateEntity();

        assertEquals("Alice", top.getPlayerName());
        assertEquals("Home", top.getName());
        assertTrue(top.vacating);
    }

    @Test
    public void canSavePlayerCountsDownAndNegativeValuesWrapToSixty() {
        TestDualVertical counting = createTile(0, 64, 0);
        counting.resyncPlayer = -20;
        counting.canSavePlayer = 2;
        counting.updateEntity();
        assertEquals(1, counting.canSavePlayer);

        TestDualVertical negative = createTile(0, 64, 0);
        negative.resyncPlayer = -20;
        negative.canSavePlayer = -1;
        negative.updateEntity();
        assertEquals(60, negative.canSavePlayer);
    }

    @Test
    public void getDescriptionPacketWrapsTheSlimDescriptionTag() {
        TestDualVertical tile = createTile(3, 64, -5);

        assertTrue(tile.getDescriptionPacket() instanceof S35PacketUpdateTileEntity);
    }

    @Test
    public void showableEquipTagsAreRebuiltWhenTheTagInstanceChangesBehindTheCache() {
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerNBT(playerTag(2, equipEntry(2, 0)));
        NBTTagList before = tile.getShowableEquipTags();

        setField(tile, "playerNBT", playerTag(5, equipEntry(101, 0)));
        NBTTagList after = tile.getShowableEquipTags();

        assertNotSame(before, after);
        assertEquals(1, after.tagCount());
        int slot = after.getCompoundTagAt(0)
            .getByte("Slot") & 255;
        assertEquals(2, slot);
    }

    @Test
    public void showableEquipTagsSkipInvalidStacksAndOutOfRangeArmorSlots() {
        NBTTagCompound invalid = new NBTTagCompound();
        invalid.setShort("id", (short) 32000);
        invalid.setByte("Slot", (byte) 2);
        TestDualVertical tile = createTile(0, 64, 0);
        tile.setPlayerNBT(playerTag(2, invalid, equipEntry(104, 0), equipEntry(103, 0)));

        NBTTagList preview = tile.getShowableEquipTags();

        assertEquals("4;", previewSlots(preview));
    }

    @Test
    public void addShowableEquipToPlayerAppliesValidStacksAndSkipsInvalidEntries() {
        EntityPlayer player = mock(EntityPlayer.class);
        NBTTagCompound invalid = new NBTTagCompound();
        invalid.setShort("id", (short) 32000);
        invalid.setByte("Slot", (byte) 7);
        NBTTagCompound tag = playerTag(2, equipEntry(2, 0), equipEntry(3, 0), invalid);

        TileEntityDualVertical.addShowableEquipToPlayer(player, tag);

        verify(player).setCurrentItemOrArmor(eq(2), any(ItemStack.class));
        verify(player).setCurrentItemOrArmor(eq(3), any(ItemStack.class));
        verify(player, never()).setCurrentItemOrArmor(eq(7), any(ItemStack.class));
    }

    /**
     * The seam is package-private in the production package, so the test reaches it reflectively.
     */
    private static void withKeepInventoryDisabled(World targetWorld, Runnable action) {
        try {
            Method method = TileEntityDualVertical.class
                .getDeclaredMethod("withKeepInventoryDisabled", World.class, Runnable.class);
            method.setAccessible(true);
            method.invoke(null, targetWorld, action);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new AssertionError("unexpected checked exception from the seam", cause);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("TileEntityDualVertical.withKeepInventoryDisabled is not callable", e);
        }
    }
}
