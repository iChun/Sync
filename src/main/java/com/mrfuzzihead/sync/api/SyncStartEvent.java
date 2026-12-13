package com.mrfuzzihead.sync.api;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.player.PlayerEvent;

public class SyncStartEvent extends PlayerEvent {

    public final NBTTagCompound prevPlayerTag;
    public final NBTTagCompound nextPlayerTag;
    public final int x;
    public final int y;
    public final int z;

    public SyncStartEvent(EntityPlayer player, NBTTagCompound prevtag, NBTTagCompound nexttag, int xCoord, int yCoord,
        int zCoord) {
        super(player);
        this.prevPlayerTag = prevtag;
        this.nextPlayerTag = nexttag;
        this.x = xCoord;
        this.y = yCoord;
        this.z = zCoord;
    }
}
