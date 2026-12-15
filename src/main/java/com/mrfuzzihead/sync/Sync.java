package com.mrfuzzihead.sync;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Property;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.common.collect.UnmodifiableIterator;
import com.mrfuzzihead.sync.api.SyncAPI;
import com.mrfuzzihead.sync.common.Constants;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.core.CommandSync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.core.ServerTaskQueue;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.Mod.EventHandler;
import cpw.mods.fml.common.Mod.Instance;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLInterModComms;
import cpw.mods.fml.common.event.FMLInterModComms.IMCEvent;
import cpw.mods.fml.common.event.FMLInterModComms.IMCMessage;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.FMLEmbeddedChannel;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import ichun.client.keybind.KeyBind;
import ichun.common.core.config.Config;
import ichun.common.core.config.ConfigHandler;
import ichun.common.core.config.IConfigUser;
import ichun.common.core.updateChecker.ModVersionChecker;
import ichun.common.core.updateChecker.ModVersionInfo;
import ichun.common.iChunUtil;

@Mod(
    modid = Constants.MOD_ID,
    name = Constants.MOD_NAME,
    version = Tags.VERSION,
    dependencies = "required-after:iChunUtil@[4.0.0,);after:CoFHCore;after:Waila;after:Morph")
public class Sync implements IConfigUser {

    // The Waila payload is a name resolved at runtime by Waila, so it must stay a literal here. A class literal
    // against the client-only provider would link that class during static initialization and crash a dedicated
    // server that has no Waila installed. SyncMetadataTest pins this exact name.
    public static final String WAILA_REGISTER_PAYLOAD = "com.mrfuzzihead.sync.client.integration.WailaShellProvider.callbackRegister";
    public static final String AE2_DUAL_VERTICAL_PAYLOAD = TileEntityDualVertical.class.getName();
    public static final String AE2_TREADMILL_PAYLOAD = TileEntityTreadmill.class.getName();

    @Instance(Constants.MOD_ID)
    public static Sync instance;
    @SidedProxy(
        clientSide = "com.mrfuzzihead.sync.client.core.ClientProxy",
        serverSide = "com.mrfuzzihead.sync.common.core.CommonProxy")
    public static CommonProxy proxy;
    public static Logger logger = LogManager.getLogger(Constants.MOD_NAME);
    public static EnumMap<Side, FMLEmbeddedChannel> channels;
    public static CreativeTabs creativeTabSync;
    public static Config config;
    public static Block blockDualVertical;
    public static Item itemBlockPlacer;
    public static Item itemSyncCore;
    public static boolean hasMorphMod;
    public static boolean hasCoFHCore;
    public static final HashMap<Class<? extends EntityLiving>, Integer> treadmillEntityHashMap = new HashMap<>();

    private static volatile String cachedDimensionBlacklistRaw;
    private static volatile Set<Integer> cachedDimensionBlacklist = Collections.emptySet();
    private static volatile String cachedTreadmillBlacklistRaw;
    private static volatile Set<String> cachedTreadmillBlacklist = Collections.emptySet();

    public boolean onConfigChange(Config cfg, Property prop) {
        return true;
    }

