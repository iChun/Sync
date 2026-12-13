package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.Test;

import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketShellStateTest extends PacketTestSupport {

    private static final int REQUIREMENT = 500;

    private TestDualVertical newShell(int x, int y, int z, int dim, String dimName) {
        TestDualVertical shell = new TestDualVertical();
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;
        shell.setWorldObj(mockWorld(dim, dimName));
        shell.setName("Base One");
        shell.setPlayerName("Alice");
        shell.setPowReceived(25);
        return shell;
    }

    private PacketShellState roundTrip(PacketShellState source) {
        ByteBuf buffer = Unpooled.buffer();
        source.writeTo(buffer, Side.CLIENT);
        assertTrue(buffer.readableBytes() > 0);

        PacketShellState decoded = new PacketShellState();
        decoded.readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        return decoded;
    }

    @Test
    public void roundTripsStorageShellPayload() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical shell = newShell(10, 20, 30, -1, "The Nether");
        shell.isHomeUnit = true;
        NBTTagCompound playerTag = new NBTTagCompound();
        playerTag.setInteger("SelectedItemSlot", 0);
        shell.setPlayerNBT(playerTag);

        PacketShellState decoded = roundTrip(new PacketShellState(shell, false));

        assertFalse(decoded.remove);
        assertEquals(10, decoded.x);
        assertEquals(20, decoded.y);
        assertEquals(30, decoded.z);
        assertEquals(-1, decoded.dim);
        assertEquals((float) REQUIREMENT, decoded.buildProgress, 0.0F);
        assertEquals(25.0F, decoded.powerReceived, 0.0F);
        assertEquals("Base One", decoded.name);
        assertEquals("The Nether", decoded.dimName);
        assertFalse(decoded.isConstructor);
        assertTrue(decoded.isHome);
        assertNotNull(decoded.tag);
        assertTrue(decoded.tag.hasKey("Inventory"));
        assertEquals(
            0,
            decoded.tag.getTagList("Inventory", 10)
                .tagCount());
    }

    @Test
    public void roundTripsConstructorShellPayload() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.xCoord = 1;
        shell.yCoord = 2;
        shell.zCoord = 3;
        shell.setWorldObj(mockWorld(0, "Overworld"));
        shell.setName("Constructor");
        shell.setPlayerName("Alice");
        setField(shell, "powReceived", 5);

        ByteBuf buffer = Unpooled.buffer();
        new PacketShellState(shell, false).writeTo(buffer, Side.CLIENT);
        int written = buffer.readableBytes();
        assertTrue(written > 0);

        PacketShellState decoded = new PacketShellState();
        decoded.readFrom(buffer, Side.CLIENT);

        assertTrue(decoded.isConstructor);
        assertFalse(decoded.isHome);
        assertNull(decoded.tag);
        assertEquals(5.0F, decoded.powerReceived, 0.0F);
        // writeTo always writes the inventory tag, but readFrom skips it for constructors.
        assertTrue(buffer.readableBytes() > 0);
    }

    @Test
    public void topShellForwardsPayloadToItsPair() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical bottom = newShell(7, 8, 9, 3, "Twilight");
        TestDualVertical top = new TestDualVertical();
        top.xCoord = 99;
        top.yCoord = 98;
        top.zCoord = 97;
        top.setWorldObj(mockWorld(-50, "Nowhere"));
        top.top = true;
        top.pair = bottom;

        PacketShellState decoded = roundTrip(new PacketShellState(top, false));

        assertEquals(7, decoded.x);
        assertEquals(8, decoded.y);
        assertEquals(9, decoded.z);
        assertEquals(3, decoded.dim);
        assertEquals("Twilight", decoded.dimName);
        assertEquals("Base One", decoded.name);
    }

    @Test
    public void topShellWithoutPairSerializesItsOwnData() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical top = newShell(40, 41, 42, 1, "Overworld");
        top.top = true;
        top.pair = null;

        PacketShellState decoded = roundTrip(new PacketShellState(top, false));

        assertEquals(40, decoded.x);
        assertEquals(41, decoded.y);
        assertEquals(42, decoded.z);
    }

    @Test
    public void removeFlagIsSerializedAlongsidePayload() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical shell = newShell(11, 12, 13, 0, "Overworld");

        PacketShellState decoded = roundTrip(new PacketShellState(shell, true));

        assertTrue(decoded.remove);
        assertEquals(11, decoded.x);
        assertEquals("Base One", decoded.name);
    }

    @Test
    public void unnamedShellReportsZeroBuildProgress() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical shell = newShell(0, 0, 0, 0, "Overworld");
        shell.setPlayerName("");

        PacketShellState decoded = roundTrip(new PacketShellState(shell, false));

        assertEquals(0.0F, decoded.buildProgress, 0.0F);
    }

    @Test
    public void remoteShellReportsRfIntakeInsteadOfReceivedPower() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical shell = newShell(0, 0, 0, 0, "Overworld");
        shell.getWorldObj().isRemote = true;
        shell.setPowReceived(70);
        shell.setRfIntake(33);

        PacketShellState decoded = roundTrip(new PacketShellState(shell, false));

        assertEquals(33.0F, decoded.powerReceived, 0.0F);
    }

    @Test
    public void decodedCoordinatesIdentifyTheSameShellState() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TestDualVertical shell = newShell(10, 20, 30, -1, "The Nether");

        PacketShellState decoded = roundTrip(new PacketShellState(shell, false));
        ShellState state = new ShellState(decoded.x, decoded.y, decoded.z, decoded.dim);

        assertTrue(state.matches(new ShellState(10, 20, 30, -1)));
        assertFalse(state.matches(new ShellState(10, 20, 30, 0)));
        assertFalse(state.matches(new ShellState(10, 20, 31, -1)));
    }
}
