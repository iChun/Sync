package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketCodecPropertyTest extends PacketTestSupport {

    private static final int CASES = 200;
    private static final int[] INT_BOUNDARIES = { Integer.MIN_VALUE, Integer.MAX_VALUE, 0, -1 };
    private static final float[] FLOAT_BOUNDARIES = { Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0.0F,
        -1.0F, Float.MAX_VALUE, -Float.MAX_VALUE };
    private static final double[] DOUBLE_BOUNDARIES = { Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
        0.0D, -1.0D, Double.MAX_VALUE, -Double.MAX_VALUE };
    private static final String LONG_ASCII = buildLongAscii();

    private static int pickInt(Random r, int i, int salt) {
        return i < INT_BOUNDARIES.length ? INT_BOUNDARIES[(i + salt) % INT_BOUNDARIES.length] : r.nextInt();
    }

    private static float pickFloat(Random r, int i, int salt) {
        return i < FLOAT_BOUNDARIES.length ? FLOAT_BOUNDARIES[(i + salt) % FLOAT_BOUNDARIES.length]
            : (r.nextFloat() - 0.5F) * 1000000.0F;
    }

    private static double pickDouble(Random r, int i, int salt) {
        return i < DOUBLE_BOUNDARIES.length ? DOUBLE_BOUNDARIES[(i + salt) % DOUBLE_BOUNDARIES.length]
            : (r.nextDouble() - 0.5D) * 1000000.0D;
    }

    private static String pickString(Random r, int i) {
        if (i == 0) return "";
        if (i == 1) return LONG_ASCII;
        char[] chars = new char[r.nextInt(40)];
        for (int c = 0; c < chars.length; c++) chars[c] = (char) ('a' + r.nextInt(26));
        return new String(chars);
    }

    private static String buildLongAscii() {
        char[] chars = new char[200];
        Arrays.fill(chars, 'A');
        return new String(chars);
    }

    private static void assertFloatEquals(String message, float expected, float actual) {
        assertEquals(message, 0, Float.compare(expected, actual));
    }

    private static void assertDoubleEquals(String message, double expected, double actual) {
        assertEquals(message, 0, Double.compare(expected, actual));
    }

    @Test
    public void zoomCameraFuzzesFieldsAndAppliesExecution() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int x = pickInt(random, i, 0), y = pickInt(random, i, 1), z = pickInt(random, i, 2);
            int dim = pickInt(random, i, 3), face = pickInt(random, i, 4);
            boolean zoom = random.nextBoolean(), zoomDeath = random.nextBoolean();
            ByteBuf buffer = Unpooled.buffer();
            new PacketZoomCamera(x, y, z, dim, face, zoom, zoomDeath).writeTo(buffer, Side.CLIENT);
            PacketZoomCamera decoded = new PacketZoomCamera();
            decoded.readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            assertEquals(x, decoded.posX);
            assertEquals(y, decoded.posY);
            assertEquals(z, decoded.posZ);
            assertEquals(dim, decoded.dimID);
            assertEquals(face, decoded.zoomFace);
            assertEquals(zoom, decoded.zoom);
            assertEquals(zoomDeath, decoded.zoomDeath);
            decoded.execute(Side.CLIENT, null);
            assertEquals(x, tickHandlerClient.zoomX);
            assertEquals(y, tickHandlerClient.zoomY);
            assertEquals(z, tickHandlerClient.zoomZ);
            assertEquals(dim, tickHandlerClient.zoomDimension);
            assertEquals(face, tickHandlerClient.zoomFace);
            assertEquals(zoom, tickHandlerClient.zoom);
            assertEquals(zoomDeath, tickHandlerClient.zoomDeath);
            assertEquals(60, tickHandlerClient.zoomTimer);
        }
    }

    @Test
    public void syncRequestFuzzesAllEightIntsAndConfirmedFlag() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int[] v = new int[8];
            for (int f = 0; f < v.length; f++) v[f] = pickInt(random, i, f);
            boolean confirmed = random.nextBoolean();
            ByteBuf buffer = Unpooled.buffer();
            new PacketSyncRequest(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], confirmed)
                .writeTo(buffer, Side.SERVER);
            assertEquals(33, buffer.readableBytes());
            PacketSyncRequest decoded = new PacketSyncRequest();
            decoded.readFrom(buffer, Side.SERVER);
            assertEquals(0, buffer.readableBytes());
            assertEquals(v[0], decoded.xCoord);
            assertEquals(v[1], decoded.yCoord);
            assertEquals(v[2], decoded.zCoord);
            assertEquals(v[3], decoded.dimID);
            assertEquals(v[4], decoded.shellPosX);
            assertEquals(v[5], decoded.shellPosY);
            assertEquals(v[6], decoded.shellPosZ);
            assertEquals(v[7], decoded.shellDimID);
            assertEquals(confirmed, decoded.confirmed);
        }
    }

    @Test
    public void legacy32ByteSyncRequestDecodesAsUnconfirmed() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(1);
        buffer.writeInt(2);
        buffer.writeInt(3);
        buffer.writeInt(0);
        buffer.writeInt(4);
        buffer.writeInt(5);
        buffer.writeInt(6);
        buffer.writeInt(1);
        assertEquals(32, buffer.readableBytes());

        PacketSyncRequest decoded = new PacketSyncRequest();
        decoded.readFrom(buffer, Side.SERVER);

        assertEquals(0, buffer.readableBytes());
        assertEquals(1, decoded.xCoord);
        assertEquals(2, decoded.yCoord);
        assertEquals(3, decoded.zCoord);
        assertEquals(6, decoded.shellPosZ);
        assertEquals(1, decoded.shellDimID);
        assertFalse(decoded.confirmed);
    }

    @Test
    public void playerEnterStorageFuzzesThreeInts() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int x = pickInt(random, i, 0), y = pickInt(random, i, 1), z = pickInt(random, i, 2);
            ByteBuf buffer = Unpooled.buffer();
            new PacketPlayerEnterStorage(x, y, z).writeTo(buffer, Side.CLIENT);
            PacketPlayerEnterStorage decoded = new PacketPlayerEnterStorage();
            decoded.readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            assertEquals(x, decoded.x);
            assertEquals(y, decoded.y);
            assertEquals(z, decoded.z);
        }
    }

    @Test
    public void shellDeathFuzzesFourInts() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int x = pickInt(random, i, 0), y = pickInt(random, i, 1), z = pickInt(random, i, 2);
            int face = pickInt(random, i, 3);
            ByteBuf buffer = Unpooled.buffer();
            new PacketShellDeath(x, y, z, face).writeTo(buffer, Side.CLIENT);
            PacketShellDeath decoded = new PacketShellDeath();
            decoded.readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            assertEquals(x, decoded.xCoord);
            assertEquals(y, decoded.yCoord);
            assertEquals(z, decoded.zCoord);
            assertEquals(face, decoded.face);
        }
    }

    @Test
    public void playerDeathFuzzesNameAndFlag() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            String name = pickString(random, i);
            boolean doDeathAnim = random.nextBoolean();
            ByteBuf buffer = Unpooled.buffer();
            new PacketPlayerDeath(name, doDeathAnim).writeTo(buffer, Side.CLIENT);
            PacketPlayerDeath decoded = new PacketPlayerDeath();
            decoded.readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            assertEquals(name, decoded.playerName);
            assertEquals(doDeathAnim, decoded.doDeathAnim);
        }
    }

    @Test
    public void updatePlayerOnZoomFinishFuzzesDoublesAndFloats() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            double x = pickDouble(random, i, 0), y = pickDouble(random, i, 1), z = pickDouble(random, i, 2);
            float yaw = pickFloat(random, i, 3), pitch = pickFloat(random, i, 4);
            ByteBuf buffer = Unpooled.buffer();
            new PacketUpdatePlayerOnZoomFinish(x, y, z, yaw, pitch).writeTo(buffer, Side.CLIENT);
            PacketUpdatePlayerOnZoomFinish decoded = new PacketUpdatePlayerOnZoomFinish();
            decoded.readFrom(buffer, Side.SERVER);
            assertEquals(0, buffer.readableBytes());
            assertDoubleEquals("posX", x, decoded.posX);
            assertDoubleEquals("posY", y, decoded.posY);
            assertDoubleEquals("posZ", z, decoded.posZ);
            assertFloatEquals("rotationYaw", yaw, decoded.rotationYaw);
            assertFloatEquals("rotationPitch", pitch, decoded.rotationPitch);
        }
    }

    @Test
    public void sessionFuzzesFourConfigInts() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int requirement = pickInt(random, i, 0), crossDim = pickInt(random, i, 1);
            int overrideDeath = pickInt(random, i, 2), hardMode = pickInt(random, i, 3);
            when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(requirement);
            when(config.getSessionInt("allowCrossDimensional")).thenReturn(crossDim);
            when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(overrideDeath);
            when(config.getSessionInt("hardMode")).thenReturn(hardMode);
            clearInvocations(config);
            ByteBuf buffer = Unpooled.buffer();
            new PacketSession().writeTo(buffer, Side.CLIENT);
            assertEquals(20, buffer.readableBytes());
            new PacketSession().readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            verify(config).updateSession("shellConstructionPowerRequirement", requirement);
            verify(config).updateSession("allowCrossDimensional", crossDim);
            verify(config).updateSession("overrideDeathIfThereAreAvailableShells", overrideDeath);
            verify(config).updateSession("hardMode", hardMode);
        }
    }

    @Test
    public void nbtRoundTripsNestedTagWithBoundaryStringAndInt() {
        NBTTagCompound outer = new NBTTagCompound();
        outer.setString("name", "");
        outer.setString("longName", LONG_ASCII);
        outer.setInteger("sync_playerGameMode", Integer.MIN_VALUE);
        outer.setInteger("maxInt", Integer.MAX_VALUE);
        NBTTagCompound inner = new NBTTagCompound();
        inner.setInteger("zero", 0);
        inner.setInteger("minusOne", -1);
        inner.setString("label", "nested");
        NBTTagList entries = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setString("id", "entry");
        entries.appendTag(entry);
        inner.setTag("entries", entries);
        outer.setTag("stats", inner);

        ByteBuf buffer = Unpooled.buffer();
        new PacketNBT(outer).writeTo(buffer, Side.CLIENT);
        PacketNBT decoded = new PacketNBT();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        assertNotNull(decoded.tag);
        assertEquals("", decoded.tag.getString("name"));
        assertEquals(LONG_ASCII, decoded.tag.getString("longName"));
        assertEquals(Integer.MIN_VALUE, decoded.tag.getInteger("sync_playerGameMode"));
        assertEquals(Integer.MAX_VALUE, decoded.tag.getInteger("maxInt"));
        NBTTagCompound decodedInner = decoded.tag.getCompoundTag("stats");
        assertEquals(0, decodedInner.getInteger("zero"));
        assertEquals(-1, decodedInner.getInteger("minusOne"));
        assertEquals("nested", decodedInner.getString("label"));
        NBTTagList decodedEntries = decodedInner.getTagList("entries", 10);
        assertEquals(1, decodedEntries.tagCount());
        assertEquals(
            "entry",
            decodedEntries.getCompoundTagAt(0)
                .getString("id"));
    }

    @Test
    public void clearShellListWritesAndReadsZeroBytes() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketClearShellList().writeTo(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        new PacketClearShellList().readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void shellStateFuzzesStoragePayloadWithInventoryTag() {
        Random random = new Random(1234L);
        for (int i = 0; i < CASES; i++) {
            int x = pickInt(random, i, 0), y = pickInt(random, i, 1), z = pickInt(random, i, 2);
            int dim = pickInt(random, i, 3), requirement = pickInt(random, i, 4), power = pickInt(random, i, 5);
            String name = pickString(random, i), dimName = pickString(random, i);
            boolean isHome = random.nextBoolean(), remove = random.nextBoolean();
            when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(requirement);
            TestDualVertical shell = new TestDualVertical();
            shell.xCoord = x;
            shell.yCoord = y;
            shell.zCoord = z;
            shell.setWorldObj(mockWorld(dim, dimName));
            shell.setName(name);
            shell.setPlayerName("Alice");
            shell.setPowReceived(power);
            shell.isHomeUnit = isHome;
            NBTTagCompound playerTag = new NBTTagCompound();
            playerTag.setInteger("SelectedItemSlot", i);
            shell.setPlayerNBT(playerTag);
            ByteBuf buffer = Unpooled.buffer();
            new PacketShellState(shell, remove).writeTo(buffer, Side.CLIENT);
            PacketShellState decoded = new PacketShellState();
            decoded.readFrom(buffer, Side.CLIENT);
            assertEquals(0, buffer.readableBytes());
            assertEquals(remove, decoded.remove);
            assertEquals(x, decoded.x);
            assertEquals(y, decoded.y);
            assertEquals(z, decoded.z);
            assertEquals(dim, decoded.dim);
            assertFloatEquals("buildProgress", (float) requirement, decoded.buildProgress);
            assertFloatEquals("powerReceived", (float) power, decoded.powerReceived);
            assertEquals(name, decoded.name);
            assertEquals(dimName, decoded.dimName);
            assertFalse(decoded.isConstructor);
            assertEquals(isHome, decoded.isHome);
            assertNotNull(decoded.tag);
            assertTrue(decoded.tag.hasKey("Inventory"));
        }
    }

    @Test
    public void shellStateRoundTripsConstructorPayloadWithoutTag() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(500);
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.xCoord = 1;
        shell.yCoord = 2;
        shell.zCoord = 3;
        shell.setWorldObj(mockWorld(0, "Overworld"));
        shell.setName("Constructor");
        shell.setPlayerName("Alice");
        shell.constructionProgress = 123.5F;
        setField(shell, "powReceived", 5);

        ByteBuf buffer = Unpooled.buffer();
        new PacketShellState(shell, false).writeTo(buffer, Side.CLIENT);
        PacketShellState decoded = new PacketShellState();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        assertFalse(decoded.remove);
        assertEquals(1, decoded.x);
        assertEquals(2, decoded.y);
        assertEquals(3, decoded.z);
        assertEquals(0, decoded.dim);
        assertEquals(123.5F, decoded.buildProgress, 0.0F);
        assertEquals(5.0F, decoded.powerReceived, 0.0F);
        assertEquals("Constructor", decoded.name);
        assertEquals("Overworld", decoded.dimName);
        assertTrue(decoded.isConstructor);
        assertFalse(decoded.isHome);
        assertNull(decoded.tag);
    }

    @Test
    public void shellListEmptyWritesOnlyTheCount() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellList(Collections.<TileEntityDualVertical>emptyList()).writeTo(buffer, Side.CLIENT);
        assertEquals(4, buffer.readableBytes());

        PacketShellList decoded = new PacketShellList();
        decoded.readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        assertTrue(decoded.states.isEmpty());
    }

    @Test
    public void shellListSingleConstructorLengthMatchesShellStatePayload() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(500);
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.xCoord = 1;
        shell.yCoord = 2;
        shell.zCoord = 3;
        shell.setWorldObj(mockWorld(0, "Overworld"));
        shell.setName("Constructor");
        shell.setPlayerName("Alice");
        shell.constructionProgress = 123.5F;
        setField(shell, "powReceived", 5);

        ByteBuf stateBuffer = Unpooled.buffer();
        new PacketShellState(shell, false).writeTo(stateBuffer, Side.CLIENT);
        int statePayload = stateBuffer.readableBytes() - 1;

        ByteBuf listBuffer = Unpooled.buffer();
        new PacketShellList(Collections.singletonList(shell)).writeTo(listBuffer, Side.CLIENT);
        int listLength = listBuffer.readableBytes();
        assertEquals(1, listBuffer.readInt());
        assertEquals(4 + statePayload, listLength);
    }

    @Test
    public void shellListMultiLengthIsCountPlusEachStatePayload() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(500);
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.xCoord = 1;
        constructor.yCoord = 2;
        constructor.zCoord = 3;
        constructor.setWorldObj(mockWorld(0, "Overworld"));
        constructor.setName("Constructor");
        constructor.setPlayerName("Alice");
        setField(constructor, "powReceived", 5);

        TestDualVertical storage = new TestDualVertical();
        storage.xCoord = 10;
        storage.yCoord = 20;
        storage.zCoord = 30;
        storage.setWorldObj(mockWorld(-1, "The Nether"));
        storage.setName("Base One");
        storage.setPlayerName("Alice");
        storage.setPowReceived(25);
        NBTTagCompound playerTag = new NBTTagCompound();
        playerTag.setInteger("SelectedItemSlot", 0);
        storage.setPlayerNBT(playerTag);

        ByteBuf first = Unpooled.buffer();
        new PacketShellState(constructor, false).writeTo(first, Side.CLIENT);
        ByteBuf second = Unpooled.buffer();
        new PacketShellState(storage, false).writeTo(second, Side.CLIENT);

        ByteBuf listBuffer = Unpooled.buffer();
        new PacketShellList(Arrays.asList(constructor, storage)).writeTo(listBuffer, Side.CLIENT);
        int listLength = listBuffer.readableBytes();
        assertEquals(2, listBuffer.readInt());
        assertEquals(4 + (first.readableBytes() - 1) + (second.readableBytes() - 1), listLength);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void truncatedBufferThrowsIndexOutOfBounds() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(1);
        new PacketSyncRequest().readFrom(buffer, Side.CLIENT);
    }
}
