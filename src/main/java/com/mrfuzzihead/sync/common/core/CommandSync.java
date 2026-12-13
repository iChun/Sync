package com.mrfuzzihead.sync.common.core;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;

import com.mrfuzzihead.sync.common.shell.ShellHandler;

public class CommandSync extends CommandBase {

    public String getCommandName() {
        return "sync";
    }

    public String getCommandUsage(ICommandSender iCommandSender) {
        return "chat.command.sync.usage";
    }

    public void processCommand(ICommandSender iCommandSender, String[] args) {
        if (args.length >= 1) {
            if (args[0].equals("clear") && args.length == 2) {
                EntityPlayer entityPlayer = getPlayer(iCommandSender, args[1]);
                if (entityPlayer != null) {
                    ShellHandler.syncInProgress.remove(args[1]);
                    entityPlayer.getEntityData()
                        .setBoolean("isDeathSyncing", false);
                    func_152373_a(
                        iCommandSender,
                        this,
                        "chat.command.clear.success",
                        new Object[] { iCommandSender.getCommandSenderName(), args[1] });
                }
            } else {
                iCommandSender.addChatMessage(new ChatComponentTranslation("chat.command.clear.usage", new Object[0]));
            }
        } else {
            iCommandSender.addChatMessage(new ChatComponentTranslation("chat.command.sync.usage", new Object[0]));
        }
    }
}
