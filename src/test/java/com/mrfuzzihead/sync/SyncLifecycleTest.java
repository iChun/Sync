package com.mrfuzzihead.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.MinecraftForge;

import org.apache.logging.log4j.Logger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.google.common.collect.ImmutableList;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.core.CommandSync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInterModComms;
import cpw.mods.fml.common.event.FMLInterModComms.IMCEvent;
import cpw.mods.fml.common.event.FMLInterModComms.IMCMessage;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import ichun.client.keybind.KeyBind;
import ichun.common.core.config.Config;
import ichun.common.core.config.ConfigHandler;
import ichun.common.core.updateChecker.ModVersionChecker;
import ichun.common.iChunUtil;

/**
 * Lifecycle coverage for {@link Sync}: the hardcore-mode session mapping written by {@code serverStarted}, the
 * shutdown teardown and the IMC treadmill validation.
 * <p>
 * The mode mapping lives in {@code Sync.applySessionHardMode(Config)} precisely so it can be tested here: the
 * {@code mapHardmodeRecipe()} tail needs {@code CraftingManager}, whose static initializer builds the vanilla recipes
 * and cannot run without FML's item registry.
 */
public class SyncLifecycleTest {

    private MockedStatic<DimensionManager> dimensionManager;

    private Config config;
    private Config originalConfig;
    private Logger originalLogger;
    private CommonProxy originalProxy;
    private Item originalItemBlockPlacer;
    private Item originalItemSyncCore;
    private HashMap<Class<? extends net.minecraft.entity.EntityLiving>, Integer> originalTreadmillMap;
    private boolean originalHasMorphMod;
    private boolean originalHasCoFHCore;

    @Before
    public void setUp() {
        originalConfig = Sync.config;
        originalLogger = Sync.logger;
        originalProxy = Sync.proxy;
        originalItemBlockPlacer = Sync.itemBlockPlacer;
        originalItemSyncCore = Sync.itemSyncCore;
        originalTreadmillMap = new HashMap<>(Sync.treadmillEntityHashMap);
        originalHasMorphMod = Sync.hasMorphMod;
        originalHasCoFHCore = Sync.hasCoFHCore;

        dimensionManager = Mockito.mockStatic(DimensionManager.class);

        config = mock(Config.class);
        Sync.config = config;
        Sync.logger = mock(Logger.class);

        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        ChunkLoadHandler.shellTickets.clear();
        ServerTaskQueue.clear();
    }

    @After
    public void tearDown() {
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        ChunkLoadHandler.shellTickets.clear();
        ServerTaskQueue.clear();
        ShellHandler.setRegistryData(null);

        Sync.config = originalConfig;
        Sync.logger = originalLogger;
        Sync.proxy = originalProxy;
        Sync.itemBlockPlacer = originalItemBlockPlacer;
        Sync.itemSyncCore = originalItemSyncCore;
        Sync.treadmillEntityHashMap.clear();
        Sync.treadmillEntityHashMap.putAll(originalTreadmillMap);
        Sync.hasMorphMod = originalHasMorphMod;
        Sync.hasCoFHCore = originalHasCoFHCore;

        dimensionManager.close();
    }

    @Test
    public void onConfigChangeAcceptsTheChange() {
        assertTrue(new Sync().onConfigChange(config, null));
    }

    @Test
    public void serverStartingRegistersTheSyncCommand() {
        FMLServerStartingEvent event = mock(FMLServerStartingEvent.class);

        new Sync().serverStarting(event);

        verify(event).registerServerCommand(any(CommandSync.class));
    }

    // ------------------------------------------------------------------ serverStarted

    @Test
    public void serverStartedMapsHardModeOffForModeZero() {
        when(config.getSessionInt("hardcoreMode")).thenReturn(0);

        Sync.applySessionHardMode(config);

        assertEquals(Integer.valueOf(0), hardModeWrittenToSession());
        dimensionManager.verifyNoInteractions();
    }

    @Test
    public void serverStartedMapsHardModeOnForModeOne() {
        when(config.getSessionInt("hardcoreMode")).thenReturn(1);

        Sync.applySessionHardMode(config);

        assertEquals(Integer.valueOf(1), hardModeWrittenToSession());
        dimensionManager.verifyNoInteractions();
    }

