package com.mrfuzzihead.sync.common.shell;

import net.minecraft.entity.Entity;
import net.minecraft.world.Teleporter;
import net.minecraft.world.WorldServer;

public class TeleporterShell extends Teleporter {

    public int dimension;
    public int xPos;
    public int yPos;
    public int zPos;
    public float playerYaw;
    public float playerPitch;

    public TeleporterShell(WorldServer par1WorldServer) {
        super(par1WorldServer);
    }

    public TeleporterShell(WorldServer server, int dimensionId, int posX, int posY, int posZ, float yaw, float pitch) {
        this(server);
        this.dimension = dimensionId;
        this.xPos = posX;
        this.yPos = posY;
        this.zPos = posZ;
        this.playerYaw = yaw;
        this.playerPitch = pitch;
    }

    public void placeInPortal(Entity par1Entity, double par2, double par4, double par6, float par8) {
        par1Entity.setLocationAndAngles(this.xPos + 0.5, this.yPos, this.zPos + 0.5, this.playerYaw, this.playerPitch);
        par1Entity.motionX = par1Entity.motionY = par1Entity.motionZ = 0.0;
    }

    public void removeStalePortalLocations(long par1) {}
}
