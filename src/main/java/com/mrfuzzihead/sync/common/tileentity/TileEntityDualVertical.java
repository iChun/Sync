package com.mrfuzzihead.sync.common.tileentity;

import java.util.Arrays;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings.GameType;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.packet.PacketNBT;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.TeleporterShell;

import cofh.api.energy.IEnergyHandler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Optional.Interface;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.EntityHelperBase;
import ichun.common.core.network.PacketHandler;
import io.netty.buffer.ByteBuf;

/**
 * Shared base for the two-block shell machines (constructor and storage): pair/top-half bookkeeping, the resync
 * timeline, the player NBT snapshot, description packets and the shared energy-handler surface.
 * <p>
 * {@link TileEntityTreadmill} is deliberately not a subclass: it is also a two-block multiblock but carries no shell
 * state (no owner, no player snapshot, no resync), pairs horizontally by facing rather than vertically, and shares
 * only the energy handlers, which live in {@link EnergyHandlerBase}. Renaming this class to a shell-specific name
 * would also change the public {@code SyncStartEvent#getShell()} type, so the asymmetry is accepted and documented
 * here (audit REF-22).
 */
@Interface(iface = "cofh.api.energy.IEnergyHandler", modid = "CoFHCore")
public abstract class TileEntityDualVertical extends EnergyHandlerBase implements IEnergyHandler {

    // Resync timeline. resyncPlayer counts down once per server tick from RESYNC_START; each step fires as the
    // counter reaches its value. Anything above RESYNC_ARRIVE is a transfer that has not landed yet.
    public static final int RESYNC_START = 120;
    public static final int RESYNC_ARRIVE = 60;
    public static final int RESYNC_DOOR = 40;
    public static final int RESYNC_SNAPSHOT = 30;
    public static final int RESYNC_MARKER = 25;
    public static final int RESYNC_DONE = 0;
    public static final int RESYNC_ABORT = -10;

    public TileEntityDualVertical pair = null;
    public boolean top = false;
    public int face;
    public boolean vacating = false;
    public boolean isHomeUnit = false;
    protected String playerName;
    protected String name;
    public TileEntityDualVertical resyncOrigin;
    protected NBTTagCompound playerNBT;
    public ResourceLocation locationSkin;
    public boolean resync;
    public int resyncPlayer;
    public int canSavePlayer;
    protected int powReceived;
    protected int rfIntake;

    /**
     * Treadmills found by the last 3x3 neighbour scan. Only the lookup result is cached; every {@code powerOutput()}
     * is summed live because it changes each tick with the runner's progress.
     */
    private TileEntityTreadmill[] cachedNeighbourTreadmills;

    private long cachedNeighbourTick = Long.MIN_VALUE;

    /**
     * Preview of the five equipment slots built from {@link #playerNBT}. A login sends one shell-state packet per
     * shell, so rebuilding the preview by deserialising the whole inventory for every packet is the dominant cost.
     * The cache is keyed by tag identity, so any call that replaces or edits the stored tag must invalidate it.
     */
    private NBTTagList cachedShowableEquipTags;

    /** The exact {@link #playerNBT} instance {@link #cachedShowableEquipTags} was built from. */
    private NBTTagCompound cachedShowableEquipSource;

    public TileEntityDualVertical() {
        this.face = 0;
        this.playerName = "";
        this.name = "";
        this.resyncPlayer = 0;
        this.canSavePlayer = 0;
        this.resyncOrigin = null;
        this.playerNBT = new NBTTagCompound();
        this.resync = false;
        this.powReceived = 0;
        this.rfIntake = 0;
    }

