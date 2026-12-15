package com.mrfuzzihead.sync.gametest;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.CommandSync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.EntityHelperBase;

/**
 * The in-game assertions. Each {@code check*} method logs its own failures with the
 * {@code [SYNC-GAMETEST] FAIL} prefix so the exit code and the CI log agree.
 *
 * <p>
 * Everything here needs the real game: the block, item and tile-entity registries, the recipe list, the loaded
 * config session, and a live {@link WorldServer}. Pure logic is covered by the JUnit suite in
 * {@code src/test/java}, so nothing here duplicates it.
 * </p>
 *
 * <p>
 * Every check runs on the server thread with no tick in between, so nothing may depend on a tick loop.
 * </p>
 */
public final class ServerGameTests {

    private static final String FAIL = "[SYNC-GAMETEST] FAIL ";
    private static final String PASS = "[SYNC-GAMETEST] ok   ";

    /** Above the terrain of the spawn chunk, so the test blocks never land inside generated terrain. */
    static final int TEST_Y = 200;

    private static int failures;
    private static int checks;

    private ServerGameTests() {}

    /**
     * Runs every assertion.
     *
     * @return the number of failed assertions
     */
    public static int runAll() {
        failures = 0;
        checks = 0;

        runSafely("registries", new Check() {

            @Override
            public void run() {
                checkRegistries();
            }
        });
        runSafely("tile entity mappings", new Check() {

            @Override
            public void run() {
                checkTileEntityMappings();
            }
        });
        runSafely("block placer recipes", new Check() {

            @Override
            public void run() {
                checkBlockPlacerRecipes();
            }
        });
        runSafely("config", new Check() {

            @Override
            public void run() {
                checkConfig();
            }
        });
        runSafely("hardmode recipe", new Check() {

            @Override
            public void run() {
                checkHardmodeRecipePath();
            }
        });
        runSafely("shell storage nbt round trip", new Check() {

            @Override
            public void run() {
                checkShellStorageNbtRoundTrip();
            }
        });
        runSafely("shell registry", new Check() {

            @Override
            public void run() {
                checkShellHandlerRegistration();
            }
        });
        runSafely("shell registry persistence", new Check() {

            @Override
            public void run() {
                checkShellRegistryPersistence();
            }
        });
        runSafely("equip preview", new Check() {

            @Override
            public void run() {
                checkEquipPreviewRoundTrip();
            }
        });
        runSafely("command registration", new Check() {

            @Override
            public void run() {
                checkCommandRegistered();
            }
        });
        runSafely("treadmill defaults", new Check() {

            @Override
            public void run() {
                checkTreadmillDefaults();
            }
        });
        runSafely("optional mod detection", new Check() {

            @Override
            public void run() {
                checkOptionalModDetection();
            }
        });
        runSafely("packet channels", new Check() {

            @Override
            public void run() {
                checkPacketChannels();
            }
        });

        return failures;
    }

    /** A single group of assertions, so a throw in one group cannot skip the rest. */
    private interface Check {

        void run();
    }

    /**
     * Runs one group of assertions, turning a throw into a single recorded failure.
     */
    private static void runSafely(String name, Check body) {
        try {
            body.run();
        } catch (Throwable t) {
            // The stack trace goes to the log so the CI failure is diagnosable, but the run continues.
            t.printStackTrace();
            check("check group '" + name + "' completed without throwing: " + t, false);
        }
    }

    /**
     * @return how many assertions {@link #runAll()} executed, for the summary line
     */
    static int failureCount() {
        return failures;
    }

