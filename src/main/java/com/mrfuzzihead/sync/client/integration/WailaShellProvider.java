package com.mrfuzzihead.sync.client.integration;

import java.text.DecimalFormat;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.Optional;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import mcp.mobius.waila.api.IWailaRegistrar;

/**
 * WAILA body provider for the shell blocks and the treadmill. Registered by name through the Waila IMC payload built
 * from this class's name, so a rename must update {@code Sync.WAILA_REGISTER_PAYLOAD}; the metadata test fails if it
 * does not resolve.
 */
@Optional.Interface(iface = "mcp.mobius.waila.api.IWailaDataProvider", modid = "Waila")
public class WailaShellProvider implements IWailaDataProvider {

    /**
     * WAILA bodies render on the client thread only, so one formatter instance is safe and avoids per-frame garbage.
     */
    private static final DecimalFormat POWER_FORMAT = new DecimalFormat("##.##");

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

            if (config.getConfig("sync.showstate")) {
                String state;
                if (tileEntityShellStorage.syncing) {
                    state = StatCollector.translateToLocal("sync.waila.state.syncing");
                } else if (tileEntityShellStorage.occupied) {
                    state = StatCollector.translateToLocal("sync.waila.state.occupied");
                } else {
                    state = StatCollector.translateToLocal("sync.waila.state.idle");
                }

                // Only a live countdown is informative; 0 is the done tick and -10 is the settled state, so a fresh
                // or idle unit would otherwise show a meaningless "(0)".
                if (tileEntityShellStorage.resyncPlayer > TileEntityDualVertical.RESYNC_DONE) {
                    state = state + " (" + tileEntityShellStorage.resyncPlayer + ")";
                }

                currenttip.add(StatCollector.translateToLocal("sync.waila.state") + ": " + state);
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
                currenttip.add(
                    StatCollector.translateToLocal("sync.waila.powerout") + ": "
                        + POWER_FORMAT.format(tileEntityTreadmill.powerOutput())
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
        registrar.registerBodyProvider(new WailaShellProvider(), BlockDualVertical.class);
        registrar.addConfig("Sync", "sync.showowner", StatCollector.translateToLocal("sync.waila.showowner"));
        registrar.addConfig("Sync", "sync.showprogress", StatCollector.translateToLocal("sync.waila.showprogress"));
        registrar.addConfig("Sync", "sync.showentity", StatCollector.translateToLocal("sync.waila.showentity"));
        registrar.addConfig("Sync", "sync.showactive", StatCollector.translateToLocal("sync.waila.showactive"));
        registrar
            .addConfig("Sync", "sync.showpower.output", StatCollector.translateToLocal("sync.waila.showpower.output"));
        registrar.addConfig("Sync", "sync.showstate", StatCollector.translateToLocal("sync.waila.showstate"));
    }
}
