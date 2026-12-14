package com.mrfuzzihead.sync.common.tileentity;

import java.util.EnumMap;

import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBed;
import net.minecraft.item.ItemNameTag;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.shell.ShellHandler;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Optional.Method;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.EntityHelperBase;
import ichun.common.core.network.PacketHandler;

public class TileEntityShellStorage extends TileEntityDualVertical {

    public boolean occupied = false;
    public boolean syncing = false;
    public boolean hasPower = true;
    public EntityPlayer playerInstance = null;
    /**
     * Last player name for which a preview player entity was built; used to detect a change, not necessarily the
     * previous occupant.
     */
    public String renderedPlayerName = "";
    public int occupationTime = 0;

    @Override
    public void updateEntity() {
        if (this.resync && this.worldObj.isRemote
            && !this.playerName.equalsIgnoreCase("")
            && !this.renderedPlayerName.equals(this.playerName)
            && this.syncing) {
            this.playerInstance = createPlayer(this.worldObj, this.playerName);
            this.renderedPlayerName = this.playerName;
            if (this.playerNBT.hasKey("Inventory")) {
                this.playerInstance.readFromNBT(this.playerNBT);
            }

            this.notifyBlockUpdate();
        }

        if (this.top && this.pair != null) {
            TileEntityShellStorage ss = (TileEntityShellStorage) this.pair;
            this.occupied = ss.occupied;
            this.syncing = ss.syncing;
            this.hasPower = ss.hasPower;
            this.playerInstance = ss.playerInstance;
            this.renderedPlayerName = ss.renderedPlayerName;
            this.occupationTime = ss.occupationTime;
        }

        super.updateEntity();
        // A decorative unit that owns nobody has nothing to settle, power or register, so skip the whole section.
        // This keeps two redstone scans and two power scans per tick off every unowned shell.
        if (this.playerName.isEmpty() && !this.occupied
            && !this.syncing
            && !this.vacating
            && this.playerNBT.hasNoTags()) {
            return;
        }

        if (!this.top && this.occupied && !this.worldObj.isRemote && !this.syncing) {
            EntityPlayer player = this.worldObj.getPlayerEntityByName(this.playerName);
            if (player != null) {
                double d3 = player.posX - (this.xCoord + 0.5);
                double d4 = player.boundingBox.minY - this.yCoord;
                double d5 = player.posZ - (this.zCoord + 0.5);
                double dist = MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d5 * d5);
                if (dist > 0.75) {
                    this.occupied = false;
                    this.playerName = "";
                    this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                    this.notifyBlockUpdate();
                }
            } else {
                this.occupied = false;
                this.playerName = "";
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                this.notifyBlockUpdate();
            }
        }

        if (this.syncing && this.occupationTime > 0) {
            this.occupationTime--;
            if (this.occupationTime == 0) {
                if (this.vacating) {
                    if (!this.worldObj.isRemote && !this.top) {
                        this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                        this.notifyBlockUpdate();
                        ShellHandler.removeShell(this.playerName, this);
                    }

                    this.vacating = false;
                    this.occupied = false;
                    this.syncing = false;
                    this.renderedPlayerName = this.playerName = "";
                    this.playerNBT = new NBTTagCompound();
                } else if (!this.worldObj.isRemote && this.occupied
                    && this.isPowered()
                    && !this.playerName.equalsIgnoreCase("")
                    && !this.top
                    && !ShellHandler.isShellAlreadyRegistered(this)) {
                        ShellHandler.addShell(this.playerName, this, true);
                        this.notifyBlockUpdate();
                    }
            }
        }

