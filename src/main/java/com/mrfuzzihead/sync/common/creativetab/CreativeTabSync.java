package com.mrfuzzihead.sync.common.creativetab;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import com.mrfuzzihead.sync.common.Sync;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class CreativeTabSync extends CreativeTabs {

    public CreativeTabSync() {
        super("sync");
    }

    @SideOnly(Side.CLIENT)
    public Item getTabIconItem() {
        return Sync.itemPlaceholder;
    }
}
