package com.mrfuzzihead.sync.common.tileentity;

import java.util.EnumMap;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.core.MorphCompat;
import com.mrfuzzihead.sync.common.packet.PacketShellDeath;
import com.mrfuzzihead.sync.common.shell.ShellHandler;

import cofh.api.tileentity.IEnergyInfo;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Optional.Interface;
import cpw.mods.fml.common.Optional.Method;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import ichun.common.core.network.PacketHandler;

@Interface(iface = "cofh.api.tileentity.IEnergyInfo", modid = "CoFHCore")
public class TileEntityShellConstructor extends TileEntityDualVertical implements IEnergyInfo {

    public float constructionProgress = 0.0F;
    public int doorTime = 0;
    public int rfBuffer;
    public boolean doorOpen = false;
    public float prevPower;

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (this.top && this.pair != null) {
            this.constructionProgress = ((TileEntityShellConstructor) this.pair).constructionProgress;
            this.doorOpen = ((TileEntityShellConstructor) this.pair).doorOpen;
        }

        if (this.isPowered()) {
            float power = this.powerAmount();
            if (this.worldObj.getWorldTime() % 200L == 0L && this.prevPower != power) {
                this.prevPower = power;
                if (!this.top && !this.worldObj.isRemote) {
                    EntityPlayer player = FMLCommonHandler.instance()
                        .getMinecraftServerInstance()
                        .getConfigurationManager()
                        .func_152612_a(this.playerName);
                    if (player != null) {
                        ShellHandler.updatePlayerOfShells(player, null, true);
                    }
                }
            }

            this.constructionProgress += power;
            if (this.constructionProgress > Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                this.constructionProgress = Sync.config.getSessionInt("shellConstructionPowerRequirement");
            }

            // Only an unfinished unit needs the periodic neighbour notification; a completed shell would keep
            // firing six neighbour callbacks every two seconds forever.
            if (this.worldObj.getWorldTime() % 40L == 0L
                && this.constructionProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                this.notifyBlockUpdate();
            }
        }

        if (!this.top) {
            if (this.doorOpen) {
                if (this.doorTime < 40) {
                    this.doorTime++;
                }

                if (!this.worldObj.isRemote && this.doorTime == 40) {
                    List list = this.worldObj.getEntitiesWithinAABB(
                        Entity.class,
                        AxisAlignedBB.getBoundingBox(
                            this.xCoord,
                            this.yCoord,
                            this.zCoord,
                            this.xCoord + 1,
                            this.yCoord + 2,
                            this.zCoord + 1));
                    if (list.isEmpty()) {
                        this.doorOpen = false;
                        this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                    }
                }
            } else if (this.doorTime > 0) {
                this.doorTime--;
            }

            if (!this.worldObj.isRemote && !this.playerName.equalsIgnoreCase("")
                && !ShellHandler.isShellAlreadyRegistered(this)) {
                ShellHandler.addShell(this.playerName, this, true);
            }
        }

        if (!this.top && !this.worldObj.isRemote) {
            this.rfBuffer = this.rfBuffer + Math.abs(this.powReceived - this.rfIntake);
            if ((float) this.rfBuffer / Sync.config.getSessionInt("shellConstructionPowerRequirement") > 0.05F
                || Math.abs((float) (this.powReceived - this.rfIntake) / this.powReceived) > 0.1F) {
                this.rfIntake = this.powReceived;
                this.rfBuffer = 0;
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

        if (this.getPlayerName()
            .equalsIgnoreCase("")) {
            if (Sync.hasMorphMod && MorphCompat.hasMorph(player.getCommandSenderName())) {
                player.addChatMessage(new ChatComponentTranslation("sync.isMorphed", new Object[0]));
                return true;
            }

            this.setPlayerName(player.getCommandSenderName());
            if (!world.isRemote && !player.capabilities.isCreativeMode) {
                BlockDualVertical.withDamageType(
                    "shellConstruct",
                    () -> player.attackEntityFrom(
                        DamageSource.outOfWorld,
                        Sync.config.getInt("damageGivenOnShellConstruction")));
            }

            this.markPairForUpdate();
            return true;
        }

        if (this.getPlayerName()
            .equalsIgnoreCase(player.getCommandSenderName()) && player.capabilities.isCreativeMode) {
            if (!world.isRemote) {
                this.constructionProgress = Sync.config.getSessionInt("shellConstructionPowerRequirement");
                ShellHandler.updatePlayerOfShells(player, null, true);
                this.markPairForUpdate();
            }

            return true;
        }

        return false;
    }

    @Override
    protected void broadcastShellDeath(World world, int x, int y, int z, TileEntityDualVertical broken) {
        if (!this.getPlayerName()
            .equalsIgnoreCase("")
            && this.constructionProgress >= Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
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

    public boolean isPowered() {
        return this.top && this.pair != null ? ((TileEntityShellConstructor) this.pair).isPowered()
            : !this.playerName.equalsIgnoreCase("");
    }

    @Override
    public float getBuildProgress() {
        return this.constructionProgress;
    }

    @Override
    protected void writeSyncedData(NBTTagCompound tag) {
        super.writeSyncedData(tag);
        tag.setFloat("constructionProgress", this.constructionProgress);
        tag.setBoolean("doorOpen", this.doorOpen);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.constructionProgress = tag.getFloat("constructionProgress");
        this.doorOpen = tag.getBoolean("doorOpen");
    }

    @Override
    public void reset() {
        super.reset();
        this.constructionProgress = 0.0F;
    }

    @Method(modid = "CoFHCore")
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        int powReq = Math.max(
            (int) Math.ceil(Sync.config.getSessionInt("shellConstructionPowerRequirement") - this.constructionProgress),
            0);
        if (powReq != 0 && !this.playerName.equalsIgnoreCase("")) {
            int pow = maxReceive;
            if (maxReceive > 24) {
                pow = 24;
            }

            if (pow > powReq) {
                pow = powReq;
            }

            if (!simulate) {
                this.powReceived = (int) (this.powReceived + (float) pow * Sync.config.getSessionInt("ratioRF"));
            }

            return pow;
        } else {
            return 0;
        }
    }

    @Method(modid = "CoFHCore")
    public int getInfoEnergyPerTick() {
        return this.powReceived;
    }

    @Method(modid = "CoFHCore")
    public int getInfoMaxEnergyPerTick() {
        return 24;
    }

    @Method(modid = "CoFHCore")
    public int getInfoEnergyStored() {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public int getInfoMaxEnergyStored() {
        return 0;
    }
}
