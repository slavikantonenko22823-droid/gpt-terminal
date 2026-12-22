package com.sellterminal;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

public class CommandSell extends CommandBase {
    @Override public String getName() { return "sell"; }
    @Override public String getUsage(ICommandSender sender) { return "/sell <цена>"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!(sender instanceof EntityPlayerMP)) return;
        EntityPlayerMP player = (EntityPlayerMP) sender;
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            player.sendMessage(new TextComponentString(TextFormatting.GOLD + "Торговый терминал — помощь"));
            player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Торговый компьютер " + TextFormatting.WHITE + "— выберите предмет из инвентаря и задайте цену в GUI"));
            player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "/sell <цена> " + TextFormatting.WHITE + "— дополнительный способ выставить предмет из правой руки"));
            player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Клик по своему лоту в терминале " + TextFormatting.WHITE + "— снять его и вернуть предмет"));
            player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Клик по чужому лоту " + TextFormatting.WHITE + "— купить его"));
            player.sendMessage(new TextComponentString(TextFormatting.GRAY + "Цена указывается за весь стак. Пример: /sell 125.50"));
            return;
        }
        try {
            if (args.length != 1) throw new NumberFormatException();
            float price = Float.parseFloat(args[0].replace(',', '.'));
            Market.listHeldItem(player, price);
        } catch (NumberFormatException e) {
            player.sendMessage(new TextComponentString(TextFormatting.RED + "Некорректная цена. Пример: /sell 125.50"));
        }
    }
}
