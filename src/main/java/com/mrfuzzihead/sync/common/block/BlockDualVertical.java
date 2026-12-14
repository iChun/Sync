package com.mrfuzzihead.sync.common.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.ForgeDirection;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.core.MorphCompat;
import com.mrfuzzihead.sync.common.packet.PacketPlayerEnterStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellConstructor;
import com.mrfuzzihead.sync.common.tileentity.TileEntityShellStorage;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichun.common.core.network.PacketHandler;

public class BlockDualVertical extends BlockContainer {

    /**
     * Block metadata, and the matching placer item damage.
     * <p>
     * These values are written into every chunk and into item damage. Do not renumber.
     */
    public static final int META_SHELL_CONSTRUCTOR = 0;
    public static final int META_SHELL_STORAGE = 1;
    public static final int META_TREADMILL = 2;

    public static int renderPass;

    public BlockDualVertical() {
        super(Material.iron);
    }

    /**
     * Runs {@code action} with the shared {@link DamageSource#outOfWorld} damage type swapped, restoring the
     * previous type even when the action throws.
     */
    public static void withDamageType(String damageType, Runnable action) {
        String previous = DamageSource.outOfWorld.damageType;
        DamageSource.outOfWorld.damageType = damageType;
        try {
            action.run();
        } finally {
            DamageSource.outOfWorld.damageType = previous;
        }
    }

    private static TileEntityDualVertical getShellAt(IBlockAccess world, int x, int y, int z) {
        return getShellAt(world.getTileEntity(x, y, z));
    }

    private static TileEntityDualVertical getShellAt(TileEntity tileEntity) {
        return tileEntity instanceof TileEntityDualVertical ? (TileEntityDualVertical) tileEntity : null;
    }

    /**
     * Returns the dual-vertical tile entity directly across the pair boundary: below a top half, above a bottom half.
     */
    private static TileEntityDualVertical getPair(IBlockAccess world, int x, int y, int z,
        TileEntityDualVertical shell) {
        return getShellAt(world, x, y + (shell.top ? -1 : 1), z);
    }

    /**
     * Resolves the bottom half of a pair: the shell itself when it is not the top, or the dual-vertical tile entity
     * below a top half. Returns null when a top half has no matching dual-vertical tile below it.
     */
    private static TileEntityDualVertical resolveBottomShell(IBlockAccess world, int x, int y, int z,
        TileEntityDualVertical shell) {
        return shell.top ? getPair(world, x, y, z, shell) : shell;
    }

    public TileEntity createNewTileEntity(World world, int i) {
        return new TileEntityShellConstructor();
    }

    public TileEntity createTileEntity(World world, int metadata) {
        switch (metadata) {
            case META_SHELL_CONSTRUCTOR:
                return new TileEntityShellConstructor();
            case META_SHELL_STORAGE:
                return new TileEntityShellStorage();
            case META_TREADMILL:
                return new TileEntityTreadmill();
            default:
                return this.createNewTileEntity(world, metadata);
        }
    }

    public boolean isOpaqueCube() {
        return false;
    }

    public boolean renderAsNormalBlock() {
        return false;
    }

    public int quantityDropped(Random random) {
        return 0;
    }

    public int getRenderType() {
        return -1;
    }