    @Test
    public void serverStartedUsesTheWorldOnlyForModeTwo() {
        when(config.getSessionInt("hardcoreMode")).thenReturn(2);

        WorldServer world = mock(WorldServer.class);
        WorldInfo worldInfo = mock(WorldInfo.class);
        when(world.getWorldInfo()).thenReturn(worldInfo);
        dimensionManager.when(() -> DimensionManager.getWorld(0))
            .thenReturn(world);

        when(worldInfo.isHardcoreModeEnabled()).thenReturn(true);
        Sync.applySessionHardMode(config);
        assertEquals(Integer.valueOf(1), hardModeWrittenToSession());

        Mockito.clearInvocations(config);
        when(worldInfo.isHardcoreModeEnabled()).thenReturn(false);
        Sync.applySessionHardMode(config);
        assertEquals(Integer.valueOf(0), hardModeWrittenToSession());
        dimensionManager.verify(() -> DimensionManager.getWorld(0), times(2));
    }

    @Test
    public void serverStartedResetsTheSessionBeforeWritingTheMode() {
        when(config.getSessionInt("hardcoreMode")).thenReturn(1);

        Sync.applySessionHardMode(config);

        InOrder order = inOrder(config);
        order.verify(config)
            .resetSession();
        order.verify(config)
            .updateSession(eq("hardMode"), any());
    }

    @Test
    public void serverStartedAppliesHardModeAndRequestsARemap() {
        when(config.getSessionInt("hardcoreMode")).thenReturn(1);
        try (MockedStatic<Sync> sync = Mockito.mockStatic(Sync.class, Mockito.CALLS_REAL_METHODS)) {
            sync.when(Sync::mapHardmodeRecipe)
                .thenAnswer(invocation -> null);

            new Sync().serverStarted(mock(FMLServerStartedEvent.class));

            verify(config).resetSession();
            verify(config).updateSession(eq("hardMode"), any());
            sync.verify(Sync::mapHardmodeRecipe);
        }
    }

    // ------------------------------------------------------------------ mapHardmodeRecipe seams

    @Test
    public void removeSyncCoreRecipesRemovesOnlyMatchingShapedRecipes() {
        Item syncCore = new Item();
        Item other = new Item();
        Sync.itemSyncCore = syncCore;

        Object matchingRecipe = shapedRecipe(new ItemStack(syncCore));
        Object otherOutputRecipe = shapedRecipe(new ItemStack(other));
        Object metadataMismatchRecipe = shapedRecipe(new ItemStack(syncCore, 1, 1));
        Object nonShapedRecipe = new Object();
        Object nullOutputRecipe = shapedRecipe(null);
        Object secondMatchingRecipe = shapedRecipe(new ItemStack(syncCore, 3, 0));

        List<Object> recipes = new ArrayList<>(
            Arrays.asList(
                otherOutputRecipe,
                matchingRecipe,
                nonShapedRecipe,
                null,
                nullOutputRecipe,
                secondMatchingRecipe,
                metadataMismatchRecipe));

        Sync.removeSyncCoreRecipes(recipes);

        assertEquals(
            Arrays.asList(otherOutputRecipe, nonShapedRecipe, null, nullOutputRecipe, metadataMismatchRecipe),
            recipes);
    }

    @Test
    public void removeSyncCoreRecipesToleratesNullAndEmptyLists() {
        Sync.removeSyncCoreRecipes(null);
        Sync.removeSyncCoreRecipes(new ArrayList<>());
    }

    @Test
    public void addHardModeRecipeUsesBeaconWhenHardModeIsOn() {
        assertHardModeRecipe(1, Blocks.beacon);
    }

    @Test
    public void addHardModeRecipeUsesEnderPearlWhenHardModeIsOff() {
        assertHardModeRecipe(0, Items.ender_pearl);
    }

