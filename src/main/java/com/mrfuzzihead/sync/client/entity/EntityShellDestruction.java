package com.mrfuzzihead.sync.client.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import com.mrfuzzihead.sync.client.model.ModelPixel;

public class EntityShellDestruction extends EntityLivingBase {

    public ResourceLocation txLocation;
    public float yaw;
    public float renderYaw;
    public float pitch;
    public float limbSwingg;
    public float limbSwinggAmount;
    public int progress = 0;
    public ModelPixel model;

    public EntityShellDestruction(World par1World) {
        super(par1World);
        this.txLocation = null;
        this.model = new ModelPixel();
    }

    public EntityShellDestruction(World par1World, float yw, float ry, float p, float ls, float lsa,
        ResourceLocation tx) {
        super(par1World);
        this.txLocation = tx;
        this.yaw = yw;
        this.renderYaw = ry;
        this.pitch = p;
        this.limbSwingg = ls;
        this.limbSwinggAmount = lsa;
        this.model = new ModelPixel();
    }

    public void onUpdate() {
        this.progress++;
        if (this.progress > 110) {
            this.setDead();
        }
    }

    public boolean isEntityAlive() {
        return !this.isDead;
    }

    public void setHealth(float par1) {}

    public boolean writeToNBTOptional(NBTTagCompound par1NBTTagCompound) {
        return false;
    }

    public void readEntityFromNBT(NBTTagCompound nbttagcompound) {}

    public void writeEntityToNBT(NBTTagCompound nbttagcompound) {}

    public ItemStack getHeldItem() {
        return null;
    }

    public ItemStack getEquipmentInSlot(int i) {
        return null;
    }

    public void setCurrentItemOrArmor(int i, ItemStack itemstack) {}

    public ItemStack[] getLastActiveItems() {
        return new ItemStack[0];
    }
}