    public void updateEntity() {
        if (this.resync) {
            TileEntity tileEntity = this.worldObj
                .getTileEntity(this.xCoord, this.yCoord + (this.top ? -1 : 1), this.zCoord);
            if (tileEntity != null && tileEntity.getClass() == this.getClass()) {
                TileEntityDualVertical dualVertical = (TileEntityDualVertical) tileEntity;
                dualVertical.pair = this;
                this.pair = dualVertical;
            }

            if (this.worldObj.isRemote) {
                this.locationSkin = this.clientSkinForOwner();
            }
        }

        if (this.top && this.pair != null) {
            this.setPlayerName(this.pair.getPlayerName());
            this.setName(this.pair.getName());
            this.vacating = this.pair.vacating;
        }

        if (!this.top && !this.worldObj.isRemote) {
            if (this.resyncPlayer > RESYNC_ABORT) {
                this.resyncPlayer--;
                if (this.resyncPlayer == RESYNC_ARRIVE) {
                    this.onResyncArrive();
                }

                if (this.resyncPlayer == RESYNC_DOOR) {
                    this.onResyncDoor();
                }

                if (this.resyncPlayer == RESYNC_SNAPSHOT) {
                    this.onResyncSnapshot();
                }

                if (this.resyncPlayer == RESYNC_MARKER) {
                    this.onResyncMarker();
                }

                if (this.resyncPlayer == RESYNC_DONE) {
                    this.onResyncDone();
                }

                if (this.resyncPlayer == RESYNC_ABORT && this.getClass() == TileEntityShellStorage.class) {
                    this.onResyncAbort();
                }
            }

            if (this.canSavePlayer > 0) {
                this.canSavePlayer--;
            }

            if (this.canSavePlayer < 0) {
                this.canSavePlayer = 60;
            }
        }

        this.resync = false;
    }

    /**
     * Teleports the owner into this unit, transferring dimensions when needed, and starts the zoom
     * camera. Fires at {@link #RESYNC_ARRIVE}.
     */
    private void onResyncArrive() {
        if (this.getClass() == TileEntityShellStorage.class) {
            TileEntityShellStorage shellStorage = (TileEntityShellStorage) this;
            shellStorage.occupied = true;
        }

        EntityPlayerMP player = FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager()
            .func_152612_a(this.getPlayerName());
        if (player != null) {
            if (!player.isEntityAlive()) {
                player.setHealth(20.0F);
                player.isDead = false;
            }

            player.extinguish();
            int dim = player.dimension;
            if (player.dimension != this.worldObj.provider.dimensionId) {
                FMLCommonHandler.instance()
                    .getMinecraftServerInstance()
                    .getConfigurationManager()
                    .transferPlayerToDimension(
                        player,
                        this.worldObj.provider.dimensionId,
                        new TeleporterShell(
                            (WorldServer) this.worldObj,
                            this.worldObj.provider.dimensionId,
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            this.getFacingYaw(),
                            0.0F));
                player = FMLCommonHandler.instance()
                    .getMinecraftServerInstance()
                    .getConfigurationManager()
                    .func_152612_a(this.getPlayerName());
                if (dim == 1 && player.isEntityAlive()) {
                    this.worldObj.spawnEntityInWorld(player);
                    player.setLocationAndAngles(
                        this.xCoord + 0.5,
                        this.yCoord,
                        this.zCoord + 0.5,
                        this.getFacingYaw(),
                        0.0F);
                    this.worldObj.updateEntityWithOptionalForce(player, false);
                    player.fallDistance = 0.0F;
                }
            } else {
                player
                    .setLocationAndAngles(this.xCoord + 0.5, this.yCoord, this.zCoord + 0.5, this.getFacingYaw(), 0.0F);
                player.fallDistance = 0.0F;
            }

            PacketHandler.sendToPlayer(
                Sync.channels,
                new PacketZoomCamera(
                    this.xCoord,
                    this.yCoord,
                    this.zCoord,
                    this.worldObj.provider.dimensionId,
                    this.face,
                    true,
                    false),
                player);
        }
    }

