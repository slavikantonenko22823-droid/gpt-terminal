package com.sellterminal;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;

/**
 * Reflection bridge to Good Ol' Currency (Never Enough Currency) AccountCapability.
 */
public final class Bank {
    private static Capability<?> cap;
    private static Method getAmount;
    private static Method setAmount;
    private static boolean tried = false;

    public static void init() {
        if (tried) return;
        tried = true;
        try {
            Class<?> cur = Class.forName("com.zundrel.currency.Currency");
            Field f = cur.getField("ACCOUNT_DATA");
            cap = (Capability<?>) f.get(null);
            Class<?> acc = Class.forName("com.zundrel.currency.capabilities.AccountCapability");
            getAmount = acc.getMethod("getAmount");
            setAmount = acc.getMethod("setAmount", float.class, boolean.class);
            SellTerminalMod.LOG.info("SellTerminal: Never Enough Currency account capability found.");
        } catch (Throwable t) {
            cap = null;
            SellTerminalMod.LOG.error("SellTerminal: Never Enough Currency not found - terminal cannot transfer money.", t);
        }
    }

    public static boolean available() {
        init();
        return cap != null && getAmount != null && setAmount != null;
    }

    @SuppressWarnings("unchecked")
    private static Object account(EntityPlayer p) {
        if (!available() || p == null) return null;
        return p.getCapability((Capability<Object>) cap, (EnumFacing) null);
    }

    public static float round2(float v) {
        return Math.round(v * 100f) / 100f;
    }

    public static float balance(EntityPlayer p) {
        try {
            Object a = account(p);
            if (a == null) return 0f;
            Object res = getAmount.invoke(a);
            return ((Number) res).floatValue();
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.balance failed", t);
            return 0f;
        }
    }

    public static boolean charge(EntityPlayer p, float price) {
        try {
            Object a = account(p);
            if (a == null) return false;
            float bal = ((Number) getAmount.invoke(a)).floatValue();
            if (bal + 0.001f < price) return false;
            float next = Math.max(0f, round2(bal - price));
            setAmount.invoke(a, Float.valueOf(next), Boolean.TRUE);
            return true;
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.charge failed", t);
            return false;
        }
    }

    public static void add(EntityPlayer p, float amount) {
        try {
            Object a = account(p);
            if (a == null) return;
            float bal = ((Number) getAmount.invoke(a)).floatValue();
            float next = round2(bal + amount);
            setAmount.invoke(a, Float.valueOf(next), Boolean.TRUE);
        } catch (Throwable t) {
            SellTerminalMod.LOG.error("Bank.add failed", t);
        }
    }

    public static String money(float v) {
        return "$" + String.format(java.util.Locale.US, "%,.2f", v);
    }

    private Bank() {}
}
