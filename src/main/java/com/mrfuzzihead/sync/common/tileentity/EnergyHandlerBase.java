package com.mrfuzzihead.sync.common.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.common.Optional.Method;

/**
 * Shared CoFH {@code IEnergyHandler} implementation for the powered tile entities. It deliberately does not declare
 * {@code implements IEnergyHandler}, so the class loads cleanly when CoFH Core is absent; each concrete subclass keeps
 * its own {@code @Optional.Interface} annotation. Only the methods that are identical across the subclasses live here:
 * {@code receiveEnergy} stays in each concrete class because its cap and side effects differ.
 */
public abstract class EnergyHandlerBase extends TileEntity {

    /** Whether this tile entity refuses energy connections from every side. */
    protected abstract boolean isConnectionBlocked();

    @Method(modid = "CoFHCore")
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean doExtract) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public int getEnergyStored(ForgeDirection from) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public int getMaxEnergyStored(ForgeDirection from) {
        return 0;
    }

    @Method(modid = "CoFHCore")
    public boolean canConnectEnergy(ForgeDirection from) {
        return !this.isConnectionBlocked();
    }
}
