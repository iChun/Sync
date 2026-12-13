package com.mrfuzzihead.sync.packet;

import net.minecraftforge.common.util.ForgeDirection;

import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;

/**
 * Minimal concrete dual vertical used to exercise the real {@code writeShellStateData} payload without touching a
 * Minecraft world. Exposes the protected power fields that the packet serializes.
 */
class TestDualVertical extends TileEntityDualVertical {

    void setPowReceived(int value) {
        this.powReceived = value;
    }

    void setRfIntake(int value) {
        this.rfIntake = value;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return false;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return 0;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return 0;
    }
}