        if (!this.worldObj.isRemote && !this.top) {
            if (!this.isPowered() && ShellHandler.isShellAlreadyRegistered(this)) {
                ShellHandler.removeShell(this.playerName, this);
                this.hasPower = false;
                this.notifyBlockUpdate();
            } else if (this.playerNBT.hasKey("Inventory") && this.isPowered()
                && !this.playerName.equalsIgnoreCase("")
                && !ShellHandler.isShellAlreadyRegistered(this)) {
                    ShellHandler.addShell(this.playerName, this, true);
                    this.hasPower = true;
                    this.notifyBlockUpdate();
                }

            if (this.powerAmount() >= Sync.config.getSessionInt("shellStoragePowerRequirement") && !this.hasPower) {
                this.hasPower = true;
                ShellHandler.addShell(this.playerName, this, true);
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }

            if (this.powerAmount() < Sync.config.getSessionInt("shellStoragePowerRequirement") && this.hasPower) {
                this.hasPower = false;
                ShellHandler.removeShell(this.playerName, this);
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }

            this.powReceived = 0;
        }
    }

    @Override
    public boolean onActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitVecX,
        float hitVecY, float hitVecZ) {
        if (player instanceof FakePlayer) {
            return false;
        }

        ItemStack itemStack = player.getCurrentEquippedItem();
        if (itemStack != null) {
            if (itemStack.getItem() instanceof ItemNameTag) {
                if ((itemStack.hasDisplayName() || !this.getName()
                    .equalsIgnoreCase("")) && (!itemStack.hasDisplayName()
                        || !this.getName()
                            .equalsIgnoreCase(itemStack.getDisplayName()))) {
                    this.setName(itemStack.hasDisplayName() ? itemStack.getDisplayName() : "");
                    if (!player.capabilities.isCreativeMode && itemStack.stackSize-- <= 0) {
                        player.setCurrentItemOrArmor(0, null);
                    }

                    this.markPairForUpdate();
                    if (!world.isRemote) {
                        EntityPlayerMP entityPlayerMP = FMLCommonHandler.instance()
                            .getMinecraftServerInstance()
                            .getConfigurationManager()
                            .func_152612_a(this.getPlayerName());
                        if (entityPlayerMP != null) {
                            ShellHandler.updatePlayerOfShells(entityPlayerMP, null, true);
                        }
                    }

                    return true;
                }

                return false;
            }

            if (itemStack.getItem() instanceof ItemBed) {
                this.isHomeUnit = !this.isHomeUnit;
                world.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                world.markBlockForUpdate(this.xCoord, this.yCoord + 1, this.zCoord);
                if (!world.isRemote) {
                    EntityPlayerMP entityPlayerMP = FMLCommonHandler.instance()
                        .getMinecraftServerInstance()
                        .getConfigurationManager()
                        .func_152612_a(this.getPlayerName());
                    if (entityPlayerMP != null) {
                        ShellHandler.updatePlayerOfShells(entityPlayerMP, null, true);
                    }
                }

                return true;
            }
        }

        return false;
    }

    @Override
    protected void broadcastShellDeath(World world, int x, int y, int z, TileEntityDualVertical broken) {
        if (this.resyncPlayer == -10 && ((TileEntityShellStorage) broken).syncing
            && broken.getPlayerNBT()
                .hasKey("Inventory")) {
            FakePlayer fake = new FakePlayer(
                (WorldServer) world,
                EntityHelperBase.getSimpleGameProfileFromName(broken.getPlayerName()));
            fake.readFromNBT(broken.getPlayerNBT());
            fake.setLocationAndAngles(x + 0.5, y, z + 0.5, broken.getFacingYaw(), 0.0F);
            fake.captureDrops = true;
            fake.capturedDrops.clear();
            fake.inventory.dropAllItems();
            fake.captureDrops = false;
            PlayerDropsEvent event = new PlayerDropsEvent(fake, DamageSource.outOfWorld, fake.capturedDrops, false);
            if (!MinecraftForge.EVENT_BUS.post(event)) {
                for (EntityItem item : fake.capturedDrops) {
                    fake.joinEntityItemWithWorld(item);
                }
            }

            EnumMap channels = Sync.channels;
            PacketShellDeath packet = new PacketShellDeath(this.xCoord, this.yCoord, this.zCoord, this.face);
            PacketHandler.sendToAllAround(
                channels,
                packet,
                new TargetPoint(
                    broken.getWorldObj().provider.dimensionId,
                    this.xCoord,
                    this.yCoord,
                    this.zCoord,
                    64.0));
        }
    }

    @SideOnly(Side.CLIENT)
    public static EntityPlayer createPlayer(World world, String playerName) {
        return new EntityOtherPlayerMP(world, EntityHelperBase.getFullGameProfileFromName(playerName));
    }

    public boolean isPowered() {
        return this.top && this.pair != null ? ((TileEntityShellStorage) this.pair).isPowered()
            : (this.worldObj.isBlockIndirectlyGettingPowered(this.xCoord, this.yCoord, this.zCoord)
                || this.worldObj.isBlockIndirectlyGettingPowered(this.xCoord, this.yCoord + 1, this.zCoord))
                && this.hasPower;
    }

    @Override
    protected void writeSyncedData(NBTTagCompound tag) {
        super.writeSyncedData(tag);
        tag.setBoolean("occupied", this.occupied);
        tag.setBoolean("syncing", this.syncing);
        tag.setBoolean("hasPower", this.hasPower);
        tag.setInteger("occupationTime", this.occupationTime);
    }

    /**
     * The entering-player animation renders the restored snapshot's held item and armour, so the client needs the
     * player tag while syncing. Once the sync ends the tag is dropped from the description packet again.
     */
    @Override
    protected boolean needsPlayerNbtOnClient() {
        return this.syncing;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.occupied = tag.getBoolean("occupied");
        this.syncing = tag.getBoolean("syncing");
        this.hasPower = tag.getBoolean("hasPower");
        this.occupationTime = tag.getInteger("occupationTime");
    }

    @Override
    public void reset() {
        super.reset();
        this.syncing = false;
        this.playerInstance = null;
        this.vacating = false;
        this.occupied = false;
        this.occupationTime = 0;
        this.renderedPlayerName = "";
    }

    @Method(modid = "CoFHCore")
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        if (Sync.config.getSessionInt("shellStoragePowerRequirement") == 0) {
            return 0;
        } else {
            int pow = maxReceive;
            if (maxReceive > Sync.config.getSessionInt("shellStoragePowerRequirement")) {
                pow = Sync.config.getSessionInt("shellStoragePowerRequirement");
            }

            if (!simulate) {
                this.powReceived = (int) (this.powReceived + (float) pow * Sync.config.getSessionInt("ratioRF"));
            }

            return pow;
        }
    }

}
