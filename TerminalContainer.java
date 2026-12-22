package com.sellterminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

/** Server-authoritative market and listing screens. */
public class TerminalContainer extends Container {
    private static final int SHOP_SLOTS = 54;
    private static final int PER_PAGE = 45;
    private static final int SLOT_PREV = 45;
    private static final int SLOT_SELL = 49;
    private static final int SLOT_NEXT = 53;

    private static final int MODE_MARKET = 0;
    private static final int MODE_SELL = 1;

    private final EntityPlayerMP player;
    private final InventoryBasic inv = new InventoryBasic("Торговый терминал", false, SHOP_SLOTS);
    private final List<String> shownIds = new ArrayList<String>();
    private int page = 0;
    private int mode = MODE_MARKET;
    private int selectedInventorySlot = -1;
    private float sellPrice = 1.00f;

    private static final class ReadOnlySlot extends Slot {
        ReadOnlySlot(IInventory inventory, int index, int x, int y) { super(inventory, index, x, y); }
        @Override public boolean isItemValid(ItemStack stack) { return false; }
        @Override public boolean canTakeStack(EntityPlayer playerIn) { return false; }
    }

    public TerminalContainer(EntityPlayerMP player) {
        this.player = player;
        for (int row = 0; row < 6; ++row) {
            for (int col = 0; col < 9; ++col) {
                addSlotToContainer(new ReadOnlySlot(inv, col + row * 9, 8 + col * 18, 18 + row * 18));
            }
        }
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; ++col) {
            addSlotToContainer(new Slot(player.inventory, col, 8 + col * 18, 198));
        }
        refresh();
    }

    @Override public boolean canInteractWith(EntityPlayer playerIn) { return true; }
    @Override public ItemStack transferStackInSlot(EntityPlayer playerIn, int index) { return ItemStack.EMPTY; }
    @Override public boolean canMergeSlot(ItemStack stack, Slot slotIn) {
        return !(slotIn instanceof ReadOnlySlot) && super.canMergeSlot(stack, slotIn);
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, EntityPlayer playerIn) {
        if (slotId >= 0 && slotId < SHOP_SLOTS) {
            if (clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.QUICK_MOVE) {
                if (mode == MODE_MARKET) onMarketClick(slotId);
                else onSellClick(slotId);
            }
            return ItemStack.EMPTY;
        }

        // In listing mode inventory clicks select a stack; they never move or remove it.
        if (mode == MODE_SELL && slotId >= SHOP_SLOTS && slotId < inventorySlots.size()) {
            if (clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.QUICK_MOVE) {
                Slot clicked = inventorySlots.get(slotId);
                int index = clicked.getSlotIndex();
                ItemStack stack = player.inventory.getStackInSlot(index);
                if (!stack.isEmpty()) {
                    selectedInventorySlot = index;
                } else {
                    player.sendMessage(new TextComponentString(TextFormatting.RED + "В этой ячейке нет предмета."));
                }
                refresh();
            }
            return ItemStack.EMPTY;
        }
        if (mode == MODE_SELL) return ItemStack.EMPTY;
        return super.slotClick(slotId, dragType, clickTypeIn, playerIn);
    }

    private void onMarketClick(int slot) {
        List<Market.Listing> all = Market.snapshot();
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        if (slot == SLOT_PREV) {
            if (page > 0) page--;
        } else if (slot == SLOT_NEXT) {
            if (page + 1 < pages) page++;
        } else if (slot == SLOT_SELL) {
            mode = MODE_SELL;
            selectedInventorySlot = -1;
            sellPrice = 1.00f;
        } else if (slot < PER_PAGE && slot < shownIds.size()) {
            Market.buyListing(player, shownIds.get(slot));
        }
        refresh();
    }

    private void onSellClick(int slot) {
        switch (slot) {
            case 18: adjustPrice(-100.00f); break;
            case 19: adjustPrice(-10.00f); break;
            case 20: adjustPrice(-1.00f); break;
            case 21: adjustPrice(-0.01f); break;
            case 23: adjustPrice(0.01f); break;
            case 24: adjustPrice(1.00f); break;
            case 25: adjustPrice(10.00f); break;
            case 26: adjustPrice(100.00f); break;
            case 31:
                if (selectedInventorySlot < 0) {
                    player.sendMessage(new TextComponentString(TextFormatting.RED + "Сначала нажмите на предмет в своём инвентаре."));
                } else if (Market.listInventorySlot(player, selectedInventorySlot, sellPrice)) {
                    mode = MODE_MARKET;
                    selectedInventorySlot = -1;
                    page = 0;
                }
                break;
            case 40:
                mode = MODE_MARKET;
                selectedInventorySlot = -1;
                break;
            default: break;
        }
        refresh();
    }

    private void adjustPrice(float amount) {
        sellPrice = Bank.round2(Math.max(0.01f, Math.min(100000000f, sellPrice + amount)));
    }

    private static void lore(ItemStack stack, List<String> lines) {
        NBTTagCompound display = stack.getOrCreateSubCompound("display");
        NBTTagList list = new NBTTagList();
        for (String line : lines) list.appendTag(new NBTTagString(line));
        display.setTag("Lore", list);
    }

    private static ItemStack named(ItemStack stack, String name, String... lines) {
        stack.setStackDisplayName(name);
        List<String> lore = new ArrayList<String>();
        for (String line : lines) lore.add(line);
        if (!lore.isEmpty()) lore(stack, lore);
        return stack;
    }

    private static ItemStack filler() {
        return named(new ItemStack(Blocks.STAINED_GLASS_PANE, 1, 15), " ");
    }

    private void clearTop() {
        shownIds.clear();
        for (int i = 0; i < SHOP_SLOTS; i++) inv.setInventorySlotContents(i, filler());
    }

    private void refresh() {
        clearTop();
        if (mode == MODE_SELL) refreshSellScreen();
        else refreshMarketScreen();
        detectAndSendChanges();
    }

    private void refreshMarketScreen() {
        float balance = Bank.balance(player);
        List<Market.Listing> all = Market.snapshot();
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= all.size()) break;
            Market.Listing listing = all.get(idx);
            shownIds.add(listing.id);
            ItemStack icon = listing.stack.copy();
            List<String> lines = new ArrayList<String>();
            lines.add(TextFormatting.GRAY + "Продавец: " + TextFormatting.WHITE + listing.sellerName);
            lines.add(TextFormatting.GRAY + "Количество: " + TextFormatting.WHITE + listing.stack.getCount());
            lines.add(TextFormatting.GRAY + "Цена за весь стак: " + TextFormatting.GREEN + Bank.money(listing.price));
            lines.add(TextFormatting.DARK_GRAY + "Лот #" + listing.id);
            lines.add("");
            if (listing.sellerUuid.equals(player.getUniqueID())) {
                lines.add(TextFormatting.YELLOW + "Ваш товар");
                lines.add(TextFormatting.YELLOW + "Нажмите, чтобы снять с продажи");
            } else if (balance + 0.001f >= listing.price) {
                lines.add(TextFormatting.AQUA + "Нажмите, чтобы купить");
            } else {
                lines.add(TextFormatting.RED + "Недостаточно средств");
            }
            lore(icon, lines);
            inv.setInventorySlotContents(i, icon);
        }

        inv.setInventorySlotContents(SLOT_SELL, named(new ItemStack(Items.GOLD_INGOT),
                TextFormatting.GOLD + "Выставить товар",
                TextFormatting.GRAY + "Выберите предмет из своего инвентаря",
                TextFormatting.GRAY + "и задайте цену прямо здесь.",
                "", TextFormatting.YELLOW + "Нажмите, чтобы открыть."));
        inv.setInventorySlotContents(SLOT_SELL - 1, named(new ItemStack(Items.EMERALD),
                TextFormatting.GREEN + "Баланс: " + Bank.money(balance)));

        if (page > 0) {
            inv.setInventorySlotContents(SLOT_PREV, named(new ItemStack(Items.ARROW),
                    TextFormatting.AQUA + "Предыдущая страница"));
        }
        if (page + 1 < pages) {
            inv.setInventorySlotContents(SLOT_NEXT, named(new ItemStack(Items.ARROW),
                    TextFormatting.AQUA + "Следующая страница"));
        }
    }

    private void refreshSellScreen() {
        inv.setInventorySlotContents(4, named(new ItemStack(Items.NAME_TAG),
                TextFormatting.GOLD + "Создание объявления",
                TextFormatting.GRAY + "1. Нажмите на предмет в нижнем инвентаре.",
                TextFormatting.GRAY + "2. Настройте цену кнопками.",
                TextFormatting.GRAY + "3. Подтвердите выставление."));

        ItemStack selected = selectedInventorySlot >= 0
                ? player.inventory.getStackInSlot(selectedInventorySlot).copy() : ItemStack.EMPTY;
        if (selected.isEmpty()) {
            inv.setInventorySlotContents(22, named(new ItemStack(Blocks.CHEST),
                    TextFormatting.YELLOW + "Предмет не выбран",
                    TextFormatting.GRAY + "Нажмите на нужный стак в своём инвентаре."));
        } else {
            List<String> details = new ArrayList<String>();
            details.add(TextFormatting.GRAY + "Количество: " + TextFormatting.WHITE + selected.getCount());
            details.add(TextFormatting.GRAY + "Цена за весь стак:");
            details.add(TextFormatting.GREEN + Bank.money(sellPrice));
            details.add("");
            details.add(TextFormatting.YELLOW + "Нажмите +/- для настройки цены.");
            lore(selected, details);
            inv.setInventorySlotContents(22, selected);
        }

        inv.setInventorySlotContents(18, named(new ItemStack(Blocks.STAINED_GLASS_PANE, 1, 14), TextFormatting.RED + "-$100"));
        inv.setInventorySlotContents(19, named(new ItemStack(Items.GOLD_NUGGET), TextFormatting.RED + "-$10"));
        inv.setInventorySlotContents(20, named(new ItemStack(Items.REDSTONE), TextFormatting.RED + "-$1"));
        inv.setInventorySlotContents(21, named(new ItemStack(Items.REDSTONE), TextFormatting.RED + "-$0.01"));
        inv.setInventorySlotContents(23, named(new ItemStack(Items.EMERALD), TextFormatting.GREEN + "+$0.01"));
        inv.setInventorySlotContents(24, named(new ItemStack(Items.EMERALD), TextFormatting.GREEN + "+$1"));
        inv.setInventorySlotContents(25, named(new ItemStack(Items.GOLD_INGOT), TextFormatting.GREEN + "+$10"));
        inv.setInventorySlotContents(26, named(new ItemStack(Blocks.STAINED_GLASS_PANE, 1, 5), TextFormatting.GREEN + "+$100"));

        inv.setInventorySlotContents(31, named(new ItemStack(Blocks.EMERALD_BLOCK),
                TextFormatting.GREEN + "Выставить на продажу",
                TextFormatting.GRAY + "Цена: " + Bank.money(sellPrice),
                TextFormatting.GRAY + "Будет выставлен весь стак."));
        inv.setInventorySlotContents(40, named(new ItemStack(Blocks.BARRIER),
                TextFormatting.RED + "Отмена",
                TextFormatting.GRAY + "Вернуться в торговый зал."));
        inv.setInventorySlotContents(49, named(new ItemStack(Items.PAPER),
                TextFormatting.YELLOW + "Текущая цена: " + Bank.money(sellPrice),
                TextFormatting.GRAY + "Цена указывается за весь стак."));
    }
}
