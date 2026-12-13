package com.mrfuzzihead.sync.common.tileentity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.util.ForgeDirection;

import com.mrfuzzihead.sync.common.Sync;

import cofh.api.energy.IEnergyHandler;
import cpw.mods.fml.common.Optional.Interface;
import cpw.mods.fml.common.Optional.Method;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@Interface(iface = "cofh.api.energy.IEnergyHandler", modid = "CoFHCore")
public class TileEntityTreadmill extends TileEntity implements IEnergyHandler {

    public TileEntityTreadmill pair = null;
    public boolean back = false;
    public int face;
    public EntityLiving latchedEnt = null;
    public int latchedEntId;
    public float latchedHealth;
    public int timeRunning;
    public boolean resync;

    public TileEntityTreadmill() {
        this.face = 0;
        this.resync = false;
    }

    public void updateEntity() {
        if (this.resync) {
            TileEntity te = this.worldObj.getTileEntity(
                this.back ? (this.face == 1 ? this.xCoord + 1 : (this.face == 3 ? this.xCoord - 1 : this.xCoord))
                    : (this.face == 1 ? this.xCoord - 1 : (this.face == 3 ? this.xCoord + 1 : this.xCoord)),
                this.yCoord,
                this.back ? (this.face == 0 ? this.zCoord - 1 : (this.face == 2 ? this.zCoord + 1 : this.zCoord))
                    : (this.face == 0 ? this.zCoord + 1 : (this.face == 2 ? this.zCoord - 1 : this.zCoord)));
            if (te != null && te.getClass() == this.getClass()) {
                TileEntityTreadmill sc = (TileEntityTreadmill) te;
                sc.pair = this;
                this.pair = sc;
            }

            if (this.latchedEntId != -1) {
                if (this.worldObj.isRemote) {
                    Entity ent = this.worldObj.getEntityByID(this.latchedEntId);
                    if (ent != null
                        && ent.getDistance(this.getMidCoord(0), this.yCoord + 0.175, this.getMidCoord(1)) < 7.0) {
                        this.latchedEnt = (EntityLiving) ent;
                        this.latchedHealth = this.latchedEnt.getHealth();
                    }
                } else {
                    AxisAlignedBB aabb = AxisAlignedBB
                        .getBoundingBox(
                            this.getMidCoord(0),
                            this.yCoord + 0.175,
                            this.getMidCoord(1),
                            this.getMidCoord(0),
                            this.yCoord + 0.175,
                            this.getMidCoord(1))
                        .expand(0.4, 0.4, 0.4);

                    for (Object aList : this.worldObj.getEntitiesWithinAABB(Entity.class, aabb)) {
                        Entity ent = (Entity) aList;
                        if (isEntityValidForTreadmill(ent) && ent.posX > aabb.minX
                            && ent.posX < aabb.maxX
                            && ent.posY > aabb.minY
                            && ent.posY < aabb.maxY
                            && ent.posZ > aabb.minZ
                            && ent.posZ < aabb.maxZ) {
                            this.latchedEnt = (EntityLiving) ent;
                            this.latchedHealth = this.latchedEnt.getHealth();
                            this.latchedEnt.setLocationAndAngles(
                                this.getMidCoord(0),
                                this.yCoord + 0.175,
                                this.getMidCoord(1),
                                (this.face - 2) * 90.0F,
                                0.0F);
                            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                            break;
                        }
                    }
                }
            } else if (this.latchedEnt != null) {
                this.latchedEnt = null;
                this.timeRunning = 0;
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }
        }

        this.resync = false;
        if (this.worldObj.isRemote && !this.back) {
            if (this.latchedEnt == null && this.latchedEntId != -1 && this.worldObj.getWorldTime() % 27L == 0L) {
                Entity ent = this.worldObj.getEntityByID(this.latchedEntId);
                if (ent != null
                    && ent.getDistance(this.getMidCoord(0), this.yCoord + 0.175, this.getMidCoord(1)) < 3.0) {
                    this.latchedEnt = (EntityLiving) ent;
                    this.latchedHealth = this.latchedEnt.getHealth();
                }
            }

            if (this.latchedEnt != null && this.latchedEnt.isDead) {
                Entity ent = this.worldObj.getEntityByID(this.latchedEntId);
                if (ent != null
                    && ent.getDistance(this.getMidCoord(0), this.yCoord + 0.175, this.getMidCoord(1)) < 7.0) {
                    this.latchedEnt = (EntityLiving) ent;
                    this.latchedHealth = this.latchedEnt.getHealth();
                }
            }

            if (this.latchedEnt != null) {
                this.latchedEnt.setLocationAndAngles(
                    this.getMidCoord(0),
                    this.yCoord + 0.175,
                    this.getMidCoord(1),
                    (this.face - 2) * 90.0F,
                    0.0F);
                this.timeRunning++;
                if (this.timeRunning > 12000) {
                    this.timeRunning = 12000;
                }

                if (0.3F + MathHelper.clamp_float(this.timeRunning / 12000.0F, 0.0F, 1.0F) * 0.7F
                    > this.worldObj.rand.nextFloat()) {
                    this.spawnParticles();
                }
            }
        }

        if (!this.worldObj.isRemote && !this.back) {
            AxisAlignedBB aabb = this.latchedEnt != null ? this.latchedEnt.boundingBox.contract(0.1, 0.1, 0.1)
                : AxisAlignedBB
                    .getBoundingBox(
                        this.getMidCoord(0),
                        this.yCoord + 0.175,
                        this.getMidCoord(1),
                        this.getMidCoord(0),
                        this.yCoord + 0.175,
                        this.getMidCoord(1))
                    .expand(0.15, 0.005, 0.15);
            List list = this.worldObj.getEntitiesWithinAABB(Entity.class, aabb);
            if (this.latchedEnt != null) {
                boolean remove = false;
                if (this.latchedEnt instanceof EntityTameable) {
                    EntityTameable entityTameable = (EntityTameable) this.latchedEnt;
                    if (entityTameable.isSitting()) {
                        this.timeRunning = 0;
                        this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                        remove = true;
                    }

                    if (entityTameable.isTamed()) {
                        this.latchedEnt.setLocationAndAngles(
                            this.getMidCoord(0),
                            this.yCoord + 0.175,
                            this.getMidCoord(1),
                            (this.face - 2) * 90.0F,
                            0.0F);
                        aabb = this.latchedEnt.boundingBox.contract(0.1, 0.1, 0.1);
                        list = this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, aabb);
                    } else {
                        entityTameable.ticksExisted = 1200;
                    }
                }

                for (Object aListx : list) {
                    Entity ent = (Entity) aListx;
                    if (ent != this.latchedEnt && ent instanceof EntityLivingBase && !(ent instanceof EntityPlayer)) {
                        double velo = 0.9;
                        switch (this.face) {
                            case 0:
                                ent.motionZ = velo;
                                break;
                            case 1:
                                ent.motionX = -velo;
                                break;
                            case 2:
                                ent.motionZ = -velo;
                                break;
                            case 3:
                                ent.motionX = velo;
                        }

                        remove = true;
                    }
                }

                if (this.latchedEnt != null && (!list.contains(this.latchedEnt) || remove
                    || this.latchedHealth > this.latchedEnt.getHealth())) {
                    if (this.latchedHealth <= this.latchedEnt.getHealth()) {
                        double velo = 1.3;
                        switch (this.face) {
                            case 0:
                                this.latchedEnt.motionZ = velo;
                                break;
                            case 1:
                                this.latchedEnt.motionX = -velo;
                                break;
                            case 2:
                                this.latchedEnt.motionZ = -velo;
                                break;
                            case 3:
                                this.latchedEnt.motionX = velo;
                        }
                    }

                    this.latchedEnt = null;
                    this.timeRunning = 0;
                    this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                }

                if (this.latchedEnt != null) {
                    this.latchedHealth = this.latchedEnt.getHealth();
                    this.latchedEnt.setLocationAndAngles(
                        this.getMidCoord(0),
                        this.yCoord + 0.175,
                        this.getMidCoord(1),
                        (this.face - 2) * 90.0F,
                        0.0F);
                    this.latchedEnt.getNavigator()
                        .clearPathEntity();
                    if (this.timeRunning < 12000) {
                        this.timeRunning++;
                    }

                    if (Sync.hasCoFHCore) {
                        this.sendRFEnergyToNearbyDevices();
                    }
                }
            } else {
                for (Object aListxx : list) {
                    Entity ent = (Entity) aListxx;
                    if (isEntityValidForTreadmill(ent) && ent.posX > aabb.minX
                        && ent.posX < aabb.maxX
                        && ent.posY > aabb.minY
                        && ent.posY < aabb.maxY
                        && ent.posZ > aabb.minZ
                        && ent.posZ < aabb.maxZ) {
                        this.latchedEnt = (EntityLiving) ent;
                        this.latchedHealth = this.latchedEnt.getHealth();
                        this.timeRunning = 0;
                        this.latchedEnt.setLocationAndAngles(
                            this.getMidCoord(0),
                            this.yCoord + 0.175,
                            this.getMidCoord(1),
                            (this.face - 2) * 90.0F,
                            0.0F);
                        this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
                        break;
                    }
                }
            }
        }
    }

    @Method(modid = "CoFHCore")
    private void sendRFEnergyToNearbyDevices() {
        float power = this.powerOutput() / Sync.config.getInt("ratioRF");
        int handlerCount = 0;
        IEnergyHandler[] handlers = new IEnergyHandler[ForgeDirection.VALID_DIRECTIONS.length];

        for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
            if (dir != ForgeDirection.UP) {
                TileEntity te = this.worldObj
                    .getTileEntity(this.xCoord + dir.offsetX, this.yCoord + dir.offsetY, this.zCoord + dir.offsetZ);
                if (te instanceof IEnergyHandler && !(te instanceof TileEntityDualVertical)) {
                    IEnergyHandler energy = (IEnergyHandler) te;
                    if (energy.canConnectEnergy(dir.getOpposite())) {
                        handlerCount++;
                        if (energy.receiveEnergy(dir.getOpposite(), (int) power, true) > 0) {
                            handlers[dir.getOpposite()
                                .ordinal()] = energy;
                        }
                    }
                }
            }
        }

        for (int i = 0; i < handlers.length; i++) {
            IEnergyHandler handler = handlers[i];
            if (handler != null) {
                handler.receiveEnergy(
                    ForgeDirection.getOrientation(i),
                    Math.max(Math.round(power / handlerCount), 1),
                    false);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public void spawnParticles() {
        if (this.latchedEnt != null && this.pair != null) {
            double xVelo = this.face == 1 ? -30.0 : (this.face == 3 ? 30.0 : 0.0);
            double zVelo = this.face == 0 ? 30.0 : (this.face == 2 ? -30.0 : 0.0);
            if (this.worldObj.rand.nextFloat() < 0.5F) {
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new EntityDiggingFX(
                        this.worldObj,
                        this.pair.xCoord + this.worldObj.rand.nextFloat(),
                        this.pair.yCoord + 0.4,
                        this.pair.zCoord + this.worldObj.rand.nextFloat(),
                        xVelo,
                        0.0,
                        zVelo,
                        Sync.blockDualVertical,
                        2).applyRenderColor(2));
            } else {
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new EntityDiggingFX(
                        this.worldObj,
                        this.xCoord + this.worldObj.rand.nextFloat(),
                        this.yCoord + 0.4,
                        this.zCoord + this.worldObj.rand.nextFloat(),
                        xVelo,
                        0.0,
                        zVelo,
                        Sync.blockDualVertical,
                        2).applyRenderColor(2));
            }

            if (this.timeRunning == 12000 && this.worldObj.rand.nextFloat() < 0.2F) {
                xVelo *= 0.01;
                zVelo *= 0.01;
                Minecraft.getMinecraft().effectRenderer.addEffect(
                    new EntitySmokeFX(
                        this.worldObj,
                        this.xCoord + this.worldObj.rand.nextFloat(),
                        this.yCoord + 0.4,
                        this.zCoord + this.worldObj.rand.nextFloat(),
                        xVelo,
                        0.0,
                        zVelo));
            }
        }
    }

    public double getMidCoord(int i) {
        if (this.back && this.pair != null) {
            return this.pair.getMidCoord(i);
        } else if (i == 0) {
            return this.face == 1 ? this.xCoord : (this.face == 3 ? this.xCoord + 1 : this.xCoord + 0.5);
        } else {
            return this.face == 0 ? this.zCoord + 1 : (this.face == 2 ? this.zCoord : this.zCoord + 0.5);
        }
    }

    public float powerOutput() {
        if (this.back && this.pair != null) {
            return this.pair.powerOutput();
        } else {
            float power = 0.0F;
            if (this.latchedEnt != null) {
                power = Sync.treadmillEntityHashMap.get(this.latchedEnt.getClass())
                    .intValue();
                if (this.latchedEnt instanceof EntityTameable && ((EntityTameable) this.latchedEnt).isTamed()) {
                    power = power / 2.0F + power / 4.0F;
                }

                power += MathHelper.clamp_float(this.timeRunning / 12000.0F, 0.0F, 1.0F) * 2.0F;
            }

            return power;
        }
    }

    public void setup(TileEntityTreadmill sc, boolean b, int face2) {
        this.pair = sc;
        this.back = b;
        this.face = face2;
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
        tag.setBoolean("back", this.back);
        tag.setInteger("face", this.face);
        tag.setInteger("latchedID", this.latchedEnt != null ? this.latchedEnt.getEntityId() : -1);
        tag.setInteger("timeRunning", this.timeRunning);
    }

    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.back = tag.getBoolean("back");
        this.face = tag.getInteger("face");
        this.latchedEntId = tag.getInteger("latchedID");
        this.timeRunning = tag.getInteger("timeRunning");
        this.resync = true;
    }

    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(
            this.xCoord - 1,
            this.yCoord,
            this.zCoord - 1,
            this.xCoord + 2,
            this.yCoord + 1,
            this.zCoord + 2);
    }

    public Block getBlockType() {
        return Sync.blockDualVertical;
    }

    public static boolean isEntityValidForTreadmill(Entity entity) {
        return Sync.treadmillEntityHashMap.containsKey(entity.getClass()) && !((EntityLiving) entity).isChild()
            && (!(entity instanceof EntityTameable) || !((EntityTameable) entity).isSitting());
    }

    @Method(modid = "CoFHCore")
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean doExtract) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public boolean canConnectEnergy(ForgeDirection from) {
        return !this.back;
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
