package com.mrfuzzihead.sync.tileentity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.api.SyncAPI;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cofh.api.energy.IEnergyHandler;
import ichun.common.core.config.Config;

/**
 * Behavior tests for the treadmill tile entity: NBT persistence, RF contracts, entity power lookup and the
 * server/client update branches.
 */
public class TileEntityTreadmillTest {

    private static boolean mappingRegistered;

    private Config previousConfig;

    private Config config;

    private HashMap<Class<? extends EntityLiving>, Integer> previousTreadmillEntityMap;

    private boolean previousCoFHCore;

    private CommonProxy previousProxy;

    private Block previousBlockDualVertical;

    private MockedStatic<Minecraft> minecraftStatic;

    private World world;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousCoFHCore = Sync.hasCoFHCore;
        this.previousProxy = Sync.proxy;
        this.previousBlockDualVertical = Sync.blockDualVertical;
        this.previousTreadmillEntityMap = new HashMap<Class<? extends EntityLiving>, Integer>(
            Sync.treadmillEntityHashMap);
        this.config = mock(Config.class);
        when(this.config.getSessionInt("ratioRF")).thenReturn(100);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        Sync.config = this.config;
        this.world = mock(World.class);
        registerTileEntityMapping();
        Sync.treadmillEntityHashMap.clear();
    }

    @After
    public void tearDown() {
        if (this.minecraftStatic != null) {
            this.minecraftStatic.close();
            this.minecraftStatic = null;
        }
        Sync.hasCoFHCore = this.previousCoFHCore;
        Sync.config = this.previousConfig;
        Sync.proxy = this.previousProxy;
        Sync.blockDualVertical = this.previousBlockDualVertical;
        Sync.treadmillEntityHashMap.clear();
        if (this.previousTreadmillEntityMap != null) {
            Sync.treadmillEntityHashMap.putAll(this.previousTreadmillEntityMap);
        }
    }

    private static void registerTileEntityMapping() {
        if (mappingRegistered) {
            return;
        }

        try {
            TileEntity.addMapping(TileEntityTreadmill.class, "Sync_TETreadmill");
        } catch (IllegalArgumentException ignored) {
            // Another suite already registered the treadmill under this id; the mapping is module wide.
        }

        mappingRegistered = true;
    }

    private TileEntityTreadmill createTreadmill(int x, int y, int z, int face) {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(this.world);
        treadmill.xCoord = x;
        treadmill.yCoord = y;
        treadmill.zCoord = z;
        treadmill.face = face;
        return treadmill;
    }

    private EntityPig createPig(double x, double y, double z) {
        EntityPig pig = new EntityPig(null);
        pig.setPosition(x, y, z);
        return pig;
    }

    private List<Object> listOf(Object... entities) {
        List<Object> list = new ArrayList<Object>();
        for (Object entity : entities) {
            list.add(entity);
        }
        return list;
    }

    private static void attachWorldProvider(World world) {
        try {
            Field field = World.class.getField("provider");
            field.setAccessible(true);
            WorldProvider provider = mock(WorldProvider.class);
            provider.dimensionId = 0;
            field.set(world, provider);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to attach a world provider", e);
        }
    }

    /** Random whose float stream is fixed, so particle branches are deterministic. */
    private static final class FixedFloatRandom extends Random {

        private static final long serialVersionUID = 1L;

        private final float value;

        private FixedFloatRandom(float value) {
            this.value = value;
        }

        @Override
        public float nextFloat() {
            return this.value;
        }

        @Override
        public int nextInt(int bound) {
            return 0;
        }
    }

    @Test
    public void facingYawMatchesThePlacementFaces() {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.face = 0;
        assertEquals(-180.0F, treadmill.getFacingYaw(), 0.0F);
        treadmill.face = 1;
        assertEquals(-90.0F, treadmill.getFacingYaw(), 0.0F);
        treadmill.face = 2;
        assertEquals(0.0F, treadmill.getFacingYaw(), 0.0F);
        treadmill.face = 3;
        assertEquals(90.0F, treadmill.getFacingYaw(), 0.0F);
    }

    @Test
    public void constructorUsesNeutralDefaults() {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();

        assertEquals(0, treadmill.face);
        assertFalse(treadmill.back);
        assertFalse(treadmill.resync);
        assertNull(treadmill.pair);
        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        assertEquals(0.0F, treadmill.latchedHealth, 0.0F);
    }

    @Test
    public void setupStoresPairBackAndFace() {
        TileEntityTreadmill front = createTreadmill(1, 2, 3, 1);
        TileEntityTreadmill back = createTreadmill(2, 2, 3, 1);

        back.setup(front, true, 1);

        assertEquals(front, back.pair);
        assertTrue(back.back);
        assertEquals(1, back.face);
        assertEquals(1, front.face);
    }

    @Test
    public void writeAndReadFromNbtRoundTripsState() {
        TileEntityTreadmill treadmill = createTreadmill(3, 64, -5, 2);
        treadmill.back = true;
        treadmill.timeRunning = 555;
        EntityPig latched = createPig(3.5, 64.175, -5.5);
        treadmill.latchedEnt = latched;

        NBTTagCompound tag = new NBTTagCompound();
        treadmill.writeToNBT(tag);

        TileEntityTreadmill loaded = new TileEntityTreadmill();
        loaded.readFromNBT(tag);

        assertTrue(loaded.back);
        assertEquals(2, loaded.face);
        assertEquals(555, loaded.timeRunning);
        assertEquals(latched.getEntityId(), loaded.latchedEntId);
        assertTrue(loaded.resync);
        assertEquals(3, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(-5, loaded.zCoord);
    }

    @Test
    public void writeToNbtStoresMinusOneWhenNothingIsLatched() {
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);

        NBTTagCompound tag = new NBTTagCompound();
        treadmill.writeToNBT(tag);

        assertEquals(-1, tag.getInteger("latchedID"));
        assertFalse(tag.getBoolean("back"));
        assertEquals(0, tag.getInteger("face"));
    }

    @Test
    public void descriptionPacketRoundTripAppliesNbt() {
        TileEntityTreadmill treadmill = createTreadmill(1, 2, 3, 3);
        treadmill.timeRunning = 77;
        treadmill.face = 1;

        NBTTagCompound tag = new NBTTagCompound();
        treadmill.writeToNBT(tag);
        S35PacketUpdateTileEntity packet = mock(S35PacketUpdateTileEntity.class);
        when(packet.func_148857_g()).thenReturn(tag);

        TileEntityTreadmill target = createTreadmill(1, 2, 3, 0);
        target.onDataPacket(null, packet);

        assertEquals(77, target.timeRunning);
        assertEquals(1, target.face);
        assertTrue(target.resync);
    }

    @Test
    public void powerOutputIsZeroWithoutLatchedEntity() {
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        treadmill.timeRunning = 12000;

        assertEquals(0.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void powerOutputUsesRegisteredEntityPower() {
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 4);
        treadmill.latchedEnt = createPig(0.5, 0.0, 0.5);

        assertEquals(4.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void powerOutputHalvesAndQuartersPowerForTamedEntities() {
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        EntityWolf wolf = new EntityWolf(null);
        wolf.setTamed(true);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 4);
        treadmill.latchedEnt = wolf;

        assertEquals(3.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void powerOutputAddsRunProgressBonusCappedAtTwo() {
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        treadmill.latchedEnt = createPig(0.5, 0.0, 0.5);

        treadmill.timeRunning = 0;
        assertEquals(2.0F, treadmill.powerOutput(), 0.0001F);

        treadmill.timeRunning = 6000;
        assertEquals(3.0F, treadmill.powerOutput(), 0.0001F);

        treadmill.timeRunning = 12000;
        assertEquals(4.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void powerOutputDelegatesToPairOnBackHalf() {
        TileEntityTreadmill front = createTreadmill(0, 0, 0, 0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 5);
        front.latchedEnt = createPig(0.5, 0.0, 0.5);

        TileEntityTreadmill back = createTreadmill(1, 0, 0, 0);
        back.back = true;
        back.pair = front;

        assertEquals(5.0F, back.powerOutput(), 0.0001F);
    }

    @Test
    public void isEntityValidForTreadmillChecksRegistrationChildStateAndSitting() {
        EntityPig pig = createPig(0.0, 0.0, 0.0);
        assertFalse("unregistered classes must be rejected", TileEntityTreadmill.isEntityValidForTreadmill(pig));

        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        assertTrue("registered adults are valid", TileEntityTreadmill.isEntityValidForTreadmill(pig));

        pig.setGrowingAge(-24000);
        assertTrue(pig.isChild());
        assertFalse("children must be rejected", TileEntityTreadmill.isEntityValidForTreadmill(pig));

        EntityWolf wolf = new EntityWolf(null);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 3);
        wolf.setSitting(true);
        assertFalse("sitting pets must be rejected", TileEntityTreadmill.isEntityValidForTreadmill(wolf));

        wolf.setSitting(false);
        assertTrue("standing pets are valid", TileEntityTreadmill.isEntityValidForTreadmill(wolf));
    }

    @Test
    public void getMidCoordDependsOnFacing() {
        assertEquals(10.5, createTreadmill(10, 64, 10, 0).getMidCoord(0), 0.0001);
        assertEquals(11.0, createTreadmill(10, 64, 10, 0).getMidCoord(1), 0.0001);
        assertEquals(10.0, createTreadmill(10, 64, 10, 1).getMidCoord(0), 0.0001);
        assertEquals(10.5, createTreadmill(10, 64, 10, 1).getMidCoord(1), 0.0001);
        assertEquals(10.5, createTreadmill(10, 64, 10, 2).getMidCoord(0), 0.0001);
        assertEquals(10.0, createTreadmill(10, 64, 10, 2).getMidCoord(1), 0.0001);
        assertEquals(11.0, createTreadmill(10, 64, 10, 3).getMidCoord(0), 0.0001);
        assertEquals(10.5, createTreadmill(10, 64, 10, 3).getMidCoord(1), 0.0001);
    }

    @Test
    public void getMidCoordDelegatesToPairOnBackHalf() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 1);
        TileEntityTreadmill back = createTreadmill(11, 64, 10, 1);
        back.back = true;
        back.pair = front;

        assertEquals(10.0, back.getMidCoord(0), 0.0001);
        assertEquals(10.5, back.getMidCoord(1), 0.0001);
    }

    @Test
    public void energyContractIsReadOnlyAndOnlyFrontHalfConnects() {
        TileEntityTreadmill front = createTreadmill(0, 0, 0, 0);
        TileEntityTreadmill back = createTreadmill(1, 0, 0, 0);
        back.back = true;

        assertEquals(0, front.receiveEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, front.extractEnergy(ForgeDirection.UP, 1000, false));
        assertEquals(0, front.getEnergyStored(ForgeDirection.UP));
        assertEquals(0, front.getMaxEnergyStored(ForgeDirection.UP));
        assertTrue(front.canConnectEnergy(ForgeDirection.UP));
        assertFalse(back.canConnectEnergy(ForgeDirection.UP));
    }

    @Test
    public void getBlockTypeUsesTheRegisteredDualVerticalBlock() {
        net.minecraft.block.Block previous = Sync.blockDualVertical;
        BlockDualVertical block = new BlockDualVertical();
        Sync.blockDualVertical = block;
        try {
            assertEquals(block, createTreadmill(0, 0, 0, 0).getBlockType());
        } finally {
            Sync.blockDualVertical = previous;
        }
    }

    @Test
    public void getRenderBoundingBoxSpansAllNeighbours() {
        AxisAlignedBB box = createTreadmill(5, 6, 7, 0).getRenderBoundingBox();

        assertEquals(4.0, box.minX, 0.0);
        assertEquals(6.0, box.minY, 0.0);
        assertEquals(6.0, box.minZ, 0.0);
        assertEquals(7.0, box.maxX, 0.0);
        assertEquals(7.0, box.maxY, 0.0);
        assertEquals(9.0, box.maxZ, 0.0);
    }

    @Test
    public void updateEntityResyncLinksPairTileEntity() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        TileEntityTreadmill pair = createTreadmill(10, 64, 9, 0);
        when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenReturn(pair);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(new ArrayList());

        treadmill.updateEntity();

        assertFalse(treadmill.resync);
        assertEquals(pair, treadmill.pair);
        assertEquals(treadmill, pair.pair);
    }

    @Test
    public void updateEntityClearsLatchedEntityWhenResyncIdIsGone() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = -1;
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);
        treadmill.timeRunning = 400;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(new ArrayList());

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        verify(this.world).markBlockForUpdate(10, 64, 10);
    }

    @Test
    public void updateEntityLatchesValidEntityStandingInFront() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        assertEquals(pig, treadmill.latchedEnt);
        assertEquals(pig.getHealth(), treadmill.latchedHealth, 0.0F);
        assertEquals(0, treadmill.timeRunning);
        verify(this.world).markBlockForUpdate(10, 64, 10);
        assertEquals(10.5, pig.posX, 0.0001);
        assertEquals(64.175, pig.posY, 0.0001);
    }

    @Test
    public void updateEntityKeepsLatchedEntityAndPushesRf() {
        boolean previousCoFH = Sync.hasCoFHCore;
        Sync.hasCoFHCore = true;
        try {
            TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
            EntityPig pig = createPig(10.5, 64.175, 11.0);
            Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
            treadmill.latchedEnt = pig;
            treadmill.latchedHealth = pig.getHealth();
            treadmill.timeRunning = 100;
            when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

            treadmill.updateEntity();

            assertEquals(pig, treadmill.latchedEnt);
            assertEquals(101, treadmill.timeRunning);
            verify(this.world, times(5)).getTileEntity(anyInt(), anyInt(), anyInt());
            verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
        } finally {
            Sync.hasCoFHCore = previousCoFH;
        }
    }

    @Test
    public void updateEntityDropsSittingPet() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityWolf wolf = new EntityWolf(null);
        wolf.setSitting(true);
        wolf.setPosition(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 3);
        treadmill.latchedEnt = wolf;
        treadmill.latchedHealth = wolf.getHealth();
        treadmill.timeRunning = 500;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(new ArrayList());

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        assertEquals(1200, wolf.ticksExisted);
        verify(this.world, times(2)).markBlockForUpdate(10, 64, 10);
    }

    @Test
    public void updateEntityDoesNoEntityScanningOnBackHalf() {
        this.world.isRemote = true;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.back = true;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, never()).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
        verify(this.world, never()).getEntityByID(anyInt());
        assertEquals(0, treadmill.timeRunning);
    }

    @Test
    public void clientUpdateLooksUpLatchedEntityByPeriodicId() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(27L);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntityByID(7)).thenReturn(pig);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertEquals(pig, treadmill.latchedEnt);
        assertEquals(pig.getHealth(), treadmill.latchedHealth, 0.0F);
        assertEquals(1, treadmill.timeRunning);
    }

    @Test
    public void powerOutputIsZeroForAnUnregisteredLatchedEntity() {
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 4);
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        // Mockito's generated subclass is never present in the registry, exactly like an unregistered mob class.
        treadmill.latchedEnt = mock(EntityLiving.class);

        assertEquals(0.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void powerOutputStillUsesTheRegisteredPower() {
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 4);
        TileEntityTreadmill treadmill = createTreadmill(0, 0, 0, 0);
        treadmill.latchedEnt = createPig(0.5, 0.0, 0.5);

        treadmill.timeRunning = 0;
        assertEquals(2.0F, treadmill.powerOutput(), 0.0001F);

        treadmill.timeRunning = 12000;
        assertEquals(4.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void rfPerTickReturnsZeroForANonPositiveRatio() {
        assertEquals(0, TileEntityTreadmill.rfPerTick(10.0F, 0));
        assertEquals(0, TileEntityTreadmill.rfPerTick(10.0F, -3));
    }

    @Test
    public void rfPerTickScalesByTheRatio() {
        assertEquals(5, TileEntityTreadmill.rfPerTick(10.0F, 2));
        assertEquals(10, TileEntityTreadmill.rfPerTick(10.0F, 1));
        assertEquals(3, TileEntityTreadmill.rfPerTick(10.0F, 3));
        assertEquals(0, TileEntityTreadmill.rfPerTick(-10.0F, 2));
    }

    @Test
    public void clientLatchIgnoresANonLivingEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        EntityItem item = new EntityItem(null);
        item.setPosition(10.5, 64.175, 11.0);
        when(this.world.getEntityByID(7)).thenReturn(item);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(7, treadmill.latchedEntId);
        assertEquals(0.0F, treadmill.latchedHealth, 0.0F);
        assertEquals(0, treadmill.timeRunning);
    }

    @Test
    public void clientLatchAcceptsAValidTamedEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        when(this.world.getEntityByID(7)).thenReturn(pig);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertEquals(pig, treadmill.latchedEnt);
        assertEquals(pig.getHealth(), treadmill.latchedHealth, 0.0F);
        assertEquals(10.5, pig.posX, 0.0001);
        assertEquals(64.175, pig.posY, 0.0001);
    }

    /**
     * Idle cadence: the counter starts at zero, so ticks 1, 5, 9, ... scan and the ticks in between reuse nothing.
     * Eight ticks therefore perform exactly two {@code getEntitiesWithinAABB} calls (ticks 1 and 5).
     */
    @Test
    public void idleTreadmillScansForEntitiesEveryFourthTick() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());

        for (int tick = 1; tick <= 8; tick++) {
            treadmill.updateEntity();
        }

        verify(this.world, times(2)).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void latchedTreadmillScansEveryTick() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        treadmill.latchedEnt = pig;
        treadmill.latchedHealth = pig.getHealth();
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        for (int tick = 1; tick <= 4; tick++) {
            treadmill.updateEntity();
        }

        assertEquals(pig, treadmill.latchedEnt);
        verify(this.world, times(4)).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
    }

    @Test
    public void latchingResetsTheIdleCooldown() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        // Scan order: tick 1 (empty), tick 5 (latches the pig), tick 6 (immediately after the manual unlatch).
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>(), listOf(pig), new ArrayList<Object>());

        for (int tick = 1; tick <= 4; tick++) {
            treadmill.updateEntity();
        }

        verify(this.world, times(1)).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
        assertNull("the idle cadence must not scan on tick 4", treadmill.latchedEnt);

        treadmill.updateEntity();

        assertEquals("tick 5 is the next idle scan and latches the pig", pig, treadmill.latchedEnt);

        treadmill.latchedEnt = null;
        treadmill.updateEntity();

        assertNull("tick 6 scans immediately but the stub returns no entity", treadmill.latchedEnt);
        verify(this.world, times(3)).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
    }

    @Test
    public void rfDistributionPushesToConnectableNeighbours() {
        Sync.hasCoFHCore = true;
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 4);

        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);

        TileEntity acceptorTile = mock(TileEntity.class, withSettings().extraInterfaces(IEnergyHandler.class));
        IEnergyHandler acceptor = (IEnergyHandler) acceptorTile;
        when(acceptor.canConnectEnergy(ForgeDirection.SOUTH)).thenReturn(true);
        when(acceptor.receiveEnergy(ForgeDirection.SOUTH, 4, true)).thenReturn(4);
        when(this.world.getTileEntity(10, 64, 9)).thenReturn(acceptorTile);

        TileEntity refuserTile = mock(TileEntity.class, withSettings().extraInterfaces(IEnergyHandler.class));
        IEnergyHandler refuser = (IEnergyHandler) refuserTile;
        when(refuser.canConnectEnergy(ForgeDirection.WEST)).thenReturn(false);
        when(this.world.getTileEntity(11, 64, 10)).thenReturn(refuserTile);

        sendRfEnergyToNearbyDevices(treadmill);

        InOrder order = inOrder(acceptor);
        order.verify(acceptor)
            .receiveEnergy(ForgeDirection.SOUTH, 4, true);
        order.verify(acceptor)
            .receiveEnergy(ForgeDirection.SOUTH, 4, false);
        verify(refuser, never()).receiveEnergy(any(ForgeDirection.class), anyInt(), anyBoolean());
    }

    @Test
    public void rfDistributionSkipsTheHandlerAbove() {
        Sync.hasCoFHCore = true;
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 4);

        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);

        TileEntity aboveTile = mock(TileEntity.class, withSettings().extraInterfaces(IEnergyHandler.class));
        IEnergyHandler above = (IEnergyHandler) aboveTile;
        when(above.canConnectEnergy(any(ForgeDirection.class))).thenReturn(true);
        when(above.receiveEnergy(any(ForgeDirection.class), anyInt(), anyBoolean())).thenReturn(4);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(aboveTile);

        sendRfEnergyToNearbyDevices(treadmill);

        verify(this.world, never()).getTileEntity(10, 65, 10);
        verify(above, never()).canConnectEnergy(any(ForgeDirection.class));
        verify(above, never()).receiveEnergy(any(ForgeDirection.class), anyInt(), anyBoolean());
    }

    /**
     * The distributor is package-private in the production package, so the test calls it reflectively.
     */
    private static void sendRfEnergyToNearbyDevices(TileEntityTreadmill treadmill) {
        try {
            Method method = TileEntityTreadmill.class.getDeclaredMethod("sendRFEnergyToNearbyDevices");
            method.setAccessible(true);
            method.invoke(treadmill);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("unable to invoke sendRFEnergyToNearbyDevices", e);
        }
    }

    @Test
    public void aSubclassOfARegisteredEntityLatchesAndGeneratesPower() {
        assertTrue(SyncAPI.registerTreadmillEntity(EntityTameable.class, 6));

        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityWolf wolf = new EntityWolf(null);
        wolf.setPosition(10.5, 64.175, 11.0);
        treadmill.latchedEnt = wolf;
        treadmill.latchedHealth = wolf.getHealth();

        assertTrue(TileEntityTreadmill.isEntityValidForTreadmill(wolf));
        assertTrue(treadmill.powerOutput() > 0.0F);
        assertEquals(6.0F, treadmill.powerOutput(), 0.0001F);
    }

    @Test
    public void resyncCoordinatesFollowEveryFaceAndBackCombination() {
        for (int face = 0; face < 4; face++) {
            for (boolean back : new boolean[] { false, true }) {
                TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, face);
                treadmill.back = back;
                treadmill.resync = true;
                treadmill.latchedEntId = -1;
                Mockito.clearInvocations(this.world);
                when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenReturn(null);
                when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
                    .thenReturn(new ArrayList<Object>());

                treadmill.updateEntity();

                int expectedX = back ? (face == 1 ? 11 : (face == 3 ? 9 : 10))
                    : (face == 1 ? 9 : (face == 3 ? 11 : 10));
                int expectedZ = back ? (face == 0 ? 9 : (face == 2 ? 11 : 10))
                    : (face == 0 ? 11 : (face == 2 ? 9 : 10));
                verify(this.world).getTileEntity(expectedX, 64, expectedZ);
                assertFalse(treadmill.resync);
                assertNull(treadmill.latchedEnt);
            }
        }
    }

    @Test
    public void resyncIgnoresANonTreadmillTileEntity() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = -1;
        when(this.world.getTileEntity(anyInt(), anyInt(), anyInt())).thenReturn(mock(TileEntity.class));
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());

        treadmill.updateEntity();

        assertNull(treadmill.pair);
    }

    @Test
    public void resyncServerLatchesAValidEntityInsideTheExpandedBox() {
        this.world.isRemote = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        assertEquals(pig, treadmill.latchedEnt);
        assertEquals(pig.getHealth(), treadmill.latchedHealth, 0.0F);
        verify(this.world).markBlockForUpdate(10, 64, 10);
    }

    private void assertResyncServerScanAccepts(double x, double y, double z, boolean accepted) {
        this.world.isRemote = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;
        EntityPig pig = createPig(x, y, z);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        if (accepted) {
            assertEquals(pig, treadmill.latchedEnt);
        } else {
            assertNull(treadmill.latchedEnt);
        }
    }

    @Test
    public void resyncServerScanCoversInvalidEntityAndPositionGuards() {
        assertResyncServerScanAccepts(10.5, 64.175, 11.0, true);
        assertResyncServerScanAccepts(10.0, 64.175, 11.0, false);
        assertResyncServerScanAccepts(11.0, 64.175, 11.0, false);
        assertResyncServerScanAccepts(10.5, 63.0, 11.0, false);
        assertResyncServerScanAccepts(10.5, 65.0, 11.0, false);
        assertResyncServerScanAccepts(10.5, 64.175, 10.0, false);
        assertResyncServerScanAccepts(10.5, 64.175, 12.0, false);

        this.world.isRemote = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;
        EntityItem item = new EntityItem(null);
        item.setPosition(10.5, 64.175, 11.0);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(item));

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
    }

    private void assertIdleScanAccepts(double x, double y, double z, boolean accepted) {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(x, y, z);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        if (accepted) {
            assertEquals(pig, treadmill.latchedEnt);
        } else {
            assertNull(treadmill.latchedEnt);
        }
    }

    @Test
    public void idleScanCoversInvalidEntityAndEveryPositionGuard() {
        assertIdleScanAccepts(10.5, 64.175, 11.0, true);
        assertIdleScanAccepts(10.3, 64.175, 11.0, false);
        assertIdleScanAccepts(10.7, 64.175, 11.0, false);
        assertIdleScanAccepts(10.5, 64.1, 11.0, false);
        assertIdleScanAccepts(10.5, 64.2, 11.0, false);
        assertIdleScanAccepts(10.5, 64.175, 10.8, false);
        assertIdleScanAccepts(10.5, 64.175, 11.2, false);

        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityItem item = new EntityItem(null);
        item.setPosition(10.5, 64.175, 11.0);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(item));

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void clientResyncSkipsMissingOrDistantEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        when(this.world.getEntityByID(7)).thenReturn(null);
        TileEntityTreadmill missing = createTreadmill(10, 64, 10, 0);
        missing.resync = true;
        missing.latchedEntId = 7;

        missing.updateEntity();

        assertNull(missing.latchedEnt);

        TileEntityTreadmill distant = createTreadmill(10, 64, 10, 0);
        distant.resync = true;
        distant.latchedEntId = 7;
        when(this.world.getEntityByID(7)).thenReturn(createPig(0.0, 64.0, 0.0));

        distant.updateEntity();

        assertNull(distant.latchedEnt);
    }

    @Test
    public void clientResyncClearsLatchedEntityForUnregisteredLivingEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        when(this.world.getEntityByID(7)).thenReturn(pig);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.resync = true;
        treadmill.latchedEntId = 7;
        treadmill.latchedEnt = pig;

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(7, treadmill.latchedEntId);
        assertEquals(0.0F, treadmill.latchedHealth, 0.0F);
    }

    @Test
    public void clientPeriodicRefreshSkipsWhenAlreadyLatched() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(27L);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, never()).getEntityByID(anyInt());
        assertEquals(1, treadmill.timeRunning);
    }

    @Test
    public void clientPeriodicRefreshSkipsWhenIdIsMissing() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(27L);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEntId = -1;

        treadmill.updateEntity();

        verify(this.world, never()).getEntityByID(anyInt());
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void clientPeriodicRefreshSkipsOffCadence() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, never()).getEntityByID(anyInt());
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void clientPeriodicRefreshSkipsMissingEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(27L);
        when(this.world.getEntityByID(7)).thenReturn(null);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, times(1)).getEntityByID(7);
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void clientPeriodicRefreshSkipsDistantEntity() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(27L);
        when(this.world.getEntityByID(7)).thenReturn(createPig(0.0, 64.0, 0.0));
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, times(1)).getEntityByID(7);
        assertNull(treadmill.latchedEnt);
        assertEquals(0.0F, treadmill.latchedHealth, 0.0F);
    }

    @Test
    public void clientDeadLatchedEntityRelatchesReplacement() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPig dead = createPig(10.5, 64.175, 11.0);
        dead.setDead();
        EntityPig replacement = createPig(10.5, 64.175, 11.0);
        when(this.world.getEntityByID(7)).thenReturn(replacement);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = dead;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertEquals(replacement, treadmill.latchedEnt);
        assertEquals(replacement.getHealth(), treadmill.latchedHealth, 0.0F);
        assertEquals(1, treadmill.timeRunning);
    }

    @Test
    public void clientDeadLatchedEntityStaysWhenLookupIsMissing() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        EntityPig dead = createPig(10.5, 64.175, 11.0);
        dead.setDead();
        when(this.world.getEntityByID(7)).thenReturn(null);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = dead;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertEquals(dead, treadmill.latchedEnt);
        assertEquals(1, treadmill.timeRunning);
    }

    @Test
    public void clientDeadLatchedEntityStaysWhenReplacementIsDistant() {
        this.world.isRemote = true;
        this.world.rand = new Random(0L);
        when(this.world.getWorldTime()).thenReturn(1L);
        EntityPig dead = createPig(10.5, 64.175, 11.0);
        dead.setDead();
        when(this.world.getEntityByID(7)).thenReturn(createPig(0.0, 64.0, 0.0));
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = dead;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        assertEquals(dead, treadmill.latchedEnt);
    }

    @Test
    public void clientUpdateClampsRunTimerAndCallsParticleHook() {
        this.world.isRemote = true;
        this.world.rand = new FixedFloatRandom(0.9F);
        when(this.world.getWorldTime()).thenReturn(1L);
        when(this.world.getTotalWorldTime()).thenReturn(2L);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);
        treadmill.latchedEntId = 7;
        treadmill.timeRunning = 12000;

        treadmill.updateEntity();

        assertEquals(12000, treadmill.timeRunning);

        this.world.rand = new FixedFloatRandom(0.0F);
        TileEntityTreadmill particle = createTreadmill(10, 64, 10, 0);
        particle.latchedEnt = createPig(10.5, 64.175, 11.0);
        particle.latchedEntId = 7;

        particle.updateEntity();

        assertEquals(1, particle.timeRunning);
    }

    @Test
    public void serverBackHalfDoesNotScanOrLatch() {
        this.world.isRemote = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.back = true;
        treadmill.latchedEntId = 7;

        treadmill.updateEntity();

        verify(this.world, never()).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void serverMaintenanceCoversEntityPushAndRelocationFaces() {
        Sync.hasCoFHCore = false;
        EntityItem item = new EntityItem(null);
        item.setPosition(10.5, 64.175, 11.0);
        EntityPlayer player = mock(EntityPlayer.class);
        for (int face = 0; face < 4; face++) {
            TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, face);
            EntityPig latched = createPig(10.5, 64.175, 11.0);
            EntityPig other = createPig(10.6, 64.175, 11.1);
            Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
            treadmill.latchedEnt = latched;
            treadmill.latchedHealth = latched.getHealth();
            treadmill.timeRunning = 5;
            when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
                .thenReturn(listOf(latched, item, player, other));

            treadmill.updateEntity();

            assertNull(treadmill.latchedEnt);
            assertEquals(0, treadmill.timeRunning);
            double otherVelocity = face == 1 || face == 2 ? -0.9 : 0.9;
            double latchedVelocity = face == 1 || face == 2 ? -1.3 : 1.3;
            if (face == 0 || face == 2) {
                assertEquals(otherVelocity, other.motionZ, 0.0001);
                assertEquals(latchedVelocity, latched.motionZ, 0.0001);
            } else {
                assertEquals(otherVelocity, other.motionX, 0.0001);
                assertEquals(latchedVelocity, latched.motionX, 0.0001);
            }
        }
    }

    @Test
    public void serverMaintenancePushesEntitiesForAnOutOfRangeFaceDefault() {
        Sync.hasCoFHCore = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 4);
        EntityPig latched = createPig(10.5, 64.175, 11.0);
        EntityPig other = createPig(10.6, 64.175, 11.1);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        treadmill.latchedEnt = latched;
        treadmill.latchedHealth = latched.getHealth();
        treadmill.timeRunning = 5;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(listOf(latched, other));

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        assertEquals(0.0, other.motionX, 0.0001);
        assertEquals(0.0, other.motionZ, 0.0001);
        assertEquals(0.0, latched.motionX, 0.0001);
        assertEquals(0.0, latched.motionZ, 0.0001);
    }

    @Test
    public void serverMaintenanceDropsLatchedEntityWhenHealthDrops() {
        Sync.hasCoFHCore = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        pig.setHealth(4.0F);
        treadmill.latchedEnt = pig;
        treadmill.latchedHealth = 8.0F;
        treadmill.timeRunning = 100;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        assertNull(treadmill.latchedEnt);
        assertEquals(0, treadmill.timeRunning);
        verify(this.world).markBlockForUpdate(10, 64, 10);
    }

    @Test
    public void serverMaintenanceKeepsTamedPetAndRescansLivingBase() {
        Sync.hasCoFHCore = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityWolf wolf = new EntityWolf(null);
        wolf.setTamed(true);
        wolf.setSitting(false);
        wolf.setPosition(10.5, 64.175, 11.0);
        Sync.treadmillEntityHashMap.put(EntityWolf.class, 4);
        treadmill.latchedEnt = wolf;
        treadmill.latchedHealth = wolf.getHealth();
        treadmill.timeRunning = 5;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(wolf));

        treadmill.updateEntity();

        assertEquals(wolf, treadmill.latchedEnt);
        assertEquals(6, treadmill.timeRunning);
        verify(this.world, times(2)).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
    }

    @Test
    public void serverMaintenanceStopsIncrementingAtRunCap() {
        Sync.hasCoFHCore = false;
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        EntityPig pig = createPig(10.5, 64.175, 11.0);
        treadmill.latchedEnt = pig;
        treadmill.latchedHealth = pig.getHealth();
        treadmill.timeRunning = 12000;
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(listOf(pig));

        treadmill.updateEntity();

        assertEquals(pig, treadmill.latchedEnt);
        assertEquals(12000, treadmill.timeRunning);
    }

    @Test
    public void rfDistributionSkipsDualVerticalNeighbour() {
        Sync.hasCoFHCore = true;
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 4);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);

        TileEntity dualTile = mock(TileEntityDualVertical.class, withSettings().extraInterfaces(IEnergyHandler.class));
        IEnergyHandler dual = (IEnergyHandler) dualTile;
        when(this.world.getTileEntity(10, 64, 9)).thenReturn(dualTile);

        sendRfEnergyToNearbyDevices(treadmill);

        verify(dual, never()).canConnectEnergy(any(ForgeDirection.class));
        verify(dual, never()).receiveEnergy(any(ForgeDirection.class), anyInt(), anyBoolean());
    }

    @Test
    public void rfDistributionSkipsHandlerThatRefusesSimulatedEnergy() {
        Sync.hasCoFHCore = true;
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 4);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);

        TileEntity tile = mock(TileEntity.class, withSettings().extraInterfaces(IEnergyHandler.class));
        IEnergyHandler handler = (IEnergyHandler) tile;
        when(handler.canConnectEnergy(ForgeDirection.SOUTH)).thenReturn(true);
        when(handler.receiveEnergy(ForgeDirection.SOUTH, 4, true)).thenReturn(0);
        when(this.world.getTileEntity(10, 64, 9)).thenReturn(tile);

        sendRfEnergyToNearbyDevices(treadmill);

        verify(handler).receiveEnergy(ForgeDirection.SOUTH, 4, true);
        verify(handler, never()).receiveEnergy(any(ForgeDirection.class), anyInt(), eq(false));
    }

    @Test
    public void descriptionPacketCarriesSerializedState() {
        TileEntityTreadmill treadmill = createTreadmill(3, 4, 5, 2);
        treadmill.timeRunning = 77;

        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) treadmill.getDescriptionPacket();

        assertNotNull(packet);
        assertEquals(
            77,
            packet.func_148857_g()
                .getInteger("timeRunning"));
        assertEquals(
            2,
            packet.func_148857_g()
                .getInteger("face"));
    }

    @Test
    public void readFromNbtHandlesAbsentKeysWithDefaults() {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();

        treadmill.readFromNBT(new NBTTagCompound());

        assertFalse(treadmill.back);
        assertEquals(0, treadmill.face);
        assertEquals(0, treadmill.latchedEntId);
        assertEquals(0, treadmill.timeRunning);
        assertTrue(treadmill.resync);
    }

    @Test
    public void isEntityValidRejectsNonLivingEntity() {
        assertFalse(TileEntityTreadmill.isEntityValidForTreadmill(new EntityItem(null)));
    }

    @Test
    public void backHalfWithoutPairUsesOwnCoordinatesAndPower() {
        Sync.treadmillEntityHashMap.put(EntityPig.class, 5);
        TileEntityTreadmill back = createTreadmill(10, 64, 10, 1);
        back.back = true;
        back.pair = null;
        back.latchedEnt = createPig(0.5, 0.0, 0.5);

        assertEquals(10.0, back.getMidCoord(0), 0.0001);
        assertEquals(10.5, back.getMidCoord(1), 0.0001);
        assertEquals(5.0F, back.powerOutput(), 0.0001F);
    }

    @Test
    public void rfPerTickSaturatesToIntegerMax() {
        assertEquals(Integer.MAX_VALUE, TileEntityTreadmill.rfPerTick(Float.MAX_VALUE, 1));
    }

    private EffectRenderer installParticleRenderer() {
        this.minecraftStatic = Mockito.mockStatic(Minecraft.class);
        Minecraft minecraft = mock(Minecraft.class);
        EffectRenderer renderer = mock(EffectRenderer.class);
        minecraft.effectRenderer = renderer;
        this.minecraftStatic.when(() -> Minecraft.getMinecraft())
            .thenReturn(minecraft);
        Block block = mock(Block.class);
        when(block.getIcon(anyInt(), anyInt())).thenReturn(mock(IIcon.class));
        block.blockParticleGravity = 1.0F;
        Sync.blockDualVertical = block;
        attachWorldProvider(this.world);
        return renderer;
    }

    private TileEntityTreadmill particleTreadmill(int face, int timeRunning, float randomValue) {
        this.world.isRemote = true;
        this.world.rand = new FixedFloatRandom(randomValue);
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, face);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);
        treadmill.pair = createTreadmill(10, 64, 9, face);
        treadmill.timeRunning = timeRunning;
        return treadmill;
    }

    @Test
    public void spawnParticlesRequiresLatchedEntityAndPair() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0);
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);
        treadmill.pair = null;
        treadmill.spawnParticles();

        treadmill.latchedEnt = null;
        treadmill.pair = createTreadmill(10, 64, 9, 0);
        treadmill.spawnParticles();

        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void clientParticlesAreRolledOnlyOnEverySecondTick() {
        this.world.isRemote = true;
        this.world.rand = new FixedFloatRandom(0.0F);
        when(this.world.getWorldTime()).thenReturn(1L);
        CountingTreadmill treadmill = new CountingTreadmill();
        treadmill.setWorldObj(this.world);
        treadmill.xCoord = 10;
        treadmill.yCoord = 64;
        treadmill.zCoord = 10;
        treadmill.face = 0;
        treadmill.latchedEnt = createPig(10.5, 64.175, 11.0);

        when(this.world.getTotalWorldTime()).thenReturn(1L);
        treadmill.updateEntity();
        assertEquals(0, treadmill.particleCalls);

        when(this.world.getTotalWorldTime()).thenReturn(2L);
        treadmill.updateEntity();
        assertEquals(1, treadmill.particleCalls);
    }

    private static final class CountingTreadmill extends TileEntityTreadmill {

        private int particleCalls;

        @Override
        public void spawnParticles() {
            this.particleCalls++;
        }
    }

    @Test
    public void spawnParticlesCoversEveryFacingAndSmokeBranch() {
        EffectRenderer renderer = installParticleRenderer();
        particleTreadmill(0, 0, 0.1F).spawnParticles();
        verify(renderer, times(1)).addEffect(any(EntityFX.class));

        Mockito.clearInvocations(renderer);
        particleTreadmill(1, 12000, 0.6F).spawnParticles();
        verify(renderer, times(1)).addEffect(any(EntityFX.class));

        Mockito.clearInvocations(renderer);
        particleTreadmill(2, 12000, 0.1F).spawnParticles();
        verify(renderer, times(2)).addEffect(any(EntityFX.class));

        Mockito.clearInvocations(renderer);
        particleTreadmill(3, 12000, 0.6F).spawnParticles();
        verify(renderer, times(1)).addEffect(any(EntityFX.class));
    }
}
