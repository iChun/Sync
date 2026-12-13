package com.mrfuzzihead.sync.block;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import ichun.common.core.config.Config;

/**
 * Behavior tests for the dual vertical block: tile entity creation, bounding boxes, neighbour/break cleanup,
 * treadmill latching and comparator output.
 */
public class BlockDualVerticalTest {

    private Config previousConfig;

    private Config config;

    private net.minecraft.block.Block previousBlock;

    private net.minecraft.item.Item previousPlacer;

    private World world;

    private BlockDualVertical block;

    @Before
    public void setUp() throws Exception {
        this.previousConfig = Sync.config;
        this.previousBlock = Sync.blockDualVertical;
        this.previousPlacer = Sync.itemBlockPlacer;

        this.config = mock(Config.class);
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(48000);
        when(this.config.getInt("damageGivenOnShellConstruction")).thenReturn(2);
        Sync.config = this.config;

        this.world = mock(World.class);
        attachWorldProvider(this.world);
        this.world.rand = new Random(1234L);

        this.block = new BlockDualVertical();
        Sync.blockDualVertical = this.block;
        Sync.itemBlockPlacer = new ItemSyncBlockPlacer();

        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.blockDualVertical = this.previousBlock;
        Sync.itemBlockPlacer = this.previousPlacer;
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();
    }

    /**
     * Entity construction reads {@code world.provider.dimensionId}, so the mocked world needs a provider.
     */
    private static void attachWorldProvider(World world) throws Exception {
        Field field = World.class.getField("provider");
        field.setAccessible(true);
        field.set(world, mock(WorldProvider.class));
    }

    private TileEntityTreadmill createTreadmill(int x, int y, int z, int face, boolean back) {
        TileEntityTreadmill treadmill = new TileEntityTreadmill();
        treadmill.setWorldObj(this.world);
        treadmill.xCoord = x;
        treadmill.yCoord = y;
        treadmill.zCoord = z;
        treadmill.face = face;
        treadmill.back = back;
        return treadmill;
    }

    private EntityPlayer createPlayer(boolean creative) {
        EntityPlayer player = mock(EntityPlayer.class);
        player.capabilities = new PlayerCapabilities();
        player.capabilities.isCreativeMode = creative;
        return player;
    }

    @Test
    public void blockPropertiesAreNonOpaqueAndCustomRendered() {
        assertEquals(Material.iron, this.block.getMaterial());
        assertFalse(this.block.isOpaqueCube());
        assertFalse(this.block.renderAsNormalBlock());
        assertEquals(-1, this.block.getRenderType());
        assertEquals(0, this.block.getRenderBlockPass());
        assertEquals(0, this.block.quantityDropped(new Random(0L)));
        assertTrue(this.block.hasComparatorInputOverride());
    }

    @Test
    public void createTileEntityMapsMetadataToTileEntityClasses() {
        assertTrue(this.block.createNewTileEntity(this.world, 0) instanceof TileEntityShellConstructor);
        assertTrue(this.block.createTileEntity(this.world, 0) instanceof TileEntityShellConstructor);
        assertTrue(this.block.createTileEntity(this.world, 1) instanceof TileEntityShellStorage);
        assertTrue(this.block.createTileEntity(this.world, 2) instanceof TileEntityTreadmill);
        assertTrue(
            "unknown metadata must fall back to the constructor tile",
            this.block.createTileEntity(this.world, 7) instanceof TileEntityShellConstructor);
    }

    @Test
    public void getPickBlockUsesWorldMetadataAndThePlacerItem() {
        when(this.world.getBlockMetadata(4, 5, 6)).thenReturn(1);

        ItemStack picked = this.block.getPickBlock(null, this.world, 4, 5, 6);

        assertEquals(Sync.itemBlockPlacer, picked.getItem());
        assertEquals(1, picked.stackSize);
        assertEquals(1, picked.getItemDamage());
    }

    @Test
    public void setBlockBoundsBasedOnStateShrinksTreadmillAndKeepsFullBlockOtherwise() {
        TileEntityTreadmill treadmill = createTreadmill(1, 2, 3, 0, false);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(treadmill);

        this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);
        assertEquals(0.0F, this.block.getBlockBoundsMinY(), 0.0001F);
        assertEquals(0.4F, this.block.getBlockBoundsMaxY(), 0.0001F);
        assertEquals(1.0F, this.block.getBlockBoundsMaxX(), 0.0001F);

