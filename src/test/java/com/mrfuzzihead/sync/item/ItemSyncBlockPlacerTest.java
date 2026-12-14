package com.mrfuzzihead.sync.item;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import ichun.common.core.config.Config;

/**
 * Behavior tests for the shell/treadmill placer item: subtype reporting and the two onItemUse placement flows.
 */
public class ItemSyncBlockPlacerTest {

    private Config previousConfig;

    private net.minecraft.block.Block previousBlock;

    private net.minecraft.item.Item previousPlacer;

    private World world;

    private ItemSyncBlockPlacer item;

    @Before
    public void setUp() {
        this.previousConfig = Sync.config;
        this.previousBlock = Sync.blockDualVertical;
        this.previousPlacer = Sync.itemBlockPlacer;
        Sync.config = mock(Config.class);
        Sync.blockDualVertical = new BlockDualVertical();
        Sync.itemBlockPlacer = new ItemSyncBlockPlacer();
        this.world = mock(World.class);
        this.item = (ItemSyncBlockPlacer) Sync.itemBlockPlacer;
    }

    @After
    public void tearDown() {
        Sync.config = this.previousConfig;
        Sync.blockDualVertical = this.previousBlock;
        Sync.itemBlockPlacer = this.previousPlacer;
    }

    private EntityPlayer createPlayer(float yaw) {
        EntityPlayer player = mock(EntityPlayer.class);
        player.rotationYaw = yaw;
        when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(true);
        return player;
    }

    private Block createReplaceableTarget() {
        Block target = mock(Block.class);
        when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(true);
        return target;
    }

