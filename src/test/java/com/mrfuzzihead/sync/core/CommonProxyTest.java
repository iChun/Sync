package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.TreeSet;

import net.minecraft.item.ItemStack;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.creativetab.CreativeTabSync;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.packet.PacketShellList;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
import com.mrfuzzihead.sync.common.packet.PacketSyncConfirm;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.ChannelHandler;

/**
 * Exercises {@link CommonProxy#initMod()}. The Forge registry, the crafting manager and the FML network registry all
 * need a live Loader/LaunchClassLoader, so the registry statics are mocked here; that keeps the assertions focused on
 * the arguments Sync actually passes (names, classes, recipe shapes, packet channel).
 */
public class CommonProxyTest {

    private MockedStatic<GameRegistry> gameRegistry;
    private MockedStatic<ChannelHandler> channelHandler;
    private EnumMap<Side, FMLEmbeddedChannel> channels;

    @Before
    public void setUp() {
        gameRegistry = Mockito.mockStatic(GameRegistry.class);
        channelHandler = Mockito.mockStatic(ChannelHandler.class);

        channels = new EnumMap<>(Side.class);
        channels.put(Side.CLIENT, mock(FMLEmbeddedChannel.class));
        channels.put(Side.SERVER, mock(FMLEmbeddedChannel.class));

        channelHandler.when(() -> ChannelHandler.getChannelHandlers(eq("Sync"), any(Class[].class)))
            .thenReturn(channels);
    }

    @After
    public void tearDown() {
        channelHandler.close();
        gameRegistry.close();

        Sync.creativeTabSync = null;
        Sync.blockDualVertical = null;
        Sync.itemBlockPlacer = null;
        Sync.itemSyncCore = null;
        Sync.channels = null;
    }

    private void initMod() {
        new CommonProxy().initMod();
    }

    @Test
    public void registersCreativeTabBlockAndItems() {
        initMod();

        assertNotNull(Sync.creativeTabSync);
        assertTrue(Sync.creativeTabSync instanceof CreativeTabSync);
        assertEquals("sync", Sync.creativeTabSync.getTabLabel());

        assertNotNull(Sync.blockDualVertical);
        assertTrue(
            Sync.blockDualVertical.getUnlocalizedName()
                .contains("Sync_ShellConstructor"));
        assertEquals(7, Sync.blockDualVertical.getLightValue());
        assertEquals(2.0F, Sync.blockDualVertical.getBlockHardness(null, 0, 0, 0), 0.0F);

        assertNotNull(Sync.itemBlockPlacer);
        assertTrue(
            Sync.itemBlockPlacer.getUnlocalizedName()
                .contains("Sync_BlockPlacer"));
        assertTrue(Sync.itemBlockPlacer.getHasSubtypes());

        assertNotNull(Sync.itemSyncCore);
        assertTrue(
            Sync.itemSyncCore.getUnlocalizedName()
                .contains("Sync_SyncCore"));

        assertSame(Sync.creativeTabSync, Sync.itemBlockPlacer.getCreativeTab());
        assertSame(Sync.creativeTabSync, Sync.itemSyncCore.getCreativeTab());
    }