    /**
     * Marks the unit occupied and opens the door so the arriving player can step out. Fires at
     * {@link #RESYNC_DOOR}.
     */
    private void onResyncDoor() {
        this.vacating = true;
        if (this.getClass() == TileEntityShellStorage.class) {
            TileEntityShellStorage shellStorage = (TileEntityShellStorage) this;
            shellStorage.occupied = true;
            shellStorage.occupationTime = 40;
        } else if (this.getClass() == TileEntityShellConstructor.class) {
            TileEntityShellConstructor shellConstructor = (TileEntityShellConstructor) this;
            shellConstructor.doorOpen = true;
        }

        this.markPairForUpdate();
    }

    /**
     * Writes the stored player snapshot back onto the online player and sends it to their
     * client. Fires at {@link #RESYNC_SNAPSHOT}.
     */
    private void onResyncSnapshot() {
        EntityPlayerMP player = FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager()
            .func_152612_a(this.playerName);
        if (player != null && player.isEntityAlive()) {
            player.clearActivePotions();
            if (!this.getPlayerNBT()
                .hasKey("Inventory")) {
                NBTTagCompound tag = new NBTTagCompound();
                withKeepInventoryDisabled(this.worldObj, () -> {
                    EntityPlayerMP dummy = new EntityPlayerMP(
                        FMLCommonHandler.instance()
                            .getMinecraftServerInstance(),
                        FMLCommonHandler.instance()
                            .getMinecraftServerInstance()
                            .worldServerForDimension(player.dimension),
                        EntityHelperBase.getSimpleGameProfileFromName(player.getCommandSenderName()),
                        new ItemInWorldManager(
                            FMLCommonHandler.instance()
                                .getMinecraftServerInstance()
                                .worldServerForDimension(player.dimension)));
                    dummy.playerNetServerHandler = player.playerNetServerHandler;
                    dummy.setLocationAndAngles(
                        this.xCoord + 0.5,
                        this.yCoord,
                        this.zCoord + 0.5,
                        this.getFacingYaw(),
                        0.0F);
                    dummy.fallDistance = 0.0F;
                    dummy.clonePlayer(player, false);
                    dummy.dimension = player.dimension;
                    dummy.setEntityId(player.getEntityId());
                    dummy.writeToNBT(tag);
                });
                tag.setInteger(
                    "sync_playerGameMode",
                    player.theItemInWorldManager.getGameType()
                        .getID());
                this.setPlayerNBT(tag);
            }

            NBTTagCompound persistentData = player.getEntityData();
            if (persistentData != null) {
                NBTTagCompound forgeData = this.playerNBT.getCompoundTag("ForgeData");
                forgeData.setTag(
                    "PlayerPersisted",
                    player.getEntityData()
                        .getCompoundTag("PlayerPersisted"));
                persistentData.setBoolean("isDeathSyncing", false);
                forgeData.setBoolean("isDeathSyncing", false);
                this.playerNBT.setTag("ForgeData", forgeData);
            }

            NBTTagCompound persistent = player.getEntityData()
                .getCompoundTag("PlayerPersisted");
            int healthReduction = persistent.getInteger("Sync_HealthReduction");
            this.playerNBT.setTag(
                "EnderItems",
                player.getInventoryEnderChest()
                    .saveInventoryToNBT());
            // The snapshot above edits the stored tag in place, so a preview cached from the previous contents is
            // stale and must be rebuilt on the next shell-state packet.
            this.invalidateShowableEquipTags();
            if (Sync.keepInventoryOnSync() && player.inventory != null) {
                this.playerNBT.setTag("Inventory", player.inventory.writeToNBT(new NBTTagList()));
                this.playerNBT.setInteger("SelectedItemSlot", player.inventory.currentItem);
            }

            player.readFromNBT(this.getPlayerNBT());
            if (healthReduction > 0) {
                double curMaxHealth = player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
                    .getBaseValue();
                double morphMaxHealth = curMaxHealth - healthReduction;
                if (morphMaxHealth < 1.0) {
                    morphMaxHealth = 1.0;
                }

                if (morphMaxHealth != curMaxHealth) {
                    player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
                        .setBaseValue(morphMaxHealth);
                }
            }

            player.theItemInWorldManager.initializeGameType(
                GameType.getByID(
                    this.getPlayerNBT()
                        .getInteger("sync_playerGameMode")));
            PacketHandler.sendToPlayer(Sync.channels, new PacketNBT(this.getPlayerNBT()), player);
        }
    }

