package com.mrfuzzihead.sync.common.tileentity;

import net.minecraft.block.Block;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.entity.SharedMonsterAttributes;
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
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings.GameType;

import com.mrfuzzihead.sync.common.Sync;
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

@Interface(iface = "cofh.api.energy.IEnergyHandler", modid = "CoFHCore")
public abstract class TileEntityDualVertical extends TileEntity implements IEnergyHandler {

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
    public static final int animationTime = 40;
    protected int powReceived;
    protected int rfIntake;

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
                this.locationSkin = AbstractClientPlayer.getLocationSkin(this.getPlayerName());
                AbstractClientPlayer.getDownloadImageSkin(this.locationSkin, this.getPlayerName());
            }
        }

        if (this.top && this.pair != null) {
            this.setPlayerName(this.pair.getPlayerName());
            this.setName(this.pair.getName());
            this.vacating = this.pair.vacating;
        }

        if (!this.top && !this.worldObj.isRemote) {
            if (this.resyncPlayer > -10) {
                this.resyncPlayer--;
                if (this.resyncPlayer == 60) {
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
                                        (this.face - 2) * 90.0F,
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
                                    (this.face - 2) * 90.0F,
                                    0.0F);
                                this.worldObj.updateEntityWithOptionalForce(player, false);
                                player.fallDistance = 0.0F;
                            }
                        } else {
                            player.setLocationAndAngles(
                                this.xCoord + 0.5,
                                this.yCoord,
                                this.zCoord + 0.5,
                                (this.face - 2) * 90.0F,
                                0.0F);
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

                if (this.resyncPlayer == 40) {
                    this.vacating = true;
                    if (this.getClass() == TileEntityShellStorage.class) {
                        TileEntityShellStorage shellStorage = (TileEntityShellStorage) this;
                        shellStorage.occupied = true;
                        shellStorage.occupationTime = 40;
                    } else if (this.getClass() == TileEntityShellConstructor.class) {
                        TileEntityShellConstructor shellConstructor = (TileEntityShellConstructor) this;
                        shellConstructor.doorOpen = true;
                    }

                    this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                    this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord + 1, this.zCoord);
                }

                if (this.resyncPlayer == 30) {
                    EntityPlayerMP player = FMLCommonHandler.instance()
                        .getMinecraftServerInstance()
                        .getConfigurationManager()
                        .func_152612_a(this.playerName);
                    if (player != null && player.isEntityAlive()) {
                        player.clearActivePotions();
                        if (!this.getPlayerNBT()
                            .hasKey("Inventory")) {
                            NBTTagCompound tag = new NBTTagCompound();
                            boolean keepInv = this.worldObj.getGameRules()
                                .getGameRuleBooleanValue("keepInventory");
                            this.worldObj.getGameRules()
                                .setOrCreateGameRule("keepInventory", "false");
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
                                (this.face - 2) * 90.0F,
                                0.0F);
                            dummy.fallDistance = 0.0F;
                            dummy.clonePlayer(player, false);
                            dummy.dimension = player.dimension;
                            dummy.setEntityId(player.getEntityId());
                            this.worldObj.getGameRules()
                                .setOrCreateGameRule("keepInventory", keepInv ? "true" : "false");
                            dummy.writeToNBT(tag);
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

                if (this.resyncPlayer == 25) {
                    ShellHandler.syncInProgress.remove(this.getPlayerName());
                }

                if (this.resyncPlayer == 0) {
                    ShellHandler.removeShell(this.getPlayerName(), this);
                    if (this.getClass() == TileEntityShellStorage.class) {
                        TileEntityShellStorage ss = (TileEntityShellStorage) this;
                        ss.occupied = true;
                    }
                }

                if (this.resyncPlayer == -10 && this.getClass() == TileEntityShellStorage.class) {
                    TileEntityShellStorage ss = (TileEntityShellStorage) this;
                    ss.occupied = true;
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

    public void setup(TileEntityDualVertical scPair, boolean isTop, int placeYaw) {
        this.pair = scPair;
        this.top = isTop;
        this.face = placeYaw;
    }

    public float powerAmount() {
        float power = 0.0F;

        for (int i = this.xCoord - 1; i <= this.xCoord + 1; i++) {
            for (int k = this.zCoord - 1; k <= this.zCoord + 1; k++) {
                if (i != this.xCoord || k != this.zCoord) {
                    TileEntity te = this.worldObj.getTileEntity(i, this.yCoord, k);
                    if (te instanceof TileEntityTreadmill && !((TileEntityTreadmill) te).back) {
                        power += ((TileEntityTreadmill) te).powerOutput();
                    }
                }
            }
        }

        return power + (this.worldObj.isRemote ? this.rfIntake : this.powReceived);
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

    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        this.writeToNBT(tag);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
    }

    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("top", this.top);
        tag.setInteger("face", this.face);
        tag.setBoolean("vacating", this.vacating);
        tag.setBoolean("isHomeUnit", this.isHomeUnit);
        tag.setString("playerName", this.canSavePlayer > 0 ? "" : this.playerName);
        tag.setString("name", this.name);
        tag.setTag("playerNBT", this.canSavePlayer > 0 ? new NBTTagCompound() : this.playerNBT);
        tag.setInteger("rfIntake", this.rfIntake);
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
            buffer.writeBoolean(this.getClass() == TileEntityShellConstructor.class);
            buffer.writeBoolean(this.isHomeUnit);
            NBTTagCompound invTag = new NBTTagCompound();
            invTag.setTag("Inventory", generateShowableEquipTags(this.playerNBT));
            ByteBufUtils.writeTag(buffer, invTag);
        }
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

    public void reset() {
        this.setPlayerName("");
        this.setPlayerNBT(new NBTTagCompound());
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
