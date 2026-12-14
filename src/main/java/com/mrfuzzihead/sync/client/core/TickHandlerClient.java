package com.mrfuzzihead.sync.client.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.client.model.ModelShellConstructor;
import com.mrfuzzihead.sync.client.render.RenderShellDestruction;
import com.mrfuzzihead.sync.client.render.TileRendererDualVertical;
import com.mrfuzzihead.sync.common.packet.PacketUpdatePlayerOnZoomFinish;
import com.mrfuzzihead.sync.common.shell.ShellState;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.common.gameevent.TickEvent.RenderTickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import ichun.common.core.network.PacketHandler;

public class TickHandlerClient {

    public boolean radialShow;
    public float radialPlayerYaw;
    public float radialPlayerPitch;
    public double radialDeltaX;
    public double radialDeltaY;
    public int radialTime;
    public long clock;
    public int zoomFace;
    public int zoomTimer;
    public int zoomTimeout;
    public boolean zoom;
    public int zoomX;
    public int zoomY;
    public int zoomZ;
    public int zoomDimension;
    public float zoomPrevYaw;
    public float zoomPrevPitch;
    public double zoomPrevX;
    public double zoomPrevY;
    public double zoomPrevZ;
    public boolean zoomDeath;
    public boolean hideGui;
    public int lockTime;
    public TileEntityShellStorage lockedStorage = null;
    public ArrayList<ShellState> shells = new ArrayList<>();
    public ModelShellConstructor modelShellConstructor = new ModelShellConstructor();

    private List<ShellState> radialShellsCache = null;
    private ArrayList<ShellState> radialShellsCacheSource = null;
    private int radialShellsCacheDimension;
    private int radialShellsCacheAllowCrossDim;
    private TileEntityShellStorage radialShellsCacheOrigin;
    private int radialShellsCacheOriginX;
    private int radialShellsCacheOriginY;
    private int radialShellsCacheOriginZ;
    private int radialShellsCacheOriginDimension;
    private ShellState[] radialShellsCacheSnapshot = new ShellState[0];
    private String[] radialShellsCacheDimNames = new String[0];
    private boolean[] radialShellsCacheConstructors = new boolean[0];
    private boolean[] radialShellsCacheHasPlayer = new boolean[0];
    private boolean radialShellsDirty = true;
    int radialShellsRebuildCount;
    public HashMap<String, Integer> refusePlayerRender = new HashMap<>();
    public boolean forceRender;
    public ResourceLocation txHome = new ResourceLocation("sync", "textures/icon/home.png");