    @EventHandler
    public void preLoad(FMLPreInitializationEvent event) {
        config = ConfigHandler.createConfig(
            event.getSuggestedConfigurationFile(),
            Constants.MOD_ID,
            Constants.MOD_NAME,
            logger,
            instance);
        config.setCurrentCategory("gameplay", "sync.config.cat.gameplay.name", "sync.config.cat.gameplay.comment");
        config.createIntProperty(
            "shellConstructionPowerRequirement",
            "sync.config.prop.shellConstructionPowerRequirement.name",
            "sync.config.prop.shellConstructionPowerRequirement.comment",
            true,
            true,
            48000,
            0,
            Integer.MAX_VALUE);
        config.createIntProperty(
            "shellStoragePowerRequirement",
            "sync.config.prop.shellStoragePowerRequirement.name",
            "sync.config.prop.shellStoragePowerRequirement.comment",
            true,
            false,
            0,
            0,
            Integer.MAX_VALUE);
        config.createIntProperty(
            "allowCrossDimensional",
            "sync.config.prop.allowCrossDimensional.name",
            "sync.config.prop.allowCrossDimensional.comment",
            true,
            true,
            1,
            0,
            2);
        config.createIntProperty(
            "reduceHealthOnDeathSync",
            "sync.config.prop.reduceHealthOnDeathSync.name",
            "sync.config.prop.reduceHealthOnDeathSync.comment",
            true,
            false,
            0,
            0,
            Integer.MAX_VALUE);
        config.createIntProperty(
            "damageGivenOnShellConstruction",
            "sync.config.prop.damageGivenOnShellConstruction.name",
            "sync.config.prop.damageGivenOnShellConstruction.comment",
            true,
            false,
            2,
            0,
            Integer.MAX_VALUE);
        config.createIntProperty(
            "overrideDeathIfThereAreAvailableShells",
            "sync.config.prop.overrideDeathIfThereAreAvailableShells.name",
            "sync.config.prop.overrideDeathIfThereAreAvailableShells.comment",
            true,
            true,
            1,
            0,
            2);
        config.createIntBoolProperty(
            "prioritizeHomeShellOnDeath",
            "sync.config.prop.prioritizeHomeShellOnDeath.name",
            "sync.config.prop.prioritizeHomeShellOnDeath.comment",
            true,
            false,
            true);
        config.createIntBoolProperty(
            "crossDimensionalSyncingOnDeath",
            "sync.config.prop.crossDimensionalSyncingOnDeath.name",
            "sync.config.prop.crossDimensionalSyncingOnDeath.comment",
            true,
            false,
            true);
        config.createIntBoolProperty(
            "allowChunkLoading",
            "sync.config.prop.allowChunkLoading.name",
            "sync.config.prop.allowChunkLoading.comment",
            true,
            false,
            true);
        config.createStringProperty(
            "dimensionBlacklist",
            "sync.config.prop.dimensionBlacklist.name",
            "sync.config.prop.dimensionBlacklist.comment",
            true,
            true,
            "");
        config.createStringProperty(
            "treadmillBlacklist",
            "sync.config.prop.treadmillBlacklist.name",
            "sync.config.prop.treadmillBlacklist.comment",
            true,
            true,
            "");
        config.createIntBoolProperty(
            "keepInventoryOnSync",
            "sync.config.prop.keepInventoryOnSync.name",
            "sync.config.prop.keepInventoryOnSync.comment",
            true,
            false,
            false);
        config.createIntProperty(
            "hardcoreMode",
            "sync.config.prop.hardcoreMode.name",
            "sync.config.prop.hardcoreMode.comment",
            true,
            true,
            2,
            0,
            2);
        config.createIntProperty(
            "ratioRF",
            "sync.config.prop.ratioRF.name",
            "sync.config.prop.ratioRF.comment",
            true,
            false,
            2,
            1,
            Integer.MAX_VALUE);
        if (FMLCommonHandler.instance()
            .getEffectiveSide() == Side.CLIENT) {
            config.setCurrentCategory(
                "clientOnly",
                "sync.config.cat.clientOnly.name",
                "sync.config.cat.clientOnly.comment");
            config.createIntProperty(
                "showAllShellInfoInGui",
                "sync.config.prop.showAllShellInfoInGui.name",
                "sync.config.prop.showAllShellInfoInGui.comment",
                true,
                false,
                1,
                0,
                2);
        }

        com.mrfuzzihead.sync.common.core.EventHandler handler = new com.mrfuzzihead.sync.common.core.EventHandler();
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
        MinecraftForge.EVENT_BUS.register(handler);
        proxy.initMod();
        // Report the build's own version so the checker never drifts from Tags.VERSION.
        ModVersionChecker.register_iChunMod(new ModVersionInfo(Constants.MOD_NAME, "1.7.10", Tags.VERSION, false));
        FMLInterModComms.sendMessage("BackTools", "blacklist", new ItemStack(itemBlockPlacer, 1));
    }

    /**
     * Returns whether the given dimension id appears in the comma-separated {@code dimensionBlacklist}. The parsed set
     * is cached against the raw config string, so a config change (or a test stub) takes effect on the next call.
     */
    public static boolean isDimensionBlacklisted(int dimension) {
        Config cfg = config;
        String raw = cfg == null ? null : cfg.getString("dimensionBlacklist");
        Set<Integer> blacklist = cachedDimensionBlacklist;
        if (raw == null ? cachedDimensionBlacklistRaw != null : !raw.equals(cachedDimensionBlacklistRaw)) {
            Set<Integer> parsed = new HashSet<>();
            if (raw != null) {
                for (String token : raw.split(",")) {
                    String trimmed = token.trim();
                    if (trimmed.isEmpty()) {
                        continue;
                    }

                    try {
                        parsed.add(Integer.valueOf(trimmed));
                    } catch (NumberFormatException ignored) {
                        // Ignore non-numeric tokens rather than rejecting the whole list.
                    }
                }
            }

            cachedDimensionBlacklistRaw = raw;
            cachedDimensionBlacklist = parsed;
            blacklist = parsed;
        }

        return blacklist.contains(dimension);
    }

