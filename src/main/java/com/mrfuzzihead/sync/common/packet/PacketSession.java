package com.mrfuzzihead.sync.common.packet;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.config.Property;

import com.mrfuzzihead.sync.Sync;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

/**
 * Server-to-client session snapshot. The first four ints are the frozen legacy prefix; the additive tail carries
 * every integer session property by name. A client-bound copy of this packet must never mutate server state: on the
 * receiving server side the payload is consumed and discarded instead of being applied to the global config session.
 */
public class PacketSession extends AbstractPacket {

    private static final int MAX_ENTRIES = 256;

    public void writeTo(ByteBuf buffer, Side side) {
        buffer.writeInt(Sync.config.getSessionInt("shellConstructionPowerRequirement"));
        buffer.writeInt(Sync.config.getSessionInt("allowCrossDimensional"));
        buffer.writeInt(Sync.config.getSessionInt("overrideDeathIfThereAreAvailableShells"));
        buffer.writeInt(Sync.config.getSessionInt("hardMode"));

        List<Property> entries = new ArrayList<Property>();
        if (Sync.config != null && Sync.config.sessionProps != null) {
            for (Property prop : Sync.config.sessionProps) {
                if (entries.size() >= MAX_ENTRIES) {
                    break;
                }
                if (prop == null || prop.getType() != Property.Type.INTEGER) {
                    continue;
                }
                String name = prop.getName();
                if (isLegacyName(name)) {
                    continue;
                }
                entries.add(prop);
            }
        }

        buffer.writeInt(entries.size());
        for (Property prop : entries) {
            ByteBufUtils.writeUTF8String(buffer, prop.getName());
            buffer.writeInt(prop.getInt());
        }
    }

    public void readFrom(ByteBuf buffer, Side side) {
        // Always drain the legacy prefix so the frame stays aligned.
        int shellConstructionPowerRequirement = buffer.readInt();
        int allowCrossDimensional = buffer.readInt();
        int overrideDeathIfThereAreAvailableShells = buffer.readInt();
        int hardMode = buffer.readInt();

        // Older servers send only the four-int prefix; treat an absent list as empty.
        boolean hasList = buffer.readableBytes() >= 4;
        int count = 0;
        if (hasList) {
            count = buffer.readInt();
            if (count < 0 || count > MAX_ENTRIES) {
                count = 0;
            }
        }

        if (side != Side.CLIENT) {
            if (hasList) {
                for (int i = 0; i < count; i++) {
                    ByteBufUtils.readUTF8String(buffer);
                    buffer.readInt();
                }
            }
            return;
        }

        Sync.config.updateSession("shellConstructionPowerRequirement", shellConstructionPowerRequirement);
        Sync.config.updateSession("allowCrossDimensional", allowCrossDimensional);
        Sync.config.updateSession("overrideDeathIfThereAreAvailableShells", overrideDeathIfThereAreAvailableShells);
        Sync.config.updateSession("hardMode", hardMode);

        if (hasList) {
            for (int i = 0; i < count; i++) {
                String name = ByteBufUtils.readUTF8String(buffer);
                int value = buffer.readInt();
                Sync.config.updateSession(name, value);
            }
        }
    }

    private static boolean isLegacyName(String name) {
        return "shellConstructionPowerRequirement".equals(name) || "allowCrossDimensional".equals(name)
            || "overrideDeathIfThereAreAvailableShells".equals(name)
            || "hardMode".equals(name);
    }

    public void execute(Side side, EntityPlayer player) {
        if (side != Side.CLIENT) {
            return;
        }

        Sync.mapHardmodeRecipe();
    }
}
