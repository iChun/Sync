package com.mrfuzzihead.sync.common.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map.Entry;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerDropsEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.apache.logging.log4j.Level;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.client.core.RadialMenuSelection;
import com.mrfuzzihead.sync.client.core.SyncConfirmation;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellRegistryData;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.client.keybind.KeyEvent;
import ichun.common.core.network.PacketHandler;

public class EventHandler {

    /**
     * Drains the server-bound packet work queued from the netty thread. START is used so the world writes for a
     * packet land at the beginning of the tick rather than after the tick's own work.
     */
    /**
     * Loads the persistent shell registry from the overworld, which is the single record set shared by every
     * dimension. Loading on the server only keeps the client's copy of the world from touching the save data.
     */
    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.world != null && !event.world.isRemote
            && event.world.provider != null
            && event.world.provider.dimensionId == 0) {
            ShellHandler.loadRegistry(event.world);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ServerTaskQueue.drain();
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onKeyEvent(KeyEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null && event.keyBind.isPressed()) {
            if (event.keyBind.keyIndex == -100) {
                ArrayList<ShellState> orderedShells = new ArrayList<>(Sync.proxy.tickHandlerClient.shells);
                Collections.sort(orderedShells);
                int allowCrossDimensional = Sync.config.getSessionInt("allowCrossDimensional");
                ShellState selected = RadialMenuSelection.select(
                    orderedShells,
                    Sync.proxy.tickHandlerClient.lockedStorage,
                    allowCrossDimensional,
                    mc.theWorld.provider.dimensionId,
                    Sync.proxy.tickHandlerClient.radialDeltaX,
                    Sync.proxy.tickHandlerClient.radialDeltaY);

                if (selected != null
                    && selected.buildProgress >= Sync.config.getSessionInt("shellConstructionPowerRequirement")
                    && Sync.proxy.tickHandlerClient.lockedStorage != null) {
                    PacketHandler.sendToServer(
                        Sync.channels,
                        new PacketSyncRequest(
                            Sync.proxy.tickHandlerClient.lockedStorage.xCoord,
                            Sync.proxy.tickHandlerClient.lockedStorage.yCoord,
                            Sync.proxy.tickHandlerClient.lockedStorage.zCoord,
                            Sync.proxy.tickHandlerClient.lockedStorage.getWorldObj().provider.dimensionId,
                            selected.xCoord,
                            selected.yCoord,
                            selected.zCoord,
                            selected.dimension,
                            SyncConfirmation.consume(
                                selected.xCoord,
                                selected.yCoord,
                                selected.zCoord,
                                selected.dimension,
                                System.currentTimeMillis())));
                }

                Sync.proxy.tickHandlerClient.radialShow = false;
                Sync.proxy.tickHandlerClient.lockedStorage = null;
            } else if (event.keyBind.keyIndex == -99) {
                Sync.proxy.tickHandlerClient.radialShow = false;
                Sync.proxy.tickHandlerClient.lockedStorage = null;
            }
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onMouseEvent(MouseEvent event) {
        if (Sync.proxy.tickHandlerClient.radialShow) {
            if (!Sync.proxy.tickHandlerClient.shells.isEmpty()) {
                Sync.proxy.tickHandlerClient.radialDeltaX = Sync.proxy.tickHandlerClient.radialDeltaX
                    + event.dx / 100.0;
                Sync.proxy.tickHandlerClient.radialDeltaY = Sync.proxy.tickHandlerClient.radialDeltaY
                    + event.dy / 100.0;
                double mag = Math.sqrt(
                    Sync.proxy.tickHandlerClient.radialDeltaX * Sync.proxy.tickHandlerClient.radialDeltaX
                        + Sync.proxy.tickHandlerClient.radialDeltaY * Sync.proxy.tickHandlerClient.radialDeltaY);
                if (mag > 1.0) {
                    Sync.proxy.tickHandlerClient.radialDeltaX /= mag;
                    Sync.proxy.tickHandlerClient.radialDeltaY /= mag;
                }
            }

            if (event.button == 0 || event.button == 1) {
                event.setCanceled(true);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onRenderPlayer(Pre event) {
        if (Sync.proxy.tickHandlerClient.refusePlayerRender.containsKey(event.entityPlayer.getCommandSenderName())
            && !Sync.proxy.tickHandlerClient.forceRender
            && Sync.proxy.tickHandlerClient.refusePlayerRender.get(event.entityPlayer.getCommandSenderName()) < 118) {
            event.entityPlayer.lastTickPosX = event.entityPlayer.prevPosX = event.entityPlayer.posX;
            event.entityPlayer.lastTickPosY = event.entityPlayer.prevPosY = event.entityPlayer
                != Minecraft.getMinecraft().thePlayer
                && Sync.proxy.tickHandlerClient.refusePlayerRender.get(event.entityPlayer.getCommandSenderName()) > 60
                    ? 500.0
                    : event.entityPlayer.posY;
            event.entityPlayer.lastTickPosZ = event.entityPlayer.prevPosZ = event.entityPlayer.posZ;
            event.entityPlayer.renderYawOffset = event.entityPlayer.rotationYaw;
            event.entityPlayer.deathTime = 0;
            if (!event.entityPlayer.isEntityAlive()) {
                event.entityPlayer.setHealth(1.0F);
            }

            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onClientConnect(ClientConnectedToServerEvent event) {
        Sync.config.resetSession();
        Sync.proxy.tickHandlerClient.radialShow = false;
        Sync.proxy.tickHandlerClient.zoom = false;
        Sync.proxy.tickHandlerClient.lockTime = 0;
        Sync.proxy.tickHandlerClient.zoomTimer = -10;
        Sync.proxy.tickHandlerClient.zoomTimeout = 0;
        Sync.proxy.tickHandlerClient.shells.clear();
        Sync.proxy.tickHandlerClient.refusePlayerRender.clear();
        Sync.proxy.tickHandlerClient.lockedStorage = null;
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerLoggedInEvent event) {
        PacketHandler.sendToPlayer(Sync.channels, new PacketSession(), event.player);
        ShellHandler.updatePlayerOfShells(event.player, null, true);
        EntityPlayerMP entityPlayerMP = (EntityPlayerMP) event.player;
        if (entityPlayerMP.getEntityData()
            .hasKey("isDeathSyncing")
            && entityPlayerMP.getEntityData()
                .getBoolean("isDeathSyncing")) {
            TileEntityDualVertical tpPosition = getClosestRespawnShell(entityPlayerMP);
            if (tpPosition != null) {
                PacketHandler.sendToPlayer(
                    Sync.channels,
                    new PacketZoomCamera(
                        (int) Math.floor(entityPlayerMP.posX),
                        (int) Math.floor(entityPlayerMP.posY),
                        (int) Math.floor(entityPlayerMP.posZ),
                        entityPlayerMP.dimension,
                        -1,
                        false,
                        true),
                    event.player);
                tpPosition.resyncPlayer = TileEntityDualVertical.RESYNC_START;
                PacketHandler
                    .sendToAll(Sync.channels, new PacketPlayerDeath(entityPlayerMP.getCommandSenderName(), true));
                entityPlayerMP.setHealth(20.0F);
                if (!ShellHandler.syncInProgress.containsKey(entityPlayerMP.getCommandSenderName())) {
                    ShellHandler.syncInProgress.put(entityPlayerMP.getCommandSenderName(), tpPosition);
                }
            } else {
                entityPlayerMP.setDead();
                entityPlayerMP.setHealth(0.0F);
                entityPlayerMP.getEntityData()
                    .setBoolean("isDeathSyncing", false);
                ShellHandler.syncInProgress.remove(entityPlayerMP.getCommandSenderName());
            }
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerLoggedOutEvent event) {
        if (ShellHandler.syncInProgress.containsKey(event.player.getCommandSenderName())) {
            TileEntityDualVertical tileEntityDualVertical = ShellHandler.syncInProgress
                .get(event.player.getCommandSenderName());
            Sync.logger.log(
                Level.INFO,
                String.format(
                    "%s logged out mid-sync whilst sync process was at %s",
                    event.player.getCommandSenderName(),
                    tileEntityDualVertical.resyncPlayer));
            if (tileEntityDualVertical.resyncPlayer > TileEntityDualVertical.RESYNC_ARRIVE) {
                tileEntityDualVertical.resyncPlayer = TileEntityDualVertical.RESYNC_ABORT;
                if (tileEntityDualVertical.resyncOrigin != null) {
                    tileEntityDualVertical.reset();
                    TileEntityDualVertical.markPairForUpdate(tileEntityDualVertical);
                }
            }

            ShellHandler.syncInProgress.remove(event.player.getCommandSenderName());
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onRenderGameOverlayPre(net.minecraftforge.client.event.RenderGameOverlayEvent.Pre event) {
        if (event.type == ElementType.CROSSHAIRS && Sync.proxy.tickHandlerClient.radialShow) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        if (Sync.config.getSessionInt("overrideDeathIfThereAreAvailableShells") > 0
            && event.entityLiving instanceof EntityPlayerMP
            && !(event.entityLiving instanceof FakePlayer)
            && !event.entityLiving.worldObj.isRemote) {
            EntityPlayerMP player = (EntityPlayerMP) event.entityLiving;
            TileEntityDualVertical tpPosition = getClosestRespawnShell(player);
            if (tpPosition != null) {
                // FML's event transformer makes @Cancelable events report isCancelable() == true in game. Guard the
                // call so an environment where the transformer has not run (for example a plain-JVM unit test)
                // cannot throw here; the resync below still happens either way.
                if (event.isCancelable()) {
                    event.setCanceled(true);
                }
                PacketHandler.sendToPlayer(
                    Sync.channels,
                    new PacketZoomCamera(
                        (int) Math.floor(event.entityLiving.posX),
                        (int) Math.floor(event.entityLiving.posY),
                        (int) Math.floor(event.entityLiving.posZ),
                        event.entityLiving.dimension,
                        -1,
                        false,
                        true),
                    player);
                tpPosition.resyncPlayer = TileEntityDualVertical.RESYNC_START;
                PacketHandler
                    .sendToAll(Sync.channels, new PacketPlayerDeath(event.entityLiving.getCommandSenderName(), true));
                player.setHealth(20.0F);
                if (!ShellHandler.syncInProgress.containsKey(player.getCommandSenderName())) {
                    player.getEntityData()
                        .setBoolean("isDeathSyncing", true);
                    ShellHandler.syncInProgress.put(player.getCommandSenderName(), tpPosition);
                }

                NBTTagCompound persistent = player.getEntityData()
                    .getCompoundTag("PlayerPersisted");
                persistent.setInteger(
                    "Sync_HealthReduction",
                    persistent.getInteger("Sync_HealthReduction") + Sync.config.getInt("reduceHealthOnDeathSync"));
                player.getEntityData()
                    .setTag("PlayerPersisted", persistent);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerDrops(PlayerDropsEvent event) {
        // A player who is being resynced into a backup body must not also drop the dying body's inventory: the
        // resync restores the shell's own snapshot, so the drops would duplicate it.
        if (event.entityPlayer == null) return;
        if (!(event.entityPlayer instanceof EntityPlayerMP)) return;
        NBTTagCompound data = event.entityPlayer.getEntityData();
        boolean deathSyncing = data != null && data.getBoolean("isDeathSyncing");
        if (deathSyncing || ShellHandler.syncInProgress.containsKey(event.entityPlayer.getCommandSenderName())) {
            if (event.isCancelable()) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityAttacked(LivingAttackEvent event) {
        if (event.entityLiving instanceof EntityPlayer && event.source != DamageSource.outOfWorld
            && ShellHandler.syncInProgress.containsKey(((EntityPlayer) event.entityLiving).getCommandSenderName())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityHurt(LivingHurtEvent event) {
        if (event.entityLiving instanceof EntityPlayerMP && !(event.entityLiving instanceof FakePlayer)
            && !event.entityLiving.worldObj.isRemote) {
            EntityPlayerMP player = (EntityPlayerMP) event.entityLiving;
            if (player.getEntityData()
                .hasKey("isDeathSyncing")
                && player.getEntityData()
                    .getBoolean("isDeathSyncing")) {
                event.setCanceled(true);
                return;
            }
        }

        if (event.entityLiving instanceof EntityPlayer && event.source != DamageSource.outOfWorld
            && ShellHandler.syncInProgress.containsKey(((EntityPlayer) event.entityLiving).getCommandSenderName())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onItemPickup(EntityItemPickupEvent event) {
        if (ShellHandler.syncInProgress.containsKey(event.entityPlayer.getCommandSenderName())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onEntityInteract(EntityInteractEvent event) {
        if (TileEntityTreadmill.isEntityValidForTreadmill(event.target)) {
            TileEntity tileEntity = event.target.worldObj.getTileEntity(
                (int) Math.floor(event.target.posX),
                (int) Math.floor(event.target.posY),
                (int) Math.floor(event.target.posZ));
            if (tileEntity instanceof TileEntityTreadmill) {
                TileEntityTreadmill tm = (TileEntityTreadmill) tileEntity;
                if (tm.back) {
                    tm = tm.pair;
                }

                if (tm != null && tm.latchedEnt == event.target) {
                    double velo = 1.3;
                    switch (tm.face) {
                        case 0:
                            tm.latchedEnt.motionZ = velo;
                            break;
                        case 1:
                            tm.latchedEnt.motionX = -velo;
                            break;
                        case 2:
                            tm.latchedEnt.motionZ = -velo;
                            break;
                        case 3:
                            tm.latchedEnt.motionX = velo;
                    }

                    tm.latchedEnt = null;
                    tm.timeRunning = 0;
                    tm.getWorldObj()
                        .markBlockForUpdate(tm.xCoord, tm.yCoord, tm.zCoord);
                    event.setCanceled(true);
                }
            }
        }
    }

    @SubscribeEvent
    public void onItemToss(ItemTossEvent e) {
        if (ShellHandler.syncInProgress.containsKey(e.player.getCommandSenderName())) {
            e.setCanceled(true);
        }
    }

    /** True when the live registry already holds a shell at the record's block. */
    private static boolean isLiveShell(List<TileEntityDualVertical> dvs, ShellRegistryData.Record record) {
        for (TileEntityDualVertical dv : dvs) {
            if (dv.xCoord == record.x && dv.yCoord == record.y
                && dv.zCoord == record.z
                && dv.getWorldObj() != null
                && dv.getWorldObj().provider != null
                && dv.getWorldObj().provider.dimensionId == record.dimension) {
                return true;
            }
        }

        return false;
    }

    /**
     * Restores a persisted shell: loads its chunk when necessary, re-registers the live unit and returns it. Returns
     * null when the dimension is not loaded, the block no longer holds a shell, or the block now belongs to someone
     * else.
     */
    private static TileEntityDualVertical restoreStoredShell(ShellRegistryData.Record record) {
        if (Sync.isDimensionBlacklisted(record.dimension)) {
            return null;
        }

        WorldServer world = DimensionManager.getWorld(record.dimension);
        if (world == null) {
            return null;
        }

        int chunkX = record.x >> 4;
        int chunkZ = record.z >> 4;
        if (!world.getChunkProvider()
            .chunkExists(chunkX, chunkZ)) {
            world.getChunkProvider()
                .loadChunk(chunkX, chunkZ);
        }

        TileEntity tile = world.getTileEntity(record.x, record.y, record.z);
        if (!(tile instanceof TileEntityDualVertical)) {
            return null;
        }

        TileEntityDualVertical shell = (TileEntityDualVertical) tile;
        if (shell.top && shell.pair instanceof TileEntityDualVertical) {
            shell = shell.pair;
        }

        if (!record.playerName.equalsIgnoreCase(shell.getPlayerName())) {
            return null;
        }

        ShellHandler.addShell(record.playerName, shell, true);
        return shell;
    }

    public static TileEntityDualVertical getClosestRespawnShell(EntityPlayer player) {
        ArrayList<TileEntityDualVertical> dvs = new ArrayList<>();
        boolean reiterateShells = false;

        for (Entry<String, TileEntityDualVertical> e : ShellHandler.playerShells.entries()) {
            if (e.getKey()
                .equalsIgnoreCase(player.getCommandSenderName())) {
                TileEntityDualVertical dv1 = e.getValue();
                if (dv1.getWorldObj()
                    .getTileEntity(dv1.xCoord, dv1.yCoord, dv1.zCoord) == dv1) {
                    dvs.add(dv1);
                } else {
                    reiterateShells = true;
                }
            }
        }

        if (reiterateShells) {
            ShellHandler.updatePlayerOfShells(player, null, true);
        }

        // A backup body in an unloaded chunk is still a valid respawn target: restore those shells from the save-file
        // registry, loading only the chunks that actually hold the player's own shells.
        for (ShellRegistryData.Record record : ShellHandler.storedShells(player.getCommandSenderName())) {
            if (isLiveShell(dvs, record)) {
                continue;
            }

            TileEntityDualVertical restored = restoreStoredShell(record);
            if (restored != null) {
                dvs.add(restored);
            }
        }

        TileEntityDualVertical nearestCrossDimHome = null;
        TileEntityDualVertical nearestCrossDim = null;
        TileEntityDualVertical nearestDv = null;
        TileEntityDualVertical nearestHome = null;
        TileEntityDualVertical tpPosition = null;
        double crossDimHomeDist = -1.0;
        double crossDimDist = -1.0;
        double dist = -1.0;
        double homeDist = -1.0;

        for (TileEntityDualVertical dv : dvs) {
            if (dv.getWorldObj() != null && dv.getWorldObj().provider != null
                && Sync.isDimensionBlacklisted(dv.getWorldObj().provider.dimensionId)) {
                continue;
            }

            if (dv instanceof TileEntityShellConstructor) {
                TileEntityShellConstructor sc = (TileEntityShellConstructor) dv;
                if (Sync.config.getSessionInt("overrideDeathIfThereAreAvailableShells") == 1
                    || sc.constructionProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                    continue;
                }
            }

            double dvDist = player.getDistance(dv.xCoord + 0.5, dv.yCoord, dv.zCoord + 0.5);
            if (dv.getWorldObj().provider.dimensionId == player.dimension) {
                if (dv.isHomeUnit && (homeDist == -1.0 || dvDist < homeDist)) {
                    nearestHome = dv;
                    homeDist = dvDist;
                }

                if (dist == -1.0 || dvDist < dist) {
                    nearestDv = dv;
                    dist = dvDist;
                }
            } else if (Sync.config.getSessionInt("allowCrossDimensional") == 1
                && (player.dimension != 1 || Sync.config.getSessionInt("allowCrossDimensional") == 2)
                && Sync.config.getSessionInt("crossDimensionalSyncingOnDeath") == 1) {
                    if (dv.isHomeUnit && (crossDimHomeDist == -1.0 || dvDist < crossDimHomeDist)) {
                        nearestCrossDimHome = dv;
                        crossDimHomeDist = dvDist;
                    }

                    if (crossDimDist == -1.0 || dvDist < crossDimDist) {
                        nearestCrossDim = dv;
                        crossDimDist = dvDist;
                    }
                }
        }

        if (Sync.config.getInt("prioritizeHomeShellOnDeath") == 1) {
            if (nearestHome != null) {
                tpPosition = nearestHome;
            } else if (nearestCrossDimHome != null) {
                tpPosition = nearestCrossDimHome;
            }
        }

        if (tpPosition == null) {
            if (nearestDv != null) {
                tpPosition = nearestDv;
            } else if (nearestCrossDim != null) {
                tpPosition = nearestCrossDim;
            }
        }

        return tpPosition;
    }
}