    private void assertHardModeRecipe(int hardMode, Object expectedCenter) {
        Sync.itemSyncCore = new Item();
        when(config.getSessionInt("hardMode")).thenReturn(hardMode);

        try (MockedStatic<GameRegistry> gameRegistry = Mockito.mockStatic(GameRegistry.class)) {
            Sync.addHardModeRecipe();

            ArgumentCaptor<ItemStack> output = ArgumentCaptor.forClass(ItemStack.class);
            ArgumentCaptor<Object[]> ingredients = ArgumentCaptor.forClass(Object[].class);
            gameRegistry.verify(() -> GameRegistry.addRecipe(output.capture(), ingredients.capture()), times(1));

            assertSame(
                Sync.itemSyncCore,
                output.getValue()
                    .getItem());
            assertEquals(1, output.getValue().stackSize);

            Object[] recipe = ingredients.getValue();
            assertEquals(15, recipe.length);
            assertEquals("DLD", recipe[0]);
            assertEquals("QEQ", recipe[1]);
            assertEquals("MRM", recipe[2]);
            assertEquals(
                new TreeSet<>(Arrays.asList('D', 'L', 'Q', 'E', 'M', 'R')),
                new TreeSet<>(Arrays.asList(recipe[3], recipe[5], recipe[7], recipe[9], recipe[11], recipe[13])));
            assertSame(Blocks.daylight_detector, ingredientFor(recipe, 'D'));
            assertSame(Blocks.lapis_block, ingredientFor(recipe, 'L'));
            assertSame(Items.quartz, ingredientFor(recipe, 'Q'));
            assertSame(expectedCenter, ingredientFor(recipe, 'E'));
            assertSame(Items.emerald, ingredientFor(recipe, 'M'));
            assertSame(Blocks.redstone_block, ingredientFor(recipe, 'R'));
        }
    }

    private static ShapedRecipes shapedRecipe(ItemStack output) {
        return new ShapedRecipes(1, 1, new ItemStack[0], output);
    }

    private static Object ingredientFor(Object[] recipe, char key) {
        for (int i = 3; i < recipe.length; i += 2) {
            if (recipe[i].equals(key)) {
                return recipe[i + 1];
            }
        }
        throw new AssertionError("Missing ingredient key " + key);
    }

    // ------------------------------------------------------------------ serverStopped