    @SubscribeEvent
    public void worldTick(ClientTickEvent event) {
        if (event.phase == Phase.END && Minecraft.getMinecraft().theWorld != null) {
            Minecraft mc = Minecraft.getMinecraft();
            WorldClient world = mc.theWorld;
            if (this.radialTime > 0) {
                this.radialTime--;
            }

            if (mc.currentScreen != null) {
                this.radialShow = false;
                this.lockedStorage = null;
            }

            if (this.clock != world.getWorldTime() || !world.getGameRules()
                .getGameRuleBooleanValue("doDaylightCycle")) {
                this.clock = world.getWorldTime();

                for (ShellState state : this.shells) {
                    state.tick();
                }

                Iterator<Entry<String, Integer>> ite = this.refusePlayerRender.entrySet()
                    .iterator();

                while (ite.hasNext()) {
                    Entry<String, Integer> e = ite.next();
                    e.setValue(e.getValue() - 1);
                    if (e.getValue() <= 0) {
                        ite.remove();
                    }
                }

                if (this.lockTime > 0) {
                    this.lockTime--;
                    if (this.lockedStorage != null) {
                        mc.thePlayer.setLocationAndAngles(
                            this.lockedStorage.xCoord + 0.5,
                            this.lockedStorage.yCoord,
                            this.lockedStorage.zCoord + 0.5,
                            this.lockedStorage.getFacingYaw(),
                            0.0F);
                    }
                }

                if (this.zoomDimension == world.provider.dimensionId) {
                    if (this.zoomTimer == 60) {
                        TileEntity te = world.getTileEntity(this.zoomX, this.zoomY, this.zoomZ);
                        if (te instanceof TileEntityShellStorage) {
                            TileEntityShellStorage ss = (TileEntityShellStorage) te;
                            ss.occupied = true;
                        }
                    }

                    if (this.zoomTimer > -5 && !this.zoomDeath) {
                        mc.thePlayer.setLocationAndAngles(
                            Sync.proxy.tickHandlerClient.zoomX + 0.5,
                            Sync.proxy.tickHandlerClient.zoomY,
                            Sync.proxy.tickHandlerClient.zoomZ + 0.5,
                            (Sync.proxy.tickHandlerClient.zoomFace - 2) * 90.0F,
                            0.0F);
                    }

                    if (this.zoomTimer > -10) {
                        this.zoomTimer--;
                    }

                    if (this.zoomTimer == 0) {
                        PacketHandler.sendToServer(
                            Sync.channels,
                            new PacketUpdatePlayerOnZoomFinish(
                                mc.thePlayer.posX,
                                mc.thePlayer.posY - mc.thePlayer.yOffset,
                                mc.thePlayer.posZ,
                                mc.thePlayer.rotationYaw,
                                mc.thePlayer.rotationPitch));
                        mc.thePlayer.sendPlayerAbilities();
                    }
                } else if (this.zoomTimer > -10) {
                    if (this.zoomTimer > 60 && this.zoomTimer < 70) {
                        this.zoomTimer = 60;
                    }

                    this.zoomTimeout++;
                    if (this.zoomTimeout >= 100) {
                        this.zoomTimer = -10;
                        this.zoomTimeout = 0;
                        this.zoom = false;
                    }
                }

                if (this.lockedStorage != null) {
                    double d3 = mc.thePlayer.posX - (this.lockedStorage.xCoord + 0.5);
                    double d4 = mc.thePlayer.boundingBox.minY - this.lockedStorage.yCoord;
                    double d5 = mc.thePlayer.posZ - (this.lockedStorage.zCoord + 0.5);
                    double dist = MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d5 * d5);
                    if (dist >= 0.3 || world
                        .getTileEntity(this.lockedStorage.xCoord, this.lockedStorage.yCoord, this.lockedStorage.zCoord)
                        != this.lockedStorage) {
                        this.radialShow = false;
                        this.lockedStorage = null;
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public void renderTick(RenderTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != null) {
            if (event.phase == Phase.START) {
                if (this.radialShow) {
                    Mouse.getDX();
                    Mouse.getDY();
                    mc.mouseHelper.deltaX = mc.mouseHelper.deltaY = 0;
                    mc.renderViewEntity.prevRotationYawHead = mc.renderViewEntity.rotationYawHead = this.radialPlayerYaw;
                    mc.renderViewEntity.prevRotationYaw = mc.renderViewEntity.rotationYaw = this.radialPlayerYaw;
                    mc.renderViewEntity.prevRotationPitch = mc.renderViewEntity.rotationPitch = this.radialPlayerPitch;
                }

                this.updateZoom(mc.renderViewEntity, event.renderTickTime, false);
            } else {
                this.updateZoom(mc.renderViewEntity, event.renderTickTime, true);
                if (this.radialShow) {
                    double mag = Math.sqrt(
                        Sync.proxy.tickHandlerClient.radialDeltaX * Sync.proxy.tickHandlerClient.radialDeltaX
                            + Sync.proxy.tickHandlerClient.radialDeltaY * Sync.proxy.tickHandlerClient.radialDeltaY);
                    double magAcceptance = 0.8;
                    ScaledResolution reso = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
                    float prog = MathHelper
                        .clamp_float((3.0F - this.radialTime + event.renderTickTime) / 3.0F, 0.0F, 1.0F);
                    int radius = 80;
                    radius = (int) (radius * Math.pow(prog, 0.5));
                    if (!mc.gameSettings.hideGUI) {
                        GL11.glDisable(3553);
                        GL11.glEnable(3042);
                        GL11.glBlendFunc(770, 771);
                        GL11.glMatrixMode(5888);
                        GL11.glPushMatrix();
                        GL11.glLoadIdentity();
                        GL11.glMatrixMode(5889);
                        GL11.glPushMatrix();
                        GL11.glLoadIdentity();
                        int roundness = 100;
                        double zLev = 0.05;
                        int stencilBit = MinecraftForgeClient.reserveStencilBit();
                        if (stencilBit >= 0) {
                            GL11.glEnable(2960);
                            GL11.glColorMask(false, false, false, false);
                            int stencilMask = 1 << stencilBit;
                            GL11.glStencilMask(stencilMask);
                            GL11.glStencilFunc(519, stencilMask, stencilMask);
                            GL11.glStencilOp(7680, 7680, 7681);
                            GL11.glClear(1024);
                            float rad = (mag > magAcceptance ? 0.85F : 0.82F) * prog
                                * (257.0F / reso.getScaledHeight());
                            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                            GL11.glBegin(6);
                            GL11.glVertex3d(0.0, 0.0, zLev);

                            for (int i = 0; i <= roundness; i++) {
                                double angle = (Math.PI * 2) * i / roundness;
                                GL11.glVertex3d(
                                    Math.cos(angle) * reso.getScaledHeight_double()
                                        / reso.getScaledWidth_double()
                                        * rad,
                                    Math.sin(angle) * rad,
                                    zLev);
                            }

                            GL11.glEnd();
                            GL11.glStencilFunc(519, 0, stencilMask);
                            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                            rad = 0.44F * prog * (257.0F / reso.getScaledHeight());
                            GL11.glBegin(6);
                            GL11.glVertex3d(0.0, 0.0, zLev);

                            for (int i = 0; i <= roundness; i++) {
                                double angle = (Math.PI * 2) * i / roundness;
                                GL11.glVertex3d(
                                    Math.cos(angle) * reso.getScaledHeight_double()
                                        / reso.getScaledWidth_double()
                                        * rad,
                                    Math.sin(angle) * rad,
                                    zLev);
                            }

                            GL11.glEnd();
                            GL11.glStencilMask(0);
                            GL11.glStencilFunc(514, stencilMask, stencilMask);
                            GL11.glColorMask(true, true, true, true);
                        }

                        float rad = (mag > magAcceptance ? 0.85F : 0.82F) * prog * (257.0F / reso.getScaledHeight());
                        GL11.glColor4f(0.0F, 0.0F, 0.0F, mag > magAcceptance ? 0.6F : 0.4F);
                        GL11.glBegin(6);
                        GL11.glVertex3d(0.0, 0.0, zLev);

                        for (int i = 0; i <= roundness; i++) {
                            double angle = (Math.PI * 2) * i / roundness;
                            GL11.glVertex3d(
                                Math.cos(angle) * reso.getScaledHeight_double() / reso.getScaledWidth_double() * rad,
                                Math.sin(angle) * rad,
                                zLev);
                        }

                        GL11.glEnd();
                        if (stencilBit >= 0) {
                            GL11.glDisable(2960);
                        }

                        MinecraftForgeClient.releaseStencilBit(stencilBit);
                        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                        GL11.glPopMatrix();
                        GL11.glMatrixMode(5888);
                        GL11.glPopMatrix();
                        GL11.glDisable(3042);
                        GL11.glEnable(3553);
                    }

                    GL11.glPushMatrix();
                    double radialAngle = RadialMenuSelection.radialAngle(
                        Sync.proxy.tickHandlerClient.radialDeltaX,
                        Sync.proxy.tickHandlerClient.radialDeltaY);

                    GL11.glDepthMask(true);
                    GL11.glEnable(2929);
                    GL11.glEnable(3008);
                    List<ShellState> selectedShells = this.getRadialShells(
                        mc.theWorld.provider.dimensionId,
                        Sync.config.getSessionInt("allowCrossDimensional"));

                    ShellState selected = null;
                    int shellCount = selectedShells.size();
                    int[] shellPosX = new int[shellCount];
                    int[] shellPosY = new int[shellCount];
                    boolean hideGui = mc.gameSettings.hideGUI;
                    Sync.proxy.tickHandlerClient.forceRender = true;
                    mc.gameSettings.hideGUI = true;
                    if (shellCount > 0) {
                        GL11.glEnable(2903);
                        GL11.glDisable(3008);
                    }

                    try {
                        for (int i = 0; i < shellCount; i++) {
                            double angle = RadialMenuSelection.placementAngle(i, shellCount);
                            boolean selectedState = RadialMenuSelection.isHighlighted(i, shellCount, radialAngle, mag);
                            if (selectedState) {
                                selected = selectedShells.get(i);
                            }

                            int posX = reso.getScaledWidth() / 2 + (int) (radius * Math.cos(angle));
                            int posY = (reso.getScaledHeight() + 32) / 2 + (int) (radius * Math.sin(angle));
                            shellPosX[i] = posX;
                            shellPosY[i] = posY;
                            this.drawEntityOnScreen(
                                selectedShells.get(i),
                                selectedShells.get(i).playerState,
                                posX,
                                posY,
                                16.0F * prog + (float) (selectedState ? 6.0 * mag : 0.0),
                                2.0F,
                                2.0F,
                                event.renderTickTime,
                                selectedState);
                        }
                    } finally {
                        mc.gameSettings.hideGUI = hideGui;
                        if (shellCount > 0) {
                            GL11.glEnable(3008);
                        }
                        Sync.proxy.tickHandlerClient.forceRender = false;
                    }

                    this.drawHomeIcons(selectedShells, shellPosX, shellPosY);
                    this.drawSelectedShellText(reso, selected);
                    GL11.glPopMatrix();
                }
            }
        }
    }

    /**
     * Forces the radial shell cache to be rebuilt on the next read. The cache also detects shell list mutations on its
     * own, so packet handlers do not need to call this; it exists for callers that know the inputs changed.
     */
    public void markShellsDirty() {
        this.radialShellsDirty = true;
    }

    /**
     * Returns the sorted, visibility-filtered shell list for the radial menu. The result is cached and only rebuilt
     * when the filter inputs, the origin shell, or the backing shell list contents change, so the render path does not
     * copy and sort the list every frame. Callers must treat the returned list as read-only.
     *
     * @param currentDimension      the dimension the player is currently in
     * @param allowCrossDimensional the session setting: 0 hides other dimensions, 1 allows End only, 2 allows all
     */
    public List<ShellState> getRadialShells(int currentDimension, int allowCrossDimensional) {
        if (!this.isRadialShellsCacheValid(currentDimension, allowCrossDimensional)) {
            this.rebuildRadialShellsCache(currentDimension, allowCrossDimensional);
        }

        return this.radialShellsCache;
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        RenderShellDestruction.clearSkinCaches();
        this.markShellsDirty();
    }

    private boolean isRadialShellsCacheValid(int currentDimension, int allowCrossDimensional) {
        if (this.radialShellsDirty || this.radialShellsCache == null || this.radialShellsCacheSource != this.shells) {
            return false;
        }

        if (this.radialShellsCacheDimension != currentDimension
            || this.radialShellsCacheAllowCrossDim != allowCrossDimensional
            || this.radialShellsCacheOrigin != this.lockedStorage) {
            return false;
        }

        TileEntityShellStorage origin = this.lockedStorage;
        int originX = origin == null ? 0 : origin.xCoord;
        int originY = origin == null ? 0 : origin.yCoord;
        int originZ = origin == null ? 0 : origin.zCoord;
        int originDimension = origin == null || origin.getWorldObj() == null || origin.getWorldObj().provider == null
            ? Integer.MIN_VALUE
            : origin.getWorldObj().provider.dimensionId;
        if (this.radialShellsCacheOriginX != originX || this.radialShellsCacheOriginY != originY
            || this.radialShellsCacheOriginZ != originZ
            || this.radialShellsCacheOriginDimension != originDimension) {
            return false;
        }

        int size = this.shells.size();
        if (this.radialShellsCacheSnapshot.length != size) {
            return false;
        }

        for (int i = 0; i < size; i++) {
            ShellState state = this.shells.get(i);
            String dimName = state == null ? null : state.dimName;
            if (this.radialShellsCacheSnapshot[i] != state
                || this.radialShellsCacheConstructors[i] != (state != null && state.isConstructor)
                || this.radialShellsCacheHasPlayer[i] != (state != null && state.playerState != null)
                || !equalStrings(this.radialShellsCacheDimNames[i], dimName)) {
                return false;
            }
        }

        return true;
    }

    private void rebuildRadialShellsCache(int currentDimension, int allowCrossDimensional) {
        ArrayList<ShellState> orderedShells = new ArrayList<>(this.shells);
        Collections.sort(orderedShells);
        List<ShellState> visibleShells = RadialMenuSelection
            .visibleShells(orderedShells, this.lockedStorage, allowCrossDimensional, currentDimension);

        int size = this.shells.size();
        ShellState[] snapshot = new ShellState[size];
        String[] dimNames = new String[size];
        boolean[] constructors = new boolean[size];
        boolean[] hasPlayer = new boolean[size];
        for (int i = 0; i < size; i++) {
            ShellState state = this.shells.get(i);
            snapshot[i] = state;
            dimNames[i] = state == null ? null : state.dimName;
            constructors[i] = state != null && state.isConstructor;
            hasPlayer[i] = state != null && state.playerState != null;
        }

        TileEntityShellStorage origin = this.lockedStorage;
        this.radialShellsCache = visibleShells;
        this.radialShellsCacheSource = this.shells;
        this.radialShellsCacheDimension = currentDimension;
        this.radialShellsCacheAllowCrossDim = allowCrossDimensional;
        this.radialShellsCacheOrigin = origin;
        this.radialShellsCacheOriginX = origin == null ? 0 : origin.xCoord;
        this.radialShellsCacheOriginY = origin == null ? 0 : origin.yCoord;
        this.radialShellsCacheOriginZ = origin == null ? 0 : origin.zCoord;
        this.radialShellsCacheOriginDimension = origin == null || origin.getWorldObj() == null
            || origin.getWorldObj().provider == null ? Integer.MIN_VALUE : origin.getWorldObj().provider.dimensionId;
        this.radialShellsCacheSnapshot = snapshot;
        this.radialShellsCacheDimNames = dimNames;
        this.radialShellsCacheConstructors = constructors;
        this.radialShellsCacheHasPlayer = hasPlayer;
        this.radialShellsDirty = false;
        this.radialShellsRebuildCount++;
    }

    private static boolean equalStrings(String first, String second) {
        return first == null ? second == null : first.equals(second);
    }

    public void updateZoom(EntityLivingBase ent, float f, boolean revert) {
        if ((!this.zoom || this.zoomTimer > 0) && this.zoomTimer > -10) {
            if (this.zoomDeath && Minecraft.getMinecraft().currentScreen instanceof GuiGameOver) {
                Minecraft.getMinecraft().thePlayer.setHealth(1.0F);
                Minecraft.getMinecraft().thePlayer.deathTime = 0;
                Minecraft.getMinecraft()
                    .displayGuiScreen(null);
            }

            if (!revert && Minecraft.getMinecraft().currentScreen != null
                && !(Minecraft.getMinecraft().currentScreen instanceof GuiGameOver)
                && !(Minecraft.getMinecraft().currentScreen instanceof GuiChat)) {
                Minecraft.getMinecraft()
                    .displayGuiScreen(null);
            }

            float prog = MathHelper.clamp_float((60 - this.zoomTimer + f) / 60.0F, 0.0F, 1.0F);
            if (this.zoom) {
                prog = 1.0F - prog;
            }

            float rotProg = 1.0F - MathHelper.clamp_float(
                (float) Math
                    .pow(1.0F - MathHelper.clamp_float(prog / (this.zoomDeath ? 0.2F : 0.333F), 0.0F, 1.0F), 4.0),
                0.0F,
                1.0F);
            float disProg = 1.0F - MathHelper.clamp_float(
                (float) Math
                    .pow(1.0F - MathHelper.clamp_float(prog / (this.zoomDeath ? 0.2F : 0.333F), 0.0F, 1.0F), 2.0),
                0.0F,
                1.0F);
            float posYProg = (float) Math.pow(MathHelper.clamp_float((prog - 0.25F) / 0.75F, 0.0F, 1.0F), 2.0);
            float pitchProg = (float) Math.pow(MathHelper.clamp_float((prog - 0.1F) / 0.2F, 0.0F, 1.0F), 2.0);
            if (!revert) {
                Mouse.getDX();
                Mouse.getDY();
                this.zoomPrevYaw = ent.rotationYaw;
                this.zoomPrevPitch = ent.rotationPitch;
                this.zoomPrevX = ent.posX;
                this.zoomPrevY = ent.posY;
                this.zoomPrevZ = ent.posZ;
                this.hideGui = Minecraft.getMinecraft().gameSettings.hideGUI;
                Minecraft.getMinecraft().gameSettings.hideGUI = true;
            }

            ent.prevRotationYawHead = ent.prevRotationYaw = ent.prevRotationYaw
                + (revert ? -1 : 1) * (this.zoomDeath ? 180.0F * rotProg
                    : (this.zoomFace - 2) * 90.0F + 180.0F * rotProg - this.zoomPrevYaw);
            ent.rotationYawHead = ent.rotationYaw = ent.rotationYaw
                + (revert ? -1 : 1) * (this.zoomDeath ? 180.0F * rotProg
                    : (this.zoomFace - 2) * 90.0F + 180.0F * rotProg - this.zoomPrevYaw);
            ent.prevRotationPitch += (revert ? -1 : 1) * (90.0F * pitchProg);
            ent.rotationPitch += (revert ? -1 : 1) * (90.0F * pitchProg);
            if (revert) {
                ent.prevRotationPitch = ent.rotationPitch = this.zoomPrevPitch;
                Minecraft.getMinecraft().gameSettings.hideGUI = this.hideGui;
            }

            ent.lastTickPosY += (revert ? -1 : 1) * (600.0 * posYProg);
            ent.prevPosY += (revert ? -1 : 1) * (600.0 * posYProg);
            ent.posY += (revert ? -1 : 1) * (600.0 * posYProg);
            switch (this.zoomFace) {
                case 0:
                    ent.lastTickPosZ -= (revert ? -1 : 1) * (1.5 * disProg);
                    ent.prevPosZ -= (revert ? -1 : 1) * (1.5 * disProg);
                    ent.posZ -= (revert ? -1 : 1) * (1.5 * disProg);
                    break;
                case 1:
                    ent.lastTickPosX += (revert ? -1 : 1) * (1.5 * disProg);
                    ent.prevPosX += (revert ? -1 : 1) * (1.5 * disProg);
                    ent.posX += (revert ? -1 : 1) * (1.5 * disProg);
                    break;
                case 2:
                    ent.lastTickPosZ += (revert ? -1 : 1) * (1.5 * disProg);
                    ent.prevPosZ += (revert ? -1 : 1) * (1.5 * disProg);
                    ent.posZ += (revert ? -1 : 1) * (1.5 * disProg);
                    break;
                case 3:
                    ent.lastTickPosX -= (revert ? -1 : 1) * (1.5 * disProg);
                    ent.prevPosX -= (revert ? -1 : 1) * (1.5 * disProg);
                    ent.posX -= (revert ? -1 : 1) * (1.5 * disProg);
            }

            if (this.zoomDeath) {
                double motionX = -MathHelper.sin(this.zoomPrevYaw / 180.0F * (float) Math.PI)
                    * MathHelper.cos(this.zoomPrevPitch / 180.0F * (float) Math.PI);
                double motionZ = MathHelper.cos(this.zoomPrevYaw / 180.0F * (float) Math.PI)
                    * MathHelper.cos(this.zoomPrevPitch / 180.0F * (float) Math.PI);
                ent.lastTickPosX += (revert ? -1 : 1) * (motionX * 2.0 * disProg);
                ent.prevPosX += (revert ? -1 : 1) * (motionX * 2.0 * disProg);
                ent.posX += (revert ? -1 : 1) * (motionX * 2.0 * disProg);
                ent.lastTickPosZ += (revert ? -1 : 1) * (motionZ * 2.0 * disProg);
                ent.prevPosZ += (revert ? -1 : 1) * (motionZ * 2.0 * disProg);
                ent.posZ += (revert ? -1 : 1) * (motionZ * 2.0 * disProg);
            }
        }
    }

    private void drawShellInfo(ShellState state, boolean selected) {
        if (Sync.config.getInt("showAllShellInfoInGui") > 0) {
            if (this.radialShow) {
                GL11.glPushMatrix();
                GL11.glTranslatef(0.0F, 0.0F, 100.0F);
                if (state != null) {
                    float scaleee = 0.75F;
                    GL11.glScalef(scaleee, scaleee, scaleee);
                    String prefix = selected ? EnumChatFormatting.YELLOW.toString() : "";
                    String label = RadialMenuSelection.displayName(state);
                    if (!label.isEmpty()) {
                        String string = prefix + label;
                        Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                            string,
                            (int) (-5.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(string) / 2 * scaleee),
                            5,
                            16777215);
                    }

                    if (Sync.config.getInt("showAllShellInfoInGui") == 2) {
                        GL11.glScalef(scaleee, scaleee, scaleee);
                        String string = Integer.toString(state.xCoord);
                        Minecraft.getMinecraft().fontRenderer
                            .drawStringWithShadow(prefix + string, state.xCoord < 0 ? 2 : 8, -52, 16777215);
                        string = Integer.toString(state.yCoord);
                        Minecraft.getMinecraft().fontRenderer
                            .drawStringWithShadow(prefix + string, state.yCoord < 0 ? 2 : 8, -42, 16777215);
                        string = Integer.toString(state.zCoord);
                        Minecraft.getMinecraft().fontRenderer
                            .drawStringWithShadow(prefix + string, state.zCoord < 0 ? 2 : 8, -32, 16777215);
                        string = state.dimName;
                        Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(prefix + string, 8, -22, 16777215);
                    }
                }

                GL11.glPopMatrix();
            }
        }
    }

    private void drawHomeIcons(List<ShellState> shells, int[] posX, int[] posY) {
        if (!this.radialShow) {
            return;
        }

        int showAll = Sync.config.getInt("showAllShellInfoInGui");
        if (showAll <= 0) {
            return;
        }

        List<double[]> vertices = collectHomeIconVertices(shells, posX, posY, showAll);
        if (vertices.isEmpty()) {
            return;
        }

        drawHomeIconBatch(
            Minecraft.getMinecraft()
                .getTextureManager(),
            this.txHome,
            Tessellator.instance,
            vertices);
    }

    /**
     * Builds the home icon quad vertices in the radial frame's modelview space. The per-shell label pass translates by
     * {@code (posX, posY, 50)}, then {@code drawShellInfo} translates by {@code (0, 0, 100)} before scaling by
     * {@code 0.75}, or {@code 0.75 * 0.75} when coordinates are displayed, so each vertex lands at
     * {@code (posX + scale * pX, posY + scale * pY, 150)}.
     */
    static List<double[]> collectHomeIconVertices(List<ShellState> shells, int[] posX, int[] posY, int showAll) {
        List<double[]> vertices = new ArrayList<>();
        if (shells == null || showAll <= 0) {
            return vertices;
        }

        double scale = showAll == 2 ? 0.75 * 0.75 : 0.75;
        double offsetX = 10.5 * scale;
        double offsetY = -10.5 * scale;
        double size = 12.0 * scale;
        for (int i = 0; i < shells.size(); i++) {
            ShellState state = shells.get(i);
            if (state == null || !state.isHome) {
                continue;
            }

            double x = posX[i] + offsetX;
            double y = posY[i] + offsetY;
            double z = 150.0;
            vertices.add(new double[] { x, y + size, z, 0.0, 0.999 });
            vertices.add(new double[] { x + size, y + size, z, 1.0, 0.999 });
            vertices.add(new double[] { x + size, y, z, 1.0, 0.0 });
            vertices.add(new double[] { x, y, z, 0.0, 0.0 });
        }

        return vertices;
    }

    static void drawHomeIconBatch(TextureManager textureManager, ResourceLocation homeTexture, Tessellator tessellator,
        List<double[]> vertices) {
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        textureManager.bindTexture(homeTexture);
        GL11.glColor4f(0.95F, 0.95F, 0.95F, 1.0F);
        tessellator.setColorRGBA(240, 240, 240, 255);
        tessellator.startDrawingQuads();
        for (double[] vertex : vertices) {
            tessellator.addVertexWithUV(vertex[0], vertex[1], vertex[2], vertex[3], vertex[4]);
        }
        tessellator.draw();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
    }

    private void drawShellConstructionPercentage(ShellState state) {
        if (this.radialShow) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 0.0F, 100.0F);
            if (state != null) {
                if (state.buildProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                    GL11.glPushMatrix();
                    float scaleee = 1.5F;
                    GL11.glScalef(scaleee, scaleee, scaleee);
                    String name = EnumChatFormatting.RED.toString() + (int) Math.floor(
                        state.buildProgress / Sync.config.getSessionInt("shellConstructionPowerRequirement") * 100.0F)
                        + "%";
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (6.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        -14,
                        16777215);
                    GL11.glPopMatrix();
                } else if (state.isConstructor) {
                    GL11.glPushMatrix();
                    float scaleee = 0.75F;
                    GL11.glScalef(scaleee, scaleee, scaleee);
                    String name = I18n.format("gui.done", new Object[0]);
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (-3.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        -14,
                        16762880);
                    GL11.glPopMatrix();
                }
            }

            GL11.glPopMatrix();
        }
    }

