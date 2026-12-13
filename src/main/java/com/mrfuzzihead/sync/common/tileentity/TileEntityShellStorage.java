package com.mrfuzzihead.sync.common.tileentity;

import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.shell.ShellHandler;

import cpw.mods.fml.common.Optional.Method;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.EntityHelperBase;

public class TileEntityShellStorage extends TileEntityDualVertical {

    public boolean occupied = false;
    public boolean syncing = false;
    public boolean hasPower = true;
    public EntityPlayer playerInstance = null;
    public String prevPlayerName = "";
    public int occupationTime = 0;

    @Override
    public void updateEntity() {
        if (this.resync && this.worldObj.isRemote
            && !this.playerName.equalsIgnoreCase("")
            && !this.prevPlayerName.equals(this.playerName)
            && this.syncing) {
            this.playerInstance = createPlayer(this.worldObj, this.playerName);
            this.prevPlayerName = this.playerName;
            if (this.playerNBT.hasKey("Inventory")) {
                this.playerInstance.readFromNBT(this.playerNBT);
            }

            this.worldObj.func_147453_f(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
        }

        if (this.top && this.pair != null) {
            TileEntityShellStorage ss = (TileEntityShellStorage) this.pair;
            this.occupied = ss.occupied;
            this.syncing = ss.syncing;
            this.hasPower = ss.hasPower;
            this.playerInstance = ss.playerInstance;
            this.prevPlayerName = ss.prevPlayerName;
            this.occupationTime = ss.occupationTime;
        }

        super.updateEntity();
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
                    this.worldObj.func_147453_f(
                        this.xCoord,
                        this.yCoord,
                        this.zCoord,
                        this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
                }
            } else {
                this.occupied = false;
                this.playerName = "";
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                this.worldObj.func_147453_f(
                    this.xCoord,
                    this.yCoord,
                    this.zCoord,
                    this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
            }
        }

        if (this.syncing && this.occupationTime > 0) {
            this.occupationTime--;
            if (this.occupationTime == 0) {
                if (this.vacating) {
                    if (!this.worldObj.isRemote && !this.top) {
                        this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                        this.worldObj.func_147453_f(
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
                        ShellHandler.removeShell(this.playerName, this);
                    }

                    this.vacating = false;
                    this.occupied = false;
                    this.syncing = false;
                    this.prevPlayerName = this.playerName = "";
                    this.playerNBT = new NBTTagCompound();
                } else if (!this.worldObj.isRemote && this.occupied
                    && this.isPowered()
                    && !this.playerName.equalsIgnoreCase("")
                    && !this.top
                    && !ShellHandler.isShellAlreadyRegistered(this)) {
                        ShellHandler.addShell(this.playerName, this, true);
                        this.worldObj.func_147453_f(
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
                    }
            }
        }

        if (!this.worldObj.isRemote && !this.top) {
            if (!this.isPowered() && ShellHandler.isShellAlreadyRegistered(this)) {
                ShellHandler.removeShell(this.playerName, this);
                this.hasPower = false;
                this.worldObj.func_147453_f(
                    this.xCoord,
                    this.yCoord,
                    this.zCoord,
                    this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
            } else if (this.playerNBT.hasKey("Inventory") && this.isPowered()
                && !this.playerName.equalsIgnoreCase("")
                && !ShellHandler.isShellAlreadyRegistered(this)) {
                    ShellHandler.addShell(this.playerName, this, true);
                    this.hasPower = true;
                    this.worldObj.func_147453_f(
                        this.xCoord,
                        this.yCoord,
                        this.zCoord,
                        this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord));
                }

            if (this.powerAmount() >= Sync.config.getInt("shellStoragePowerRequirement") && !this.hasPower) {
                this.hasPower = true;
                ShellHandler.addShell(this.playerName, this, true);
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }

            if (this.powerAmount() < Sync.config.getInt("shellStoragePowerRequirement") && this.hasPower) {
                this.hasPower = false;
                ShellHandler.removeShell(this.playerName, this);
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }

            this.powReceived = 0;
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
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("occupied", this.occupied);
        tag.setBoolean("syncing", this.canSavePlayer <= 0 && this.syncing);
        tag.setBoolean("hasPower", this.hasPower);
        tag.setInteger("occupationTime", this.occupationTime);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.occupied = tag.getBoolean("occupied");
        this.syncing = tag.getBoolean("syncing");
        this.hasPower = tag.getBoolean("hasPower");
        this.occupationTime = tag.getInteger("occupationTime");
        this.resync = true;
    }

    @Override
    public void reset() {
        super.reset();
        this.syncing = false;
        this.playerInstance = null;
        this.vacating = false;
        this.occupied = false;
        this.occupationTime = 0;
        this.prevPlayerName = "";
    }

    @Method(modid = "CoFHCore")
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        if (Sync.config.getInt("shellStoragePowerRequirement") == 0) {
            return 0;
        } else {
            int pow = maxReceive;
            if (maxReceive > Sync.config.getInt("shellStoragePowerRequirement")) {
                pow = Sync.config.getInt("shellStoragePowerRequirement");
            }

            if (!simulate) {
                this.powReceived = (int) (this.powReceived + (float) pow * Sync.config.getInt("ratioRF"));
            }

            return pow;
        }
    }

    @Method(modid = "CoFHCore")
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public boolean canConnectEnergy(ForgeDirection from) {
        return !this.top;
    }

    @Method(modid = "CoFHCore")
    public int getEnergyStored(ForgeDirection from) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public int getMaxEnergyStored(ForgeDirection from) {
        return 0;
    }
}
