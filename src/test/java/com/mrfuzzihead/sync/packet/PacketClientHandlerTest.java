package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings.GameType;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.relauncher.Side;

/**
 * Client-side {@code execute}/{@code handleClient} behavior for the packets that read the client Minecraft singleton.
 * The codec round trips are covered by the per-packet suites; this class mocks {@link Minecraft} statically and wires
 * the instance fields the handlers touch.
 */
public class PacketClientHandlerTest extends PacketTestSupport {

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

    private Minecraft installMinecraft(WorldClient world, EntityClientPlayerMP player) {
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "theWorld", world);
        setField(mc, "thePlayer", player);
        this.minecraftStatic.when(() -> Minecraft.getMinecraft())
            .thenReturn(mc);
        return mc;
    }

    private WorldClient mockClientWorld(int dimensionId, String dimensionName) {
        WorldClient world = mock(WorldClient.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        when(provider.getDimensionName()).thenReturn(dimensionName);
        setField(world, "provider", provider);
        return world;
    }

    // ------------------------------------------------------------------ PacketClearShellList

    @Test
    public void clearShellListExecuteEmptiesClientShells() {
        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));
        assertEquals(1, tickHandlerClient.shells.size());

        new PacketClearShellList().execute(Side.CLIENT, null);

        assertTrue(tickHandlerClient.shells.isEmpty());
    }

    // ------------------------------------------------------------------ PacketPlayerEnterStorage

    @Test
    public void enterStorageMovesPlayerAndStartsRadial() {
        WorldClient world = mockClientWorld(0, "Overworld");
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        EntityLivingBase view = mock(EntityLivingBase.class);
        setField(view, "rotationYaw", 30.0F);
        setField(view, "rotationPitch", -15.0F);

        Minecraft mc = installMinecraft(world, player);
        setField(mc, "renderViewEntity", view);

        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.xCoord = 12;
        storage.yCoord = 64;
        storage.zCoord = -30;
        storage.face = 1;
        when(world.getTileEntity(12, 64, -30)).thenReturn(storage);
        tickHandlerClient.shells.add(new ShellState(20, 64, 20, 0));

        new PacketPlayerEnterStorage(12, 64, -30).execute(Side.CLIENT, null);

        verify(player).setLocationAndAngles(12.5D, 64.0D, -29.5D, -90.0F, 0.0F);
        verify(player, never()).addChatMessage(Mockito.any(ChatComponentTranslation.class));
        assertSame(storage, tickHandlerClient.lockedStorage);
        assertEquals(5, tickHandlerClient.lockTime);
        assertTrue(tickHandlerClient.radialShow);
        assertEquals(3, tickHandlerClient.radialTime);
        assertEquals(30.0F, tickHandlerClient.radialPlayerYaw, 0.0F);
        assertEquals(-15.0F, tickHandlerClient.radialPlayerPitch, 0.0F);
        assertEquals(0.0D, tickHandlerClient.radialDeltaX, 0.0D);
        assertEquals(0.0D, tickHandlerClient.radialDeltaY, 0.0D);
    }

    @Test
    public void enterStorageWithNoShellsShowsTheEmptyMessage() {
        WorldClient world = mockClientWorld(0, "Overworld");
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        installMinecraft(world, player);

        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.xCoord = 12;
        storage.yCoord = 64;
        storage.zCoord = -30;
        storage.face = 1;
        when(world.getTileEntity(12, 64, -30)).thenReturn(storage);

        new PacketPlayerEnterStorage(12, 64, -30).execute(Side.CLIENT, null);

        ArgumentCaptor<ChatComponentTranslation> message = ArgumentCaptor.forClass(ChatComponentTranslation.class);
        verify(player).addChatMessage(message.capture());
        assertEquals(
            "chat.sync.radial.empty",
            message.getValue()
                .getKey());
        assertNull(tickHandlerClient.lockedStorage);
        assertEquals(0, tickHandlerClient.lockTime);
        assertFalse(tickHandlerClient.radialShow);
        assertEquals(0, tickHandlerClient.radialTime);
    }

    @Test
    public void enterStorageIgnoresNonStorageTileEntity() {
        WorldClient world = mockClientWorld(0, "Overworld");
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        installMinecraft(world, player);
        when(world.getTileEntity(5, 6, 7)).thenReturn(null);

        new PacketPlayerEnterStorage(5, 6, 7).execute(Side.CLIENT, null);

        verify(player, never()).setLocationAndAngles(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
        assertNull(tickHandlerClient.lockedStorage);
        assertEquals(0, tickHandlerClient.lockTime);
        assertFalse(tickHandlerClient.radialShow);
    }

    // ------------------------------------------------------------------ PacketNBT

    @Test
    public void nbtAppliesTagAndResetsDeathTimeWhenAlive() {
        WorldClient world = mockClientWorld(0, "Overworld");
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        PlayerControllerMP controller = mock(PlayerControllerMP.class);
        setField(player, "deathTime", 5);
        when(player.isEntityAlive()).thenReturn(true);

        Minecraft mc = installMinecraft(world, player);
        setField(mc, "playerController", controller);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("sync_playerGameMode", 1);

        new PacketNBT(tag).execute(Side.CLIENT, null);

        verify(player).readFromNBT(tag);
        assertEquals(0, player.deathTime);
        verify(controller).setGameType(GameType.CREATIVE);
    }

    @Test
    public void nbtLeavesDeathTimeWhenNotAlive() {
        WorldClient world = mockClientWorld(0, "Overworld");
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        PlayerControllerMP controller = mock(PlayerControllerMP.class);
        setField(player, "deathTime", 7);
        when(player.isEntityAlive()).thenReturn(false);

        Minecraft mc = installMinecraft(world, player);
        setField(mc, "playerController", controller);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("sync_playerGameMode", 0);

        new PacketNBT(tag).handleClient();

        verify(player).readFromNBT(tag);
        assertEquals(7, player.deathTime);
        verify(controller).setGameType(GameType.SURVIVAL);
    }

    // ------------------------------------------------------------------ PacketPlayerDeath

    @Test
    public void playerDeathWithAnimationSpawnsDestructionEntity() {
        WorldClient world = mockClientWorld(0, "Overworld");
        AbstractClientPlayer player = mock(AbstractClientPlayer.class);
        ResourceLocation skin = new ResourceLocation("sync", "textures/icon/home.png");
        setField(player, "worldObj", world);
        setField(player, "deathTime", 9);
        setField(player, "rotationYaw", 10.0F);
        setField(player, "renderYawOffset", 20.0F);
        setField(player, "rotationPitch", -5.0F);
        setField(player, "limbSwing", 0.5F);
        setField(player, "limbSwingAmount", 0.25F);
        setField(player, "posX", 1.0D);
        setField(player, "posY", 64.0D);
        setField(player, "posZ", 2.0D);
        setField(player, "yOffset", 1.62F);
        when(player.getLocationSkin()).thenReturn(skin);
        when(world.getPlayerEntityByName("Alice")).thenReturn(player);

        Minecraft mc = mock(Minecraft.class);
        setField(mc, "theWorld", world);
        this.minecraftStatic.when(() -> Minecraft.getMinecraft())
            .thenReturn(mc);

        new PacketPlayerDeath("Alice", true).execute(Side.CLIENT, null);

        assertEquals(Integer.valueOf(120), tickHandlerClient.refusePlayerRender.get("Alice"));
        assertEquals(0, player.deathTime);
        verify(player).setHealth(1.0F);

        ArgumentCaptor<Entity> spawned = ArgumentCaptor.forClass(Entity.class);
        verify(world).spawnEntityInWorld(spawned.capture());
        assertTrue(spawned.getValue() instanceof EntityShellDestruction);
        EntityShellDestruction sd = (EntityShellDestruction) spawned.getValue();
        assertSame(skin, sd.txLocation);
        assertEquals(10.0F, sd.yaw, 0.0F);
        assertEquals(20.0F, sd.renderYaw, 0.0F);
        assertEquals(-5.0F, sd.pitch, 0.0F);
        assertEquals(0.5F, sd.limbSwingg, 0.0F);
        assertEquals(0.25F, sd.limbSwinggAmount, 0.0F);
        assertEquals(1.0D, sd.posX, 0.0D);
        assertEquals(64.0D - 1.62D, sd.posY, 0.0001D);
        assertEquals(2.0D, sd.posZ, 0.0D);
    }

    @Test
    public void playerDeathSkipsAnimationWhenPlayerIsAbsent() {
        WorldClient world = mockClientWorld(0, "Overworld");
        when(world.getPlayerEntityByName("Bob")).thenReturn(null);
        Minecraft mc = mock(Minecraft.class);
        setField(mc, "theWorld", world);
        this.minecraftStatic.when(() -> Minecraft.getMinecraft())
            .thenReturn(mc);

        new PacketPlayerDeath("Bob", true).execute(Side.CLIENT, null);

        assertEquals(Integer.valueOf(120), tickHandlerClient.refusePlayerRender.get("Bob"));
        verify(world, never()).spawnEntityInWorld(Mockito.any(Entity.class));
    }

    // ------------------------------------------------------------------ PacketShellState

    @Test
    public void shellStateRemoveDeletesOnlyMatchingState() {
        Minecraft mc = mock(Minecraft.class);
        this.minecraftStatic.when(() -> Minecraft.getMinecraft())
            .thenReturn(mc);

        tickHandlerClient.shells.add(new ShellState(1, 2, 3, 0));
        tickHandlerClient.shells.add(new ShellState(4, 5, 6, 0));

        PacketShellState packet = new PacketShellState();
        packet.remove = true;
        packet.x = 1;
        packet.y = 2;
        packet.z = 3;
        packet.dim = 0;

        packet.execute(Side.CLIENT, null);

        assertEquals(1, tickHandlerClient.shells.size());
        ShellState remaining = tickHandlerClient.shells.get(0);
        assertTrue(remaining.matches(new ShellState(4, 5, 6, 0)));
    }
}
