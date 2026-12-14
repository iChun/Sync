package com.mrfuzzihead.sync.common.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.block.BlockDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityDualVertical;
import com.mrfuzzihead.sync.common.tileentity.TileEntityTreadmill;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class ItemSyncBlockPlacer extends Item {

    public ItemSyncBlockPlacer() {
        this.maxStackSize = 1;
        this.setMaxDamage(0);
        this.setHasSubtypes(true);
    }

    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister reg) {
        this.itemIcon = reg.registerIcon("sync:shellConstructorPlacer");
    }

    @SideOnly(Side.CLIENT)
    public void getSubItems(Item item, CreativeTabs tab, List itemList) {
        itemList.add(new ItemStack(item, 1, BlockDualVertical.META_SHELL_CONSTRUCTOR));
        itemList.add(new ItemStack(item, 1, BlockDualVertical.META_SHELL_STORAGE));
        itemList.add(new ItemStack(item, 1, BlockDualVertical.META_TREADMILL));
    }

    public String getUnlocalizedName(ItemStack is) {
        if (is.getItemDamage() == BlockDualVertical.META_SHELL_STORAGE) {
            return "item.Sync_ShellStorage";
        } else {
            return is.getItemDamage() == BlockDualVertical.META_TREADMILL ? "item.Sync_Treadmill"
                : "item.Sync_ShellConstructor";
        }
    }

    public boolean onItemUse(ItemStack par1ItemStack, EntityPlayer par2EntityPlayer, World par3World, int par4,
        int par5, int par6, int par7, float hitVecX, float hitVecY, float hitVecZ) {
        Block block = par3World.getBlock(par4, par5, par6);
        if (block == Blocks.snow_layer && (par3World.getBlockMetadata(par4, par5, par6) & 7) < 1) {
            par7 = 1;
        } else if (block != Blocks.vine && block != Blocks.tallgrass
            && block != Blocks.deadbush
            && !block.isReplaceable(par3World, par4, par5, par6)) {
                if (par7 == 0) {
                    par5--;
                }

                if (par7 == 1) {
                    par5++;
                }

                if (par7 == 2) {
                    par6--;
                }

                if (par7 == 3) {
                    par6++;
                }

                if (par7 == 4) {
                    par4--;
                }

                if (par7 == 5) {
                    par4++;
                }
            }

        if (!par2EntityPlayer.canPlayerEdit(par4, par5, par6, par7, par1ItemStack)) {
            return false;
        } else if (par1ItemStack.stackSize == 0) {
            return false;
        } else {
            Block block1 = Sync.blockDualVertical;
            if (par1ItemStack.getItemDamage() == BlockDualVertical.META_TREADMILL) {
                int face = MathHelper.floor_double(par2EntityPlayer.rotationYaw * 4.0F / 360.0F + 0.5) & 3;
                int ii = face == 1 ? par4 - 1 : (face == 3 ? par4 + 1 : par4);
                int kk = face == 0 ? par6 + 1 : (face == 2 ? par6 - 1 : par6);
                boolean flag = !(par3World.getTileEntity(par4, par5 - 1, par6) instanceof TileEntityTreadmill)
                    && par3World.canPlaceEntityOnSide(block1, par4, par5, par6, false, par7, null, par1ItemStack)
                    && !(par3World.getTileEntity(ii, par5 - 1, kk) instanceof TileEntityTreadmill)
                    && par3World.canPlaceEntityOnSide(block1, ii, par5, kk, false, par7, null, par1ItemStack);
                if (flag && par3World.setBlock(par4, par5, par6, block1, par1ItemStack.getItemDamage(), 3)
                    && par3World.setBlock(ii, par5, kk, block1, par1ItemStack.getItemDamage(), 3)) {
                    TileEntity te = par3World.getTileEntity(par4, par5, par6);
                    TileEntity te1 = par3World.getTileEntity(ii, par5, kk);
                    if (te instanceof TileEntityTreadmill && te1 instanceof TileEntityTreadmill) {
                        TileEntityTreadmill sc = (TileEntityTreadmill) te;
                        TileEntityTreadmill sc1 = (TileEntityTreadmill) te1;
                        sc.setup(sc1, false, face);
                        sc1.setup(sc, true, face);
                    }

                    par3World.playSoundEffect(
                        par4 + 0.5F,
                        par5 + 0.5F,
                        par6 + 0.5F,
                        block1.stepSound.func_150496_b(),
                        (block1.stepSound.getVolume() + 1.0F) / 2.0F,
                        block1.stepSound.getPitch() * 0.8F);
                    par1ItemStack.stackSize--;
                }
            } else {
                boolean flag = par3World.getBlock(par4, par5 - 1, par6)
                    .isOpaqueCube()
                    && par3World.canPlaceEntityOnSide(block1, par4, par5, par6, false, par7, null, par1ItemStack)
                    && par3World.canPlaceEntityOnSide(block1, par4, par5 + 1, par6, false, par7, null, par1ItemStack);
                if (!flag) {
                    par5--;
                    flag = par3World.getBlock(par4, par5 - 1, par6)
                        .isOpaqueCube()
                        && par3World.canPlaceEntityOnSide(block1, par4, par5, par6, false, par7, null, par1ItemStack)
                        && par3World
                            .canPlaceEntityOnSide(block1, par4, par5 + 1, par6, false, par7, null, par1ItemStack);
                }

                if (flag && par3World.setBlock(par4, par5, par6, block1, par1ItemStack.getItemDamage(), 3)
                    && par3World.setBlock(par4, par5 + 1, par6, block1, par1ItemStack.getItemDamage(), 3)) {
                    TileEntity te = par3World.getTileEntity(par4, par5, par6);
                    TileEntity te1 = par3World.getTileEntity(par4, par5 + 1, par6);
                    if (te instanceof TileEntityDualVertical && te1 instanceof TileEntityDualVertical) {
                        TileEntityDualVertical sc = (TileEntityDualVertical) te;
                        TileEntityDualVertical sc1 = (TileEntityDualVertical) te1;
                        int face = MathHelper.floor_double(par2EntityPlayer.rotationYaw * 4.0F / 360.0F + 0.5) & 3;
                        sc.setup(sc1, false, face);
                        sc1.setup(sc, true, face);
                    }

                    par3World.playSoundEffect(
                        par4 + 0.5F,
                        par5 + 0.5F,
                        par6 + 0.5F,
                        block1.stepSound.func_150496_b(),
                        (block1.stepSound.getVolume() + 1.0F) / 2.0F,
                        block1.stepSound.getPitch() * 0.8F);
                    par1ItemStack.stackSize--;
                }
            }

            return true;
        }
    }
}
