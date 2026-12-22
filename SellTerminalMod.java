package com.sellterminal;

import java.io.File;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.network.play.server.SPacketOpenWindow;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@Mod(modid = SellTerminalMod.MODID, name = SellTerminalMod.NAME, version = SellTerminalMod.VERSION, acceptableRemoteVersions = "*")
public class SellTerminalMod {
    public static final String MODID = "sellterminal";
    public static final String NAME = "Sell Terminal";
    public static final String VERSION = "1.1.0";
    public static final Logger LOG = LogManager.getLogger(MODID);

    public static File configDir;
    public static BlockSellTerminal BLOCK_TERMINAL;
    public static ItemBlock ITEM_TERMINAL;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        configDir = new File(event.getModConfigurationDirectory(), MODID);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(Market.INSTANCE);
        Market.load();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        // Never Enough Currency registers and injects ACCOUNT_DATA during init.
        // By postInit all mods have completed that registration phase.
        Bank.init();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandSell());
    }

    @SubscribeEvent
    public void registerBlocks(RegistryEvent.Register<Block> event) {
        BLOCK_TERMINAL = new BlockSellTerminal();
        event.getRegistry().register(BLOCK_TERMINAL);
    }

    @SubscribeEvent
    public void registerItems(RegistryEvent.Register<Item> event) {
        ITEM_TERMINAL = new ItemBlock(BLOCK_TERMINAL);
        ITEM_TERMINAL.setRegistryName(BLOCK_TERMINAL.getRegistryName());
        event.getRegistry().register(ITEM_TERMINAL);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void registerModels(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(
                ITEM_TERMINAL, 0,
                new net.minecraft.client.renderer.block.model.ModelResourceLocation(ITEM_TERMINAL.getRegistryName(), "inventory"));
    }

    public static void openTerminal(EntityPlayerMP player) {
        player.getNextWindowId();
        player.connection.sendPacket(new SPacketOpenWindow(
                player.currentWindowId,
                "minecraft:container",
                new TextComponentString("Торговый терминал"),
                54));
        player.openContainer = new TerminalContainer(player);
        player.openContainer.windowId = player.currentWindowId;
        player.openContainer.addListener(player);
    }
}