    @Test
    public void serverStoppedClearsEveryRegistry() {
        ShellHandler.playerShells.put("Alice", mock(TileEntityDualVertical.class));
        ShellHandler.syncInProgress.put("Alice", mock(TileEntityDualVertical.class));
        ChunkLoadHandler.shellTickets.put(mock(TileEntityDualVertical.class), mock(Ticket.class));
        ServerTaskQueue.enqueue(() -> {});

        new Sync().serverStopped(null);

        assertTrue(ShellHandler.playerShells.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertTrue(ChunkLoadHandler.shellTickets.isEmpty());
        assertEquals(0, ServerTaskQueue.size());
    }

    @Test
    public void serverStoppedDetachesThePersistentRegistry() {
        ShellHandler.setRegistryData(new ShellRegistryData());

        new Sync().serverStopped(null);

        assertNull(ShellHandler.getRegistryData());
        assertTrue(ShellHandler.playerShells.isEmpty());
        assertTrue(ShellHandler.syncInProgress.isEmpty());
        assertTrue(ChunkLoadHandler.shellTickets.isEmpty());
        assertEquals(0, ServerTaskQueue.size());
    }

    // ------------------------------------------------------------------ preLoad

    @Test
    public void preLoadCreatesTheConfigAndRegistersTheEventHandler() throws Exception {
        seedLoaderInstance();

        EventBus forgeBus = mock(EventBus.class);
        EventBus fmlBus = mock(EventBus.class);
        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getEffectiveSide()).thenReturn(Side.SERVER);
        when(fmlInstance.bus()).thenReturn(fmlBus);

        CommonProxy proxy = mock(CommonProxy.class);
        Sync.proxy = proxy;
        Sync.itemBlockPlacer = mock(Item.class);
        File configFile = new File("sync-test.cfg");
        FMLPreInitializationEvent event = mock(FMLPreInitializationEvent.class);
        when(event.getSuggestedConfigurationFile()).thenReturn(configFile);

        EventBus originalBus = swapEventBus(forgeBus);
        try (MockedStatic<ConfigHandler> configHandler = Mockito.mockStatic(ConfigHandler.class);
            MockedStatic<ModVersionChecker> versionChecker = Mockito.mockStatic(ModVersionChecker.class);
            MockedStatic<FMLInterModComms> imc = Mockito.mockStatic(FMLInterModComms.class);
            MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class)) {
            configHandler.when(() -> ConfigHandler.createConfig(any(), anyString(), anyString(), any(), any()))
                .thenReturn(config);
            fml.when(FMLCommonHandler::instance)
                .thenReturn(fmlInstance);

            new Sync().preLoad(event);

            configHandler.verify(
                () -> ConfigHandler.createConfig(eq(configFile), eq("sync"), eq("Sync"), eq(Sync.logger), any()),
                times(1));
            verify(config).setCurrentCategory(
                eq("gameplay"),
                eq("sync.config.cat.gameplay.name"),
                eq("sync.config.cat.gameplay.comment"));
            verify(config).createIntProperty(
                eq("shellConstructionPowerRequirement"),
                anyString(),
                anyString(),
                eq(true),
                eq(true),
                eq(48000),
                eq(0),
                eq(Integer.MAX_VALUE));
            verify(config).createIntBoolProperty(
                eq("prioritizeHomeShellOnDeath"),
                anyString(),
                anyString(),
                eq(true),
                eq(false),
                eq(true));
            verify(config).createIntProperty(
                eq("ratioRF"),
                anyString(),
                anyString(),
                eq(true),
                eq(false),
                eq(2),
                eq(1),
                eq(Integer.MAX_VALUE));
            verify(config, never()).setCurrentCategory(eq("clientOnly"), anyString(), anyString());

            verify(proxy).initMod();
            versionChecker.verify(() -> ModVersionChecker.register_iChunMod(any()));
            imc.verify(
                () -> FMLInterModComms
                    .sendMessage(eq("BackTools"), eq("blacklist"), any(net.minecraft.item.ItemStack.class)));

            ArgumentCaptor<Object> fmlHandler = ArgumentCaptor.forClass(Object.class);
            verify(fmlBus).register(fmlHandler.capture());
            ArgumentCaptor<Object> forgeHandler = ArgumentCaptor.forClass(Object.class);
            verify(forgeBus).register(forgeHandler.capture());
            assertTrue(fmlHandler.getValue() instanceof com.mrfuzzihead.sync.common.core.EventHandler);
            assertSame(fmlHandler.getValue(), forgeHandler.getValue());
        } finally {
            swapEventBus(originalBus);
        }
    }

    @Test
    public void preLoadCreatesTheClientOnlySettings() throws Exception {
        seedLoaderInstance();

        EventBus forgeBus = mock(EventBus.class);
        EventBus fmlBus = mock(EventBus.class);
        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getEffectiveSide()).thenReturn(Side.CLIENT);
        when(fmlInstance.bus()).thenReturn(fmlBus);

        CommonProxy proxy = mock(CommonProxy.class);
        Sync.proxy = proxy;
        Sync.itemBlockPlacer = mock(Item.class);
        File configFile = new File("sync-test.cfg");
        FMLPreInitializationEvent event = mock(FMLPreInitializationEvent.class);
        when(event.getSuggestedConfigurationFile()).thenReturn(configFile);

        EventBus originalBus = swapEventBus(forgeBus);
        try (MockedStatic<ConfigHandler> configHandler = Mockito.mockStatic(ConfigHandler.class);
            MockedStatic<ModVersionChecker> versionChecker = Mockito.mockStatic(ModVersionChecker.class);
            MockedStatic<FMLInterModComms> imc = Mockito.mockStatic(FMLInterModComms.class);
            MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class)) {
            configHandler.when(() -> ConfigHandler.createConfig(any(), anyString(), anyString(), any(), any()))
                .thenReturn(config);
            fml.when(FMLCommonHandler::instance)
                .thenReturn(fmlInstance);

            new Sync().preLoad(event);

            verify(config).setCurrentCategory(
                eq("clientOnly"),
                eq("sync.config.cat.clientOnly.name"),
                eq("sync.config.cat.clientOnly.comment"));
            verify(config).createIntProperty(
                eq("showAllShellInfoInGui"),
                anyString(),
                anyString(),
                eq(true),
                eq(false),
                eq(1),
                eq(0),
                eq(2));
        } finally {
            swapEventBus(originalBus);
        }
    }

    // ------------------------------------------------------------------ load

    @Test
    public void loadRegistersTickHandlersChunkCallbackAndTreadmillDefaults() throws Exception {
        CommonProxy proxy = mock(CommonProxy.class);
        Sync.proxy = proxy;
        Sync.treadmillEntityHashMap.clear();

        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getEffectiveSide()).thenReturn(Side.SERVER);
        try (MockedStatic<ForgeChunkManager> chunkManager = Mockito.mockStatic(ForgeChunkManager.class);
            MockedStatic<Loader> loader = Mockito.mockStatic(Loader.class);
            MockedStatic<FMLInterModComms> imc = Mockito.mockStatic(FMLInterModComms.class);
            MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class)) {
            fml.when(FMLCommonHandler::instance)
                .thenReturn(fmlInstance);
            loader.when(() -> Loader.isModLoaded("Morph"))
                .thenReturn(false);
            loader.when(() -> Loader.isModLoaded("CoFHCore"))
                .thenReturn(false);

            Sync sync = new Sync();
            sync.load(null);

            verify(proxy).initTickHandlers();
            chunkManager
                .verify(() -> ForgeChunkManager.setForcedChunkLoadingCallback(eq(sync), any(ChunkLoadHandler.class)));
            loader.verify(() -> Loader.isModLoaded("Morph"));
            loader.verify(() -> Loader.isModLoaded("CoFHCore"));
            imc.verify(
                () -> FMLInterModComms
                    .sendMessage(eq("AppliedEnergistics"), eq("movabletile"), eq(Sync.AE2_DUAL_VERTICAL_PAYLOAD)));
            imc.verify(
                () -> FMLInterModComms
                    .sendMessage(eq("AppliedEnergistics"), eq("movabletile"), eq(Sync.AE2_TREADMILL_PAYLOAD)));
            imc.verify(
                () -> FMLInterModComms.sendMessage(eq("Waila"), eq("register"), eq(Sync.WAILA_REGISTER_PAYLOAD)));

            assertEquals(Integer.valueOf(4), Sync.treadmillEntityHashMap.get(EntityWolf.class));
            assertEquals(Integer.valueOf(2), Sync.treadmillEntityHashMap.get(EntityPig.class));
        }
    }

    @Test
    public void loadDetectsPresentOptionalMods() throws Exception {
        CommonProxy proxy = mock(CommonProxy.class);
        Sync.proxy = proxy;
        Sync.treadmillEntityHashMap.clear();

        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getEffectiveSide()).thenReturn(Side.SERVER);
        try (MockedStatic<ForgeChunkManager> chunkManager = Mockito.mockStatic(ForgeChunkManager.class);
            MockedStatic<Loader> loader = Mockito.mockStatic(Loader.class);
            MockedStatic<FMLInterModComms> imc = Mockito.mockStatic(FMLInterModComms.class);
            MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class)) {
            fml.when(FMLCommonHandler::instance)
                .thenReturn(fmlInstance);
            loader.when(() -> Loader.isModLoaded("Morph"))
                .thenReturn(true);
            loader.when(() -> Loader.isModLoaded("CoFHCore"))
                .thenReturn(true);

            new Sync().load(null);

            assertTrue(Sync.hasMorphMod);
            assertTrue(Sync.hasCoFHCore);
        }
    }

    @Test
    public void loadRegistersClientKeyBindsAfterPreInitialization() throws Exception {
        CommonProxy proxy = mock(CommonProxy.class);
        Sync.proxy = proxy;
        Sync.treadmillEntityHashMap.clear();

        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getEffectiveSide()).thenReturn(Side.CLIENT);
        ichun.common.core.CommonProxy previousIChunProxy = iChunUtil.proxy;
        ichun.common.core.CommonProxy iChunProxy = mock(ichun.common.core.CommonProxy.class);
        iChunUtil.proxy = iChunProxy;
        try (MockedStatic<ForgeChunkManager> chunkManager = Mockito.mockStatic(ForgeChunkManager.class);
            MockedStatic<Loader> loader = Mockito.mockStatic(Loader.class);
            MockedStatic<FMLInterModComms> imc = Mockito.mockStatic(FMLInterModComms.class);
            MockedStatic<FMLCommonHandler> fml = Mockito.mockStatic(FMLCommonHandler.class)) {
            fml.when(FMLCommonHandler::instance)
                .thenReturn(fmlInstance);

            new Sync().load(null);

            ArgumentCaptor<KeyBind> binds = ArgumentCaptor.forClass(KeyBind.class);
            verify(iChunProxy, times(2)).registerKeyBind(binds.capture(), isNull());
            List<Integer> keyIndexes = new ArrayList<>();
            for (KeyBind bind : binds.getAllValues()) {
                keyIndexes.add(bind.keyIndex);
            }
            assertTrue(keyIndexes.contains(-100));
            assertTrue(keyIndexes.contains(-99));
        } finally {
            iChunUtil.proxy = previousIChunProxy;
        }
    }

    // ------------------------------------------------------------------ processIMC

    @Test
    public void processIMCRejectsMalformedMessages() throws Exception {
        Map<Class, Integer> before = new HashMap<>(Sync.treadmillEntityHashMap);

        new Sync().processIMC(
            imcEvent(
                imcMessage("treadmill", "net.minecraft.entity.passive.EntityPig:2:3"),
                imcMessage("treadmill", "net.minecraft.entity.passive.EntityPig:notANumber"),
                imcMessage("treadmill", "no.such.Class:2")));

        assertEquals("malformed payloads must not register anything", before, Sync.treadmillEntityHashMap);
    }

    @Test
    public void processIMCProcessesOnlyValidTreadmillMessages() throws Exception {
        Sync.treadmillEntityHashMap.clear();

        new Sync().processIMC(
            imcEvent(
                imcMessage("other", "net.minecraft.entity.passive.EntityPig:2"),
                imcMessage("treadmill", new NBTTagCompound()),
                imcMessage("treadmill", "net.minecraft.entity.passive.EntityChicken:5")));

        assertEquals(Integer.valueOf(5), Sync.treadmillEntityHashMap.get(EntityChicken.class));
        assertNull(Sync.treadmillEntityHashMap.get(EntityPig.class));
    }

    @Test
    public void processIMCValidMessageFromASenderLogsAndRegistersTheEntity() throws Exception {
        Sync.treadmillEntityHashMap.clear();

        new Sync()
            .processIMC(imcEvent(imcMessage("testmod", "treadmill", "net.minecraft.entity.passive.EntityChicken:7")));

        assertEquals(Integer.valueOf(7), Sync.treadmillEntityHashMap.get(EntityChicken.class));
    }

    // ------------------------------------------------------------------ helpers

    /** {@code updateSession("hardMode", x)} carries an autoboxed {@link Integer}; returns it for comparison. */
    private Object hardModeWrittenToSession() {
        ArgumentCaptor<Object> value = ArgumentCaptor.forClass(Object.class);
        verify(config).updateSession(eq("hardMode"), value.capture());
        return value.getValue();
    }

    private static IMCMessage imcMessage(String key, Object value) throws Exception {
        Constructor<IMCMessage> constructor = IMCMessage.class.getDeclaredConstructor(String.class, Object.class);
        constructor.setAccessible(true);
        return constructor.newInstance(key, value);
    }

    private static IMCMessage imcMessage(String sender, String key, Object value) throws Exception {
        IMCMessage message = imcMessage(key, value);
        Field senderField = IMCMessage.class.getDeclaredField("sender");
        senderField.setAccessible(true);
        senderField.set(message, sender);
        return message;
    }

    /**
     * FML's static initializer builds a ModClassLoader from its own class loader, which only works inside a
     * LaunchClassLoader. Seeding Loader.instance with a mock keeps FMLCommonHandler initializable for the static mock.
     */
    private static void seedLoaderInstance() throws Exception {
        Loader loader = mock(Loader.class);
        when(loader.getCallableCrashInformation()).thenReturn(mock(ICrashCallable.class));
        Field field = Loader.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, loader);
    }

    private static EventBus swapEventBus(EventBus replacement) {
        try {
            Field field = MinecraftForge.class.getDeclaredField("EVENT_BUS");
            field.setAccessible(true);
            Field modifiers = Field.class.getDeclaredField("modifiers");
            modifiers.setAccessible(true);
            modifiers.setInt(field, field.getModifiers() & ~Modifier.FINAL);
            EventBus previous = (EventBus) field.get(null);
            field.set(null, replacement);
            return previous;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to swap the Forge event bus", e);
        }
    }

    private static IMCEvent imcEvent(IMCMessage... messages) throws Exception {
        IMCEvent event = new IMCEvent();
        Field currentList = IMCEvent.class.getDeclaredField("currentList");
        currentList.setAccessible(true);
        currentList.set(event, ImmutableList.copyOf(messages));
        return event;
    }
}
