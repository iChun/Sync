package com.mrfuzzihead.sync.block;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBed;
import net.minecraft.item.ItemNameTag;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.MorphCompat;
import com.mrfuzzihead.sync.common.item.ItemSyncBlockPlacer;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.ICrashCallable;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import ichun.common.core.config.Config;
import ichun.common.core.network.AbstractPacket;
import ichun.common.core.network.PacketHandler;

/**
 * Interaction tests for the dual vertical block: entering a powered storage unit, the gates that stop it, creating
 * and finishing a shell constructor, renaming and marking a storage, breaking a half (drop, ownership warning and the
 * sync-fail kill). Behavior coverage that the geometry/neighbour suite in {@link BlockDualVerticalTest} does not reach.
 */
public class BlockDualVerticalInteractionTest {

    private Config previousConfig;

    private Block previousBlock;

    private Item previousPlacer;

    private boolean previousMorph;

    private Config config;

    private World world;

    private BlockDualVertical block;

    private ServerConfigurationManager configurationManager;

    private MockedStatic<FMLCommonHandler> fml;

    private MockedStatic<PacketHandler> packets;

    private List<AbstractPacket> sentToPlayer;

    @Before
    public void setUp() throws Exception {
        this.previousConfig = Sync.config;
        this.previousBlock = Sync.blockDualVertical;
        this.previousPlacer = Sync.itemBlockPlacer;
        this.previousMorph = Sync.hasMorphMod;
        Sync.hasMorphMod = false;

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

        seedLoaderInstance();
        MinecraftServer server = mock(MinecraftServer.class);
        this.configurationManager = mock(ServerConfigurationManager.class);
        when(server.getConfigurationManager()).thenReturn(this.configurationManager);
        FMLCommonHandler fmlInstance = mock(FMLCommonHandler.class);
        when(fmlInstance.getMinecraftServerInstance()).thenReturn(server);
        this.fml = Mockito.mockStatic(FMLCommonHandler.class);
        this.fml.when(FMLCommonHandler::instance)
            .thenReturn(fmlInstance);

        this.packets = Mockito.mockStatic(PacketHandler.class);
        this.sentToPlayer = new ArrayList<>();
        this.packets.when(() -> PacketHandler.sendToPlayer(any(), any(AbstractPacket.class), any(EntityPlayer.class)))
            .thenAnswer(invocation -> {
                this.sentToPlayer.add(invocation.getArgument(1));
                return null;
            });
    }

    @After
    public void tearDown() {
        this.packets.close();
        this.fml.close();
        Sync.config = this.previousConfig;
        Sync.blockDualVertical = this.previousBlock;
        Sync.itemBlockPlacer = this.previousPlacer;
        Sync.hasMorphMod = this.previousMorph;
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
        Sync.treadmillEntityHashMap.clear();
    }

    // ------------------------------------------------------------------ entering a storage