    @Test
    public void registersBlockAndItemsWithModNames() {
        initMod();

        gameRegistry.verify(() -> GameRegistry.registerBlock(Sync.blockDualVertical, "Sync_ShellConstructor"));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemBlockPlacer, "Sync_BlockPlacer"));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemSyncCore, "Sync_ItemPlaceholder"));
    }

    @Test
    public void registersTheThreeDualVerticalTileEntities() {
        initMod();

        gameRegistry
            .verify(() -> GameRegistry.registerTileEntity(TileEntityShellConstructor.class, "Sync_TEShellConstructor"));
        gameRegistry.verify(() -> GameRegistry.registerTileEntity(TileEntityShellStorage.class, "Sync_TEShellStorage"));
        gameRegistry.verify(() -> GameRegistry.registerTileEntity(TileEntityTreadmill.class, "Sync_TETreadmill"));
    }

    @Test
    public void registersThreeBlockPlacerRecipesWithDistinctMetadata() {
        initMod();

        ArgumentCaptor<ItemStack> outputs = ArgumentCaptor.forClass(ItemStack.class);
        gameRegistry.verify(() -> GameRegistry.addRecipe(outputs.capture(), any(Object[].class)), times(3));

        List<ItemStack> results = outputs.getAllValues();
        assertEquals(3, results.size());

        TreeSet<Integer> metadata = new TreeSet<>();
        for (ItemStack stack : results) {
            assertSame("every recipe must output the block placer", Sync.itemBlockPlacer, stack.getItem());
            assertEquals(1, stack.stackSize);
            metadata.add(stack.getItemDamage());
        }

        assertEquals("the recipe damages are a save format", new TreeSet<>(Arrays.asList(0, 1, 2)), metadata);
        assertEquals(
            new TreeSet<>(
                Arrays.asList(
                    BlockDualVertical.META_SHELL_CONSTRUCTOR,
                    BlockDualVertical.META_SHELL_STORAGE,
                    BlockDualVertical.META_TREADMILL)),
            metadata);
    }

    @Test
    public void recipesUseTheExpectedIngredientKeysAndTheSyncCore() {
        initMod();

        ArgumentCaptor<Object[]> ingredients = ArgumentCaptor.forClass(Object[].class);
        gameRegistry.verify(() -> GameRegistry.addRecipe(any(ItemStack.class), ingredients.capture()), times(3));

        List<Object[]> recipes = ingredients.getAllValues();

        assertEquals(new TreeSet<>(Arrays.asList('O', 'C', 'G', 'R')), keysOf(recipes.get(0)));
        assertEquals(new TreeSet<>(Arrays.asList('O', 'C', 'G', 'R', 'I', 'P')), keysOf(recipes.get(1)));
        assertEquals(new TreeSet<>(Arrays.asList('O', 'C', 'D', 'I', 'R')), keysOf(recipes.get(2)));

        assertSame(
            "the shell constructor recipe must consume the Sync core",
            Sync.itemSyncCore,
            ingredientFor(recipes.get(0), 'C'));
        assertSame(
            "the shell storage recipe must consume the Sync core",
            Sync.itemSyncCore,
            ingredientFor(recipes.get(1), 'C'));
    }

    @Test
    public void registersChannelHandlerWithAllTwelvePackets() {
        initMod();

        assertNotNull(Sync.channels);
        assertEquals(2, Sync.channels.size());
        assertSame(channels, Sync.channels);

        channelHandler.verify(
            () -> ChannelHandler.getChannelHandlers(
                "Sync",
                new Class[] { PacketSyncRequest.class, PacketZoomCamera.class, PacketPlayerDeath.class,
                    PacketUpdatePlayerOnZoomFinish.class, PacketPlayerEnterStorage.class, PacketShellDeath.class,
                    PacketSession.class, PacketClearShellList.class, PacketShellState.class, PacketNBT.class,
                    PacketShellList.class, PacketSyncConfirm.class }));
    }

    /**
     * ARCH-7: the packet discriminator id on the wire is the index of the class in the array passed to
     * {@code ChannelHandler.getChannelHandlers}. This pins the exact order so that reordering or inserting a packet
     * fails the build instead of silently renumbering the protocol for existing clients and worlds.
     */
    @Test
    public void packetDiscriminatorOrderIsFrozen() {
        List<Class<?>[]> captured = new ArrayList<>();
        channelHandler.when(() -> ChannelHandler.getChannelHandlers(any(String.class), any(Class[].class)))
            .thenAnswer(invocation -> {
                // A varargs parameter arrives as separate arguments; the raw array is what encodes the ids.
                captured.add((Class<?>[]) invocation.getRawArguments()[1]);
                return channels;
            });

        initMod();

        assertEquals(1, captured.size());
        assertArrayEquals(
            "packet ids are array positions; append new packets, never insert or reorder",
            new Class[] { PacketSyncRequest.class, PacketZoomCamera.class, PacketPlayerDeath.class,
                PacketUpdatePlayerOnZoomFinish.class, PacketPlayerEnterStorage.class, PacketShellDeath.class,
                PacketSession.class, PacketClearShellList.class, PacketShellState.class, PacketNBT.class,
                PacketShellList.class, PacketSyncConfirm.class },
            captured.get(0));
    }

    @Test
    public void networkChannelNameIsFrozen() {
        List<String> names = new ArrayList<>();
        channelHandler.when(() -> ChannelHandler.getChannelHandlers(any(String.class), any(Class[].class)))
            .thenAnswer(invocation -> {
                names.add(invocation.getArgument(0));
                return channels;
            });

        initMod();

        assertEquals(1, names.size());
        assertEquals("Sync", names.get(0));
        assertEquals("Sync", CommonProxy.NETWORK_CHANNEL);
    }

    /**
     * ARCH-8: renaming any of these values orphans existing worlds and breaks Forge's registry lookups.
     */
    @Test
    public void registryNamesAreFrozen() {
        assertEquals("Sync_ShellConstructor", CommonProxy.BLOCK_NAME);
        assertEquals("Sync_BlockPlacer", CommonProxy.ITEM_BLOCK_PLACER);
        assertEquals("Sync_ItemPlaceholder", CommonProxy.ITEM_PLACEHOLDER);
        assertEquals("Sync_TEShellConstructor", CommonProxy.TE_SHELL_CONSTRUCTOR);
        assertEquals("Sync_TEShellStorage", CommonProxy.TE_SHELL_STORAGE);
        assertEquals("Sync_TETreadmill", CommonProxy.TE_TREADMILL);
        assertEquals("Sync", CommonProxy.NETWORK_CHANNEL);
    }

    @Test
    public void registrationUsesTheConstants() {
        initMod();

        gameRegistry.verify(() -> GameRegistry.registerBlock(Sync.blockDualVertical, CommonProxy.BLOCK_NAME));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemBlockPlacer, CommonProxy.ITEM_BLOCK_PLACER));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemSyncCore, CommonProxy.ITEM_PLACEHOLDER));
        gameRegistry.verify(
            () -> GameRegistry.registerTileEntity(TileEntityShellConstructor.class, CommonProxy.TE_SHELL_CONSTRUCTOR));
        gameRegistry
            .verify(() -> GameRegistry.registerTileEntity(TileEntityShellStorage.class, CommonProxy.TE_SHELL_STORAGE));
        gameRegistry.verify(() -> GameRegistry.registerTileEntity(TileEntityTreadmill.class, CommonProxy.TE_TREADMILL));
    }

    @Test
    public void initTickHandlersIsANoOpOnTheServer() {
        CommonProxy proxy = new CommonProxy();
        proxy.initTickHandlers();

        assertEquals(null, proxy.tickHandlerClient);
    }

    private static TreeSet<Character> keysOf(Object[] recipe) {
        TreeSet<Character> keys = new TreeSet<>();
        for (int i = 0; i < recipe.length; i++) {
            if (recipe[i] instanceof Character) {
                keys.add((Character) recipe[i]);
                i++;
            }
        }
        return keys;
    }

    private static Object ingredientFor(Object[] recipe, char key) {
        for (int i = 0; i < recipe.length; i++) {
            if (recipe[i] instanceof Character && ((Character) recipe[i]).charValue() == key) {
                return recipe[i + 1];
            }
        }
        return null;
    }
}