    public static int checkCount() {
        return checks;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Registry smoke checks
    // ---------------------------------------------------------------------------------------------------------

    private static void checkRegistries() {
        // The block and the two items are registered by name in CommonProxy; a rename or a failed registration
        // would break every crafting guide and world save, so assert the registry round-trip rather than just the
        // static field.
        Block shellBlock = GameRegistry.findBlock("sync", "Sync_ShellConstructor");
        Item blockPlacer = GameRegistry.findItem("sync", "Sync_BlockPlacer");
        Item syncCore = GameRegistry.findItem("sync", "Sync_ItemPlaceholder");

        check("block sync:Sync_ShellConstructor resolves", shellBlock != null);
        check("item sync:Sync_BlockPlacer resolves", blockPlacer != null);
        check("item sync:Sync_ItemPlaceholder resolves", syncCore != null);

        check("Sync.blockDualVertical is set", Sync.blockDualVertical != null);
        check("Sync.itemBlockPlacer is set", Sync.itemBlockPlacer != null);
        check("Sync.itemSyncCore is set", Sync.itemSyncCore != null);

        check("Sync.blockDualVertical matches the registry", Sync.blockDualVertical == shellBlock);
        check("Sync.itemBlockPlacer matches the registry", Sync.itemBlockPlacer == blockPlacer);
        check("Sync.itemSyncCore matches the registry", Sync.itemSyncCore == syncCore);
    }

    /**
     * Verifies the three tile entities are mapped under the ids used by block metadata. 1.7.10 has no public
     * {@code GameRegistry} lookup for tile entities, so the mapping is exercised through
     * {@link TileEntity#createAndLoadEntity(NBTTagCompound)}, which is exactly the path a world load takes.
     */
    private static void checkTileEntityMappings() {
        checkTileEntityMapping("Sync_TEShellConstructor", TileEntityShellConstructor.class);
        checkTileEntityMapping("Sync_TEShellStorage", TileEntityShellStorage.class);
        checkTileEntityMapping("Sync_TETreadmill", TileEntityTreadmill.class);
    }

    private static void checkTileEntityMapping(String id, Class<? extends TileEntity> expected) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", id);
        TileEntity loaded;
        try {
            loaded = TileEntity.createAndLoadEntity(tag);
        } catch (Throwable t) {
            check("tile entity " + id + " loads without throwing: " + t, false);
            return;
        }
        check("tile entity " + id + " loads", loaded != null);
        check("tile entity " + id + " is a " + expected.getSimpleName(), expected.isInstance(loaded));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Recipes
    // ---------------------------------------------------------------------------------------------------------

    private static void checkBlockPlacerRecipes() {
        // The block placer is a single item with three metadata variants; if a recipe is lost the shell storage,
        // shell constructor or treadmill becomes unobtainable.
        for (int meta = 0; meta < 3; meta++) {
            check(
                "recipe for Sync_BlockPlacer variant " + meta,
                hasRecipeOutput(new ItemStack(Sync.itemBlockPlacer, 1, meta)));
        }
        // A recipe count that ignores the metadata would make the three lookups above meaningless.
        boolean variantsAreDistinct = !new ItemStack(Sync.itemBlockPlacer, 1, 0)
            .isItemEqual(new ItemStack(Sync.itemBlockPlacer, 1, 1));
        check("Sync_BlockPlacer variants are distinct item stacks", variantsAreDistinct);
    }

    @SuppressWarnings("unchecked")
    private static boolean hasRecipeOutput(ItemStack expected) {
        List<IRecipe> recipes = CraftingManager.getInstance()
            .getRecipeList();
        for (IRecipe recipe : recipes) {
            ItemStack output = recipe.getRecipeOutput();
            if (output != null && output.isItemEqual(expected)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Config and the hardmode recipe swap
    // ---------------------------------------------------------------------------------------------------------

    private static void checkConfig() {
        check("Sync.config exists", Sync.config != null);
        if (Sync.config == null) return;

        // getSessionInt returns -2 for an unknown key, so this also proves Sync's serverStarted populated the
        // session config before we ran.
        check(
            "shellConstructionPowerRequirement > 0",
            Sync.config.getSessionInt("shellConstructionPowerRequirement") > 0);

        int crossDimensional = Sync.config.getSessionInt("allowCrossDimensional");
        check(
            "allowCrossDimensional is within 0..2 (was " + crossDimensional + ")",
            crossDimensional >= 0 && crossDimensional <= 2);
    }

    private static void checkHardmodeRecipePath() {
        if (Sync.itemSyncCore == null) {
            check("hardmode recipe path runs", false);
            return;
        }
        int syncCoreRecipesBefore;
        try {
            syncCoreRecipesBefore = countSyncCoreRecipes();
            Sync.mapHardmodeRecipe();
        } catch (Throwable t) {
            check("hardmode recipe path runs without throwing: " + t, false);
            return;
        }
        check("hardmode recipe path runs", true);
        // The swap removes every Sync Core recipe and adds exactly one, so the count must not grow and the
        // ingredient must stay obtainable.
        int syncCoreRecipesAfter = countSyncCoreRecipes();
        check(
            "hardmode recipe path leaves exactly one Sync Core recipe (had " + syncCoreRecipesBefore + ")",
            syncCoreRecipesAfter == 1);
    }

    @SuppressWarnings("unchecked")
    private static int countSyncCoreRecipes() {
        List<IRecipe> recipes = CraftingManager.getInstance()
            .getRecipeList();
        int count = 0;
        for (IRecipe recipe : recipes) {
            ItemStack output = recipe.getRecipeOutput();
            if (output != null && output.isItemEqual(new ItemStack(Sync.itemSyncCore))) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Live world: tile entity NBT round-trip
    // ---------------------------------------------------------------------------------------------------------

    private static void checkShellStorageNbtRoundTrip() {
        WorldServer world = overworld();
        if (world == null) {
            check("overworld is available", false);
            return;
        }
        int[] spot = findClearSpot(world);
        if (spot == null) {
            check("found a clear test area at y=" + TEST_Y, false);
            return;
        }
        int x = spot[0];
        int z = spot[1];

        // Metadata 1 is the shell storage variant of the dual block, so this also proves the block creates the
        // right tile entity.
        world.setBlock(x, TEST_Y, z, Sync.blockDualVertical, 1, 3);
        TileEntity tile = world.getTileEntity(x, TEST_Y, z);
        check("placed shell storage block creates a tile entity", tile instanceof TileEntityShellStorage);
        if (!(tile instanceof TileEntityShellStorage)) {
            world.removeTileEntity(x, TEST_Y, z);
            world.setBlockToAir(x, TEST_Y, z);
            return;
        }

        TileEntityShellStorage storage = (TileEntityShellStorage) tile;
        storage.setPlayerName("GameTestPlayer");
        storage.setName("GameTest Shell");
        storage.isHomeUnit = true;
        storage.occupied = true;
        storage.hasPower = true;
        storage.occupationTime = 7;
        NBTTagCompound playerNbt = new NBTTagCompound();
        playerNbt.setString("GameTestMarker", "survives");
        storage.setPlayerNBT(playerNbt);

        // A world save can land inside the 60-tick window after a sync starts. The owner and the stored inventory
        // must still be persisted then, or the backup body is silently destroyed by the save.
        storage.canSavePlayer = 30;

        NBTTagCompound saved = new NBTTagCompound();
        storage.writeToNBT(saved);

        // Reload the way a chunk load does, so the mapping and every field read path is exercised.
        TileEntity reloaded = TileEntity.createAndLoadEntity(saved);
        check("shell storage reloads from its own NBT", reloaded instanceof TileEntityShellStorage);
        if (reloaded instanceof TileEntityShellStorage) {
            TileEntityShellStorage copy = (TileEntityShellStorage) reloaded;
            check("player name survives the round trip", "GameTestPlayer".equals(copy.getPlayerName()));
            check("shell name survives the round trip", "GameTest Shell".equals(copy.getName()));
            check("isHomeUnit survives the round trip", copy.isHomeUnit);
            check("occupied survives the round trip", copy.occupied);
            check("hasPower survives the round trip", copy.hasPower);
            check("occupationTime survives the round trip", copy.occupationTime == 7);
            String marker = copy.getPlayerNBT()
                .getString("GameTestMarker");
            check("playerNBT survives the round trip", "survives".equals(marker));
            check("owner survives a save taken during the sync window", "GameTestPlayer".equals(copy.getPlayerName()));
            check("inventory survives a save taken during the sync window", "survives".equals(marker));
        }

        // The description packet is a slim tag: it must not ship the stored inventory unless the storage is syncing,
        // but it still has to carry everything the client needs to rebuild and render the tile entity.
        NBTTagCompound description = storage.createDescriptionTag();
        check("description tag omits the stored inventory", !description.hasKey("playerNBT"));
        check("description tag keeps the owner", "GameTestPlayer".equals(description.getString("playerName")));
        check("description tag keeps the block coordinates", description.getInteger("x") == x);
        TileEntity fromDescription = TileEntity.createAndLoadEntity(description);
        check(
            "the client can rebuild the shell from the description tag",
            fromDescription instanceof TileEntityShellStorage);
        if (fromDescription instanceof TileEntityShellStorage) {
            TileEntityShellStorage copy = (TileEntityShellStorage) fromDescription;
            check("the description rebuild keeps the owner", "GameTestPlayer".equals(copy.getPlayerName()));
            check(
                "the description rebuild has no stored inventory",
                copy.getPlayerNBT()
                    .hasNoTags());
        }

        storage.syncing = true;
        NBTTagCompound syncingDescription = storage.createDescriptionTag();
        check(
            "a syncing description carries the inventory for the entering-player animation",
            syncingDescription.hasKey("playerNBT") && "survives".equals(
                syncingDescription.getCompoundTag("playerNBT")
                    .getString("GameTestMarker")));

        // Remove the tile entity before the block so breakBlock's shell-drop path cannot run for a fake player.
        world.removeTileEntity(x, TEST_Y, z);
        world.setBlockToAir(x, TEST_Y, z);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Live world: the persistent shell registry
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Exercises the save-file registry end to end: the world-load hook installed it, a placed shell is recorded,
     * the record survives an NBT round trip, and removing the shell forgets it. Chunk persistence itself is covered by
     * the unit tests and by the chunk save/unload/reload scenario.
     */
    private static void checkShellRegistryPersistence() {
        WorldServer world = overworld();
        if (world == null) {
            check("overworld is available for the registry check", false);
            return;
        }

        ShellRegistryData data = ShellHandler.getRegistryData();
        check("the persistent shell registry is installed on world load", data != null);
        if (data == null) {
            return;
        }

        int[] spot = findClearSpot(world);
        if (spot == null) {
            check("found a clear spot for the registry check", false);
            return;
        }

        int x = spot[0];
        int z = spot[1];
        int y = TEST_Y;
        world.setBlock(x, y - 1, z, Blocks.stone);
        world.setBlock(x, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);
        world.setBlock(x, y + 1, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);

        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityShellStorage)) {
            check("placed a storage for the registry check", false);
            world.setBlockToAir(x, y, z);
            world.setBlockToAir(x, y + 1, z);
            world.setBlockToAir(x, y - 1, z);
            return;
        }

        TileEntityShellStorage storage = (TileEntityShellStorage) tile;
        storage.setPlayerName("GameTestRegistry");
        ShellHandler.addShell("GameTestRegistry", storage, false);

        List<ShellRegistryData.Record> records = ShellHandler.storedShells("GameTestRegistry");
        check("addShell records the shell in the save registry", records.size() == 1);
        if (records.size() == 1) {
            check("the record carries the block position", records.get(0).x == x && records.get(0).z == z);
            check("the record carries the dimension", records.get(0).dimension == 0);
            check("the record carries the storage type", "storage".equals(records.get(0).type));
        }

        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        ShellRegistryData reloaded = new ShellRegistryData();
        reloaded.readFromNBT(tag);
        check(
            "the registry survives an NBT round trip",
            reloaded.forPlayer("GameTestRegistry")
                .size() == 1);

        ShellHandler.removeShell("GameTestRegistry", storage);
        check(
            "removeShell forgets the record",
            ShellHandler.storedShells("GameTestRegistry")
                .isEmpty());

        world.setBlockToAir(x, y, z);
        world.setBlockToAir(x, y + 1, z);
        world.setBlockToAir(x, y - 1, z);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Live world: the 5-slot equipment preview shown by the radial menu
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Exercises the preview NBT round trip with the real item registry. This cannot be a unit test: {@code Items} is
     * populated by the game bootstrap from {@code Item.itemRegistry}, and the bootstrap cannot run in a plain JVM.
     */
    private static void checkEquipPreviewRoundTrip() {
        WorldServer world = overworld();
        if (world == null) {
            check("overworld is available for the equip preview check", false);
            return;
        }

        NBTTagList inventory = new NBTTagList();
        inventory.appendTag(equipTag(2, new ItemStack(Items.apple)));
        inventory.appendTag(equipTag(100, new ItemStack(Items.leather_boots)));
        inventory.appendTag(equipTag(102, new ItemStack(Items.diamond_chestplate, 1, 120)));

        NBTTagCompound playerTag = new NBTTagCompound();
        playerTag.setInteger("SelectedItemSlot", 2);
        playerTag.setTag("Inventory", inventory);

        NBTTagList preview = TileEntityDualVertical.generateShowableEquipTags(playerTag);
        check("equip preview keeps the selected item and both armour pieces", preview.tagCount() == 3);
        if (preview.tagCount() == 3) {
            check(
                "equip preview writes the held item to slot 0",
                (preview.getCompoundTagAt(0)
                    .getByte("Slot") & 255) == 0);
            check(
                "equip preview writes the boots to slot 1",
                (preview.getCompoundTagAt(1)
                    .getByte("Slot") & 255) == 1);
            check(
                "equip preview writes the chestplate to slot 3",
                (preview.getCompoundTagAt(2)
                    .getByte("Slot") & 255) == 3);
        }

        NBTTagCompound restore = new NBTTagCompound();
        restore.setTag("Inventory", preview);
        FakePlayer fake = new FakePlayer(world, EntityHelperBase.getSimpleGameProfileFromName("SyncGameTest"));
        TileEntityDualVertical.addShowableEquipToPlayer(fake, restore);

        ItemStack held = fake.getEquipmentInSlot(0);
        ItemStack boots = fake.getEquipmentInSlot(1);
        ItemStack chest = fake.getEquipmentInSlot(3);
        check("equip preview restores the held item", held != null && held.getItem() == Items.apple);
        check("equip preview restores the boots", boots != null && boots.getItem() == Items.leather_boots);
        check(
            "equip preview restores the chestplate and its damage",
            chest != null && chest.getItem() == Items.diamond_chestplate && chest.getItemDamage() == 120);
    }

    private static NBTTagCompound equipTag(int slot, ItemStack stack) {
        NBTTagCompound tag = stack.writeToNBT(new NBTTagCompound());
        tag.setByte("Slot", (byte) slot);
        return tag;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Live world: the shell registry
    // ---------------------------------------------------------------------------------------------------------

    private static void checkShellHandlerRegistration() {
        WorldServer world = overworld();
        if (world == null) {
            check("overworld is available for the shell registry check", false);
            return;
        }
        int[] spot = findClearSpot(world);
        if (spot == null) {
            check("found a clear test area for the shell registry check", false);
            return;
        }
        int x = spot[0];
        int z = spot[1];

        world.setBlock(x, TEST_Y, z, Sync.blockDualVertical, 1, 3);
        TileEntity tile = world.getTileEntity(x, TEST_Y, z);
        check("shell registry check has a shell storage", tile instanceof TileEntityDualVertical);
        if (!(tile instanceof TileEntityDualVertical)) {
            world.removeTileEntity(x, TEST_Y, z);
            world.setBlockToAir(x, TEST_Y, z);
            return;
        }
        TileEntityDualVertical shell = (TileEntityDualVertical) tile;

        // A fake name keeps the check independent of who is online; shouldChunkLoad is off so the check cannot
        // force-load a ticket it would have to release.
        String playerName = "GameTestShellOwner";
        check("shell is not registered before addShell", !ShellHandler.isShellAlreadyRegistered(shell));
        ShellHandler.addShell(playerName, shell, false);
        check("shell is registered after addShell", ShellHandler.isShellAlreadyRegistered(shell));
        check("shell is listed for the player", ShellHandler.playerShells.containsEntry(playerName, shell));

        ShellHandler.removeShell(playerName, shell);
        check("shell is unregistered after removeShell", !ShellHandler.isShellAlreadyRegistered(shell));
        check("player has no shells left after removeShell", !ShellHandler.playerShells.containsKey(playerName));

        world.removeTileEntity(x, TEST_Y, z);
        world.setBlockToAir(x, TEST_Y, z);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Command registration
    // ---------------------------------------------------------------------------------------------------------

    private static void checkCommandRegistered() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            check("the server instance is available", false);
            return;
        }
        check(
            "command /sync is registered",
            server.getCommandManager()
                .getCommands()
                .containsKey("sync"));
        check(
            "command /sync is Sync's own command",
            server.getCommandManager()
                .getCommands()
                .get("sync") instanceof CommandSync);
        try {
            // The no-argument path only prints usage, so it must not throw for a console sender.
            server.getCommandManager()
                .executeCommand(server, "sync");
            check("command /sync executes", true);
        } catch (Throwable t) {
            check("command /sync executes: " + t, false);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // IMC treadmill defaults (the mod registers these itself in init; IMC failures are silent)
    // ---------------------------------------------------------------------------------------------------------

    private static void checkOptionalModDetection() {
        check("Morph detection matches the loaded mod", Sync.hasMorphMod == Loader.isModLoaded("Morph"));
        check("CoFH Core detection matches the loaded mod", Sync.hasCoFHCore == Loader.isModLoaded("CoFHCore"));
        check("iChunUtil is always loaded", Loader.isModLoaded("iChunUtil"));
    }

    private static void checkTreadmillDefaults() {
        check(
            "treadmill default for EntityPig is 2",
            Integer.valueOf(2)
                .equals(Sync.treadmillEntityHashMap.get(EntityPig.class)));
        check(
            "treadmill default for EntityWolf is 4",
            Integer.valueOf(4)
                .equals(Sync.treadmillEntityHashMap.get(EntityWolf.class)));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Packet channel registration
    // ---------------------------------------------------------------------------------------------------------

    private static void checkPacketChannels() {
        // iChunUtil builds one embedded channel per side; if the channel map were empty every Sync packet would
        // be dropped, which only shows up at runtime.
        check("Sync.channels is populated", Sync.channels != null && Sync.channels.size() == 2);
        if (Sync.channels == null) return;
        check("Sync.channels has a client side", Sync.channels.containsKey(Side.CLIENT));
        check("Sync.channels has a server side", Sync.channels.containsKey(Side.SERVER));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------------------

    static WorldServer overworld() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return null;
        try {
            return server.worldServerForDimension(0);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Finds an air position in the spawn chunk at {@link #TEST_Y} so the test never overwrites generated terrain.
     *
     * @return {@code {x, z}} or {@code null} if the area is not clear
     */
    static int[] findClearSpot(WorldServer world) {
        for (int x = 0; x <= 12; x += 2) {
            for (int z = 0; z <= 12; z += 2) {
                Block block = world.getBlock(x, TEST_Y, z);
                if (block == Blocks.air && world.getBlock(x, TEST_Y + 1, z) == Blocks.air) {
                    return new int[] { x, z };
                }
            }
        }
        return null;
    }

    static void check(String description, boolean condition) {
        checks++;
        if (condition) {
            System.out.println(PASS + description);
        } else {
            failures++;
            System.out.println(FAIL + description);
        }
    }
}
