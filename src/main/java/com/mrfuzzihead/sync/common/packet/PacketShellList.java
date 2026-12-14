package com.mrfuzzihead.sync.common.packet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

/**
 * One roster packet carrying every live shell for a player, replacing the per-shell {@link PacketShellState} fan-out
 * that followed {@code PacketClearShellList}. The wire payload is {@code int count} followed by the exact per-shell
 * payload of {@code PacketShellState} without its leading removal flag.
 */
public class PacketShellList extends AbstractPacket {

    /** Upper bound on the roster size so a corrupt frame cannot trigger an unbounded allocation. */
    public static final int MAX_SHELLS = 256;

    /** Server-side source shells. */
    public List<TileEntityDualVertical> shells;

    /** Client-side decoded states. */
    public List<PacketShellState> states;

    public PacketShellList() {}

    public PacketShellList(List<TileEntityDualVertical> shells) {
        this.shells = shells;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        List<TileEntityDualVertical> source = this.shells == null ? Collections.<TileEntityDualVertical>emptyList()
            : this.shells;
        int count = Math.min(source.size(), MAX_SHELLS);
        buffer.writeInt(count);
        for (int i = 0; i < count; i++) {
            PacketShellState.writeStateTo(buffer, source.get(i));
        }
    }

    public void readFrom(ByteBuf buffer, Side side) {
        int count = buffer.readInt();
        if (count < 0 || count > MAX_SHELLS) {
            throw new IllegalArgumentException("Invalid shell roster count: " + count);
        }
        this.states = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            this.states.add(PacketShellState.readStateFrom(buffer));
        }
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        List<ShellState> clientShells = Sync.proxy.tickHandlerClient.shells;
        clientShells.clear();

        if (this.states == null) {
            return;
        }

        for (PacketShellState packetState : this.states) {
            ShellState state = new ShellState(packetState.x, packetState.y, packetState.z, packetState.dim);
            state.buildProgress = packetState.buildProgress;
            state.powerReceived = packetState.powerReceived;
            state.name = packetState.name;
            state.dimName = packetState.dimName;
            state.isConstructor = packetState.isConstructor;
            state.isHome = packetState.isHome;
            PacketShellState.applyClient(state, packetState.tag);
        }
    }
}
