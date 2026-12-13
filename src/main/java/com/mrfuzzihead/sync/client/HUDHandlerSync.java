package com.mrfuzzihead.sync.client;

import java.text.DecimalFormat;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import mcp.mobius.waila.api.IWailaRegistrar;

public class HUDHandlerSync implements IWailaDataProvider {

    public ItemStack getWailaStack(IWailaDataAccessor accessor, IWailaConfigHandler config) {
        return null;
    }

    public List<String> getWailaHead(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
        IWailaConfigHandler config) {
        return null;
    }

    public List<String> getWailaBody(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
        IWailaConfigHandler config) {
        if (accessor.getTileEntity() instanceof TileEntityShellConstructor) {
            TileEntityShellConstructor tileEntityShellConstructor = (TileEntityShellConstructor) accessor
                .getTileEntity();
            if (config.getConfig("sync.showowner")) {
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.owner") + ": "
                        + (tileEntityShellConstructor.getPlayerName()
                            .equals("") ? "None" : tileEntityShellConstructor.getPlayerName()));
            }

            if (config.getConfig("sync.showprogress")) {
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.progress") + ": "
                        + (int) Math.ceil(
                            tileEntityShellConstructor.getBuildProgress()
                                / Sync.config.getSessionInt("shellConstructionPowerRequirement")
                                * 100.0F)
                        + "%");
            }
        } else if (accessor.getTileEntity() instanceof TileEntityShellStorage) {
            TileEntityShellStorage tileEntityShellStorage = (TileEntityShellStorage) accessor.getTileEntity();
            if (config.getConfig("sync.showowner")) {
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.owner") + ": "
                        + (tileEntityShellStorage.getPlayerName()
                            .equals("") ? "None" : tileEntityShellStorage.getPlayerName()));
            }

            if (config.getConfig("sync.showactive")) {
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.active") + ": "
                        + (tileEntityShellStorage.isPowered() ? StatCollector.translateToLocal("gui.yes")
                            : StatCollector.translateToLocal("gui.no")));
            }
        } else if (accessor.getTileEntity() instanceof TileEntityTreadmill) {
            TileEntityTreadmill tileEntityTreadmill = (TileEntityTreadmill) accessor.getTileEntity();
            if (config.getConfig("sync.showentity")) {
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.entity") + ": "
                        + (tileEntityTreadmill.latchedEnt != null
                            ? tileEntityTreadmill.latchedEnt.getCommandSenderName()
                            : "None"));
            }

            if (config.getConfig("sync.showpower.output")) {
                DecimalFormat decimalFormat = new DecimalFormat("##.##");
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.powerout") + ": "
                        + decimalFormat.format(tileEntityTreadmill.powerOutput())
                        + "PW");
            }
        }

        return currenttip;
    }

    public List<String> getWailaTail(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
        IWailaConfigHandler config) {
        return null;
    }

    public NBTTagCompound getNBTData(EntityPlayerMP player, TileEntity tileEntity, NBTTagCompound tag, World world,
        int x, int y, int z) {
        return tag;
    }

    public static void callbackRegister(IWailaRegistrar registrar) {
        registrar.registerBodyProvider(new HUDHandlerSync(), BlockDualVertical.class);
        registrar.addConfig("Sync", "sync.showowner", StatCollector.translateToLocal("sync.waila.showowner"));
        registrar.addConfig("Sync", "sync.showprogress", StatCollector.translateToLocal("sync.waila.showprogress"));
        registrar.addConfig("Sync", "sync.showentity", StatCollector.translateToLocal("sync.waila.showentity"));
        registrar.addConfig("Sync", "sync.showactive", StatCollector.translateToLocal("sync.waila.showactive"));
        registrar
            .addConfig("Sync", "sync.showpower.output", StatCollector.translateToLocal("sync.waila.showpower.output"));
    }
}
