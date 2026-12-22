package com.sellterminal;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.items.ItemHandlerHelper;

public final class Market {

    public static final class Listing {
        public final String id;
        public final UUID sellerUuid;
        public final String sellerName;
        public final ItemStack stack;
        public final float price;
        public final long createdAt;

        public Listing(String id, UUID sellerUuid, String sellerName, ItemStack stack, float price, long createdAt) {
            this.id = id;
            this.sellerUuid = sellerUuid;
            this.sellerName = sellerName;
            this.stack = stack;
            this.price = price;
            this.createdAt = createdAt;
        }
    }

    private static final Object LOCK = new Object();
    private static final List<Listing> LISTINGS = new ArrayList<Listing>();
    private static final Map<UUID, Float> PENDING_PAYOUTS = new HashMap<UUID, Float>();
    private static boolean loaded = false;

    private static File dataFile() {
        File dir = SellTerminalMod.configDir;
        if (dir == null) dir = new File("config/sellterminal");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "market.dat");
    }

    public static void load() {
        synchronized (LOCK) {
            LISTINGS.clear();
            PENDING_PAYOUTS.clear();
            loaded = true;
            File f = dataFile();
            if (!f.exists()) return;
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
                NBTTagCompound root = CompressedStreamTools.read(in);
                if (root == null) return;

                NBTTagList list = root.getTagList("listings", 10);
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound tag = list.getCompoundTagAt(i);
                    String id = tag.getString("id");
                    UUID sellerUuid = UUID.fromString(tag.getString("sellerUuid"));
                    String sellerName = tag.getString("sellerName");
                    float price = tag.getFloat("price");
                    long createdAt = tag.getLong("createdAt");
                    ItemStack stack = new ItemStack(tag.getCompoundTag("item"));
                    if (!stack.isEmpty() && price > 0f) {
                        LISTINGS.add(new Listing(id, sellerUuid, sellerName, stack, price, createdAt));
                    }
                }

                NBTTagList payouts = root.getTagList("payouts", 10);
                for (int i = 0; i < payouts.tagCount(); i++) {
                    NBTTagCompound tag = payouts.getCompoundTagAt(i);
                    UUID uuid = UUID.fromString(tag.getString("uuid"));
                    float amount = tag.getFloat("amount");
                    if (amount > 0f) {
                        PENDING_PAYOUTS.put(uuid, amount);
                    }
                }
            } catch (Exception e) {
                SellTerminalMod.LOG.error("Failed to load market.dat", e);
            }
        }
    }

    public static void save() {
        synchronized (LOCK) {
            File f = dataFile();
            NBTTagCompound root = new NBTTagCompound();

            NBTTagList list = new NBTTagList();
            for (Listing l : LISTINGS) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("id", l.id);
                tag.setString("sellerUuid", l.sellerUuid.toString());
                tag.setString("sellerName", l.sellerName);
                tag.setFloat("price", l.price);
                tag.setLong("createdAt", l.createdAt);
                tag.setTag("item", l.stack.writeToNBT(new NBTTagCompound()));
                list.appendTag(tag);
            }
            root.setTag("listings", list);

            NBTTagList payouts = new NBTTagList();
            for (Map.Entry<UUID, Float> e : PENDING_PAYOUTS.entrySet()) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("uuid", e.getKey().toString());
                tag.setFloat("amount", e.getValue());
                payouts.appendTag(tag);
            }
            root.setTag("payouts", payouts);

            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(f))) {
                CompressedStreamTools.write(root, out);
            } catch (IOException e) {
                SellTerminalMod.LOG.error("Failed to save market.dat", e);
            }
        }
    }

    public static List<Listing> snapshot() {
        synchronized (LOCK) {
            if (!loaded) load();
            return Collections.unmodifiableList(new ArrayList<Listing>(LISTINGS));
        }
    }

    private static boolean validPrice(EntityPlayerMP seller, float price) {
        float rounded = Bank.round2(price);
        if (Float.isNaN(price) || Float.isInfinite(price) || rounded <= 0f || rounded > 100000000f) {
            seller.sendMessage(new TextComponentString(TextFormatting.RED + "Укажите цену от $0.01 до $100,000,000.00."));
            return false;
        }
        return true;
    }

    private static boolean addListing(EntityPlayerMP seller, ItemStack source, float price, Runnable removeSource) {
        float rounded = Bank.round2(price);
        if (!validPrice(seller, price)) return false;
        if (source == null || source.isEmpty()) {
            seller.sendMessage(new TextComponentString(TextFormatting.RED + "Сначала выберите предмет в инвентаре."));
            return false;
        }

        ItemStack copy = source.copy();
        String listingId;
        synchronized (LOCK) {
            if (!loaded) load();
            if (LISTINGS.size() >= 500) {
                seller.sendMessage(new TextComponentString(TextFormatting.RED + "Рынок заполнен (максимум 500 лотов)."));
                return false;
            }
            listingId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            LISTINGS.add(new Listing(listingId, seller.getUniqueID(), seller.getName(), copy, rounded, System.currentTimeMillis()));
            removeSource.run();
            seller.inventory.markDirty();
            save();
        }
        seller.sendMessage(new TextComponentString(TextFormatting.GREEN + "Выставлено на терминал: "
                + copy.getCount() + "x " + copy.getDisplayName() + " за " + Bank.money(rounded)
                + TextFormatting.GRAY + " (лот #" + listingId + ")"));
        return true;
    }

    public static boolean listHeldItem(final EntityPlayerMP seller, float price) {
        final ItemStack held = seller.getHeldItemMainhand();
        if (held.isEmpty()) {
            seller.sendMessage(new TextComponentString(TextFormatting.RED + "Возьмите предмет в правую руку."));
            return false;
        }
        return addListing(seller, held, price, new Runnable() {
            @Override public void run() { held.setCount(0); }
        });
    }

    /** Lists the complete stack from a normal player inventory slot (0-35). */
    public static boolean listInventorySlot(final EntityPlayerMP seller, final int inventorySlot, float price) {
        if (inventorySlot < 0 || inventorySlot >= 36) {
            seller.sendMessage(new TextComponentString(TextFormatting.RED + "Некорректная ячейка инвентаря."));
            return false;
        }
        final ItemStack stack = seller.inventory.getStackInSlot(inventorySlot);
        if (stack.isEmpty()) {
            seller.sendMessage(new TextComponentString(TextFormatting.RED + "Выбранный предмет больше не находится в этой ячейке."));
            return false;
        }
        return addListing(seller, stack, price, new Runnable() {
            @Override public void run() { seller.inventory.setInventorySlotContents(inventorySlot, ItemStack.EMPTY); }
        });
    }

    public static boolean cancelListing(EntityPlayerMP player, String listingId) {
        Listing removed = null;
        synchronized (LOCK) {
            if (!loaded) load();
            Iterator<Listing> it = LISTINGS.iterator();
            while (it.hasNext()) {
                Listing l = it.next();
                if (l.id.equals(listingId)) {
                    if (!l.sellerUuid.equals(player.getUniqueID()) && !player.canUseCommand(2, "sellterminal")) {
                        player.sendMessage(new TextComponentString(TextFormatting.RED + "Это не ваш лот."));
                        return false;
                    }
                    it.remove();
                    removed = l;
                    save();
                    break;
                }
            }
        }
        if (removed == null) {
            player.sendMessage(new TextComponentString(TextFormatting.RED + "Этот лот уже снят или куплен."));
            return false;
        }
        ItemHandlerHelper.giveItemToPlayer(player, removed.stack.copy());
        player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Лот снят с продажи, предмет возвращён."));
        return true;
    }

    public static boolean buyListing(EntityPlayerMP buyer, String listingId) {
        if (!Bank.available()) {
            buyer.sendMessage(new TextComponentString(TextFormatting.RED + "Банковский счёт (Never Enough Currency) не найден."));
            return false;
        }

        Listing target = null;
        synchronized (LOCK) {
            if (!loaded) load();
            Iterator<Listing> it = LISTINGS.iterator();
            while (it.hasNext()) {
                Listing listing = it.next();
                if (!listing.id.equals(listingId)) continue;
                if (listing.sellerUuid.equals(buyer.getUniqueID())) {
                    // A seller clicking their own lot removes it without charging.
                    it.remove();
                    target = listing;
                    save();
                    break;
                }
                // Charge and remove while holding the market lock so two buyers
                // cannot both pay for the same listing.
                if (!Bank.charge(buyer, listing.price)) {
                    buyer.sendMessage(new TextComponentString(TextFormatting.RED + "Не хватает средств ("
                            + Bank.money(listing.price) + ", баланс: " + Bank.money(Bank.balance(buyer)) + ")"));
                    return false;
                }
                it.remove();
                target = listing;
                creditSellerOrQueue(listing.sellerUuid, listing.price);
                save();
                break;
            }
        }

        if (target == null) {
            buyer.sendMessage(new TextComponentString(TextFormatting.RED + "Этот лот уже снят или куплен."));
            return false;
        }
        if (target.sellerUuid.equals(buyer.getUniqueID())) {
            ItemHandlerHelper.giveItemToPlayer(buyer, target.stack.copy());
            buyer.sendMessage(new TextComponentString(TextFormatting.YELLOW + "Лот снят с продажи, предмет возвращён."));
            return true;
        }
        ItemHandlerHelper.giveItemToPlayer(buyer, target.stack.copy());
        buyer.sendMessage(new TextComponentString(TextFormatting.GREEN + "Куплено: "
                + target.stack.getCount() + "x " + target.stack.getDisplayName()
                + " за " + Bank.money(target.price)
                + ". Баланс: " + Bank.money(Bank.balance(buyer))));
        return true;
    }

    private static void creditSellerOrQueue(UUID sellerUuid, float amount) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        EntityPlayerMP seller = server != null ? server.getPlayerList().getPlayerByUUID(sellerUuid) : null;
        if (seller != null && Bank.available()) {
            Bank.add(seller, amount);
            seller.sendMessage(new TextComponentString(TextFormatting.GREEN + "Ваш товар в терминале купили! Начислено: "
                    + Bank.money(amount)));
            return;
        }
        float prev = PENDING_PAYOUTS.containsKey(sellerUuid) ? PENDING_PAYOUTS.get(sellerUuid) : 0f;
        PENDING_PAYOUTS.put(sellerUuid, Bank.round2(prev + amount));
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) event.player;
        Float owed;
        synchronized (LOCK) {
            if (!loaded) load();
            owed = PENDING_PAYOUTS.remove(p.getUniqueID());
            if (owed != null) save();
        }
        if (owed != null && owed > 0f && Bank.available()) {
            Bank.add(p, owed);
            p.sendMessage(new TextComponentString(TextFormatting.GREEN + "Выплата с терминала зачислена: "
                    + Bank.money(owed)));
        }
    }

    public static final Market INSTANCE = new Market();
    private Market() {}
}