    /**
     * Returns whether the given fully-qualified class name appears in the comma-separated {@code treadmillBlacklist}.
     * The parsed set is cached against the raw config string, so a config change (or a test stub) takes effect on the
     * next call.
     */
    public static boolean isTreadmillEntityBlacklisted(String className) {
        Config cfg = config;
        String raw = cfg == null ? null : cfg.getString("treadmillBlacklist");
        Set<String> blacklist = cachedTreadmillBlacklist;
        if (raw == null ? cachedTreadmillBlacklistRaw != null : !raw.equals(cachedTreadmillBlacklistRaw)) {
            Set<String> parsed = new HashSet<>();
            if (raw != null) {
                for (String token : raw.split(",")) {
                    String trimmed = token.trim();
                    if (!trimmed.isEmpty()) {
                        parsed.add(trimmed);
                    }
                }
            }

            cachedTreadmillBlacklistRaw = raw;
            cachedTreadmillBlacklist = parsed;
            blacklist = parsed;
        }

        return blacklist.contains(className);
    }

    /** Returns whether the target body keeps the inventory the player is carrying at sync time. */
    public static boolean keepInventoryOnSync() {
        return config != null && config.getInt("keepInventoryOnSync") == 1;
    }

    @EventHandler
    public void load(FMLInitializationEvent event) {
        proxy.initTickHandlers();
        // iChunUtil creates its client keybind list in its own pre-initialization; registering here (after every
        // mod's pre-initialization has finished) keeps the radial selection binds working regardless of mod order.
        if (FMLCommonHandler.instance()
            .getEffectiveSide() == Side.CLIENT) {
            iChunUtil.proxy.registerKeyBind(new KeyBind(-100, false, false, false, false), null);
            iChunUtil.proxy.registerKeyBind(new KeyBind(-99, false, false, false, false), null);
        }
        ForgeChunkManager.setForcedChunkLoadingCallback(this, new ChunkLoadHandler());
        hasMorphMod = Loader.isModLoaded("Morph");
        hasCoFHCore = Loader.isModLoaded("CoFHCore");
        FMLInterModComms.sendMessage("AppliedEnergistics", "movabletile", AE2_DUAL_VERTICAL_PAYLOAD);
        FMLInterModComms.sendMessage("AppliedEnergistics", "movabletile", AE2_TREADMILL_PAYLOAD);
        FMLInterModComms.sendMessage("Waila", "register", WAILA_REGISTER_PAYLOAD);
        treadmillEntityHashMap.put(EntityWolf.class, 4);
        treadmillEntityHashMap.put(EntityPig.class, 2);
    }

