package com.mrfuzzihead.sync.api;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.common.eventhandler.Cancelable;

/**
 * Fired when a player asks to sync into a shell, before any state has been mutated.
 * <p>
 * The event is posted on the server thread: the request packet hands its world writes to the server tick queue, so
 * listeners never run on the netty thread. Canceling the event aborts the transfer before the origin shell is
 * occupied, before the target shell is marked for resync, and before any packet is sent to the client.
 * <p>
 * The player tags are defensive copies. A listener can read them, but mutating them does not touch the shell's stored
 * inventory.
 */
@Cancelable
public class SyncStartEvent extends PlayerEvent {

    public final NBTTagCompound prevPlayerTag;
    public final NBTTagCompound nextPlayerTag;
    public final int x;
    public final int y;
    public final int z;

    private final TileEntityDualVertical shell;

    public SyncStartEvent(EntityPlayer player, NBTTagCompound prevtag, NBTTagCompound nexttag, int xCoord, int yCoord,
        int zCoord) {
        this(player, null, prevtag, nexttag, xCoord, yCoord, zCoord);
    }

    public SyncStartEvent(EntityPlayer player, TileEntityDualVertical shell, NBTTagCompound prevtag,
        NBTTagCompound nexttag, int xCoord, int yCoord, int zCoord) {
        super(player);
        this.prevPlayerTag = copy(prevtag);
        this.nextPlayerTag = copy(nexttag);
        this.x = xCoord;
        this.y = yCoord;
        this.z = zCoord;
        this.shell = shell;
    }

    /**
     * The target shell of the transfer, or null when the event was built without one.
     */
    public TileEntityDualVertical getShell() {
        return this.shell;
    }

    /**
     * The dimension id of the target shell, or 0 when the shell or its world is not available.
     */
    public int getTargetDimension() {
        if (this.shell == null || this.shell.getWorldObj() == null || this.shell.getWorldObj().provider == null) {
            return 0;
        }

        return this.shell.getWorldObj().provider.dimensionId;
    }

    private static NBTTagCompound copy(NBTTagCompound tag) {
        return tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
    }
}
