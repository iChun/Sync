package com.mrfuzzihead.sync.common.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map.Entry;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

import org.apache.logging.log4j.Level;

import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.packet.PacketPlayerDeath;
import com.mrfuzzihead.sync.common.packet.PacketSession;
import com.mrfuzzihead.sync.common.packet.PacketSyncRequest;
import com.mrfuzzihead.sync.common.packet.PacketZoomCamera;
import com.mrfuzzihead.sync.common.shell.ShellHandler;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.client.keybind.KeyEvent;
import ichun.common.core.network.PacketHandler;

public class EventHandler {

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onKeyEvent(KeyEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen == null && event.keyBind.isPressed()) {
            if (event.keyBind.keyIndex == -100) {
                double mag = Math.sqrt(
                    Sync.proxy.tickHandlerClient.radialDeltaX * Sync.proxy.tickHandlerClient.radialDeltaX
                        + Sync.proxy.tickHandlerClient.radialDeltaY * Sync.proxy.tickHandlerClient.radialDeltaY);
                double magAcceptance = 0.8;
                double radialAngle = -720.0;
                if (mag > magAcceptance) {
                    double aSin = Math.toDegrees(Math.asin(Sync.proxy.tickHandlerClient.radialDeltaX));
                    if (Sync.proxy.tickHandlerClient.radialDeltaY >= 0.0
                        && Sync.proxy.tickHandlerClient.radialDeltaX >= 0.0) {
                        radialAngle = aSin;
                    } else if (Sync.proxy.tickHandlerClient.radialDeltaY < 0.0
                        && Sync.proxy.tickHandlerClient.radialDeltaX >= 0.0) {
                            radialAngle = 90.0 + (90.0 - aSin);
                        } else if (Sync.proxy.tickHandlerClient.radialDeltaY < 0.0
                            && Sync.proxy.tickHandlerClient.radialDeltaX < 0.0) {
                                radialAngle = 180.0 - aSin;
                            } else if (Sync.proxy.tickHandlerClient.radialDeltaY >= 0.0
                                && Sync.proxy.tickHandlerClient.radialDeltaX < 0.0) {
                                    radialAngle = 270.0 + (90.0 + aSin);
                                }
                }

                if (mag > 0.9999999) {
                    mag = Math.round(mag);
                }

                ArrayList<ShellState> selectedShells = new ArrayList<>(Sync.proxy.tickHandlerClient.shells);
                Collections.sort(selectedShells);

                for (int i = selectedShells.size() - 1; i >= 0; i--) {
                    ShellState state = selectedShells.get(i);
                    if (state.playerState == null || state.dimension != mc.theWorld.provider.dimensionId
                        && (Sync.config.getSessionInt("allowCrossDimensional") == 0
                            || Sync.config.getSessionInt("allowCrossDimensional") == 1
                                && (state.dimension == 1 && mc.theWorld.provider.dimensionId != 1
                                    || state.dimension != 1 && mc.theWorld.provider.dimensionId == 1))) {
                        selectedShells.remove(i);
                    }

                    if (Sync.proxy.tickHandlerClient.lockedStorage != null
                        && Sync.proxy.tickHandlerClient.lockedStorage.xCoord == state.xCoord
                        && Sync.proxy.tickHandlerClient.lockedStorage.yCoord == state.yCoord
                        && Sync.proxy.tickHandlerClient.lockedStorage.zCoord == state.zCoord
                        && Sync.proxy.tickHandlerClient.lockedStorage.getWorldObj().provider.dimensionId
                            == state.dimension) {
                        selectedShells.remove(i);
                    }
                }

                ShellState selected = null;

                for (int i = 0; i < selectedShells.size(); i++) {
                    float leeway = 360.0F / selectedShells.size();
                    if (mag > magAcceptance * 0.75 && (i == 0
                        && (radialAngle < leeway / 2.0F && radialAngle >= 0.0 || radialAngle > 360.0F - leeway / 2.0F)
                        || i != 0 && radialAngle < leeway * i + leeway / 2.0F
                            && radialAngle > leeway * i - leeway / 2.0F)) {
                        selected = selectedShells.get(i);
                        break;
                    }
                }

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
                            selected.dimension));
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
                tpPosition.resyncPlayer = 120;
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
            if (tileEntityDualVertical.resyncPlayer > 60) {
                tileEntityDualVertical.resyncPlayer = -10;
                if (tileEntityDualVertical.resyncOrigin != null) {
                    tileEntityDualVertical.reset();
                    tileEntityDualVertical.getWorldObj()
                        .markBlockForUpdate(
                            tileEntityDualVertical.xCoord,
                            tileEntityDualVertical.yCoord,
                            tileEntityDualVertical.zCoord);
                    tileEntityDualVertical.getWorldObj()
                        .markBlockForUpdate(
                            tileEntityDualVertical.xCoord,
                            tileEntityDualVertical.yCoord + 1,
                            tileEntityDualVertical.zCoord);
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
                tpPosition.resyncPlayer = 120;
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