        when(this.world.getTileEntity(9, 9, 9)).thenReturn(null);
        this.block.setBlockBoundsBasedOnState(this.world, 9, 9, 9);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
    }

    @Test
    public void addCollisionBoxesForTreadmillAddsOnePlatformBoxAndResetsBounds() {
        TileEntityTreadmill treadmill = createTreadmill(1, 2, 3, 0, false);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(treadmill);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals(1, boxes.size());
        AxisAlignedBB box = (AxisAlignedBB) boxes.get(0);
        assertEquals(2.0, box.minY, 0.0001);
        assertEquals(2.175, box.maxY, 0.0001);
        assertEquals(
            "bounds must be restored after the collision pass",
            1.0F,
            this.block.getBlockBoundsMaxY(),
            0.0001F);
    }

    @Test
    public void addCollisionBoxesForClosedConstructorUsesOneSolidBox() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.setWorldObj(this.world);
        shell.top = false;
        shell.face = 0;
        shell.doorOpen = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals(1, boxes.size());
    }

    @Test
    public void addCollisionBoxesForOpenConstructorAddsOneBoxPerClosedSide() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.setWorldObj(this.world);
        shell.top = false;
        shell.face = 0;
        shell.doorOpen = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals("door faces are skipped, the three walls remain", 3, boxes.size());
    }

    @Test
    public void addCollisionBoxesForFreeStorageAddsWallBoxes() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.top = false;
        storage.face = 1;
        storage.occupied = false;
        storage.syncing = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals(3, boxes.size());
    }

    @Test
    public void onNeighborBlockChangeBreaksLowerHalfWithoutOpaqueFloor() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        verify(this.world).setBlockToAir(1, 2, 3);
    }

    @Test
    public void onNeighborBlockChangeKeepsLowerHalfOnOpaqueFloor() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(true);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        verify(this.world, never()).setBlockToAir(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void onNeighborBlockChangeIgnoresTopHalf() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.top = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        verify(this.world, never()).setBlockToAir(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void onNeighborBlockChangeBreaksTreadmillStackedOnTreadmill() {
        TileEntityTreadmill lower = createTreadmill(1, 1, 3, 0, false);
        TileEntityTreadmill upper = createTreadmill(1, 2, 3, 0, false);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(upper);
        when(this.world.getTileEntity(1, 1, 3)).thenReturn(lower);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, this.block);

        verify(this.world).setBlockToAir(1, 2, 3);
    }

    @Test
    public void breakBlockTreadmillDropsPlacerFromFrontHalf() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        TileEntityTreadmill back = createTreadmill(10, 64, 11, 0, true);
        front.pair = back;
        back.pair = front;
        when(this.world.getTileEntity(10, 64, 11)).thenReturn(back);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);

        this.block.breakBlock(this.world, 10, 64, 11, this.block, 2);

        verify(this.world).playAuxSFX(2001, 10, 64, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 64, 10);
        verify(this.world).spawnEntityInWorld(any(EntityItem.class));
    }

    @Test
    public void breakBlockDualVerticalRemovesPairAndDropsConstructorPlacer() {
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        bottom.setWorldObj(this.world);
        bottom.top = false;
        bottom.xCoord = 10;
        bottom.yCoord = 64;
        bottom.zCoord = 10;
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        top.setWorldObj(this.world);
        top.top = true;
        top.xCoord = 10;
        top.yCoord = 65;
        top.zCoord = 10;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.world.isRemote = true;

        this.block.breakBlock(this.world, 10, 64, 10, this.block, 0);

        verify(this.world).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 65, 10);
        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void breakBlockWithoutPairTileEntityDoesNothing() {
        TileEntityShellStorage bottom = new TileEntityShellStorage();
        bottom.setWorldObj(this.world);
        bottom.top = false;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(null);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, 1);

        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
        verify(this.world, never()).setBlockToAir(anyInt(), anyInt(), anyInt());
        assertEquals(0, ShellHandler.playerShells.size());
    }

    @Test
    public void onBlockActivatedLatchesLeashedEntityAndClearsLeash() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        EntityPig pig = new EntityPig(this.world);
        pig.setPosition(10.5, 64.0, 11.0);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPlayer player = createPlayer(true);
        pig.setLeashedToEntity(player, false);
        List<Object> entities = new ArrayList<Object>();
        entities.add(pig);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(entities);

        boolean result = this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(pig, front.latchedEnt);
        assertEquals(pig.getHealth(), front.latchedHealth, 0.0F);
        assertFalse(pig.getLeashed());
        verify(this.world).markBlockForUpdate(10, 64, 10);
    }

    @Test
    public void onBlockActivatedResolvesBackHalfToFrontHalf() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        TileEntityTreadmill back = createTreadmill(10, 64, 11, 0, true);
        back.pair = front;
        when(this.world.getTileEntity(10, 64, 11)).thenReturn(back);
        EntityPlayer player = createPlayer(false);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(new ArrayList());

        boolean result = this.block.onBlockActivated(this.world, 10, 64, 11, player, 1, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        assertNull(front.latchedEnt);
    }

    @Test
    public void onBlockActivatedDoesNothingWhenEntityAlreadyLatched() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        front.latchedEnt = new EntityPig(this.world);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        EntityPlayer player = createPlayer(true);

        boolean result = this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        verify(this.world, never()).getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class));
    }

    @Test
    public void getComparatorInputOverrideUsesConstructionProgress() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.setPlayerName("Alice");
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.getTileEntity(4, 5, 6)).thenReturn(null);

        assertEquals(
            "named shells report full progress scaled to 15",
            15,
            this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0));
        assertEquals(0, this.block.getComparatorInputOverride(this.world, 4, 5, 6, 0));

        storage.setPlayerName("");
        assertEquals(0, this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0));

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(this.world);
        constructor.constructionProgress = 16000.0F;
        when(this.world.getTileEntity(7, 8, 9)).thenReturn(constructor);
        assertEquals(5, this.block.getComparatorInputOverride(this.world, 7, 8, 9, 0));
    }

    @Test
    public void isSideSolidOnlyAllowsVerticalFacesForConstructors() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.face = 0;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);

        assertTrue(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.UP));
        assertTrue(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.DOWN));
        assertFalse(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.NORTH));
        assertFalse(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.SOUTH));
    }

    @Test
    public void isSideSolidFollowsFacingForShelves() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);

        storage.face = 0;
        assertTrue(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.SOUTH));
        assertFalse(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.NORTH));

        storage.face = 1;
        assertTrue(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.WEST));
        assertFalse(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.EAST));

        storage.face = 2;
        assertTrue(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.NORTH));
        assertFalse(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.SOUTH));

        storage.face = 3;
        assertTrue(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.EAST));
        assertFalse(faceIsSolid(storage, net.minecraftforge.common.util.ForgeDirection.WEST));
    }

    private boolean faceIsSolid(TileEntityShellStorage storage, net.minecraftforge.common.util.ForgeDirection side) {
        return this.block.isSideSolid(this.world, 1, 2, 3, side);
    }

    @Test
    public void isSideSolidIsFalseWithoutDualVerticalTileEntity() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(null);

        assertFalse(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.UP));
    }

    @Test
    public void isLocalPlayerRejectsNullNames() {
        assertFalse(this.block.isLocalPlayer(null));
    }

    @Test
    public void onEntityCollidedWithBlockIgnoresNonPlayersAndNonStorageBlocks() {
        TileEntityTreadmill treadmill = createTreadmill(1, 2, 3, 0, false);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(treadmill);

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, new EntityPig(this.world));
        assertNull(treadmill.latchedEnt);
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, createPlayer(false));
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void onEntityCollidedWithBlockSkipsOccupiedStorage() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.top = false;
        storage.occupied = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, createPlayer(false));

        assertTrue(storage.occupied);
        verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void setBlockBoundsBasedOnStateKeepsFullBoxForTreadmillPair() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);

        this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);

        assertEquals(0.0F, this.block.getBlockBoundsMinY(), 0.0001F);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
    }
}
