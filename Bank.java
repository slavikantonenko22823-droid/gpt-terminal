package com.sellterminal;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;

/**
 * Reflection bridge to Never Enough Currency 4.0.1 AccountCapability.
 *
 * IMPORTANT: Currency.ACCOUNT_DATA is injected only after Never Enough
 * Currency registers AccountCapability during its init phase. Do not cache
 * a null capability from our own preInit phase; retry until it is available.
 */
public final class Bank {
    private static volatile Capability<?> cap;
    private static volatile Method getAmount;
    private static volatile Method setAmount;

    private static boolean missingModLogged = false;
    private static boolean waitingForInjectionLogged = false;
    private static boolean linkedLogged = false;

    public static synchronized void init() {
        if (cap != null && getAmount != null && setAmount != null) {
            return;
        }

        try {
            Class<?> currencyClass = Class.forName("com.zundrel.currency.Currency");
            Field accountField = currencyClass.getField("ACCOUNT_DATA");
            Capability<?> discoveredCapability = (Capability<?>) accountField.get(null);

            // @CapabilityInject is populated only after Currency registers
            // AccountCapability. A null here is a timing issue, not a missing mod.
            if (discoveredCapability == null) {
                if (!waitingForInjectionLogged) {
                    SellTerminalMod.LOG.info(
                            "SellTerminal: Never Enough Currency is present; waiting for ACCOUNT_DATA capability injection.");
                    waitingForInjectionLogged = true;
                }
                return;
            }

            Class<?> accountClass =
                    Class.forName("com.zundrel.currency.capabilities.AccountCapability");
            Method discoveredGetAmount = accountClass.getMethod("getAmount");
            Method discoveredSetAmount =
                    accountClass.getMethod("setAmount", float.class, boolean.class);

            // Publish only after all API members have been found successfully.
            getAmount = discoveredGetAmount;
            setAmount = discoveredSetAmount;
            cap = discoveredCapability;

            if (!linkedLogged) {
                SellTerminalMod.LOG.info(
                        "SellTerminal: connected to Never Enough Currency AccountCapability.");
                linkedLogged = true;
            }
        } catch (ClassNotFoundException e) {
            if (!missingModLogged) {
                SellTerminalMod.LOG.warn(
                        "SellTerminal: Never Enough Currency was not found. Install NeverEnoughCurrency 4.0.1 to enable money transfers.");
                missingModLogged = true;
            }
        } catch (Throwable t) {
            SellTerminalMod.LOG.error(
                    "SellTerminal: failed to connect to Never Enough Currency AccountCapability.", t);
        }
    }

    public static boolean available() {
        init();
        return cap != null && getAmount != null && setAmount != null;
    }

    @SuppressWarnings("unchecked")
    private static Object account(EntityPlayer player) {
        if (player == null || !available()) {
            return null;
        }
        return player.getCapability((Capability<Object>) cap, (EnumFacing) null);
    }

    public static float round2(float value) {
        return Math.round(value * 100f) / 100f;
    }

    public static float balance(EntityPlayer player) {
        try {
            Object account = account(player);
            if (account == null) {
                return 0f;
            }
            Object result = getAmount.invoke(account);
            return ((Number) result).floatValue();
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.balance failed", t);
            return 0f;
        }
    }

    public static boolean charge(EntityPlayer player, float price) {
        try {
            Object account = account(player);
            if (account == null || price < 0f) {
                return false;
            }

            float currentBalance = ((Number) getAmount.invoke(account)).floatValue();
            if (currentBalance + 0.001f < price) {
                return false;
            }

            float newBalance = Math.max(0f, round2(currentBalance - price));
            setAmount.invoke(account, Float.valueOf(newBalance), Boolean.TRUE);
            return true;
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.charge failed", t);
            return false;
        }
    }

    public static void add(EntityPlayer player, float amount) {
        try {
            Object account = account(player);
            if (account == null || amount < 0f) {
                return;
            }

            float currentBalance = ((Number) getAmount.invoke(account)).floatValue();
            float newBalance = round2(currentBalance + amount);
            setAmount.invoke(account, Float.valueOf(newBalance), Boolean.TRUE);
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.add failed", t);
        }
    }

    public static String money(float value) {
        return "$" + String.format(java.util.Locale.US, "%,.2f", value);
    }

    private Bank() {
    }
}