    /**
     * Clears the in-progress marker so other systems stop treating the player as mid sync. Fires
     * at {@link #RESYNC_MARKER}.
     */
    private void onResyncMarker() {
        ShellHandler.syncInProgress.remove(this.getPlayerName());
    }

    /**
     * Unregisters the finished shell and claims the storage. Fires at {@link #RESYNC_DONE}.
     */
    private void onResyncDone() {
        ShellHandler.removeShell(this.getPlayerName(), this);
        if (this.getClass() == TileEntityShellStorage.class) {
            TileEntityShellStorage ss = (TileEntityShellStorage) this;
            ss.occupied = true;
        }
    }

    /**
     * Aborted resync: nothing to restore, so only the storage is claimed again. Fires at
     * {@link #RESYNC_ABORT}.
     */
    private void onResyncAbort() {
        TileEntityShellStorage ss = (TileEntityShellStorage) this;
        ss.occupied = true;
    }

    public void setup(TileEntityDualVertical scPair, boolean isTop, int placeYaw) {
        this.pair = scPair;
        this.top = isTop;
        this.face = placeYaw;
    }

    /**
     * Runs {@code action} while the server-wide {@code keepInventory} gamerule is forced off, restoring the
     * previous value even when the action throws.
     */
    static void withKeepInventoryDisabled(World world, Runnable action) {
        boolean keepInventory = world.getGameRules()
            .getGameRuleBooleanValue("keepInventory");
        world.getGameRules()
            .setOrCreateGameRule("keepInventory", "false");
        try {
            action.run();
        } finally {
            world.getGameRules()
                .setOrCreateGameRule("keepInventory", keepInventory ? "true" : "false");
        }
    }

    public float powerAmount() {
        if (this.worldObj == null) {
            // Without a world there is no side to pick and no ring to scan; keep the stored contribution only.
            return this.powReceived;
        }

        long worldTick = this.worldObj.getTotalWorldTime();
        if (this.cachedNeighbourTreadmills == null || this.cachedNeighbourTick != worldTick) {
            this.cachedNeighbourTreadmills = scanNeighbourTreadmills();
            this.cachedNeighbourTick = worldTick;
        }

        float power = 0.0F;
        for (TileEntityTreadmill treadmill : this.cachedNeighbourTreadmills) {
            power += treadmill.powerOutput();
        }

        return power + (this.worldObj.isRemote ? this.rfIntake : this.powReceived);
    }

    /**
     * Collects the front-half treadmills in the 3x3 ring around this block, excluding the centre. The array is at most
     * eight long and is only rebuilt when the cached world tick changes.
     */
    private TileEntityTreadmill[] scanNeighbourTreadmills() {
        TileEntityTreadmill[] neighbours = new TileEntityTreadmill[8];
        int count = 0;
        for (int i = this.xCoord - 1; i <= this.xCoord + 1; i++) {
            for (int k = this.zCoord - 1; k <= this.zCoord + 1; k++) {
                if (i != this.xCoord || k != this.zCoord) {
                    TileEntity te = this.worldObj.getTileEntity(i, this.yCoord, k);
                    if (te instanceof TileEntityTreadmill && !((TileEntityTreadmill) te).back) {
                        neighbours[count++] = (TileEntityTreadmill) te;
                    }
                }
            }
        }

        return count == neighbours.length ? neighbours : Arrays.copyOf(neighbours, count);
    }

    /** Yaw a unit faces, derived from its placement face (0-3). */
    public static float facingYaw(int face) {
        return (face - 2) * 90.0F;
    }

    /** Yaw this unit faces. */
    public float getFacingYaw() {
        return facingYaw(this.face);
    }

