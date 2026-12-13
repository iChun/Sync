package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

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

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.creativetab.CreativeTabSync;
import com.mrfuzzihead.sync.common.packet.PacketClearShellList;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.packet.PacketShellState;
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
        Sync.itemPlaceholder = null;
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

        assertNotNull(Sync.itemPlaceholder);
        assertTrue(
            Sync.itemPlaceholder.getUnlocalizedName()
                .contains("Sync_SyncCore"));

        assertSame(Sync.creativeTabSync, Sync.itemBlockPlacer.getCreativeTab());
        assertSame(Sync.creativeTabSync, Sync.itemPlaceholder.getCreativeTab());
    }

    @Test
    public void registersBlockAndItemsWithModNames() {
        initMod();

        gameRegistry.verify(() -> GameRegistry.registerBlock(Sync.blockDualVertical, "Sync_ShellConstructor"));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemBlockPlacer, "Sync_BlockPlacer"));
        gameRegistry.verify(() -> GameRegistry.registerItem(Sync.itemPlaceholder, "Sync_ItemPlaceholder"));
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

        assertEquals(new TreeSet<>(Arrays.asList(0, 1, 2)), metadata);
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
            Sync.itemPlaceholder,
            ingredientFor(recipes.get(0), 'C'));
        assertSame(
            "the shell storage recipe must consume the Sync core",
            Sync.itemPlaceholder,
            ingredientFor(recipes.get(1), 'C'));
    }

    @Test
    public void registersChannelHandlerWithAllTenPackets() {
        initMod();

        assertNotNull(Sync.channels);
        assertEquals(2, Sync.channels.size());
        assertSame(channels, Sync.channels);

        channelHandler.verify(
            () -> ChannelHandler.getChannelHandlers(
                "Sync",
                new Class[] { PacketSyncRequest.class, PacketZoomCamera.class, PacketPlayerDeath.class,
                    PacketUpdatePlayerOnZoomFinish.class, PacketPlayerEnterStorage.class, PacketShellDeath.class,
                    PacketSession.class, PacketClearShellList.class, PacketShellState.class, PacketNBT.class }));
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