    @Test
    public void collidingWithAPoweredStorageEntersIt() {
        TileEntityShellStorage storage = storage(1, 2, 3);
        storage.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.isBlockIndirectlyGettingPowered(1, 2, 3)).thenReturn(true);
        EntityPlayer player = nearPlayer(1, 2, 3);

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, player);

        assertEquals("exactly one enter packet", 1, this.sentToPlayer.size());
        assertTrue(this.sentToPlayer.get(0) instanceof PacketPlayerEnterStorage);
        assertTrue("the unit becomes occupied so the collision cannot repeat", storage.occupied);
        assertEquals("Alice", storage.getPlayerName());
        verify(player).setLocationAndAngles(1.5D, 2.0D, 3.5D, storage.getFacingYaw(), 0.0F);
        verify(this.world).markBlockForUpdate(1, 2, 3);
        verify(this.world).markBlockForUpdate(1, 3, 3);
    }

    @Test
    public void enteringAStorageIsBlockedByEachGate() {
        TileEntityShellStorage unpowered = storage(1, 2, 3);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(unpowered);
        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, nearPlayer(1, 2, 3));
        assertFalse("an unpowered unit must not accept a player", unpowered.occupied);

        TileEntityShellStorage syncing = storage(2, 2, 3);
        syncing.syncing = true;
        when(this.world.isBlockIndirectlyGettingPowered(2, 2, 3)).thenReturn(true);
        when(this.world.getTileEntity(2, 2, 3)).thenReturn(syncing);
        this.block.onEntityCollidedWithBlock(this.world, 2, 2, 3, nearPlayer(2, 2, 3));
        assertFalse("a unit mid-sync must not be re-entered", syncing.occupied);

        TileEntityShellStorage busy = storage(3, 2, 3);
        busy.resyncPlayer = 0;
        when(this.world.isBlockIndirectlyGettingPowered(3, 2, 3)).thenReturn(true);
        when(this.world.getTileEntity(3, 2, 3)).thenReturn(busy);
        this.block.onEntityCollidedWithBlock(this.world, 3, 2, 3, nearPlayer(3, 2, 3));
        assertFalse("an unsettled resync must not be re-entered", busy.occupied);

        TileEntityShellStorage far = storage(4, 2, 3);
        when(this.world.isBlockIndirectlyGettingPowered(4, 2, 3)).thenReturn(true);
        when(this.world.getTileEntity(4, 2, 3)).thenReturn(far);
        EntityPlayer away = player("Alice", false);
        away.posX = 7.5D;
        away.posZ = 7.5D;
        setBoundingBox(away, AxisAlignedBB.getBoundingBox(7.5D, 2.0D, 7.5D, 8.5D, 3.0D, 8.5D));
        this.block.onEntityCollidedWithBlock(this.world, 4, 2, 3, away);
        assertFalse("a player outside the radius must not be seated", far.occupied);

        assertTrue("no gate may send the enter packet", this.sentToPlayer.isEmpty());
    }

    @Test
    public void collidingWithTheTopHalfEntersThroughTheBottomHalf() {
        TileEntityShellStorage bottom = storage(5, 2, 3);
        bottom.resyncPlayer = -10;
        TileEntityShellStorage top = storage(5, 3, 3);
        top.top = true;
        when(this.world.getTileEntity(5, 3, 3)).thenReturn(top);
        when(this.world.getTileEntity(5, 2, 3)).thenReturn(bottom);
        when(this.world.isBlockIndirectlyGettingPowered(5, 2, 3)).thenReturn(true);

        this.block.onEntityCollidedWithBlock(this.world, 5, 3, 3, nearPlayer(5, 2, 3));

        assertTrue(bottom.occupied);
        assertEquals(1, this.sentToPlayer.size());
    }

    // ------------------------------------------------------------------ shell constructor

    @Test
    public void samplingAConstructorNamesTheShellAndHurtsThePlayer() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", false);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertEquals("Alice", constructor.getPlayerName());
        verify(player).attackEntityFrom(DamageSource.outOfWorld, 2);
        assertEquals("the shared damage type must be restored", "outOfWorld", DamageSource.outOfWorld.damageType);
        verify(this.world).markBlockForUpdate(10, 64, 10);
        verify(this.world).markBlockForUpdate(10, 65, 10);
    }

    @Test
    public void aCreativeOwnerCanFinishAConstructor() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        constructor.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", true);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertEquals(48000.0F, constructor.constructionProgress, 0.0F);
        verify(player, never()).attackEntityFrom(any(DamageSource.class), any(Float.class));
        verify(this.world).markBlockForUpdate(10, 64, 10);
        verify(this.world).markBlockForUpdate(10, 65, 10);
    }

    @Test
    public void aSecondPlayerCannotSampleSomeoneElsesConstructor() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        constructor.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player("Bob", true), 1, 0.5F, 0.5F, 0.5F));

        assertEquals("Alice", constructor.getPlayerName());
    }

    // ------------------------------------------------------------------ storage items

    @Test
    public void aNameTagRenamesAStorage() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        ItemStack tag = new ItemStack(new ItemNameTag());
        tag.setStackDisplayName("Home");
        when(player.getCurrentEquippedItem()).thenReturn(tag);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertEquals("Home", storage.getName());
        // The production check is post-decrement (`stackSize-- <= 0`), so a one-item tag is consumed to size zero
        // rather than cleared from the hand; vanilla drops zero-sized stacks on the next inventory update.
        assertEquals(0, tag.stackSize);
        verify(this.world).markBlockForUpdate(10, 64, 10);
        verify(this.world).markBlockForUpdate(10, 65, 10);
    }

    @Test
    public void aBedTogglesTheHomeFlag() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemBed()));

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertTrue(storage.isHomeUnit);
        verify(this.world).markBlockForUpdate(10, 64, 10);
        verify(this.world).markBlockForUpdate(10, 65, 10);
    }

    @Test
    public void aBedTogglesAnExistingHomeUnitOff() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        storage.isHomeUnit = true;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemBed()));

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertFalse(storage.isHomeUnit);
    }

    // ------------------------------------------------------------------ breaking a half

    @Test
    public void breakingAConstructorDropsOnePlacerAndWarnsOtherPlayers() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        bottom.setPlayerName("Alice");
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);

        verify(this.world).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 65, 10);
        verify(this.world).setBlockToAir(10, 64, 10);
        ArgumentCaptor<EntityItem> drop = ArgumentCaptor.forClass(EntityItem.class);
        verify(this.world).spawnEntityInWorld(drop.capture());
        assertNotNull(drop.getValue());
        assertEquals(
            "a constructor drops the constructor placer",
            BlockDualVertical.META_SHELL_CONSTRUCTOR,
            drop.getValue()
                .getEntityItem()
                .getItemDamage());
        assertEquals(10, drop.getValue().delayBeforeCanPickup);
        verify(this.configurationManager).sendChatMsg(any(ChatComponentTranslation.class));
    }

    @Test
    public void creativePlayersDoNotGetAPlacerDrop() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.removedByPlayer(this.world, player("Bob", true), 10, 64, 10, true);

        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void breakingWithAStalePartnerLinkClearsThePartner() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        // The top half keeps no back link: a stale/orphaned pair.
        top.pair = null;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);

        verify(this.world).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 65, 10);
        verify(this.world, Mockito.times(1)).spawnEntityInWorld(any(EntityItem.class));
    }

    @Test
    public void breakBlockWithAStalePartnerLinkClearsThePartner() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        top.pair = null;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        verify(this.world).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 65, 10);
    }

    @Test
    public void breakingTheTopHalfDropsOnePlacerAndClearsTheBottom() {
        TileEntityShellStorage bottom = storage(10, 64, 10);
        TileEntityShellStorage top = storage(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 65, 10, true);

        verify(this.world).playAuxSFX(2001, 10, 64, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 64, 10);
        ArgumentCaptor<EntityItem> drop = ArgumentCaptor.forClass(EntityItem.class);
        verify(this.world, Mockito.times(1)).spawnEntityInWorld(drop.capture());
        assertEquals(
            "a top storage half drops the storage placer",
            BlockDualVertical.META_SHELL_STORAGE,
            drop.getValue()
                .getEntityItem()
                .getItemDamage());
    }

    @Test
    public void onEntityCollidedWithBlockOnAConstructorDoesNothing() {
        TileEntityShellConstructor constructor = constructor(1, 2, 3);
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(constructor);
        when(this.world.getTileEntity(1, 1, 3)).thenReturn(null);

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, nearPlayer(1, 2, 3));

        assertTrue(this.sentToPlayer.isEmpty());
        assertEquals("", constructor.getPlayerName());
        verify(this.world, never()).markBlockForUpdate(1, 2, 3);
        verify(this.world, never()).markBlockForUpdate(1, 3, 3);
    }

    @Test
    public void breakingDuringTheSyncWindowKillsTheSyncingPlayer() {
        TileEntityShellStorage bottom = storage(10, 64, 10);
        bottom.syncing = true;
        bottom.resyncPlayer = 30;
        TileEntityShellStorage top = storage(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        EntityPlayerMP syncingPlayer = mock(EntityPlayerMP.class);
        when(this.configurationManager.func_152612_a("")).thenReturn(syncingPlayer);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        verify(syncingPlayer).attackEntityFrom(DamageSource.outOfWorld, Float.MAX_VALUE);
        assertTrue("the aborted sync must be forgotten", ShellHandler.syncInProgress.isEmpty());
    }

    // ------------------------------------------------------------------ helpers

    private TileEntityShellStorage storage(int x, int y, int z) {
        return storageOn(this.world, x, y, z);
    }

    private TileEntityShellStorage storageOn(World world, int x, int y, int z) {
        TileEntityShellStorage storage = new TileEntityShellStorage();
        storage.setWorldObj(world);
        storage.top = false;
        storage.xCoord = x;
        storage.yCoord = y;
        storage.zCoord = z;
        storage.face = 2;
        return storage;
    }

    private TileEntityShellConstructor constructor(int x, int y, int z) {
        TileEntityShellConstructor constructor = new TileEntityShellConstructor();
        constructor.setWorldObj(this.world);
        constructor.top = false;
        constructor.xCoord = x;
        constructor.yCoord = y;
        constructor.zCoord = z;
        constructor.face = 2;
        return constructor;
    }

    private EntityPlayer player(String name, boolean creative) {
        EntityPlayer player = mock(EntityPlayer.class);
        player.capabilities = new PlayerCapabilities();
        player.capabilities.isCreativeMode = creative;
        when(player.getCommandSenderName()).thenReturn(name);
        return player;
    }

    private EntityPlayer nearPlayer(int x, int y, int z) {
        EntityPlayer player = player("Alice", false);
        player.posX = x + 0.5D;
        player.posZ = z + 0.5D;
        setBoundingBox(player, AxisAlignedBB.getBoundingBox(x + 0.5D, y, z + 0.5D, x + 1.5D, y + 1, z + 1.5D));
        return player;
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

    private static void attachWorldProvider(World world) {
        try {
            Field field = World.class.getField("provider");
            field.setAccessible(true);
            field.set(world, mock(WorldProvider.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to attach a world provider", e);
        }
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

    // ------------------------------------------------------------------ activation gaps

    @Test
    public void activatingTopConstructorUsesBottomPair() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);

        assertTrue(this.block.onBlockActivated(this.world, 10, 65, 10, player("Alice", true), 1, 0.5F, 0.5F, 0.5F));
        assertEquals("Alice", bottom.getPlayerName());
    }

    @Test
    public void activatingTopHalfWithMissingPairStillUsesTopConstructor() {
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(null);

        assertTrue(this.block.onBlockActivated(this.world, 10, 65, 10, player("Alice", true), 1, 0.5F, 0.5F, 0.5F));
        assertEquals("Alice", top.getPlayerName());
    }

    @Test
    public void morphedPlayerCannotCreateAShell() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", false);
        try (MockedStatic<MorphCompat> morph = Mockito.mockStatic(MorphCompat.class)) {
            morph.when(() -> MorphCompat.hasMorph("Alice"))
                .thenReturn(true);
            Sync.hasMorphMod = true;
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        } finally {
            Sync.hasMorphMod = false;
        }
        assertEquals("", constructor.getPlayerName());
        verify(player).addChatMessage(any(ChatComponentTranslation.class));
    }

    @Test
    public void unmorphedPlayerStillCreatesAShellWhenMorphModIsLoaded() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", false);
        try (MockedStatic<MorphCompat> morph = Mockito.mockStatic(MorphCompat.class)) {
            morph.when(() -> MorphCompat.hasMorph("Alice"))
                .thenReturn(false);
            Sync.hasMorphMod = true;
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        } finally {
            Sync.hasMorphMod = false;
        }
        assertEquals("Alice", constructor.getPlayerName());
        verify(player, never()).addChatMessage(any(ChatComponentTranslation.class));
    }

    @Test
    public void creativeSamplingDoesNotHurtThePlayer() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", true);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        assertEquals("Alice", constructor.getPlayerName());
        verify(player, never()).attackEntityFrom(any(DamageSource.class), any(Float.class));
    }

    @Test
    public void remoteSamplingDoesNotHurtThePlayer() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        EntityPlayer player = player("Alice", false);
        this.world.isRemote = true;
        try {
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
            verify(player, never()).attackEntityFrom(any(DamageSource.class), any(Float.class));
        } finally {
            this.world.isRemote = false;
        }
        assertEquals("Alice", constructor.getPlayerName());
    }

    @Test
    public void nonCreativeOwnerCannotFinishAConstructor() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        constructor.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player("Alice", false), 1, 0.5F, 0.5F, 0.5F));
        assertEquals(0.0F, constructor.constructionProgress, 0.0F);
    }

    @Test
    public void remoteCreativeOwnerFinishesAConstructorWithoutUpdatingProgress() {
        TileEntityShellConstructor constructor = constructor(10, 64, 10);
        constructor.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(constructor);
        this.world.isRemote = true;
        try {
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player("Alice", true), 1, 0.5F, 0.5F, 0.5F));
            assertEquals(0.0F, constructor.constructionProgress, 0.0F);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void emptyHandOnStorageDoesNothing() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player("Alice", false), 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void unrelatedItemOnStorageDoesNothing() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        when(player.getCurrentEquippedItem()).thenReturn(mock(ItemStack.class));

        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void redundantNameTagOperationsReturnFalse() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        ItemStack unnamedTag = new ItemStack(new ItemNameTag());
        when(player.getCurrentEquippedItem()).thenReturn(unnamedTag);
        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));

        storage.setName("Home");
        ItemStack matchingTag = new ItemStack(new ItemNameTag());
        matchingTag.setStackDisplayName("Home");
        when(player.getCurrentEquippedItem()).thenReturn(matchingTag);
        assertFalse(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
    }

    @Test
    public void unnamedNameTagClearsAnExistingStorageName() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        storage.setName("Home");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemNameTag()));

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals("", storage.getName());
    }

    @Test
    public void zeroSizeNameTagConsumesTheEquippedSlot() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        ItemStack tag = new ItemStack(new ItemNameTag());
        tag.setStackDisplayName("Home");
        tag.stackSize = 0;
        when(player.getCurrentEquippedItem()).thenReturn(tag);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        verify(player).setCurrentItemOrArmor(0, null);
    }

    @Test
    public void creativeNameTagRenameDoesNotConsumeTheTag() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", true);
        ItemStack tag = new ItemStack(new ItemNameTag());
        tag.setStackDisplayName("Home");
        when(player.getCurrentEquippedItem()).thenReturn(tag);

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(1, tag.stackSize);
        verify(player, never()).setCurrentItemOrArmor(0, null);
    }

    @Test
    public void renamingWithOnlinePlayerUpdatesTheirShellList() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        storage.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        ItemStack tag = new ItemStack(new ItemNameTag());
        tag.setStackDisplayName("Home");
        when(player.getCurrentEquippedItem()).thenReturn(tag);
        when(this.configurationManager.func_152612_a("Alice")).thenReturn(mock(EntityPlayerMP.class));

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        verify(this.configurationManager).func_152612_a("Alice");
    }

    @Test
    public void bedToggleWithOnlinePlayerUpdatesTheirShellList() {
        TileEntityShellStorage storage = storage(10, 64, 10);
        storage.setPlayerName("Alice");
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(storage);
        EntityPlayer player = player("Alice", false);
        when(player.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemBed()));
        when(this.configurationManager.func_152612_a("Alice")).thenReturn(mock(EntityPlayerMP.class));

        assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, player, 1, 0.5F, 0.5F, 0.5F));
        assertTrue(storage.isHomeUnit);
        verify(this.configurationManager).func_152612_a("Alice");
    }

    @Test
    public void storageItemActionsOnRemoteWorldSkipOnlinePlayerUpdates() {
        TileEntityShellStorage tagStorage = storage(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(tagStorage);
        EntityPlayer tagPlayer = player("Alice", false);
        ItemStack tag = new ItemStack(new ItemNameTag());
        tag.setStackDisplayName("Home");
        when(tagPlayer.getCurrentEquippedItem()).thenReturn(tag);

        TileEntityShellStorage bedStorage = storage(11, 64, 10);
        when(this.world.getTileEntity(11, 64, 10)).thenReturn(bedStorage);
        EntityPlayer bedPlayer = player("Bob", false);
        when(bedPlayer.getCurrentEquippedItem()).thenReturn(new ItemStack(new ItemBed()));

        this.world.isRemote = true;
        try {
            assertTrue(this.block.onBlockActivated(this.world, 10, 64, 10, tagPlayer, 1, 0.5F, 0.5F, 0.5F));
            assertTrue(this.block.onBlockActivated(this.world, 11, 64, 10, bedPlayer, 1, 0.5F, 0.5F, 0.5F));
        } finally {
            this.world.isRemote = false;
        }
        verify(this.configurationManager, never()).func_152612_a(any(String.class));
    }

    // ------------------------------------------------------------------ collision gaps

    @Test
    public void fakePlayerDoesNotEnterAStorage() {
        TileEntityShellStorage storage = storage(1, 2, 3);
        storage.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.isBlockIndirectlyGettingPowered(1, 2, 3)).thenReturn(true);

        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, mock(FakePlayer.class));

        assertFalse(storage.occupied);
        assertTrue(this.sentToPlayer.isEmpty());
    }

    @Test
    public void topStorageWithoutBottomPairDoesNothing() {
        TileEntityShellStorage top = storage(5, 3, 3);
        top.top = true;
        when(this.world.getTileEntity(5, 3, 3)).thenReturn(top);
        when(this.world.getTileEntity(5, 2, 3)).thenReturn(null);

        this.block.onEntityCollidedWithBlock(this.world, 5, 3, 3, nearPlayer(5, 3, 3));

        assertFalse(top.occupied);
        assertTrue(this.sentToPlayer.isEmpty());
    }

    @Test
    public void remoteWorldDoesNotEnterStorage() {
        TileEntityShellStorage storage = storage(1, 2, 3);
        storage.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.isBlockIndirectlyGettingPowered(1, 2, 3)).thenReturn(true);
        this.world.isRemote = true;
        try {
            this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, nearPlayer(1, 2, 3));
            assertFalse(storage.occupied);
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void unpoweredNearOrPoweredFarStorageDoesNotAcceptPlayer() {
        TileEntityShellStorage unpowered = storage(1, 2, 3);
        unpowered.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(unpowered);
        this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, nearPlayer(1, 2, 3));
        assertFalse(unpowered.occupied);

        TileEntityShellStorage far = storage(2, 2, 3);
        far.resyncPlayer = -10;
        when(this.world.getTileEntity(2, 2, 3)).thenReturn(far);
        when(this.world.isBlockIndirectlyGettingPowered(2, 2, 3)).thenReturn(true);
        EntityPlayer away = player("Alice", false);
        away.posX = 7.5D;
        away.posZ = 7.5D;
        setBoundingBox(away, AxisAlignedBB.getBoundingBox(7.5D, 2.0D, 7.5D, 8.5D, 3.0D, 8.5D));
        this.block.onEntityCollidedWithBlock(this.world, 2, 2, 3, away);
        assertFalse(far.occupied);
        assertTrue(this.sentToPlayer.isEmpty());
    }

    @Test
    public void morphedPlayerCollisionDoesNotSendEnterPacket() {
        TileEntityShellStorage storage = storage(1, 2, 3);
        storage.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.isBlockIndirectlyGettingPowered(1, 2, 3)).thenReturn(true);
        EntityPlayer player = nearPlayer(1, 2, 3);
        try (MockedStatic<MorphCompat> morph = Mockito.mockStatic(MorphCompat.class)) {
            morph.when(() -> MorphCompat.hasMorph("Alice"))
                .thenReturn(true);
            Sync.hasMorphMod = true;
            this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, player);
        } finally {
            Sync.hasMorphMod = false;
        }
        assertTrue(this.sentToPlayer.isEmpty());
        verify(player).addChatMessage(any(ChatComponentTranslation.class));
        assertTrue(storage.occupied);
    }

    @Test
    public void unmorphedPlayerCollisionEntersWhenMorphModIsLoaded() {
        TileEntityShellStorage storage = storage(1, 2, 3);
        storage.resyncPlayer = -10;
        when(this.world.getTileEntity(1, 2, 3)).thenReturn(storage);
        when(this.world.isBlockIndirectlyGettingPowered(1, 2, 3)).thenReturn(true);
        EntityPlayer player = nearPlayer(1, 2, 3);
        try (MockedStatic<MorphCompat> morph = Mockito.mockStatic(MorphCompat.class)) {
            morph.when(() -> MorphCompat.hasMorph("Alice"))
                .thenReturn(false);
            Sync.hasMorphMod = true;
            this.block.onEntityCollidedWithBlock(this.world, 1, 2, 3, player);
        } finally {
            Sync.hasMorphMod = false;
        }
        assertEquals(1, this.sentToPlayer.size());
        assertTrue(this.sentToPlayer.get(0) instanceof PacketPlayerEnterStorage);
    }

    // ------------------------------------------------------------------ breaking gaps

    @Test
    public void breakBlockNamedCompleteConstructorBroadcastsShellDeath() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        bottom.setPlayerName("Alice");
        bottom.constructionProgress = 48000.0F;
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        this.packets
            .verify(() -> PacketHandler.sendToAllAround(any(), any(PacketShellDeath.class), any(TargetPoint.class)));
    }

    @Test
    public void breakBlockNamedIncompleteConstructorSkipsShellDeath() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        bottom.setPlayerName("Alice");
        bottom.constructionProgress = 0.0F;
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        this.packets.verify(
            () -> PacketHandler.sendToAllAround(any(), any(PacketShellDeath.class), any(TargetPoint.class)),
            Mockito.never());
    }

    @Test
    public void breakBlockTopHalfClearsBottomPair() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 10, 65, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        verify(this.world).playAuxSFX(2001, 10, 64, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(10, 64, 10);
    }

    @Test
    public void breakBlockTopHalfWithStaleSameClassPartnerClearsPartner() {
        TileEntityShellConstructor bottom = constructor(12, 64, 10);
        TileEntityShellConstructor top = constructor(12, 65, 10);
        top.top = true;
        top.pair = null;
        when(this.world.getTileEntity(12, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(12, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 12, 65, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        verify(this.world).playAuxSFX(2001, 12, 64, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world).setBlockToAir(12, 64, 10);
    }

    @Test
    public void breakBlockIgnoresPartnerOfDifferentClass() {
        TileEntityShellConstructor bottom = constructor(14, 64, 10);
        TileEntityShellStorage top = storage(14, 65, 10);
        top.top = true;
        top.pair = null;
        when(this.world.getTileEntity(14, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(14, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 14, 64, 10, this.block, BlockDualVertical.META_SHELL_CONSTRUCTOR);

        verify(this.world, never()).playAuxSFX(2001, 14, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world, never()).setBlockToAir(14, 65, 10);
    }

    @Test
    public void breakBlockStorageSyncAbortWithoutInventoryOrSyncingSkipsFakePlayer() {
        TileEntityShellStorage noInventory = storage(20, 64, 10);
        noInventory.syncing = true;
        noInventory.resyncPlayer = -10;
        TileEntityShellStorage noInventoryTop = storage(20, 65, 10);
        noInventoryTop.top = true;
        noInventory.pair = noInventoryTop;
        noInventoryTop.pair = noInventory;
        when(this.world.getTileEntity(20, 64, 10)).thenReturn(noInventory);
        when(this.world.getTileEntity(20, 65, 10)).thenReturn(noInventoryTop);

        this.block.breakBlock(this.world, 20, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        TileEntityShellStorage notSyncing = storage(21, 64, 10);
        notSyncing.syncing = false;
        notSyncing.resyncPlayer = -10;
        TileEntityShellStorage notSyncingTop = storage(21, 65, 10);
        notSyncingTop.top = true;
        notSyncing.pair = notSyncingTop;
        notSyncingTop.pair = notSyncing;
        when(this.world.getTileEntity(21, 64, 10)).thenReturn(notSyncing);
        when(this.world.getTileEntity(21, 65, 10)).thenReturn(notSyncingTop);

        this.block.breakBlock(this.world, 21, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        this.packets.verify(
            () -> PacketHandler.sendToAllAround(any(), any(PacketShellDeath.class), any(TargetPoint.class)),
            Mockito.never());
    }

    @Test
    public void breakBlockStorageSyncAbortDropsInventoryAndHonorsCancelledEvent() {
        WorldServer serverWorld = mock(WorldServer.class);
        attachWorldProvider(serverWorld);
        serverWorld.rand = new Random(1234L);
        this.world = serverWorld;

        TileEntityShellStorage bottom = storageOn(serverWorld, 20, 64, 10);
        bottom.syncing = true;
        bottom.resyncPlayer = -10;
        bottom.setPlayerName("Alice");
        bottom.getPlayerNBT()
            .setTag("Inventory", new NBTTagList());
        TileEntityShellStorage top = storageOn(serverWorld, 20, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(serverWorld.getTileEntity(20, 64, 10)).thenReturn(bottom);
        when(serverWorld.getTileEntity(20, 65, 10)).thenReturn(top);

        TileEntityShellStorage cancelled = storageOn(serverWorld, 21, 64, 10);
        cancelled.syncing = true;
        cancelled.resyncPlayer = -10;
        cancelled.setPlayerName("Alice");
        cancelled.getPlayerNBT()
            .setTag("Inventory", new NBTTagList());
        TileEntityShellStorage cancelledTop = storageOn(serverWorld, 21, 65, 10);
        cancelledTop.top = true;
        cancelled.pair = cancelledTop;
        cancelledTop.pair = cancelled;
        when(serverWorld.getTileEntity(21, 64, 10)).thenReturn(cancelled);
        when(serverWorld.getTileEntity(21, 65, 10)).thenReturn(cancelledTop);

        EventBus eventBus = mock(EventBus.class);
        EventBus previousBus = swapEventBus(eventBus);
        try (MockedConstruction<FakePlayer> construction = Mockito
            .mockConstruction(FakePlayer.class, (fake, context) -> {
                fake.inventory = mock(InventoryPlayer.class);
                fake.capturedDrops = new ArrayList<EntityItem>();
                Mockito.doAnswer(invocation -> {
                    fake.capturedDrops
                        .add(new EntityItem(serverWorld, 20.5, 64.0, 10.5, new ItemStack(new ItemNameTag())));
                    return null;
                })
                    .when(fake.inventory)
                    .dropAllItems();
            })) {
            when(eventBus.post(any(PlayerDropsEvent.class))).thenReturn(false);
            this.block.breakBlock(serverWorld, 20, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

            when(eventBus.post(any(PlayerDropsEvent.class))).thenReturn(true);
            this.block.breakBlock(serverWorld, 21, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);
        } finally {
            swapEventBus(previousBus);
        }
        this.packets.verify(
            () -> PacketHandler.sendToAllAround(any(), any(PacketShellDeath.class), any(TargetPoint.class)),
            Mockito.times(2));
    }

    @Test
    public void breakBlockDuringSyncWindowWithMissingPlayerDoesNotThrow() {
        TileEntityShellStorage bottom = storage(10, 64, 10);
        bottom.resyncPlayer = 30;
        TileEntityShellStorage top = storage(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.breakBlock(this.world, 10, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        assertTrue(ShellHandler.syncInProgress.isEmpty());
        verify(this.configurationManager, Mockito.atLeastOnce()).func_152612_a("");
    }

    @Test
    public void breakBlockSyncWindowBoundaryResyncDoesNotKill() {
        EntityPlayerMP syncingPlayer = mock(EntityPlayerMP.class);
        when(this.configurationManager.func_152612_a("")).thenReturn(syncingPlayer);
        TileEntityShellStorage low = storage(30, 64, 10);
        low.resyncPlayer = 25;
        TileEntityShellStorage lowTop = storage(30, 65, 10);
        lowTop.top = true;
        low.pair = lowTop;
        lowTop.pair = low;
        when(this.world.getTileEntity(30, 64, 10)).thenReturn(low);
        when(this.world.getTileEntity(30, 65, 10)).thenReturn(lowTop);
        this.block.breakBlock(this.world, 30, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        TileEntityShellStorage high = storage(31, 64, 10);
        high.resyncPlayer = 120;
        TileEntityShellStorage highTop = storage(31, 65, 10);
        highTop.top = true;
        high.pair = highTop;
        highTop.pair = high;
        when(this.world.getTileEntity(31, 64, 10)).thenReturn(high);
        when(this.world.getTileEntity(31, 65, 10)).thenReturn(highTop);
        this.block.breakBlock(this.world, 31, 64, 10, this.block, BlockDualVertical.META_SHELL_STORAGE);

        verify(syncingPlayer, never()).attackEntityFrom(any(DamageSource.class), any(Float.class));
    }

    // ------------------------------------------------------------------ removedByPlayer gaps

    @Test
    public void removedByPlayerOnClientSkipsPairCleanupAndDrop() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);
        this.world.isRemote = true;
        try {
            this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);
            verify(this.world, never()).playAuxSFX(anyInt(), anyInt(), anyInt(), anyInt(), anyInt());
            verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
        } finally {
            this.world.isRemote = false;
        }
    }

    @Test
    public void removedByPlayerWithoutDualTileDoesNothing() {
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(null);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);

        verify(this.world, never()).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void removedByPlayerWithoutPairTileDoesNothing() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(null);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);

        verify(this.world, never()).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world, never()).spawnEntityInWorld(any(Entity.class));
    }

    @Test
    public void removedByPlayerIgnoresPartnerOfDifferentClass() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        TileEntityShellStorage top = storage(10, 65, 10);
        top.top = true;
        top.pair = null;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.removedByPlayer(this.world, player("Bob", false), 10, 64, 10, true);

        verify(this.world, never()).playAuxSFX(2001, 10, 65, 10, Block.getIdFromBlock(Sync.blockDualVertical));
        verify(this.world, never()).setBlockToAir(10, 65, 10);
        verify(this.world, Mockito.times(1)).spawnEntityInWorld(any(EntityItem.class));
    }

    @Test
    public void breakingOwnShellByOwnerDoesNotWarn() {
        TileEntityShellConstructor bottom = constructor(10, 64, 10);
        bottom.setPlayerName("Alice");
        TileEntityShellConstructor top = constructor(10, 65, 10);
        top.top = true;
        bottom.pair = top;
        top.pair = bottom;
        when(this.world.getTileEntity(10, 64, 10)).thenReturn(bottom);
        when(this.world.getTileEntity(10, 65, 10)).thenReturn(top);

        this.block.removedByPlayer(this.world, player("Alice", false), 10, 64, 10, true);

        verify(this.configurationManager, never()).sendChatMsg(any(ChatComponentTranslation.class));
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
}