    /**
     * Marks this unit's block and its partner half for a render update. The partner is above a bottom half and below
     * a top half, so a unit that is addressed directly always refreshes the half it belongs to.
     */
    public void markPairForUpdate() {
        markPairForUpdate(this);
    }

    /**
     * Marks a unit and its partner half for a render update. Static so call sites that hold a mocked tile entity in
     * tests still issue the two world updates.
     */
    public static void markPairForUpdate(TileEntityDualVertical dualVertical) {
        if (dualVertical == null) {
            return;
        }

        markPairForUpdate(
            dualVertical.getWorldObj(),
            dualVertical.xCoord,
            dualVertical.yCoord,
            dualVertical.zCoord,
            dualVertical.top);
    }

    /**
     * Marks the block at {@code (x, y, z)} and its partner half for a render update, using the supplied world. Call
     * sites that already hold the world use this form.
     */
    public static void markPairForUpdate(World world, int x, int y, int z, boolean top) {
        if (world == null) {
            return;
        }

        world.markBlockForUpdate(x, y, z);
        world.markBlockForUpdate(x, y + (top ? -1 : 1), z);
    }

    /** Notifies neighbours that this unit's block state changed, the same call as {@code func_147453_f}. */
    public void notifyBlockUpdate() {
        if (this.worldObj == null) {
            return;
        }

        this.worldObj.func_147453_f(
            this.xCoord,
            this.yCoord,
            this.zCoord,
            this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
    }

    @Override
    protected boolean isConnectionBlocked() {
        return this.top;
    }

    public float getBuildProgress() {
        return this.playerName.equals("") ? 0.0F : Sync.config.getSessionInt("shellConstructionPowerRequirement");
    }

    public boolean shouldRenderInPass(int pass) {
        BlockDualVertical.renderPass = pass;
        return pass == 0 || pass == 1;
    }

    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        this.readFromNBT(pkt.func_148857_g());
    }

