package com.mrfuzzihead.sync.common.packet;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketShellState extends AbstractPacket {

    public boolean remove;
    public TileEntityDualVertical dv;
    public int x;
    public int y;
    public int z;
    public int dim;
    public float buildProgress;
    public float powerReceived;
    public String name;
    public String dimName;
    public boolean isConstructor;
    public boolean isHome;
    public NBTTagCompound tag;

    public PacketShellState() {}

    public PacketShellState(TileEntityDualVertical dv1, boolean remove) {
        this.remove = remove;
        this.dv = dv1;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeBoolean(this.remove);
        writeStateTo(buffer, this.dv);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.remove = buffer.readBoolean();
        PacketShellState payload = readStateFrom(buffer);
        this.x = payload.x;
        this.y = payload.y;
        this.z = payload.z;
        this.dim = payload.dim;
        this.buildProgress = payload.buildProgress;
        this.powerReceived = payload.powerReceived;
        this.name = payload.name;
        this.dimName = payload.dimName;
        this.isConstructor = payload.isConstructor;
        this.isHome = payload.isHome;
        this.tag = payload.tag;
    }

    /** Writes the shared per-shell payload used by both {@link PacketShellState} and {@link PacketShellList}. */
    static void writeStateTo(ByteBuf buffer, TileEntityDualVertical dv) {
        dv.writeShellStateData(buffer);
    }

    /** Reads the shared per-shell payload, without the leading removal flag, into a fresh holder. */
    static PacketShellState readStateFrom(ByteBuf buffer) {
        PacketShellState state = new PacketShellState();
        PacketBuf.Pos pos = PacketBuf.readPos(buffer);
        state.x = pos.x;
        state.y = pos.y;
        state.z = pos.z;
        state.dim = buffer.readInt();
        state.buildProgress = buffer.readFloat();
        state.powerReceived = buffer.readFloat();
        state.name = ByteBufUtils.readUTF8String(buffer);
        state.dimName = ByteBufUtils.readUTF8String(buffer);
        state.isConstructor = buffer.readBoolean();
        state.isHome = buffer.readBoolean();
        if (!state.isConstructor) {
            state.tag = ByteBufUtils.readTag(buffer);
        }
        return state;
    }

    /**
     * Inserts a decoded shell state into the client roster, creates its preview player when needed, and applies the
     * storage equipment preview. Shared by {@link PacketShellState} and {@link PacketShellList}.
     */
    @SideOnly(Side.CLIENT)
    static void applyClient(ShellState state, NBTTagCompound tag) {
        Minecraft mc = Minecraft.getMinecraft();
        upsertShell(Sync.proxy.tickHandlerClient.shells, state);

        if (state.playerState == null) {
            state.playerState = TileEntityShellStorage.createPlayer(mc.theWorld, mc.thePlayer.getCommandSenderName());
        }
        if (!state.isConstructor && tag != null && tag.hasKey("Inventory")) {
            TileEntityDualVertical.addShowableEquipToPlayer(state.playerState, tag);
        }
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        ShellState state = new ShellState(this.x, this.y, this.z, this.dim);
        if (this.remove) {
            for (int i = Sync.proxy.tickHandlerClient.shells.size() - 1; i >= 0; i--) {
                ShellState state1 = Sync.proxy.tickHandlerClient.shells.get(i);
                if (state1.matches(state)) {
                    Sync.proxy.tickHandlerClient.shells.remove(i);
                }
            }
        } else {
            state.buildProgress = this.buildProgress;
            state.powerReceived = this.powerReceived;
            state.name = this.name;
            state.dimName = this.dimName;
            state.isConstructor = this.isConstructor;
            state.isHome = this.isHome;

            applyClient(state, this.tag);
        }
    }

    /**
     * Inserts the given shell state into the client list, replacing an existing entry for the same block instead of
     * appending a duplicate.
     *
     * @return true when an existing entry was replaced in place, false when the state was appended
     */
    static boolean upsertShell(List<ShellState> shells, ShellState state) {
        for (int i = 0; i < shells.size(); i++) {
            ShellState existing = shells.get(i);
            if (existing.matches(state)) {
                if (existing.playerState != null) {
                    state.playerState = existing.playerState;
                }
                shells.set(i, state);
                return true;
            }
        }

        shells.add(state);
        return false;
    }
}
