package com.mrfuzzihead.sync.block;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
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
        when(this.config.getInt("shellConstructionPowerRequirement")).thenReturn(48000);
        when(this.config.getSessionInt("shellStoragePowerRequirement")).thenReturn(48000);
        when(this.config.getInt("shellStoragePowerRequirement")).thenReturn(48000);
        when(this.config.getSessionInt("ratioRF")).thenReturn(1);
        when(this.config.getInt("ratioRF")).thenReturn(1);
        when(this.config.getInt("damageGivenOnShellConstruction")).thenReturn(2);
        when(this.config.getSessionInt("damageGivenOnShellConstruction")).thenReturn(2);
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
    public void metadataConstantsAreFrozen() {
        assertEquals("the shell constructor metadata is a save format", 0, BlockDualVertical.META_SHELL_CONSTRUCTOR);
        assertEquals("the shell storage metadata is a save format", 1, BlockDualVertical.META_SHELL_STORAGE);
        assertEquals("the treadmill metadata is a save format", 2, BlockDualVertical.META_TREADMILL);
    }

    @Test
    public void createTileEntityMapsEachConstantToItsType() {
        assertTrue(
            this.block.createTileEntity(
                this.world,
                BlockDualVertical.META_SHELL_CONSTRUCTOR) instanceof TileEntityShellConstructor);
        assertTrue(
            this.block
                .createTileEntity(this.world, BlockDualVertical.META_SHELL_STORAGE) instanceof TileEntityShellStorage);
        assertTrue(
            this.block.createTileEntity(this.world, BlockDualVertical.META_TREADMILL) instanceof TileEntityTreadmill);
    }

    @Test
    public void createTileEntityStillMapsUnknownMetadataToTheConstructorTile() {
        assertTrue(this.block.createNewTileEntity(this.world, 0) instanceof TileEntityShellConstructor);
        assertTrue(
            "unknown metadata must fall back to the constructor tile",
            this.block.createTileEntity(this.world, 7) instanceof TileEntityShellConstructor);
    }

    @Test
    public void pickBlockAndItemDamageAgreeWithTheConstants() {
        when(this.world.getBlockMetadata(4, 5, 6)).thenReturn(BlockDualVertical.META_SHELL_STORAGE);

        ItemStack picked = this.block.getPickBlock(null, this.world, 4, 5, 6);

        assertEquals(Sync.itemBlockPlacer, picked.getItem());
        assertEquals(1, picked.stackSize);
        assertEquals(BlockDualVertical.META_SHELL_STORAGE, picked.getItemDamage());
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
    public void removingTheFloorDropsOnePlacer() {
        TileEntityShellStorage shell = new TileEntityShellStorage();
        shell.setWorldObj(this.world);
        shell.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        when(this.world.getTileEntity(1, 3, 3)).thenReturn(null);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        ArgumentCaptor<EntityItem> drop = ArgumentCaptor.forClass(EntityItem.class);
        verify(this.world).spawnEntityInWorld(drop.capture());
        assertEquals(
            "a shelved storage drops the storage placer",
            BlockDualVertical.META_SHELL_STORAGE,
            drop.getValue()
                .getEntityItem()
                .getItemDamage());
        assertEquals(10, drop.getValue().delayBeforeCanPickup);
        verify(this.world).setBlockToAir(1, 2, 3);
    }

    @Test
    public void removingTheFloorClearsAnOrphanedTopHalf() {
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        bottom.setWorldObj(this.world);
        bottom.top = false;
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        top.setWorldObj(this.world);
        top.top = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(bottom);
        when(this.world.getTileEntity(1, 3, 3)).thenReturn(top);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        verify(this.world).setBlockToAir(1, 3, 3);
        verify(this.world).setBlockToAir(1, 2, 3);
        verify(this.world, times(1)).spawnEntityInWorld(any(EntityItem.class));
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

        this.block.breakBlock(this.world, 10, 64, 11, this.block, BlockDualVertical.META_TREADMILL);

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

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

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

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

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

    /**
     * The seam is package-private in the production package, so the test reaches it reflectively.
     */
    private static void withDamageType(String damageType, Runnable action) {
        try {
            Method method = BlockDualVertical.class.getDeclaredMethod("withDamageType", String.class, Runnable.class);
            method.setAccessible(true);
            method.invoke(null, damageType, action);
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
            throw new AssertionError("BlockDualVertical.withDamageType is not callable", e);
        }
    }

    @Test
    public void isSideSolidIsFalseWithoutDualVerticalTileEntity() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(null);

        assertFalse(this.block.isSideSolid(this.world, 1, 2, 3, net.minecraftforge.common.util.ForgeDirection.UP));
    }

    @Test
    public void registerBlockIconsUsesThePlaceholderTexture() {
        IIconRegister register = mock(IIconRegister.class);

        this.block.registerBlockIcons(register);

        verify(register).registerIcon("sync:dvBlockPlaceholder");
    }

    @Test
    public void isLocalPlayerRejectsNullNames() {
        assertFalse(this.block.isLocalPlayer(null));
    }

    @Test
    public void isLocalPlayerMatchesTheClientPlayerName() {
        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        minecraft.thePlayer = player;

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            assertTrue(this.block.isLocalPlayer("Alice"));
            assertTrue(this.block.isLocalPlayer("alice"));
            assertFalse(this.block.isLocalPlayer("Bob"));
            assertFalse(this.block.isLocalPlayer(null));

            minecraft.thePlayer = null;
            assertFalse(this.block.isLocalPlayer("Alice"));
        }
    }

    @Test
    public void getDistanceMeasuresFromTheClientPlayer() {
        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        player.posX = 0.5D;
        player.posZ = 0.5D;
        setBoundingBox(player, AxisAlignedBB.getBoundingBox(0.0D, 2.0D, 0.0D, 1.0D, 3.0D, 1.0D));
        minecraft.thePlayer = player;

        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            assertEquals(0.0D, this.block.getDistance(0, 2, 0), 0.0001D);
        }
    }

    @Test
    public void setBlockBoundsShrinksOccupiedStorageOnlyForTheLocalPlayerInRange() {
        this.world.isRemote = true;
        TileEntityShellStorage bottom = new TileEntityShellStorage();
        bottom.setWorldObj(this.world);
        bottom.setPlayerName("Alice");
        bottom.occupied = true;
        bottom.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(bottom);

        TileEntityShellStorage top = new TileEntityShellStorage();
        top.setWorldObj(this.world);
        top.setPlayerName("Alice");
        top.top = true;
        top.pair = bottom;
        when(this.world.getTileEntity(4, 3, 3)).thenReturn(top);

        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        minecraft.thePlayer = player;
        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            player.posX = 1.5D;
            player.posZ = 3.5D;
            setBoundingBox(player, AxisAlignedBB.getBoundingBox(1.5D, 2.0D, 3.5D, 2.5D, 3.0D, 4.5D));
            this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);
            assertEquals(0.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

            player.posX = 5.3D;
            player.posZ = 3.5D;
            setBoundingBox(player, AxisAlignedBB.getBoundingBox(5.3D, 3.0D, 3.5D, 6.3D, 4.0D, 4.5D));
            this.block.setBlockBoundsBasedOnState(this.world, 4, 3, 3);
            assertEquals(0.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

            player.posX = 2.3D;
            player.posZ = 3.5D;
            setBoundingBox(player, AxisAlignedBB.getBoundingBox(2.3D, 2.0D, 3.5D, 3.3D, 3.0D, 4.5D));
            this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);
            assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

            player.posX = 10.3D;
            player.posZ = 3.5D;
            setBoundingBox(player, AxisAlignedBB.getBoundingBox(10.3D, 3.0D, 3.5D, 11.3D, 4.0D, 4.5D));
            this.block.setBlockBoundsBasedOnState(this.world, 4, 3, 3);
            assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void setBlockBoundsLeavesOccupiedStorageFullForAnotherLocalPlayer() {
        this.world.isRemote = true;
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.setPlayerName("Bob");
        storage.occupied = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);

        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        minecraft.thePlayer = player;
        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);

            this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);
            assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void addCollisionBoxesForOccupiedStorageOnClientDependsOnTheLocalPlayer() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(this.world);
        storage.face = 1;
        storage.occupied = true;
        storage.syncing = false;
        storage.setPlayerName("Alice");
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        this.world.isRemote = true;

        Minecraft minecraft = mock(Minecraft.class);
        EntityClientPlayerMP player = mock(EntityClientPlayerMP.class);
        when(player.getCommandSenderName()).thenReturn("Alice");
        minecraft.thePlayer = player;
        try (MockedStatic<Minecraft> mcStatic = Mockito.mockStatic(Minecraft.class)) {
            mcStatic.when(Minecraft::getMinecraft)
                .thenReturn(minecraft);
            AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

            List<Object> localBoxes = new ArrayList<Object>();
            this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, localBoxes, null);
            assertEquals(3, localBoxes.size());

            minecraft.thePlayer = null;
            List<Object> otherBoxes = new ArrayList<Object>();
            this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, otherBoxes, null);
            assertEquals(1, otherBoxes.size());
        } finally {
            this.world.isRemote = false;
        }
    }

    private static void setBoundingBox(Entity entity, AxisAlignedBB box) {
        try {
            Field field = Entity.class.getDeclaredField("boundingBox");
            field.setAccessible(true);
            field.set(entity, box);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to set the entity bounding box", e);
        }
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
    public void damageTypeIsRestoredWhenTheActionThrows() {
        String previous = DamageSource.outOfWorld.damageType;
        try {
            try {
                withDamageType("syncFail", () -> { throw new IllegalStateException("boom"); });
                fail("the action exception must propagate");
            } catch (IllegalStateException e) {
                assertEquals("boom", e.getMessage());
            }
            assertEquals("the shared damage type must be restored", previous, DamageSource.outOfWorld.damageType);
        } finally {
            DamageSource.outOfWorld.damageType = previous;
        }
    }

    @Test
    public void comparatorSignalIsClampedWhenTheRequirementIsBelowFifteenSteps() {
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(10);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(this.world);
        constructor.setPlayerName("Alice");
        constructor.constructionProgress = 5.0F;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(constructor);

        int signal = this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0);
        assertTrue("the signal must stay in the redstone range", signal >= 0 && signal <= 15);
        assertFalse("a tiny requirement must not overflow the signal", signal == Integer.MAX_VALUE);

        constructor.constructionProgress = 20.0F;
        assertEquals(15, this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0));
    }

    @Test
    public void comparatorSignalScalesNormally() {
        when(this.config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(150);

        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(this.world);
        constructor.setPlayerName("Alice");
        constructor.constructionProgress = 75.0F;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(constructor);

        assertEquals(7, this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0));
    }

    @Test
    public void aSpawnEggLatchesAValidEntity() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(treadmill);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemMonsterPlacer(), 1, 90));
        EntityPig pig = new EntityPig(this.world);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        try (MockedStatic<ItemMonsterPlacer> eggs = Mockito.mockStatic(ItemMonsterPlacer.class)) {
            eggs.when(
                () -> ItemMonsterPlacer
                    .spawnCreature(any(World.class), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(pig);

            boolean result = this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(pig, treadmill.latchedEnt);
            assertEquals(pig.getHealth(), treadmill.latchedHealth, 0.0F);
            verify(this.world, times(1)).markBlockForUpdate(10, 64, 10);
        }
    }

    @Test
    public void aSpawnEggThatSpawnsAnInvalidEntityDoesNothing() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(treadmill);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemMonsterPlacer(), 1, 90));
        EntityChicken chicken = new EntityChicken(this.world);
        try (MockedStatic<ItemMonsterPlacer> eggs = Mockito.mockStatic(ItemMonsterPlacer.class)) {
            eggs.when(
                () -> ItemMonsterPlacer
                    .spawnCreature(any(World.class), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(chicken);

            boolean result = this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F);

            assertFalse(result);
            assertNull(treadmill.latchedEnt);
            verify(this.world, never()).markBlockForUpdate(anyInt(), anyInt(), anyInt());
        }
    }

    @Test
    public void getComparatorInputOverrideReturnsZeroForAPlainTileEntity() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(new TileEntity());

        assertEquals(0, this.block.getComparatorInputOverride(this.world, 1, 2, 3, 0));
    }

    @Test
    public void onNeighborBlockChangeWithoutATileEntityDoesNothing() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(null);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, this.block);

        verify(this.world, never()).setBlockToAir(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void setBlockBoundsBasedOnStateKeepsFullBoxForTreadmillPair() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);

        this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);

        assertEquals(0.0F, this.block.getBlockBoundsMinY(), 0.0001F);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
    }

    @Test
    public void onBlockActivatedWithFakePlayerLeavesConstructorUntouched() {
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(this.world);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(constructor);

        assertFalse(this.block.onBlockActivated(this.world, 1, 2, 3, mock(FakePlayer.class), 1, 0.5F, 0.5F, 0.5F));
        assertEquals("", constructor.getPlayerName());
    }

    @Test
    public void onBlockActivatedReturnsFalseForAPlainTileEntity() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(new TileEntity());

        assertFalse(this.block.onBlockActivated(this.world, 1, 2, 3, createPlayer(false), 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void onBlockActivatedIgnoresDualVerticalsThatAreNeitherShellType() {
        TileEntityDualVertical mockDual = mock(TileEntityDualVertical.class);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(mockDual);

        assertFalse(this.block.onBlockActivated(this.world, 1, 2, 3, createPlayer(false), 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void onBlockActivatedTreadmillBackWithoutPairReturnsFalse() {
        TileEntityTreadmill back = createTreadmill(10, 64, 10, 0, true);
        back.pair = null;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(back);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, createPlayer(false), 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void onBlockActivatedTreadmillHandlesNullOrEmptyEntityLists() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        EntityPlayer player = createPlayer(false);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(null);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());
        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void onBlockActivatedTreadmillSkipsUnleashedWrongOwnerAndInvalidEntities() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPlayer player = createPlayer(false);

        EntityPig unleashed = new EntityPig(this.world);
        EntityPig other = new EntityPig(this.world);
        EntityPig leashedToOther = new EntityPig(this.world);
        leashedToOther.setLeashedToEntity(other, false);
        EntityChicken invalid = new EntityChicken(this.world);
        invalid.setLeashedToEntity(player, false);
        List<Object> entities = new ArrayList<Object>();
        entities.add(unleashed);
        entities.add(leashedToOther);
        entities.add(invalid);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(entities);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertNull(front.latchedEnt);
    }

    @Test
    public void onBlockActivatedTreadmillLeashedNonCreativeClearsLeashAndDropsIt() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPlayer player = createPlayer(false);
        EntityPig pig = new EntityPig(this.world);
        pig.setLeashedToEntity(player, false);
        List<Object> entities = new ArrayList<Object>();
        entities.add(pig);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(entities);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(pig, front.latchedEnt);
        assertFalse(pig.getLeashed());
    }

    @Test
    public void onBlockActivatedTreadmillOnRemoteWorldReturnsTrueWithoutLatching() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        EntityPlayer player = createPlayer(false);
        EntityPig pig = new EntityPig(this.world);
        pig.setLeashedToEntity(player, false);
        List<Object> entities = new ArrayList<Object>();
        entities.add(pig);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class))).thenReturn(entities);
        this.world.isRemote = true;
        try {
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
            assertNull(front.latchedEnt);
            assertTrue(pig.getLeashed());
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void onBlockActivatedTreadmillIgnoresNonMonsterPlacerItems() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(mock(ItemStack.class));
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertNull(front.latchedEnt);
    }

    @Test
    public void aSpawnEggWithDamage95LatchesAValidEntity() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(treadmill);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemMonsterPlacer(), 1, 95));
        EntityPig pig = new EntityPig(this.world);
        Sync.treadmillEntityHashMap.put(EntityPig.class, 2);
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());
        try (MockedStatic<ItemMonsterPlacer> eggs = Mockito.mockStatic(ItemMonsterPlacer.class)) {
            eggs.when(
                () -> ItemMonsterPlacer
                    .spawnCreature(any(World.class), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(pig);

            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
            assertEquals(pig, treadmill.latchedEnt);
        }
    }

    @Test
    public void aSpawnEggWithWrongDamageDoesNothing() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(treadmill);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemMonsterPlacer(), 1, 0));
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertNull(treadmill.latchedEnt);
    }

    @Test
    public void aSpawnEggOnRemoteWorldDoesNotSpawn() {
        TileEntityTreadmill treadmill = createTreadmill(10, 64, 10, 0, false);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(treadmill);
        EntityPlayer player = createPlayer(false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemMonsterPlacer(), 1, 90));
        when(this.world.getEntitiesWithinAABB(any(Class.class), any(AxisAlignedBB.class)))
            .thenReturn(new ArrayList<Object>());
        this.world.isRemote = true;
        try {
            assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
            assertNull(treadmill.latchedEnt);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void setBlockBoundsForStorageCoversOccupancyAndPairBranches() {
        TileEntityShellStorage empty = new TileEntityShellStorage();
        empty.setWorldObj(this.world);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(empty);
        this.block.setBlockBoundsBasedOnState(this.world, 1, 2, 3);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

        TileEntityShellStorage occupied = new TileEntityShellStorage();
        occupied.setWorldObj(this.world);
        occupied.occupied = true;
        when(this.world.getTileEntity(2, 2, 3)).thenReturn(occupied);
        this.block.setBlockBoundsBasedOnState(this.world, 2, 2, 3);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

        TileEntityShellStorage orphanTop = new TileEntityShellStorage();
        orphanTop.setWorldObj(this.world);
        orphanTop.top = true;
        when(this.world.getTileEntity(3, 2, 3)).thenReturn(orphanTop);
        this.block.setBlockBoundsBasedOnState(this.world, 3, 2, 3);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

        TileEntityShellStorage bottom = new TileEntityShellStorage();
        bottom.setWorldObj(this.world);
        TileEntityShellStorage top = new TileEntityShellStorage();
        top.setWorldObj(this.world);
        top.top = true;
        top.pair = bottom;
        bottom.pair = top;
        bottom.occupied = true;
        when(this.world.getTileEntity(4, 2, 3)).thenReturn(top);
        this.block.setBlockBoundsBasedOnState(this.world, 4, 2, 3);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);

        bottom.occupied = false;
        when(this.world.getTileEntity(5, 2, 3)).thenReturn(top);
        top.xCoord = 5;
        bottom.xCoord = 5;
        this.block.setBlockBoundsBasedOnState(this.world, 5, 2, 3);
        assertEquals(1.0F, this.block.getBlockBoundsMaxY(), 0.0001F);
    }

    @Test
    public void addCollisionBoxesForTopHalfUsesBottomFaceAndAddsCap() {
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        bottom.setWorldObj(this.world);
        bottom.top = false;
        bottom.face = 3;
        bottom.doorOpen = true;
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        top.setWorldObj(this.world);
        top.top = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(top);
        when(this.world.getTileEntity(1, 1, 3)).thenReturn(bottom);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals("three walls plus the top cap", 4, boxes.size());
    }

    @Test
    public void addCollisionBoxesForOpenConstructorFace2SkipsFrontWall() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.setWorldObj(this.world);
        shell.top = false;
        shell.face = 2;
        shell.doorOpen = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals(3, boxes.size());
    }

    @Test
    public void addCollisionBoxesForTopHalfWithoutPairFallsBackToSolidBox() {
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        top.setWorldObj(this.world);
        top.top = true;
        top.face = 0;
        top.doorOpen = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(top);
        when(this.world.getTileEntity(1, 1, 3)).thenReturn(null);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertEquals(1, boxes.size());
    }

    @Test
    public void addCollisionBoxesForDualVerticalSubclassLeavesNoBoxes() {
        TileEntityDualVertical mockDual = mock(TileEntityDualVertical.class);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(mockDual);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertTrue(boxes.isEmpty());
    }

    @Test
    public void addCollisionBoxesForUnknownTileLeavesNoBoxes() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(new TileEntity());
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);

        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);

        assertTrue(boxes.isEmpty());
    }

    @Test
    public void addCollisionBoxesForOccupiedOrSyncingStorageUsesSolidBox() {
        TileEntityShellStorage occupied = new TileEntityShellStorage();
        occupied.setWorldObj(this.world);
        occupied.occupied = true;
        occupied.syncing = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(occupied);
        List<Object> boxes = new ArrayList<Object>();
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(1.0, 2.0, 3.0, 2.0, 4.0, 4.0);
        this.block.addCollisionBoxesToList(this.world, 1, 2, 3, area, boxes, null);
        assertEquals(1, boxes.size());

        TileEntityShellStorage syncing = new TileEntityShellStorage();
        syncing.setWorldObj(this.world);
        syncing.occupied = false;
        syncing.syncing = true;
        when(this.world.getTileEntity(2, 2, 3)).thenReturn(syncing);
        List<Object> syncingBoxes = new ArrayList<Object>();
        AxisAlignedBB secondArea = AxisAlignedBB.getBoundingBox(2.0, 2.0, 3.0, 3.0, 4.0, 4.0);
        this.block.addCollisionBoxesToList(this.world, 2, 2, 3, secondArea, syncingBoxes, null);
        assertEquals(1, syncingBoxes.size());
    }

    @Test
    public void onNeighborBlockChangeOnClientSkipsPlacerDrop() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);
        this.world.isRemote = true;
        try {
            this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);
            verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
            verify(this.world).setBlockToAir(1, 2, 3);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void onNeighborBlockChangeWithoutPlacerSkipsPlacerDrop() {
        TileEntityShellConstructor shell = new TileEntityShellConstructor();
        shell.top = false;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(shell);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);
        net.minecraft.item.Item current = Sync.itemBlockPlacer;
        try {
            Sync.itemBlockPlacer = null;
            this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);
            verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
            verify(this.world).setBlockToAir(1, 2, 3);
        } finally {
            Sync.itemBlockPlacer = current;
        }
    }

    @Test
    public void onNeighborBlockChangeIgnoresTopHalfOfDifferentClass() {
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        bottom.top = false;
        TileEntityShellStorage top = new TileEntityShellStorage();
        top.top = true;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(bottom);
        when(this.world.getTileEntity(1, 3, 3)).thenReturn(top);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(1, 1, 3)).thenReturn(floor);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, floor);

        verify(this.world).setBlockToAir(1, 2, 3);
        verify(this.world, never()).setBlockToAir(1, 3, 3);
    }

    @Test
    public void onNeighborBlockChangeKeepsTreadmillWithoutTreadmillBelow() {
        TileEntityTreadmill upper = createTreadmill(1, 2, 3, 0, false);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(upper);
        when(this.world.getTileEntity(1, 1, 3)).thenReturn(null);

        this.block.onNeighborBlockChange(this.world, 1, 2, 3, this.block);

        verify(this.world, never()).setBlockToAir(anyInt(), anyInt(), anyInt());
    }

    @Test
    public void breakBlockIgnoresTilesThatAreNeitherShellNorTreadmill() {
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(null);

        this.block.breakBlock(this.world, 1, 2, 3, this.block, 0);

        verify(this.world, never()).playAuxSFX(anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void isSideSolidRejectsUnknownFacingForShelves() {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.face = 4;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);

        assertFalse(this.block.isSideSolid(this.world, 1, 2, 3, ForgeDirection.NORTH));
    }

    @Test
    public void breakBlockTreadmillUsesFacingOffsetsForBothHalves() {
        for (int face = 0; face < 4; face++) {
            for (int backIndex = 0; backIndex < 2; backIndex++) {
                boolean back = backIndex == 1;
                World testWorld = mock(World.class);
                TileEntityTreadmill treadmill = new TileEntityTreadmill();
                treadmill.setWorldObj(testWorld);
                treadmill.xCoord = 10;
                treadmill.yCoord = 64;
                treadmill.zCoord = 10;
                treadmill.face = face;
                treadmill.back = back;
                when(testWorld.getTileEntity(10, 64, 10)).thenReturn(treadmill);

                int expectedX = back ? (face == 1 ? 11 : (face == 3 ? 9 : 10))
                    : (face == 1 ? 9 : (face == 3 ? 11 : 10));
                int expectedZ = back ? (face == 0 ? 9 : (face == 2 ? 11 : 10))
                    : (face == 0 ? 11 : (face == 2 ? 9 : 10));

                this.block.breakBlock(testWorld, 10, 64, 10, this.block, BlockDualVertical.META_TREADMILL);

                verify(testWorld, Mockito.atLeastOnce()).getTileEntity(expectedX, 64, expectedZ);
                verify(testWorld, never()).playAuxSFX(anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
            }
        }
    }

    @Test
    public void breakBlockTreadmillWithUnlinkedPartnerSkipsAuxAndStillDropsFrontPlacer() {
        TileEntityTreadmill front = createTreadmill(10, 64, 10, 0, false);
        TileEntityTreadmill partner = createTreadmill(10, 64, 11, 0, false);
        partner.pair = null;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(front);
        when(this.world.getTileEntity(10, 64, 11)).thenReturn(partner);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_TREADMILL);

        verify(this.world, never()).playAuxSFX(anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
        verify(this.world, never()).setBlockToAir(10, 64, 11);
        verify(this.world, Mockito.times(1)).spawnEntityInWorld(any(EntityItem.class));
    }

    @Test
    public void breakBlockTreadmillWithBackPartnerSkipsDrop() {
        World testWorld = mock(World.class);
        TileEntityTreadmill front = new TileEntityTreadmill();
        front.setWorldObj(testWorld);
        front.xCoord = 20;
        front.yCoord = 64;
        front.zCoord = 10;
        front.face = 0;
        front.back = false;
        TileEntityTreadmill partner = new TileEntityTreadmill();
        partner.setWorldObj(testWorld);
        partner.xCoord = 20;
        partner.yCoord = 64;
        partner.zCoord = 11;
        partner.face = 0;
        partner.back = true;
        front.pair = partner;
        partner.pair = front;
        when(testWorld.getTileEntity(20, 64, 10)).thenReturn(front);
        when(testWorld.getTileEntity(20, 64, 11)).thenReturn(partner);

        this.block.breakBlock(testWorld, 20, 64, 10, this.block, BlockDualVertical.META_TREADMILL);

        verify(testWorld).playAuxSFX(2001, 20, 64, 11, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(testWorld).setBlockToAir(20, 64, 11);
        verify(testWorld, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void removedByPlayerTopHalfWithAStalePartnerClearsTheBottomHalf() {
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
        top.pair = null;
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);

        this.block.removedByPlayer(this.world, createPlayer(false), 10, 65, 10, true);

        verify(this.world).playAuxSFX(2001, 10, 64, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 64, 10);
    }

    @Test
    public void breakBlockTreadmillOnClientSkipsDrop() {
        World testWorld = mock(World.class);
        testWorld.isRemote = true;
        TileEntityTreadmill front = new TileEntityTreadmill();
        front.setWorldObj(testWorld);
        front.xCoord = 21;
        front.yCoord = 64;
        front.zCoord = 10;
        front.face = 0;
        front.back = false;
        TileEntityTreadmill partner = new TileEntityTreadmill();
        partner.setWorldObj(testWorld);
        partner.xCoord = 21;
        partner.yCoord = 64;
        partner.zCoord = 11;
        partner.face = 0;
        partner.back = false;
        front.pair = partner;
        partner.pair = front;
        when(testWorld.getTileEntity(21, 64, 10)).thenReturn(front);
        when(testWorld.getTileEntity(21, 64, 11)).thenReturn(partner);

        this.block.breakBlock(testWorld, 21, 64, 10, this.block, BlockDualVertical.META_TREADMILL);

        verify(testWorld).playAuxSFX(2001, 21, 64, 11, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(testWorld).setBlockToAir(21, 64, 11);
        verify(testWorld, never()).spawnEntityInWorld(any(Entity.class));
    }
}
