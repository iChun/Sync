package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketShellDeathTest extends PacketTestSupport {

    private MockedStatic<Minecraft> minecraftStatic;

    @Before
    public void installMinecraftStaticMock() {
        this.minecraftStatic = Mockito.mockStatic(Minecraft.class);
    }

    @After
    public void closeMinecraftStaticMock() {
        if (this.minecraftStatic != null) {
            this.minecraftStatic.close();
            this.minecraftStatic = null;
        }
    }

    private WorldClient installMinecraft() {
        WorldClient world = mock(WorldClient.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = 0;
        setField(world, "provider", provider);
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "theWorld", world);
        this.minecraftStatic.when(Minecraft::getMinecraft)
            .thenReturn(mc);
        return world;
    }

    @Test
    public void roundTripsPositionAndFace() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellDeath(10, 20, 30, 4).writeTo(buffer, Side.CLIENT);
        assertEquals(16, buffer.readableBytes());

        PacketShellDeath decoded = new PacketShellDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(10, decoded.xCoord);
        assertEquals(20, decoded.yCoord);
        assertEquals(30, decoded.zCoord);
        assertEquals(4, decoded.face);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void roundTripsNegativeCoordinatesAndFace() {
        ByteBuf buffer = Unpooled.buffer();
        new PacketShellDeath(-512, -1, -7, -3).writeTo(buffer, Side.CLIENT);

        PacketShellDeath decoded = new PacketShellDeath();
        decoded.readFrom(buffer, Side.CLIENT);

        assertEquals(-512, decoded.xCoord);
        assertEquals(-1, decoded.yCoord);
        assertEquals(-7, decoded.zCoord);
        assertEquals(-3, decoded.face);
    }

    @Test
    public void defaultConstructorStartsEmpty() {
        PacketShellDeath packet = new PacketShellDeath();

        assertEquals(0, packet.xCoord);
        assertEquals(0, packet.yCoord);
        assertEquals(0, packet.zCoord);
        assertEquals(0, packet.face);
    }

    @Test
    public void clientExecuteSpawnsDestructionForShellTileEntity() {
        WorldClient world = installMinecraft();
        ResourceLocation skin = new ResourceLocation("sync", "textures/icon/home.png");
        TileEntityDualVertical shell = mock(TileEntityDualVertical.class);
        shell.locationSkin = skin;
        when(world.blockExists(10, 20, 30)).thenReturn(true);
        when(world.getTileEntity(10, 20, 30)).thenReturn(shell);

        new PacketShellDeath(10, 20, 30, 4).execute(Side.CLIENT, null);

        ArgumentCaptor<Entity> spawned = ArgumentCaptor.forClass(Entity.class);
        verify(world).spawnEntityInWorld(spawned.capture());
        assertTrue(spawned.getValue() instanceof EntityShellDestruction);
        EntityShellDestruction sd = (EntityShellDestruction) spawned.getValue();
        assertSame(skin, sd.txLocation);
        assertEquals(180.0F, sd.yaw, 0.0F);
        assertEquals(180.0F, sd.renderYaw, 0.0F);
        assertEquals(10.5D, sd.posX, 0.0D);
        assertEquals(20.0D, sd.posY, 0.0D);
        assertEquals(30.5D, sd.posZ, 0.0D);
    }

    @Test
    public void clientHandlerIgnoresMissingBlock() {
        WorldClient world = installMinecraft();
        when(world.blockExists(1, 2, 3)).thenReturn(false);

        new PacketShellDeath(1, 2, 3, 0).handleClient();

        verify(world, never()).getTileEntity(1, 2, 3);
        verify(world, never()).spawnEntityInWorld(Mockito.any(Entity.class));
    }

    @Test
    public void clientHandlerIgnoresNonShellTileEntity() {
        WorldClient world = installMinecraft();
        TileEntity other = mock(TileEntity.class);
        when(world.blockExists(4, 5, 6)).thenReturn(true);
        when(world.getTileEntity(4, 5, 6)).thenReturn(other);

        new PacketShellDeath(4, 5, 6, 1).handleClient();

        verify(world, never()).spawnEntityInWorld(Mockito.any(Entity.class));
    }
}