    /**
     * Description packets carry only the fields the client renders, which keeps a state flip small. The stored player
     * tag is several KB and is only shipped when a subclass says the client actually needs it.
     */
    public Packet getDescriptionPacket() {
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, this.createDescriptionTag());
    }

    /**
     * Builds the payload of the description packet. Split out so the slim tag can be asserted without going through
     * the packet class, whose getter name differs between the compile and dev-run mappings.
     */
    public NBTTagCompound createDescriptionTag() {
        NBTTagCompound tag = new NBTTagCompound();
        // The client rebuilds the tile entity from this tag and TileEntity.readFromNBT() restores its coordinates and
        // id from it, so those base keys must stay in the description payload even though the rest is slimmed down.
        super.writeToNBT(tag);
        this.writeSyncedData(tag);
        if (this.needsPlayerNbtOnClient()) {
            tag.setTag("playerNBT", this.playerNBT);
        }

        return tag;
    }

    /**
     * Writes the fields the client needs to render this unit. Subclasses extend this for their own synced fields; the
     * key names and types are shared with {@link #writeToNBT(NBTTagCompound)}, so the disk tag stays readable.
     */
    protected void writeSyncedData(NBTTagCompound tag) {
        tag.setBoolean("top", this.top);
        tag.setInteger("face", this.face);
        tag.setBoolean("vacating", this.vacating);
        tag.setBoolean("isHomeUnit", this.isHomeUnit);
        tag.setString("playerName", this.playerName);
        tag.setString("name", this.name);
        tag.setInteger("rfIntake", this.rfIntake);
    }

    /**
     * Whether the description packet has to ship the stored player tag. Only a storage that is already syncing does,
     * because the entering-player animation renders that snapshot's equipment; everything else renders from fields.
     */
    protected boolean needsPlayerNbtOnClient() {
        return false;
    }

    /**
     * Returns the client skin texture for this shell without triggering 1.7.10's legacy skin downloader. Vanilla
     * {@link AbstractClientPlayer#getDownloadImageSkin} hardcodes
     * {@code http://skins.minecraft.net/MinecraftSkins/...},
     * which no longer resolves; every call spawns a background thread that fails with UnknownHostException. The local
     * player's skin is already loaded through the modern SkinManager, so reuse it when the shell belongs to the local
     * player and fall back to the default Steve texture otherwise.
     */
    @SideOnly(Side.CLIENT)
    private ResourceLocation clientSkinForOwner() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null
            && this.getPlayerName() != null
            && this.getPlayerName()
                .equalsIgnoreCase(mc.thePlayer.getCommandSenderName())
            && mc.thePlayer.getLocationSkin() != null) {
            return mc.thePlayer.getLocationSkin();
        }
        return AbstractClientPlayer.locationStevePng;
    }

    /**
     * Disk serializer. It must stay complete: an autosave can land at any point, including while a player is being
     * saved, so this always writes the real owner and inventory.
     */
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        this.writeSyncedData(tag);
        tag.setTag("playerNBT", this.playerNBT);
    }

    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.top = tag.getBoolean("top");
        this.face = tag.getInteger("face");
        this.vacating = tag.getBoolean("vacating");
        this.isHomeUnit = tag.getBoolean("isHomeUnit");
        this.playerName = tag.getString("playerName");
        this.name = tag.getString("name");
        this.playerNBT = tag.getCompoundTag("playerNBT");
        this.rfIntake = tag.getInteger("rfIntake");
        this.invalidateShowableEquipTags();
        this.resync = true;
    }

    public void writeShellStateData(ByteBuf buffer) {
        if (this.top && this.pair != null) {
            this.pair.writeShellStateData(buffer);
        } else {
            buffer.writeInt(this.xCoord);
            buffer.writeInt(this.yCoord);
            buffer.writeInt(this.zCoord);
            buffer.writeInt(this.worldObj.provider.dimensionId);
            buffer.writeFloat(this.getBuildProgress());
            buffer.writeFloat(this.powerAmount());
            ByteBufUtils.writeUTF8String(buffer, this.name);
            ByteBufUtils.writeUTF8String(buffer, this.worldObj.provider.getDimensionName());
            boolean isConstructor = this.getClass() == TileEntityShellConstructor.class;
            buffer.writeBoolean(isConstructor);
            buffer.writeBoolean(this.isHomeUnit);
            if (!isConstructor) {
                NBTTagCompound invTag = new NBTTagCompound();
                invTag.setTag("Inventory", this.getShowableEquipTags());
                ByteBufUtils.writeTag(buffer, invTag);
            }
        }
    }

    /**
     * Returns the preview of the five equipment slots for the current stored player tag, rebuilding it only when the
     * tag instance changed or the cache was invalidated after an in-place edit.
     */
    public NBTTagList getShowableEquipTags() {
        NBTTagCompound source = this.getPlayerNBT();
        if (this.cachedShowableEquipTags == null || this.cachedShowableEquipSource != source) {
            this.cachedShowableEquipTags = generateShowableEquipTags(source);
            this.cachedShowableEquipSource = source;
        }

        return this.cachedShowableEquipTags;
    }

    /** Drops the cached equipment preview, so the next request rebuilds it from the current player tag. */
    public void invalidateShowableEquipTags() {
        this.cachedShowableEquipTags = null;
        this.cachedShowableEquipSource = null;
    }

    public static NBTTagList generateShowableEquipTags(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        NBTTagList nbttaglist = tag.getTagList("Inventory", 10);
        int currentItem = tag.getInteger("SelectedItemSlot");
        ItemStack[] items = new ItemStack[5];

        for (int i = 0; i < nbttaglist.tagCount(); i++) {
            NBTTagCompound nbttagcompound = nbttaglist.getCompoundTagAt(i);
            int j = nbttagcompound.getByte("Slot") & 255;
            ItemStack itemstack = ItemStack.loadItemStackFromNBT(nbttagcompound);
            if (itemstack != null) {
                if (j == currentItem) {
                    items[0] = itemstack;
                }

                if (j >= 100 && j < 104) {
                    items[j - 100 + 1] = itemstack;
                }
            }
        }

        for (int ix = 0; ix < items.length; ix++) {
            if (items[ix] != null) {
                NBTTagCompound nbttagcompound = new NBTTagCompound();
                nbttagcompound.setByte("Slot", (byte) ix);
                items[ix].writeToNBT(nbttagcompound);
                list.appendTag(nbttagcompound);
            }
        }

        return list;
    }

    public static void addShowableEquipToPlayer(EntityPlayer player, NBTTagCompound tag) {
        NBTTagList nbttaglist = tag.getTagList("Inventory", 10);

        for (int i = 0; i < nbttaglist.tagCount(); i++) {
            NBTTagCompound nbttagcompound = nbttaglist.getCompoundTagAt(i);
            int j = nbttagcompound.getByte("Slot") & 255;
            ItemStack itemstack = ItemStack.loadItemStackFromNBT(nbttagcompound);
            if (itemstack != null) {
                player.setCurrentItemOrArmor(j, itemstack);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB
            .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 2, this.zCoord + 1);
    }

    public Block getBlockType() {
        return Sync.blockDualVertical;
    }

    /**
     * Handles a right-click on this unit. The block resolves the bottom half and guards against fake players before
     * dispatching here; subclasses implement their own interaction and return whether the click was consumed.
     */
    public boolean onActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitVecX,
        float hitVecY, float hitVecZ) {
        return false;
    }

    /**
     * Handles the shell half of {@code BlockDualVertical.removedByPlayer}: removes the pair, warns when another
     * player owns the shell, and drops the placer item for survival players. The block keeps the actual block removal.
     */
    public void onRemovedByPlayer(World world, int x, int y, int z, EntityPlayer player, boolean willHarvest) {
        if (!world.isRemote) {
            TileEntityDualVertical dualVertical = this;
            TileEntity tileEntity = world.getTileEntity(x, y + (dualVertical.top ? -1 : 1), z);
            TileEntityDualVertical dualVerticalPair = tileEntity instanceof TileEntityDualVertical
                ? (TileEntityDualVertical) tileEntity
                : null;
            if (dualVerticalPair != null) {
                if (dualVerticalPair.pair == dualVertical) {
                    world.playAuxSFX(
                        2001,
                        x,
                        y + (dualVertical.top ? -1 : 1),
                        z,
                        Block.getIdFromBlock(Sync.blockDualVertical));
                    world.setBlockToAir(x, y + (dualVertical.top ? -1 : 1), z);
                } else if (dualVerticalPair.getClass() == dualVertical.getClass()) {
                    world.playAuxSFX(
                        2001,
                        x,
                        y + (dualVertical.top ? -1 : 1),
                        z,
                        Block.getIdFromBlock(Sync.blockDualVertical));
                    world.setBlockToAir(x, y + (dualVertical.top ? -1 : 1), z);
                }

                TileEntityDualVertical bottom = dualVerticalPair.top ? dualVertical : dualVerticalPair;
                if (!bottom.getPlayerName()
                    .equalsIgnoreCase("")
                    && !bottom.getPlayerName()
                        .equalsIgnoreCase(player.getCommandSenderName())) {
                    FMLCommonHandler.instance()
                        .getMinecraftServerInstance()
                        .getConfigurationManager()
                        .sendChatMsg(
                            new ChatComponentTranslation(
                                "sync.breakShellUnit",
                                new Object[] { player.getCommandSenderName(), bottom.getPlayerName() }));
                }

                if (!player.capabilities.isCreativeMode) {
                    float f = 0.5F;
                    double d = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    double d1 = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    double d2 = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    EntityItem entityitem = new EntityItem(
                        world,
                        dualVertical.xCoord + d,
                        dualVertical.yCoord + d1,
                        dualVertical.zCoord + d2,
                        new ItemStack(
                            Sync.itemBlockPlacer,
                            1,
                            dualVertical instanceof TileEntityShellConstructor
                                ? BlockDualVertical.META_SHELL_CONSTRUCTOR
                                : BlockDualVertical.META_SHELL_STORAGE));
                    entityitem.delayBeforeCanPickup = 10;
                    world.spawnEntityInWorld(entityitem);
                }
            }
        }
    }

    /**
     * Handles the shell half of {@code BlockDualVertical.breakBlock}: clears the partner half and runs the
     * server-side break bookkeeping on the bottom unit. The block keeps the actual block removal callback.
     */
    public void onBroken(World world, int x, int y, int z) {
        TileEntityDualVertical dualVertical = this;
        TileEntity tileEntity = world.getTileEntity(x, y + (dualVertical.top ? -1 : 1), z);
        TileEntityDualVertical dualVerticalPair = tileEntity instanceof TileEntityDualVertical
            ? (TileEntityDualVertical) tileEntity
            : null;
        if (dualVerticalPair != null) {
            if (dualVerticalPair.pair == dualVertical) {
                world.playAuxSFX(
                    2001,
                    x,
                    y + (dualVertical.top ? -1 : 1),
                    z,
                    Block.getIdFromBlock(Sync.blockDualVertical));
                world.setBlockToAir(x, y + (dualVertical.top ? -1 : 1), z);
            } else if (dualVerticalPair.getClass() == dualVertical.getClass()) {
                world.playAuxSFX(
                    2001,
                    x,
                    y + (dualVertical.top ? -1 : 1),
                    z,
                    Block.getIdFromBlock(Sync.blockDualVertical));
                world.setBlockToAir(x, y + (dualVertical.top ? -1 : 1), z);
            }

            TileEntityDualVertical dualVerticalBottom = dualVerticalPair.top ? dualVertical : dualVerticalPair;
            if (!world.isRemote) {
                dualVerticalBottom.onBrokenServer(world, x, y, z, dualVertical);
            }
        }
    }

    /**
     * Runs the common server-side shell break bookkeeping on the bottom half, after the type-specific death
     * broadcast.
     */
    protected void onBrokenServer(World world, int x, int y, int z, TileEntityDualVertical broken) {
        this.broadcastShellDeath(world, x, y, z, broken);
        ShellHandler.removeShell(this.getPlayerName(), this);
        if (this.resyncPlayer > 25 && this.resyncPlayer < 120) {
            ShellHandler.syncInProgress.remove(this.getPlayerName());
            EntityPlayerMP syncingPlayer = FMLCommonHandler.instance()
                .getMinecraftServerInstance()
                .getConfigurationManager()
                .func_152612_a(broken.getPlayerName());
            if (syncingPlayer != null) {
                BlockDualVertical.withDamageType(
                    "syncFail",
                    () -> syncingPlayer.attackEntityFrom(DamageSource.outOfWorld, Float.MAX_VALUE));
            }
        }
    }

    /** Sends the shell-death notification appropriate to this shell type when the bottom half is broken. */
    protected void broadcastShellDeath(World world, int x, int y, int z, TileEntityDualVertical broken) {}

    public void reset() {
        this.setPlayerName("");
        this.setPlayerNBT(new NBTTagCompound());
        this.invalidateShowableEquipTags();
        this.resyncOrigin = null;
    }

    public void setPlayerName(String playerName) {
        if (playerName == null) {
            playerName = "";
        }

        this.playerName = playerName;
    }

    public void setPlayerNBT(NBTTagCompound tagCompound) {
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }

        this.playerNBT = tagCompound;
        this.invalidateShowableEquipTags();
    }

    public void setName(String name) {
        if (name == null) {
            name = "";
        }

        this.name = name;
    }

    public String getPlayerName() {
        if (this.playerName == null) {
            this.setPlayerName("");
        }

        return this.playerName;
    }

    public NBTTagCompound getPlayerNBT() {
        if (this.playerNBT == null) {
            this.setPlayerNBT(new NBTTagCompound());
        }

        return this.playerNBT;
    }

    public String getName() {
        if (this.name == null) {
            this.name = "";
        }

        return this.name;
    }
}