    @EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandSync());
    }

    @EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        applySessionHardMode(config);
        mapHardmodeRecipe();
    }

    /**
     * Resets the session and writes the resolved hardcore recipe mode. Extracted so the client/server mode mapping can
     * be tested without the vanilla recipe registry, which cannot initialize in a plain JVM.
     */
    static void applySessionHardMode(Config cfg) {
        cfg.resetSession();

        int configured = cfg.getSessionInt("hardcoreMode");
        // The world lookup is intentionally lazy: modes 0 and 1 never touch it.
        int hardMode = configured != 1 && (configured != 2 || !DimensionManager.getWorld(0)
            .getWorldInfo()
            .isHardcoreModeEnabled()) ? 0 : 1;
        cfg.updateSession("hardMode", hardMode);
    }

    @EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        ChunkLoadHandler.clearTickets();
        ShellHandler.clear();
        ShellHandler.unloadRegistry();
        ServerTaskQueue.clear();
    }

    @EventHandler
    public void processIMC(IMCEvent event) {
        UnmodifiableIterator var2 = event.getMessages()
            .iterator();

        while (var2.hasNext()) {
            IMCMessage message = (IMCMessage) var2.next();
            if (message.isStringMessage() && message.key.equals("treadmill")) {
                String[] s = message.getStringValue()
                    .split(":");
                if (s.length != 2) {
                    logger.log(
                        Level.WARN,
                        "Invalid IMC treadmill register (incorrect length) received from " + message.getSender());
                } else {
                    try {
                        String entityClassName = s[0];
                        int entityPower = Integer.valueOf(s[1]);
                        if (registerTreadmillEntity(entityClassName, entityPower, message.getSender())) {
                            logger.info(
                                String.format(
                                    "Registered IMC treadmill register from %s for %s with power %s",
                                    message.getSender(),
                                    entityClassName,
                                    entityPower));
                        }
                    } catch (NumberFormatException var8) {
                        logger.log(
                            Level.WARN,
                            "Invalid IMC treadmill register (power not integer) received from " + message.getSender());
                    }
                }
            }
        }
    }

    /** Registers an entity class for treadmill power. Returns false (and logs a warning) for invalid input. */
    public static boolean registerTreadmillEntity(String entityClassName, int entityPower) {
        return registerTreadmillEntity(entityClassName, entityPower, null);
    }

    private static boolean registerTreadmillEntity(String entityClassName, int entityPower, String sender) {
        String receivedFrom = sender == null ? "" : " received from " + sender;

        if (entityClassName == null) {
            logger.log(Level.WARN, "Invalid IMC treadmill register (null class name)" + receivedFrom);
            return false;
        }

        String trimmedClassName = entityClassName.trim();
        if (trimmedClassName.isEmpty()) {
            logger.log(Level.WARN, "Invalid IMC treadmill register (empty class name)" + receivedFrom);
            return false;
        }

        if (entityPower < 0) {
            logger.log(
                Level.WARN,
                String.format(
                    "Invalid IMC treadmill register (negative power %s) for %s%s",
                    entityPower,
                    trimmedClassName,
                    receivedFrom));
            return false;
        }

        Class<?> entityClass;
        try {
            entityClass = Class.forName(trimmedClassName);
        } catch (ClassNotFoundException e) {
            logger.log(
                Level.WARN,
                "Invalid IMC treadmill register (class not found) for " + trimmedClassName + receivedFrom);
            return false;
        }

        if (EntityPlayer.class.isAssignableFrom(entityClass)) {
            logger.log(Level.WARN, "Seriously? You're gonna try that?");
            return false;
        }

        if (!EntityLiving.class.isAssignableFrom(entityClass)) {
            logger.log(
                Level.WARN,
                "Invalid IMC treadmill register (not a living entity) for " + trimmedClassName + receivedFrom);
            return false;
        }

        @SuppressWarnings("unchecked")
        Class<? extends EntityLiving> livingClass = (Class<? extends EntityLiving>) entityClass;
        return SyncAPI.registerTreadmillEntity(livingClass, entityPower);
    }

    public static void mapHardmodeRecipe() {
        // CraftingManager.getInstance() cannot initialize in a plain JVM; only this call must stay on the game side.
        removeSyncCoreRecipes(
            CraftingManager.getInstance()
                .getRecipeList());
        addHardModeRecipe();
    }

    /**
     * Removes every shaped recipe that outputs the Sync core. Extracted so the removal rule can be tested without the
     * vanilla crafting registry. A null list or a recipe with a null output is ignored.
     */
    static void removeSyncCoreRecipes(List recipes) {
        if (recipes == null) {
            return;
        }

        ItemStack syncCore = new ItemStack(itemSyncCore);
        for (int i = recipes.size() - 1; i >= 0; i--) {
            if (recipes.get(i) instanceof ShapedRecipes) {
                ShapedRecipes recipe = (ShapedRecipes) recipes.get(i);
                ItemStack output = recipe.getRecipeOutput();
                if (output != null && output.isItemEqual(syncCore)) {
                    recipes.remove(i);
                }
            }
        }
    }

    /**
     * Registers the single hardmode-aware Sync core recipe. Extracted so the ingredient layout and the hardMode
     * branch can be verified headlessly.
     */
    static void addHardModeRecipe() {
        GameRegistry.addRecipe(
            new ItemStack(itemSyncCore),
            new Object[] { "DLD", "QEQ", "MRM", 'D', Blocks.daylight_detector, 'L', Blocks.lapis_block, 'Q',
                Items.quartz, 'E', config.getSessionInt("hardMode") == 1 ? Blocks.beacon : Items.ender_pearl, 'M',
                Items.emerald, 'R', Blocks.redstone_block });
    }
}
