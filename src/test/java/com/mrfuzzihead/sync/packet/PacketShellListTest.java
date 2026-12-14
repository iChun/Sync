package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.After;
import org.junit.Test;
import org.mockito.MockedStatic;

import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketShellListTest extends PacketTestSupport {

    private static final int REQUIREMENT = 500;

    private MockedStatic<Minecraft> minecraftStatic;
    private MockedStatic<TileEntityShellStorage> storageStatic;
    private MockedStatic<TileEntityDualVertical> dualVerticalStatic;

    @After
    public void closeStaticMocks() {
        if (dualVerticalStatic != null) {
            dualVerticalStatic.close();
            dualVerticalStatic = null;
        }
        if (storageStatic != null) {
            storageStatic.close();
            storageStatic = null;
        }
        if (minecraftStatic != null) {
            minecraftStatic.close();
            minecraftStatic = null;
        }
    }

    private TileEntityShellConstructor newConstructor(int x, int y, int z) {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;
        shell.setWorldObj(mockWorld(0, "Overworld"));
        shell.setName("Constructor");
        shell.setPlayerName("Alice");
        shell.constructionProgress = 123.5F;
        setField(shell, "powReceived", 5);
        return shell;
    }

    private TestDualVertical newStorage(int x, int y, int z) {
        TestDualVertical shell = new TestDualVertical();
        shell.xCoord = x;
        shell.yCoord = y;
        shell.zCoord = z;
        shell.setWorldObj(mockWorld(-1, "The Nether"));
        shell.setName("Base One");
        shell.setPlayerName("Alice");
        shell.isHomeUnit = true;
        shell.setPowReceived(25);
        NBTTagCompound playerTag = new NBTTagCompound();
        playerTag.setInteger("SelectedItemSlot", 0);
        shell.setPlayerNBT(playerTag);
        return shell;
    }

    private PacketShellList roundTrip(PacketShellList source) {
        ByteBuf buffer = Unpooled.buffer();
        source.writeTo(buffer, Side.CLIENT);
        assertTrue(buffer.readableBytes() > 0);

        PacketShellList decoded = new PacketShellList();
        decoded.readFrom(buffer, Side.CLIENT);
        assertEquals(0, buffer.readableBytes());
        return decoded;
    }

    @Test
    public void roundTripsConstructorAndStorageShells() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(REQUIREMENT);
        TileEntityShellConstructor constructor = newConstructor(1, 2, 3);
        TestDualVertical storage = newStorage(10, 20, 30);

        PacketShellList decoded = roundTrip(new PacketShellList(Arrays.asList(constructor, storage)));

        List<PacketShellState> states = decoded.states;
        assertEquals(2, states.size());

        PacketShellState first = states.get(0);
        assertEquals(1, first.x);
        assertEquals(2, first.y);
        assertEquals(3, first.z);
        assertEquals(0, first.dim);
        assertEquals(123.5F, first.buildProgress, 0.0F);
        assertEquals(5.0F, first.powerReceived, 0.0F);
        assertEquals("Constructor", first.name);
        assertEquals("Overworld", first.dimName);
        assertTrue(first.isConstructor);
        assertFalse(first.isHome);
        assertNull(first.tag);

        PacketShellState second = states.get(1);
        assertEquals(10, second.x);
        assertEquals(20, second.y);
        assertEquals(30, second.z);
        assertEquals(-1, second.dim);
        assertEquals((float) REQUIREMENT, second.buildProgress, 0.0F);
        assertEquals(25.0F, second.powerReceived, 0.0F);
        assertEquals("Base One", second.name);
        assertEquals("The Nether", second.dimName);
        assertFalse(second.isConstructor);
        assertTrue(second.isHome);
        assertNotNull(second.tag);
        assertTrue(second.tag.hasKey("Inventory"));
    }

    @Test
    public void roundTripsAnEmptyRoster() {
        PacketShellList decoded = roundTrip(new PacketShellList(Collections.<TileEntityDualVertical>emptyList()));

        assertTrue(decoded.states.isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsCountAboveTheCap() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(PacketShellList.MAX_SHELLS + 1);

        new PacketShellList().readFrom(buffer, Side.CLIENT);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNegativeCount() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(-1);

        new PacketShellList().readFrom(buffer, Side.CLIENT);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void truncatedFrameThrowsIndexOutOfBounds() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(1);

        new PacketShellList().readFrom(buffer, Side.CLIENT);
    }

    @Test
    public void writeToWithNullShellsWritesAnEmptyRoster() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellList().writeTo(buffer, Side.CLIENT);

        assertEquals(4, buffer.readableBytes());
        PacketShellList decoded = new PacketShellList();
        decoded.readFrom(buffer, Side.CLIENT);
        assertTrue(decoded.states.isEmpty());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void handleClientWithNullStatesClearsTheRosterAndReturns() {
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));
        PacketShellList packet = new PacketShellList();
        packet.states = null;

        packet.handleClient();

        assertTrue(tickHandlerClient.shells.isEmpty());
    }

    @Test
    public void handleClientReplacesRosterAndAppliesStorageEquipment() {
        WorldClient world = mock(WorldClient.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "theWorld", world);
        setField(mc, "thePlayer", player);
        minecraftStatic = mockStatic(Minecraft.class);
        minecraftStatic.when(Minecraft::getMinecraft)
            .thenReturn(mc);

        EntityPlayer preview = mock(EntityPlayer.class);
        storageStatic = mockStatic(TileEntityShellStorage.class);
        storageStatic.when(() -> TileEntityShellStorage.createPlayer(eq(world), eq("Alice")))
            .thenReturn(preview);
        dualVerticalStatic = mockStatic(TileEntityDualVertical.class);

        tickHandlerClient.shells.add(new ShellState(9, 9, 9, 9));

        PacketShellState constructor = new PacketShellState();
        constructor.x = 1;
        constructor.y = 2;
        constructor.z = 3;
        constructor.dim = 0;
        constructor.buildProgress = 100.0F;
        constructor.powerReceived = 5.0F;
        constructor.name = "Ctor";
        constructor.dimName = "Overworld";
        constructor.isConstructor = true;

        PacketShellState storage = new PacketShellState();
        storage.x = 10;
        storage.y = 20;
        storage.z = 30;
        storage.dim = -1;
        storage.buildProgress = 400.0F;
        storage.powerReceived = 25.0F;
        storage.name = "Storage";
        storage.dimName = "The Nether";
        storage.isConstructor = false;
        storage.isHome = true;
        storage.tag = new NBTTagCompound();
        storage.tag.setTag("Inventory", new NBTTagList());

        PacketShellList packet = new PacketShellList();
        packet.states = Arrays.asList(constructor, storage);
        packet.execute(Side.CLIENT, null);

        assertEquals(2, tickHandlerClient.shells.size());
        ShellState first = findByCoords(1, 2, 3, 0);
        ShellState second = findByCoords(10, 20, 30, -1);
        assertNotNull(first);
        assertNotNull(second);
        assertNull(findByCoords(9, 9, 9, 9));

        assertEquals("Ctor", first.name);
        assertEquals("Overworld", first.dimName);
        assertEquals(100.0F, first.buildProgress, 0.0F);
        assertEquals(5.0F, first.powerReceived, 0.0F);
        assertTrue(first.isConstructor);
        assertSame(preview, first.playerState);

        assertEquals("Storage", second.name);
        assertEquals("The Nether", second.dimName);
        assertEquals(400.0F, second.buildProgress, 0.0F);
        assertEquals(25.0F, second.powerReceived, 0.0F);
        assertFalse(second.isConstructor);
        assertTrue(second.isHome);
        assertSame(preview, second.playerState);

        dualVerticalStatic.verify(() -> TileEntityDualVertical.addShowableEquipToPlayer(eq(preview), eq(storage.tag)));
        dualVerticalStatic
            .verify(() -> TileEntityDualVertical.addShowableEquipToPlayer(eq(preview), any(NBTTagCompound.class)));
    }

    private ShellState findByCoords(int x, int y, int z, int dim) {
        for (ShellState state : tickHandlerClient.shells) {
            if (state.matches(new ShellState(x, y, z, dim))) {
                return state;
            }
        }
        return null;
    }
}