    private void allowPlacement() {
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenReturn(true);
        when(this.world.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenReturn(true);
    }

    @Test
    public void itemLimitsAndSubtypeFlags() {
        assertEquals(1, this.item.getItemStackLimit());
        assertTrue(this.item.getHasSubtypes());
        assertEquals(0, this.item.getMaxDamage());
    }

    @Test
    public void unlocalizedNameReflectsShellVariant() {
        assertEquals("item.Sync_ShellConstructor", this.item.getUnlocalizedName(new ItemStack(this.item, 1, 0)));
        assertEquals("item.Sync_ShellStorage", this.item.getUnlocalizedName(new ItemStack(this.item, 1, 1)));
        assertEquals("item.Sync_Treadmill", this.item.getUnlocalizedName(new ItemStack(this.item, 1, 2)));
        assertEquals(
            "unknown damage falls back to the constructor",
            "item.Sync_ShellConstructor",
            this.item.getUnlocalizedName(new ItemStack(this.item, 1, 9)));
    }

    @Test
    public void getSubItemsListsAllThreeVariants() {
        List<ItemStack> stacks = new ArrayList<ItemStack>();

        this.item.getSubItems(this.item, null, stacks);

        assertEquals(3, stacks.size());
        for (int i = 0; i < stacks.size(); i++) {
            assertEquals(
                this.item,
                stacks.get(i)
                    .getItem());
            assertEquals(1, stacks.get(i).stackSize);
            assertEquals(
                i,
                stacks.get(i)
                    .getItemDamage());
        }
    }

    @Test
    public void registerIconsUsesThePlacerTexture() {
        IIconRegister register = mock(IIconRegister.class);

        this.item.registerIcons(register);

        verify(register).registerIcon("sync:shellConstructorPlacer");
    }

    @Test
    public void onItemUsePlacesTreadmillPairWithFacingFromPlayer() {
        ItemStack stack = new ItemStack(this.item, 1, 2);
        EntityPlayer player = createPlayer(0.0F);
        Block target = mock(Block.class);
        when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        allowPlacement();
        TileEntityTreadmill front = new TileEntityTreadmill();
        TileEntityTreadmill back = new TileEntityTreadmill();
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(front);
        when(this.world.getTileEntity(10, 65, 11)).thenReturn(back);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals("placing consumes the single item", 0, stack.stackSize);
        verify(this.world).setBlock(10, 65, 10, Sync.blockDualVertical, 2, 3);
        verify(this.world).setBlock(10, 65, 11, Sync.blockDualVertical, 2, 3);
        verify(this.world)
            .playSoundEffect(anyDouble(), anyDouble(), anyDouble(), any(String.class), anyFloat(), anyFloat());
        assertEquals(back, front.pair);
        assertEquals(front, back.pair);
        assertFalse(front.back);
        assertTrue(back.back);
        assertEquals(0, front.face);
        assertEquals(0, back.face);
    }

    @Test
    public void onItemUseSkipsTreadmillPlacementWhenSpaceIsOccupied() {
        ItemStack stack = new ItemStack(this.item, 1, 2);
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        allowPlacement();
        TileEntityTreadmill blocking = new TileEntityTreadmill();
        when(this.world.getTileEntity(10, 63, 10)).thenReturn(blocking);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals("nothing is consumed when placement fails", 1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUsePlacesVerticalShellPair() {
        ItemStack stack = new ItemStack(this.item, 1, 0);
        EntityPlayer player = createPlayer(90.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(true);
        when(this.world.getBlock(10, 63, 10)).thenReturn(floor);
        allowPlacement();
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(0, stack.stackSize);
        verify(this.world).setBlock(10, 64, 10, Sync.blockDualVertical, 0, 3);
        verify(this.world).setBlock(10, 65, 10, Sync.blockDualVertical, 0, 3);
        assertEquals(top, bottom.pair);
        assertEquals(bottom, top.pair);
        assertFalse(bottom.top);
        assertTrue(top.top);
        assertEquals(1, bottom.face);
        assertEquals(1, top.face);
    }

    @Test
    public void onItemUseRequiresOpaqueFloorUnderneath() {
        ItemStack stack = new ItemStack(this.item, 1, 1);
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(false);
        when(this.world.getBlock(10, 63, 10)).thenReturn(floor);
        when(this.world.getBlock(10, 62, 10)).thenReturn(floor);
        allowPlacement();

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseRetriesOneBlockDownWhenTopPlacementIsBlocked() {
        ItemStack stack = new ItemStack(this.item, 1, 1);
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(true);
        when(this.world.getBlock(10, 63, 10)).thenReturn(floor);
        when(this.world.getBlock(10, 62, 10)).thenReturn(floor);
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenAnswer(
                    invocation -> Boolean.valueOf(
                        invocation.getArgument(2)
                            .equals(Integer.valueOf(63))
                            || invocation.getArgument(2)
                                .equals(Integer.valueOf(64))));
        when(this.world.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenReturn(true);
        TileEntityShellConstructor bottom = new TileEntityShellConstructor();
        TileEntityShellConstructor top = new TileEntityShellConstructor();
        when(this.world.getTileEntity(10, 63, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(top);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(0, stack.stackSize);
        verify(this.world).setBlock(10, 63, 10, Sync.blockDualVertical, 1, 3);
        verify(this.world).setBlock(10, 64, 10, Sync.blockDualVertical, 1, 3);
    }

    @Test
    public void onItemUseRespectsCanPlayerEdit() {
        ItemStack stack = new ItemStack(this.item, 1, 0);
        EntityPlayer player = createPlayer(0.0F);
        when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(false);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        allowPlacement();

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseTreatsThinSnowAsTopFaceHit() {
        ItemStack stack = new ItemStack(this.item, 1, 0);
        EntityPlayer player = createPlayer(0.0F);
        when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(Blocks.snow_layer);
        when(this.world.getBlockMetadata(10, 64, 10)).thenReturn(0);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 0, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        verify(player).canPlayerEdit(10, 64, 10, 1, stack);
    }

    @Test
    public void onItemUseWithLayeredSnowFallsThroughToReplaceableCheck() {
        ItemStack stack = new ItemStack(this.item, 1, 0);
        EntityPlayer player = createPlayer(0.0F);
        when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(Blocks.snow_layer);
        when(this.world.getBlockMetadata(10, 64, 10)).thenReturn(1);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        verify(player).canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class));
    }

    @Test
    public void onItemUseLeavesTheFaceAloneForAReplaceableBlock() {
        // Real Blocks.* entries are null in a headless JVM (Blocks.<clinit> reads an empty block registry), so the
        // replaceable branch is pinned with a mocked block instead of Blocks.vine/tallgrass/deadbush.
        World localWorld = mock(World.class);
        Block replaceable = mock(Block.class);
        when(replaceable.isReplaceable(localWorld, 10, 64, 10)).thenReturn(true);
        when(localWorld.getBlock(10, 64, 10)).thenReturn(replaceable);
        ItemStack stack = new ItemStack(this.item, 1, 0);
        EntityPlayer player = createPlayer(0.0F);
        when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(false);

        boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 3, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        verify(replaceable).isReplaceable(localWorld, 10, 64, 10);
        verify(player).canPlayerEdit(10, 64, 10, 3, stack);
    }

    @Test
    public void onItemUseLeavesTheFaceAloneForVineTallGrassAndDeadBush() throws Exception {
        String[] blockFields = { "vine", "tallgrass", "deadbush" };
        for (String blockField : blockFields) {
            World localWorld = mock(World.class);
            Block special;
            if ("tallgrass".equals(blockField)) {
                special = mock(net.minecraft.block.BlockTallGrass.class);
            } else if ("deadbush".equals(blockField)) {
                special = mock(net.minecraft.block.BlockDeadBush.class);
            } else {
                special = mock(Block.class);
            }
            Field field = Blocks.class.getField(blockField);
            field.setAccessible(true);
            Field modifiers = Field.class.getDeclaredField("modifiers");
            modifiers.setAccessible(true);
            modifiers.setInt(field, field.getModifiers() & ~Modifier.FINAL);
            Block previous = (Block) field.get(null);
            field.set(null, special);
            try {
                when(localWorld.getBlock(10, 64, 10)).thenReturn(special);
                ItemStack stack = new ItemStack(this.item, 1, 0);
                EntityPlayer player = createPlayer(0.0F);
                when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class)))
                    .thenReturn(false);

                boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 3, 0.5F, 0.5F, 0.5F);

                assertFalse(result);
                verify(player).canPlayerEdit(10, 64, 10, 3, stack);
            } finally {
                field.set(null, previous);
            }
        }
    }

    @Test
    public void onItemUseAdjustsPlacementCoordinatesForEveryFace() {
        int[][] expectedCoordinates = { { 10, 63, 10 }, { 10, 65, 10 }, { 10, 64, 9 }, { 10, 64, 11 }, { 9, 64, 10 },
            { 11, 64, 10 } };

        for (int face = 0; face < expectedCoordinates.length; face++) {
            World localWorld = mock(World.class);
            Block target = mock(Block.class);
            when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            ItemStack stack = new ItemStack(this.item, 1, 0);
            EntityPlayer player = createPlayer(0.0F);
            when(player.canPlayerEdit(anyInt(), anyInt(), anyInt(), anyInt(), any(ItemStack.class))).thenReturn(false);

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, face, 0.5F, 0.5F, 0.5F);

            assertFalse(result);
            verify(player).canPlayerEdit(
                expectedCoordinates[face][0],
                expectedCoordinates[face][1],
                expectedCoordinates[face][2],
                face,
                stack);
        }
    }

    @Test
    public void onItemUsePlacesTreadmillPairForEveryFacing() {
        float[] yaws = { 0.0F, 90.0F, 180.0F, 270.0F };
        int[][] partnerOffsets = { { 10, 11 }, { 9, 10 }, { 10, 9 }, { 11, 10 } };

        for (int facing = 0; facing < yaws.length; facing++) {
            ItemStack stack = new ItemStack(this.item, 1, 2);
            EntityPlayer player = createPlayer(yaws[facing]);
            Block target = mock(Block.class);
            when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
            World localWorld = mock(World.class);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            when(
                localWorld.canPlaceEntityOnSide(
                    any(Block.class),
                    anyInt(),
                    anyInt(),
                    anyInt(),
                    anyBoolean(),
                    anyInt(),
                    isNull(),
                    any(ItemStack.class))).thenReturn(true);
            when(localWorld.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt()))
                .thenReturn(true);
            int partnerX = partnerOffsets[facing][0];
            int partnerZ = partnerOffsets[facing][1];
            TileEntityTreadmill front = new TileEntityTreadmill();
            TileEntityTreadmill back = new TileEntityTreadmill();
            when(localWorld.getTileEntity(10, 65, 10)).thenReturn(front);
            when(localWorld.getTileEntity(partnerX, 65, partnerZ)).thenReturn(back);

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(0, stack.stackSize);
            verify(localWorld).setBlock(10, 65, 10, Sync.blockDualVertical, 2, 3);
            verify(localWorld).setBlock(partnerX, 65, partnerZ, Sync.blockDualVertical, 2, 3);
            assertEquals(facing, front.face);
            assertEquals(facing, back.face);
        }
    }

    @Test
    public void onItemUseSkipsTreadmillWhenPartnerFloorIsOccupied() {
        ItemStack stack = new ItemStack(this.item, 1, 2);
        EntityPlayer player = createPlayer(0.0F);
        Block target = mock(Block.class);
        when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        allowPlacement();
        when(this.world.getTileEntity(10, 64, 11)).thenReturn(new TileEntityTreadmill());

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseSkipsTreadmillWhenCanPlaceRejectsFirstSite() {
        ItemStack stack = new ItemStack(this.item, 1, 2);
        EntityPlayer player = createPlayer(0.0F);
        Block target = mock(Block.class);
        when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenReturn(false);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseSkipsTreadmillWhenCanPlaceRejectsPartnerSite() {
        ItemStack stack = new ItemStack(this.item, 1, 2);
        EntityPlayer player = createPlayer(0.0F);
        Block target = mock(Block.class);
        when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenAnswer(
                    invocation -> Boolean.valueOf(
                        invocation.getArgument(3)
                            .equals(Integer.valueOf(10))));
        when(this.world.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenReturn(true);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseStopsTreadmillWhenEitherSetBlockFails() {
        for (boolean firstSucceeds : new boolean[] { false, true }) {
            ItemStack stack = new ItemStack(this.item, 1, 2);
            EntityPlayer player = createPlayer(0.0F);
            Block target = mock(Block.class);
            when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
            World localWorld = mock(World.class);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            when(
                localWorld.canPlaceEntityOnSide(
                    any(Block.class),
                    anyInt(),
                    anyInt(),
                    anyInt(),
                    anyBoolean(),
                    anyInt(),
                    isNull(),
                    any(ItemStack.class))).thenReturn(true);
            when(localWorld.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenAnswer(
                invocation -> Boolean.valueOf(
                    firstSucceeds ? invocation.getArgument(2)
                        .equals(Integer.valueOf(10))
                        : !invocation.getArgument(2)
                            .equals(Integer.valueOf(10))));

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(1, stack.stackSize);
        }
    }

    @Test
    public void onItemUseSkipsTreadmillSetupWhenEitherHalfIsNotATreadmill() {
        for (int variant = 0; variant < 2; variant++) {
            ItemStack stack = new ItemStack(this.item, 1, 2);
            EntityPlayer player = createPlayer(0.0F);
            Block target = mock(Block.class);
            when(target.isReplaceable(any(IBlockAccess.class), anyInt(), anyInt(), anyInt())).thenReturn(false);
            World localWorld = mock(World.class);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            when(
                localWorld.canPlaceEntityOnSide(
                    any(Block.class),
                    anyInt(),
                    anyInt(),
                    anyInt(),
                    anyBoolean(),
                    anyInt(),
                    isNull(),
                    any(ItemStack.class))).thenReturn(true);
            when(localWorld.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt()))
                .thenReturn(true);
            TileEntityTreadmill front = new TileEntityTreadmill();
            if (variant == 0) {
                when(localWorld.getTileEntity(10, 65, 10)).thenReturn(new TileEntity());
            } else {
                when(localWorld.getTileEntity(10, 65, 10)).thenReturn(front);
                when(localWorld.getTileEntity(10, 65, 11)).thenReturn(new TileEntity());
            }

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(0, stack.stackSize);
            assertNull(front.pair);
        }
    }

    @Test
    public void onItemUseStopsShellPlacementWhenCanPlaceRejectsBothSites() {
        ItemStack stack = new ItemStack(this.item, 1, 1);
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(true);
        when(this.world.getBlock(10, 63, 10)).thenReturn(floor);
        when(this.world.getBlock(10, 62, 10)).thenReturn(floor);
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenReturn(false);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseStopsShellPlacementWhenRetryTopSiteIsBlocked() {
        ItemStack stack = new ItemStack(this.item, 1, 1);
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        Block floor = mock(Block.class);
        when(floor.isOpaqueCube()).thenReturn(true);
        when(this.world.getBlock(10, 63, 10)).thenReturn(floor);
        when(this.world.getBlock(10, 62, 10)).thenReturn(floor);
        when(
            this.world.canPlaceEntityOnSide(
                any(Block.class),
                anyInt(),
                anyInt(),
                anyInt(),
                anyBoolean(),
                anyInt(),
                isNull(),
                any(ItemStack.class))).thenAnswer(
                    invocation -> Boolean.valueOf(
                        invocation.getArgument(2)
                            .equals(Integer.valueOf(63))));
        when(this.world.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenReturn(true);

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertTrue(result);
        assertEquals(1, stack.stackSize);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }

    @Test
    public void onItemUseStopsShellWhenEitherSetBlockFails() {
        for (boolean firstSucceeds : new boolean[] { false, true }) {
            ItemStack stack = new ItemStack(this.item, 1, 1);
            EntityPlayer player = createPlayer(0.0F);
            Block target = createReplaceableTarget();
            World localWorld = mock(World.class);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            Block floor = mock(Block.class);
            when(floor.isOpaqueCube()).thenReturn(true);
            when(localWorld.getBlock(10, 63, 10)).thenReturn(floor);
            when(localWorld.getBlock(10, 62, 10)).thenReturn(floor);
            when(
                localWorld.canPlaceEntityOnSide(
                    any(Block.class),
                    anyInt(),
                    anyInt(),
                    anyInt(),
                    anyBoolean(),
                    anyInt(),
                    isNull(),
                    any(ItemStack.class))).thenReturn(true);
            when(localWorld.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt())).thenAnswer(
                invocation -> Boolean.valueOf(
                    firstSucceeds ? invocation.getArgument(1)
                        .equals(Integer.valueOf(64))
                        : !invocation.getArgument(1)
                            .equals(Integer.valueOf(64))));

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(1, stack.stackSize);
        }
    }

    @Test
    public void onItemUseSkipsShellSetupWhenEitherHalfIsNotADualVertical() {
        for (int variant = 0; variant < 2; variant++) {
            ItemStack stack = new ItemStack(this.item, 1, 1);
            EntityPlayer player = createPlayer(0.0F);
            Block target = createReplaceableTarget();
            World localWorld = mock(World.class);
            when(localWorld.getBlock(10, 64, 10)).thenReturn(target);
            Block floor = mock(Block.class);
            when(floor.isOpaqueCube()).thenReturn(true);
            when(localWorld.getBlock(10, 63, 10)).thenReturn(floor);
            when(
                localWorld.canPlaceEntityOnSide(
                    any(Block.class),
                    anyInt(),
                    anyInt(),
                    anyInt(),
                    anyBoolean(),
                    anyInt(),
                    isNull(),
                    any(ItemStack.class))).thenReturn(true);
            when(localWorld.setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt()))
                .thenReturn(true);
            TileEntityShellConstructor bottom = new TileEntityShellConstructor();
            if (variant == 0) {
                when(localWorld.getTileEntity(10, 64, 10)).thenReturn(new TileEntity());
            } else {
                when(localWorld.getTileEntity(10, 64, 10)).thenReturn(bottom);
                when(localWorld.getTileEntity(10, 65, 10)).thenReturn(new TileEntity());
            }

            boolean result = this.item.onItemUse(stack, player, localWorld, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

            assertTrue(result);
            assertEquals(0, stack.stackSize);
            assertNull(bottom.pair);
        }
    }

    @Test
    public void onItemUseRefusesEmptyStack() {
        ItemStack stack = new ItemStack(this.item, 1, 0);
        stack.stackSize = 0;
        EntityPlayer player = createPlayer(0.0F);
        Block target = createReplaceableTarget();
        when(this.world.getBlock(10, 64, 10)).thenReturn(target);
        allowPlacement();

        boolean result = this.item.onItemUse(stack, player, this.world, 10, 64, 10, 1, 0.5F, 0.5F, 0.5F);

        assertFalse(result);
        verify(this.world, never()).setBlock(anyInt(), anyInt(), anyInt(), any(Block.class), anyInt(), anyInt());
    }
}