    private void drawSelectedShellText(ScaledResolution reso, ShellState state) {
        if (this.radialShow) {
            GL11.glPushMatrix();
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glTranslatef(reso.getScaledWidth() / 2.0F, (reso.getScaledHeight() - 20) / 2.0F, 100.0F);
            if (state != null) {
                GL11.glPushMatrix();
                float scaleee = 1.0F;
                GL11.glScalef(scaleee, scaleee, scaleee);
                int height = 5;
                if (state.name.equalsIgnoreCase("")) {
                    String name = EnumChatFormatting.YELLOW
                        .toString() + state.xCoord + ", " + state.yCoord + ", " + state.zCoord;
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        height,
                        16777215);
                    name = EnumChatFormatting.YELLOW.toString() + state.dimName;
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        height + 10,
                        16777215);
                } else {
                    String name = EnumChatFormatting.YELLOW
                        .toString() + state.xCoord + ", " + state.yCoord + ", " + state.zCoord;
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        height - 5,
                        16777215);
                    name = EnumChatFormatting.YELLOW.toString() + state.name;
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        height + 5,
                        16777215);
                    name = EnumChatFormatting.YELLOW.toString() + state.dimName;
                    Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                        name,
                        (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * scaleee),
                        height + 15,
                        16777215);
                }

                GL11.glPopMatrix();
            } else {
                String name = I18n.format("gui.cancel", new Object[0]);
                Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(
                    name,
                    (int) (0.0F - Minecraft.getMinecraft().fontRenderer.getStringWidth(name) / 2 * 1.0F),
                    10,
                    16777215);
            }

            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(3042);
            GL11.glPopMatrix();
        }
    }

    private void drawEntityOnScreen(ShellState state, EntityLivingBase ent, int posX, int posY, float scale, float par4,
        float par5, float renderTick, boolean isSelected) {
        if (ent != null) {
            GL11.glPushMatrix();
            GL11.glTranslatef(posX, posY, 50.0F);
            if (Sync.config.getInt("showAllShellInfoInGui") == 2) {
                GL11.glTranslatef(-8.0F, 0.0F, 0.0F);
            }

            GL11.glScalef(-scale, scale, scale);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            float f2 = ent.renderYawOffset;
            float f3 = ent.rotationYaw;
            float f4 = ent.rotationPitch;
            float f5 = ent.rotationYawHead;
            GL11.glRotatef(135.0F, 0.0F, 1.0F, 0.0F);
            RenderHelper.enableStandardItemLighting();
            GL11.glRotatef(-135.0F, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-((float) Math.atan(par5 / 40.0F)) * 20.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(15.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
            ent.renderYawOffset = (float) Math.atan(par4 / 40.0F) * 20.0F;
            ent.rotationYaw = (float) Math.atan(par4 / 40.0F) * 40.0F;
            ent.rotationPitch = -((float) Math.atan(par5 / 40.0F)) * 20.0F;
            ent.rotationYawHead = ent.renderYawOffset;
            GL11.glTranslatef(0.0F, ent.yOffset, 0.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            float viewY = RenderManager.instance.playerViewY;
            RenderManager.instance.playerViewY = 180.0F;
            if (state.isConstructor
                && state.buildProgress < Sync.config.getSessionInt("shellConstructionPowerRequirement")) {
                GL11.glPushMatrix();
                float bodyScale = 0.5F;
                GL11.glScalef(bodyScale, -bodyScale, -bodyScale);
                GL11.glTranslatef(0.0F, -1.48F, 0.0F);
                Minecraft.getMinecraft().renderEngine.bindTexture(TileRendererDualVertical.txShellConstructor);
                this.modelShellConstructor.rand.setSeed(
                    Minecraft.getMinecraft().thePlayer.getCommandSenderName()
                        .hashCode());
                this.modelShellConstructor.txBiped = Minecraft.getMinecraft().thePlayer.getLocationSkin();
                this.modelShellConstructor.renderConstructionProgress(
                    Sync.config.getSessionInt("shellConstructionPowerRequirement") > 0 ? MathHelper.clamp_float(
                        state.buildProgress + state.powerReceived * renderTick,
                        0.0F,
                        Sync.config.getSessionInt("shellConstructionPowerRequirement"))
                        / Sync.config.getSessionInt("shellConstructionPowerRequirement") : 1.0F,
                    0.0625F,
                    false,
                    true);
                GL11.glPopMatrix();
            } else {
                RenderManager.instance.renderEntityWithPosYaw(ent, 0.0, 0.0, 0.0, 0.0F, 1.0F);
            }

            GL11.glTranslatef(0.0F, -0.22F, 0.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 204.0F, 204.0F);
            Tessellator.instance.setBrightness(240);
            RenderManager.instance.playerViewY = viewY;
            ent.renderYawOffset = f2;
            ent.rotationYaw = f3;
            ent.rotationPitch = f4;
            ent.rotationYawHead = f5;
            GL11.glPopMatrix();
            RenderHelper.disableStandardItemLighting();
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glPushMatrix();
            GL11.glTranslatef(posX, posY, 50.0F);
            this.drawShellInfo(state, isSelected);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.drawShellConstructionPercentage(state);
            GL11.glPopMatrix();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(3042);
            GL11.glDisable(32826);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(3553);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }
    }
}
