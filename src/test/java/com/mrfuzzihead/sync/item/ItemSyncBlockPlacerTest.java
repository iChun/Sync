package com.mrfuzzihead.sync.item;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.mrfuzzihead.sync.common.Sync;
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