    public int getRenderBlockPass() {
        return 0;
    }

    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister iconRegister) {
        this.blockIcon = iconRegister.registerIcon("sync:dvBlockPlaceholder");
    }

    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitVecX,
        float hitVecY, float hitVecZ) {
        TileEntity tileEntity = world.getTileEntity(x, y, z);
        TileEntityDualVertical dualVertical = getShellAt(tileEntity);
        if (dualVertical != null && !(player instanceof FakePlayer)) {
            TileEntityDualVertical bottom = resolveBottomShell(world, x, y, z, dualVertical);
            if (bottom != null) {
                dualVertical = bottom;
            }

            return dualVertical.onActivated(world, x, y, z, player, side, hitVecX, hitVecY, hitVecZ);
        } else if (tileEntity instanceof TileEntityTreadmill) {
            return ((TileEntityTreadmill) tileEntity)
                .onActivated(world, x, y, z, player, side, hitVecX, hitVecY, hitVecZ);
        }

        return false;
    }

    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        TileEntity tileEntity = world.getTileEntity(x, y, z);
        if (tileEntity instanceof TileEntityShellStorage) {
            TileEntityShellStorage shellStorage = (TileEntityShellStorage) tileEntity;
            if ((shellStorage.top && shellStorage.pair != null && ((TileEntityShellStorage) shellStorage.pair).occupied
                || shellStorage.occupied) && shellStorage.getWorldObj().isRemote
                && this.isLocalPlayer(shellStorage.getPlayerName())) {
                double dist = this.getDistance(x, y, z);
                if (dist < (shellStorage.top ? 1.1 : 0.6)) {
                    this.setBlockBounds(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                }
            }
        } else if (tileEntity instanceof TileEntityTreadmill) {
            this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.4F, 1.0F);
        }
    }

    @SideOnly(Side.CLIENT)
    public double getDistance(int x, int y, int z) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        double d3 = player.posX - (x + 0.5);
        double d4 = player.boundingBox.minY - y;
        double d5 = player.posZ - (z + 0.5);
        return MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d5 * d5);
    }

    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (entity instanceof EntityPlayer && !(entity instanceof FakePlayer)) {
            TileEntityDualVertical dualVertical = getShellAt(world, x, y, z);
            if (dualVertical != null) {
                if (dualVertical.top) {
                    if (resolveBottomShell(world, x, y, z, dualVertical) != null) {
                        this.onEntityCollidedWithBlock(world, x, y - 1, z, entity);
                    }
                } else if (dualVertical instanceof TileEntityShellStorage) {
                    TileEntityShellStorage shellStorage = (TileEntityShellStorage) dualVertical;
                    if (!shellStorage.occupied && !world.isRemote
                        && !shellStorage.syncing
                        && shellStorage.resyncPlayer <= -10) {
                        double d3 = entity.posX - (x + 0.5);
                        double d4 = entity.boundingBox.minY - y;
                        double d5 = entity.posZ - (z + 0.5);
                        double dist = MathHelper.sqrt_double(d3 * d3 + d4 * d4 + d5 * d5);
                        if (dist < 0.3 && shellStorage.isPowered()) {
                            EntityPlayer player = (EntityPlayer) entity;
                            if (Sync.hasMorphMod && MorphCompat.hasMorph(player.getCommandSenderName())) {
                                player.addChatMessage(new ChatComponentTranslation("sync.isMorphed", new Object[0]));
                            } else {
                                PacketHandler
                                    .sendToPlayer(Sync.channels, new PacketPlayerEnterStorage(x, y, z), player);
                                player.setLocationAndAngles(x + 0.5, y, z + 0.5, shellStorage.getFacingYaw(), 0.0F);
                            }

                            shellStorage.setPlayerName(player.getCommandSenderName());
                            shellStorage.occupied = true;
                            shellStorage.markPairForUpdate();
                        }
                    }
                }
            }
        }
    }

    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB aabb, List list,
        Entity entity) {
        TileEntity tileEntity = world.getTileEntity(x, y, z);
        TileEntityDualVertical dualVertical = getShellAt(tileEntity);
        if (dualVertical != null) {
            boolean top = dualVertical.top;
            TileEntityDualVertical bottom = resolveBottomShell(world, x, y, z, dualVertical);
            if (bottom != null) {
                dualVertical = bottom;
            }

            if (dualVertical instanceof TileEntityShellConstructor) {
                TileEntityShellConstructor shellConstructor = (TileEntityShellConstructor) dualVertical;
                if (shellConstructor.doorOpen) {
                    this.setDualVerticalCollisionBoxes(dualVertical, 0.05F, top, world, x, y, z, aabb, list, entity);
                } else {
                    super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
                }
            } else if (dualVertical instanceof TileEntityShellStorage) {
                TileEntityShellStorage shellStorage = (TileEntityShellStorage) dualVertical;
                if ((!shellStorage.occupied || world.isRemote && this.isLocalPlayer(shellStorage.getPlayerName()))
                    && !shellStorage.syncing) {
                    this.setDualVerticalCollisionBoxes(dualVertical, 0.05F, top, world, x, y, z, aabb, list, entity);
                } else {
                    super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
                }
            }
        } else if (tileEntity instanceof TileEntityTreadmill) {
            this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.175F, 1.0F);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }

        this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    private void setDualVerticalCollisionBoxes(TileEntityDualVertical dualVertical, float thickness, boolean isTop,
        World world, int x, int y, int z, AxisAlignedBB aabb, List list, Entity entity) {
        if (dualVertical.face != 0) {
            this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, thickness);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }

        if (dualVertical.face != 1) {
            this.setBlockBounds(1.0F - thickness, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }

        if (dualVertical.face != 2) {
            this.setBlockBounds(0.0F, 0.0F, 1.0F - thickness, 1.0F, 1.0F, 1.0F);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }

        if (dualVertical.face != 3) {
            this.setBlockBounds(0.0F, 0.0F, 0.0F, thickness, 1.0F, 1.0F);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }

        if (isTop) {
            this.setBlockBounds(0.0F, 1.0F - thickness / 2.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            super.addCollisionBoxesToList(world, x, y, z, aabb, list, entity);
        }
    }

    @SideOnly(Side.CLIENT)
    public boolean isLocalPlayer(String playerName) {
        return playerName != null && Minecraft.getMinecraft().thePlayer != null
            && playerName.equalsIgnoreCase(Minecraft.getMinecraft().thePlayer.getCommandSenderName());
    }

    public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
        TileEntity tileEntity = world.getTileEntity(x, y, z);
        TileEntityDualVertical dualVertical = getShellAt(tileEntity);
        if (dualVertical != null) {
            if (!dualVertical.top && !world.getBlock(x, y - 1, z)
                .isOpaqueCube()) {
                if (!world.isRemote && Sync.itemBlockPlacer != null) {
                    float f = 0.5F;
                    double d = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    double d1 = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    double d2 = world.rand.nextFloat() * f + (1.0F - f) * 0.5;
                    EntityItem entityitem = new EntityItem(
                        world,
                        x + d,
                        y + d1,
                        z + d2,
                        new ItemStack(
                            Sync.itemBlockPlacer,
                            1,
                            dualVertical instanceof TileEntityShellConstructor ? META_SHELL_CONSTRUCTOR
                                : META_SHELL_STORAGE));
                    entityitem.delayBeforeCanPickup = 10;
                    world.spawnEntityInWorld(entityitem);
                }

                TileEntity tileEntityAbove = world.getTileEntity(x, y + 1, z);
                if (tileEntityAbove instanceof TileEntityDualVertical
                    && tileEntityAbove.getClass() == dualVertical.getClass()) {
                    world.setBlockToAir(x, y + 1, z);
                }

                world.setBlockToAir(x, y, z);
            }
        }

        if (tileEntity instanceof TileEntityTreadmill
            && world.getTileEntity(x, y - 1, z) instanceof TileEntityTreadmill) {
            world.setBlockToAir(x, y, z);
        }
    }

    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        TileEntityDualVertical dualVertical = getShellAt(world, x, y, z);
        if (dualVertical != null) {
            dualVertical.onRemovedByPlayer(world, x, y, z, player, willHarvest);
        }

        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    public void breakBlock(World world, int x, int y, int z, Block block, int blockMeta) {
        TileEntity tileEntity = world.getTileEntity(x, y, z);
        TileEntityDualVertical dualVertical = getShellAt(tileEntity);
        if (dualVertical != null) {
            dualVertical.onBroken(world, x, y, z);
        } else if (tileEntity instanceof TileEntityTreadmill) {
            ((TileEntityTreadmill) tileEntity).onBroken(world, x, y, z);
        }

        super.breakBlock(world, x, y, z, block, blockMeta);
    }

    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z) {
        return new ItemStack(Sync.itemBlockPlacer, 1, world.getBlockMetadata(x, y, z));
    }

    public boolean hasComparatorInputOverride() {
        return true;
    }

    public int getComparatorInputOverride(World par1World, int par2, int par3, int par4, int par5) {
        TileEntityDualVertical tileEntityDualVertical = getShellAt(par1World, par2, par3, par4);
        if (tileEntityDualVertical != null) {
            float progress = tileEntityDualVertical.getBuildProgress();
            int requirement = Sync.config.getSessionInt("shellConstructionPowerRequirement");
            int steps = Math.max(1, requirement / 15);
            int signal = (int) Math.floor(progress / steps);
            return Math.max(0, Math.min(15, signal));
        } else {
            return 0;
        }
    }

    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        TileEntityDualVertical dualVertical = getShellAt(world, x, y, z);
        if (dualVertical != null) {
            if (side == ForgeDirection.DOWN || side == ForgeDirection.UP) {
                return true;
            }

            if (!(dualVertical instanceof TileEntityShellConstructor)) {
                switch (dualVertical.face) {
                    case 0:
                        return side == ForgeDirection.SOUTH;
                    case 1:
                        return side == ForgeDirection.WEST;
                    case 2:
                        return side == ForgeDirection.NORTH;
                    case 3:
                        return side == ForgeDirection.EAST;
                    default:
                        return false;
                }
            }
        }

        return false;
    }
}
