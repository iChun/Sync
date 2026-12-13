package com.mrfuzzihead.sync.common.shell;

import net.minecraft.entity.player.EntityPlayer;

import com.mrfuzzihead.sync.common.Sync;

public class ShellState implements Comparable {

    public final int xCoord;
    public final int yCoord;
    public final int zCoord;
    public final int dimension;
    public EntityPlayer playerState;
    public String name;
    public String dimName;
    public float buildProgress;
    public float powerReceived;
    public boolean isConstructor;
    public boolean isHome;

    public ShellState(int i, int j, int k, int dim) {
        this.xCoord = i;
        this.yCoord = j;
        this.zCoord = k;
        this.dimension = dim;
        this.name = "";
        this.dimName = "";
        this.isConstructor = false;
    }

    public void tick() {
        if (this.buildProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
            this.buildProgress = this.buildProgress + this.powerReceived;
            if (this.buildProgress > Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                this.buildProgress = Sync.config.getSessionInt("shellConstructionPowerRequirement");
            }
        }
    }

    public boolean matches(ShellState state) {
        return state.xCoord == this.xCoord && state.yCoord == this.yCoord
            && state.zCoord == this.zCoord
            && state.dimension == this.dimension;
    }

    @Override
    public int compareTo(Object arg0) {
        if (arg0 instanceof ShellState) {
            ShellState ss = (ShellState) arg0;
            int dimCompare = this.dimName.compareTo(ss.dimName);
            return dimCompare >= 0 && this.isConstructor && !ss.isConstructor ? -1 : dimCompare;
        } else {
            return 0;
        }
    }
}
