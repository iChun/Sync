package com.mrfuzzihead.sync.common.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.common.Sync;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.AbstractPacket;
import io.netty.buffer.ByteBuf;

public class PacketPlayerDeath extends AbstractPacket {

    public String playerName;
    public boolean doDeathAnim;

    public PacketPlayerDeath() {}

    public PacketPlayerDeath(String playerName, boolean doDeathAnimation) {
        this.playerName = playerName;
        this.doDeathAnim = doDeathAnimation;
    }

    public void writeTo(ByteBuf buffer, Side side) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        buffer.writeBoolean(this.doDeathAnim);
    }

    public void readFrom(ByteBuf buffer, Side side) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.doDeathAnim = buffer.readBoolean();
    }

    public void execute(Side side, EntityPlayer player) {
        this.handleClient();
    }

    @SideOnly(Side.CLIENT)
    public void handleClient() {
        Sync.proxy.tickHandlerClient.refusePlayerRender.put(this.playerName, 120);
        if (this.doDeathAnim) {
            EntityPlayer player = Minecraft.getMinecraft().theWorld.getPlayerEntityByName(this.playerName);
            if (player != null) {
                player.deathTime = 0;
                player.setHealth(1.0F);
                EntityShellDestruction sd = new EntityShellDestruction(
                    player.worldObj,
                    player.rotationYaw,
                    player.renderYawOffset,
                    player.rotationPitch,
                    player.limbSwing,
                    player.limbSwingAmount,
                    ((AbstractClientPlayer) player).getLocationSkin());
                sd.setLocationAndAngles(player.posX, player.posY - player.yOffset, player.posZ, 0.0F, 0.0F);
                player.worldObj.spawnEntityInWorld(sd);
            }
        }
    }
}
