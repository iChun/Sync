package com.mrfuzzihead.sync.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.ChunkLoadHandler;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Tick-driven in-game scenarios. Registered on the FML bus at {@code FMLServerStartedEvent} by {@link GameTestMod};
 * each step fires on a fixed scenario tick, so the run is deterministic and never sleeps.
 * <p>
 * Scenarios are ordered, self-cleaning and capped at {@link #TICK_BUDGET} ticks each. On exhaustion the scenario is
 * failed with a diagnostic and the runner moves on, so a hang can never wedge the dedicated server.
 * </p>
 */
public final class ScenarioRunner {

    /** Hard cap per scenario. The longest scenario counts a 120-tick resync plus slack. */
    private static final int TICK_BUDGET = 400;

    private interface Step {

        int tick();

        void run();
    }

    private static final class Scenario {

        final String name;

        final List<Step> steps;

        final Runnable cleanup;

        int next;

        int ticks;

        Scenario(String name, List<Step> steps, Runnable cleanup) {
            this.name = name;
            this.steps = steps;
            this.cleanup = cleanup;
        }
    }

    private final List<Scenario> scenarios = new ArrayList<>();

    private int index;

    private boolean done;

    ScenarioRunner() {
        this.scenarios.add(treadmillAndPig());
        this.scenarios.add(deathResyncCountdown());
        this.scenarios.add(chunkSaveUnloadReload());
        this.scenarios.add(breakSyncingStorage());
    }

    void start() {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.done) {
            return;
        }

        tick();
    }

    private void tick() {
        Scenario scenario = this.scenarios.get(this.index);
        scenario.ticks++;

        if (scenario.ticks > TICK_BUDGET) {
            check("scenario '" + scenario.name + "' finished within " + TICK_BUDGET + " ticks", false);
            finish(scenario);
            return;
        }

        while (scenario.next < scenario.steps.size() && scenario.steps.get(scenario.next)
            .tick() <= scenario.ticks) {
            scenario.steps.get(scenario.next)
                .run();
            scenario.next++;
        }

        if (scenario.next >= scenario.steps.size()) {
            finish(scenario);
        }
    }

    private void finish(Scenario scenario) {
        try {
            scenario.cleanup.run();
        } catch (Throwable t) {
            t.printStackTrace();
            check("scenario '" + scenario.name + "' cleaned up", false);
        }

        System.out.println("[SYNC-GAMETEST] scenario '" + scenario.name + "' finished in " + scenario.ticks + " ticks");

        this.index++;
        if (this.index >= this.scenarios.size()) {
            this.done = true;
            FMLCommonHandler.instance()
                .bus()
                .unregister(this);
            GameTestMod.finish();
        }
    }

    // ------------------------------------------------------------------ scenarios

    /**
     * A pig on a treadmill powers an adjacent shell constructor over real server ticks: the idle scan has to latch
     * the mob (four-tick cadence), the treadmill has to report power, and the constructor has to advance.
     */
    private static Scenario treadmillAndPig() {
        final Object[] refs = new Object[5];
        final int[] pos = new int[2];
        List<Step> steps = new ArrayList<>();

        steps.add(at(1, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                int[] spot = ServerGameTests.findClearSpot(world);
                if (spot == null) {
                    check("found a clear spot for the treadmill scenario", false);
                    return;
                }

                int x = spot[0];
                int z = spot[1];
                int y = ServerGameTests.TEST_Y;
                pos[0] = x;
                pos[1] = z;

                // The dual vertical block removes its lower half when the block below is not opaque.
                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, Sync.blockDualVertical, BlockDualVertical.META_TREADMILL, 3);
                world.setBlock(x + 1, y - 1, z, Blocks.stone);
                world.setBlock(x + 1, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_CONSTRUCTOR, 3);
                world.setBlock(x + 1, y + 1, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_CONSTRUCTOR, 3);

                TileEntityTreadmill treadmill = (TileEntityTreadmill) world.getTileEntity(x, y, z);
                TileEntityShellConstructor constructor = (TileEntityShellConstructor) world.getTileEntity(x + 1, y, z);
                if (treadmill == null || constructor == null) {
                    check("placed the treadmill and constructor", false);
                    return;
                }

                constructor.setPlayerName("GameTestOwner");
                EntityPig pig = new EntityPig(world);
                pig.setPosition(treadmill.getMidCoord(0), y + 0.175D, treadmill.getMidCoord(1));
                world.spawnEntityInWorld(pig);

                refs[0] = world;
                refs[1] = treadmill;
                refs[2] = constructor;
                refs[3] = pig;
            }
        }));

        steps.add(at(20, new Runnable() {

            @Override
            public void run() {
                TileEntityTreadmill treadmill = (TileEntityTreadmill) refs[1];
                if (treadmill == null) {
                    return;
                }
                check("the idle scan latched the pig", treadmill.latchedEnt == refs[3]);
                check("the latched treadmill generates power", treadmill.powerOutput() > 0.0F);
            }
        }));

        steps.add(at(80, new Runnable() {

            @Override
            public void run() {
                TileEntityShellConstructor constructor = (TileEntityShellConstructor) refs[2];
                if (constructor == null) {
                    return;
                }
                check("the constructor advanced on real treadmill power", constructor.constructionProgress > 0.0F);
            }
        }));

        return new Scenario("treadmill and pig", steps, new Runnable() {

            @Override
            public void run() {
                if (refs[3] instanceof EntityPig) {
                    ((EntityPig) refs[3]).setDead();
                }
                WorldServer world = (WorldServer) refs[0];
                if (world != null) {
                    int x = pos[0];
                    int z = pos[1];
                    int y = ServerGameTests.TEST_Y;
                    world.setBlockToAir(x, y, z);
                    world.setBlockToAir(x + 1, y, z);
                    world.setBlockToAir(x + 1, y + 1, z);
                    world.setBlockToAir(x, y - 1, z);
                    world.setBlockToAir(x + 1, y - 1, z);
                }
                removeStoredRecords("GameTestOwner");
                ShellHandler.clear();
            }
        });
    }

    /**
     * Arming a registered shell with {@link TileEntityDualVertical#RESYNC_START} is what the death handler does; this
     * scenario proves the 120-tick state machine runs to completion on a live server tick and unregisters the body.
     * The event dispatch itself is unit-tested (it needs a player with a network handler in game).
     */
    private static Scenario deathResyncCountdown() {
        final Object[] refs = new Object[2];
        final int[] pos = new int[2];
        List<Step> steps = new ArrayList<>();

        steps.add(at(1, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                int[] spot = ServerGameTests.findClearSpot(world);
                if (spot == null) {
                    check("found a clear spot for the resync scenario", false);
                    return;
                }

                int x = spot[0] + 6;
                int z = spot[1] + 6;
                int y = ServerGameTests.TEST_Y;
                pos[0] = x;
                pos[1] = z;

                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);
                world.setBlock(x, y + 1, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);

                TileEntityShellStorage storage = (TileEntityShellStorage) world.getTileEntity(x, y, z);
                if (storage == null) {
                    check("placed the shell storage", false);
                    return;
                }

                storage.setPlayerName("GameTestPlayer");
                storage.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
                ShellHandler.addShell("GameTestPlayer", storage, false);
                storage.resyncPlayer = TileEntityDualVertical.RESYNC_START;
                refs[0] = world;
                refs[1] = storage;
            }
        }));

        steps.add(at(TileEntityDualVertical.RESYNC_START + 20, new Runnable() {

            @Override
            public void run() {
                TileEntityShellStorage storage = (TileEntityShellStorage) refs[1];
                if (storage == null) {
                    return;
                }
                check(
                    "the resync countdown reached the done state",
                    storage.resyncPlayer <= TileEntityDualVertical.RESYNC_DONE);
                check("the shell was unregistered at the end", !ShellHandler.isShellAlreadyRegistered(storage));
                check("the in-progress marker was cleared", !ShellHandler.syncInProgress.containsKey("GameTestPlayer"));
            }
        }));

        return new Scenario("death resync countdown", steps, new Runnable() {

            @Override
            public void run() {
                WorldServer world = (WorldServer) refs[0];
                if (world != null) {
                    int x = pos[0];
                    int z = pos[1];
                    int y = ServerGameTests.TEST_Y;
                    world.setBlockToAir(x, y, z);
                    world.setBlockToAir(x, y + 1, z);
                    world.setBlockToAir(x, y - 1, z);
                }
                removeStoredRecords("GameTestPlayer");
                ShellHandler.clear();
            }
        });
    }

    /**
     * Saves, unloads and reloads a far chunk. This is the only path that exercises the real chunk NBT round trip for
     * a shell; a unit test cannot reach a chunk save.
     */
    private static Scenario chunkSaveUnloadReload() {
        final int x = 2000;
        final int z = 2000;
        final int y = ServerGameTests.TEST_Y;
        List<Step> steps = new ArrayList<>();

        steps.add(at(1, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_CONSTRUCTOR, 3);
                world.setBlock(x, y + 1, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_CONSTRUCTOR, 3);

                TileEntity tile = world.getTileEntity(x, y, z);
                if (!(tile instanceof TileEntityShellConstructor)) {
                    check("placed the far constructor", false);
                    return;
                }

                TileEntityShellConstructor constructor = (TileEntityShellConstructor) tile;
                constructor.setPlayerName("SaveTest");
                constructor.setName("Saved");
                constructor.constructionProgress = 1234.5F;
                // A named constructor registers as a chunk loader on its tick, which would force the chunk to stay
                // loaded; release the ticket so the unload half of this scenario is possible.
                ChunkLoadHandler.removeShellAsChunkloader(constructor);
                ShellHandler.addShell("SaveTest", constructor, false);
                List<ShellRegistryData.Record> stored = ShellHandler.storedShells("SaveTest");
                check("the far constructor is recorded in the shell registry", stored.size() == 1);
                if (stored.size() == 1) {
                    ShellRegistryData.Record record = stored.get(0);
                    check("the stored record has the constructor's x", record.x == 2000);
                    check("the stored record has dimension 0", record.dimension == 0);
                    check("the stored record is a constructor", "constructor".equals(record.type));
                }
            }
        }));

        steps.add(at(2, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                TileEntity tile = world.getTileEntity(x, y, z);
                if (tile instanceof TileEntityDualVertical) {
                    ChunkLoadHandler.removeShellAsChunkloader((TileEntityDualVertical) tile);
                }
                world.getChunkProvider()
                    .saveChunks(false, null);
                // unloadQueuedChunks only drops chunks that were marked; mark this one first.
                if (world.getChunkProvider() instanceof ChunkProviderServer) {
                    ((ChunkProviderServer) world.getChunkProvider()).unloadChunksIfNotNearSpawn(x >> 4, z >> 4);
                }
                world.getChunkProvider()
                    .unloadQueuedChunks();
                check(
                    "the far chunk unloaded after the save",
                    !world.getChunkProvider()
                        .chunkExists(x >> 4, z >> 4));
                check(
                    "the stored record survives the chunk unload",
                    ShellHandler.storedShells("SaveTest")
                        .size() == 1);
            }
        }));

        steps.add(at(3, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                world.getChunkProvider()
                    .loadChunk(x >> 4, z >> 4);

                TileEntity tile = world.getTileEntity(x, y, z);
                check("the constructor reloads from the saved chunk", tile instanceof TileEntityShellConstructor);
                if (tile instanceof TileEntityShellConstructor) {
                    TileEntityShellConstructor constructor = (TileEntityShellConstructor) tile;
                    check(
                        "the saved owner survives the chunk round trip",
                        "SaveTest".equals(constructor.getPlayerName()));
                    check("the saved name survives the chunk round trip", "Saved".equals(constructor.getName()));
                    check(
                        "the saved progress survives the chunk round trip",
                        constructor.constructionProgress == 1234.5F);
                }
            }
        }));

        steps.add(at(10, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                TileEntity tile = world.getTileEntity(x, y, z);
                boolean isConstructor = tile instanceof TileEntityShellConstructor;
                check("the reloaded constructor is still present", isConstructor);
                if (isConstructor) {
                    check(
                        "the reloaded constructor re-registered as a live shell",
                        ShellHandler.isShellAlreadyRegistered((TileEntityShellConstructor) tile));
                }
                check(
                    "re-registration does not duplicate the stored record",
                    ShellHandler.storedShells("SaveTest")
                        .size() == 1);
            }
        }));

        return new Scenario("chunk save, unload and reload", steps, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                world.setBlockToAir(x, y, z);
                world.setBlockToAir(x, y + 1, z);
                world.setBlockToAir(x, y - 1, z);
                world.getChunkProvider()
                    .saveChunks(false, null);
                removeStoredRecords("SaveTest");
                ShellHandler.clear();
            }
        });
    }

    /**
     * Breaks a storage that is mid-sync with a stored inventory. That path builds a {@code FakePlayer} to simulate
     * the player's drops, which cannot run in a plain JVM (it boots the recipe registry), so the in-game harness is the
     * only place it can be asserted.
     */
    private static Scenario breakSyncingStorage() {
        final Object[] refs = new Object[2];
        final int[] pos = new int[2];
        List<Step> steps = new ArrayList<>();

        steps.add(at(1, new Runnable() {

            @Override
            public void run() {
                WorldServer world = ServerGameTests.overworld();
                int[] spot = ServerGameTests.findClearSpot(world);
                if (spot == null) {
                    check("found a clear spot for the dump scenario", false);
                    return;
                }

                int x = spot[0];
                int z = spot[1] + 4;
                int y = ServerGameTests.TEST_Y;
                pos[0] = x;
                pos[1] = z;

                world.setBlock(x, y - 1, z, Blocks.stone);
                world.setBlock(x, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);
                world.setBlock(x, y + 1, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE, 3);
                // Keep the unit powered: an unpowered storage deregisters itself on its tick and reset() would clear
                // the syncing flag and the stored inventory before the break.
                world.setBlock(x + 1, y, z, Blocks.redstone_block);

                TileEntityShellStorage storage = (TileEntityShellStorage) world.getTileEntity(x, y, z);
                if (storage == null) {
                    check("placed the syncing storage", false);
                    return;
                }

                TileEntity top = world.getTileEntity(x, y + 1, z);
                if (top instanceof TileEntityDualVertical) {
                    // Manual placement skips the placer's setup(); wire the halves so breakBlock resolves the bottom.
                    storage.setup((TileEntityDualVertical) top, false, 2);
                    ((TileEntityDualVertical) top).setup(storage, true, 2);
                }

                storage.setPlayerName("DumpTest");
                storage.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
                storage.syncing = true;
                NBTTagList inventory = new NBTTagList();
                NBTTagCompound itemTag = new ItemStack(Items.diamond).writeToNBT(new NBTTagCompound());
                itemTag.setByte("Slot", (byte) 0);
                inventory.appendTag(itemTag);
                NBTTagCompound playerNbt = new NBTTagCompound();
                playerNbt.setTag("Inventory", inventory);
                storage.setPlayerNBT(playerNbt);
                ShellHandler.addShell("DumpTest", storage, false);
                refs[0] = world;
            }
        }));

        steps.add(at(2, new Runnable() {

            @Override
            public void run() {
                WorldServer world = (WorldServer) refs[0];
                if (world == null) {
                    return;
                }

                int x = pos[0];
                int z = pos[1];
                int y = ServerGameTests.TEST_Y;

                TileEntity broken = world.getTileEntity(x, y, z);
                boolean syncing = broken instanceof TileEntityShellStorage && ((TileEntityShellStorage) broken).syncing;
                boolean settled = broken instanceof TileEntityDualVertical
                    && ((TileEntityDualVertical) broken).resyncPlayer == TileEntityDualVertical.RESYNC_ABORT;
                boolean stored = broken instanceof TileEntityDualVertical
                    && ((TileEntityDualVertical) broken).getPlayerNBT()
                        .hasKey("Inventory");
                check("the broken storage is still syncing", syncing);
                check("the broken storage is settled at the abort tick", settled);
                check("the broken storage still holds its inventory", stored);

                Sync.blockDualVertical
                    .breakBlock(world, x, y, z, Sync.blockDualVertical, BlockDualVertical.META_SHELL_STORAGE);

                List items = world.getEntitiesWithinAABB(
                    EntityItem.class,
                    AxisAlignedBB.getBoundingBox(x - 2, y - 1, z - 2, x + 3, y + 3, z + 3));
                boolean dumped = false;
                for (Object element : items) {
                    if (element instanceof EntityItem && ((EntityItem) element).getEntityItem()
                        .getItem() == Items.diamond) {
                        dumped = true;
                        break;
                    }
                }

                check("a syncing storage dumps its stored inventory (items near: " + items.size() + ")", dumped);
                check("the syncing storage block is gone", world.getBlock(x, y, z) == Blocks.air);
            }
        }));

        return new Scenario("break a syncing storage", steps, new Runnable() {

            @Override
            public void run() {
                WorldServer world = (WorldServer) refs[0];
                if (world != null) {
                    int x = pos[0];
                    int z = pos[1];
                    int y = ServerGameTests.TEST_Y;
                    world.setBlockToAir(x, y, z);
                    world.setBlockToAir(x, y + 1, z);
                    world.setBlockToAir(x, y - 1, z);
                    world.setBlockToAir(x + 1, y, z);
                }
                removeStoredRecords("DumpTest");
                ShellHandler.clear();
            }
        });
    }

    // ------------------------------------------------------------------ plumbing

    private static void removeStoredRecords(String playerName) {
        if (ShellHandler.getRegistryData() == null) {
            return;
        }
        for (ShellRegistryData.Record record : new ArrayList<>(ShellHandler.storedShells(playerName))) {
            if (record != null) {
                ShellHandler.removeStored(record);
            }
        }
    }

    private static Step at(final int tick, final Runnable action) {
        return new Step() {

            @Override
            public int tick() {
                return tick;
            }

            @Override
            public void run() {
                try {
                    action.run();
                } catch (Throwable t) {
                    t.printStackTrace();
                    check("scenario step at tick " + tick + " completed without throwing: " + t, false);
                }
            }
        };
    }

    private static void check(String description, boolean condition) {
        ServerGameTests.check(description, condition);
    }
}
