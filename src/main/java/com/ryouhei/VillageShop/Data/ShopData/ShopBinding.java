package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.world.entity.Entity;

/**
 * エンティティとショップの紐づけ。
 * エンティティの NBT（Forge の永続データ = ForgeData）に shopName を保存する。
 *
 * ショップを開く前のセリフ（shopGreeting）も同じ場所に保存する。
 *
 * 例: /summon minecraft:villager ~ ~ ~ {ForgeData:{shopName:"武器屋"}}
 *     /data merge entity @e[type=villager,limit=1,sort=nearest] {ForgeData:{shopName:"武器屋"}}
 */
public final class ShopBinding {
    public static final String TAG = "shopName";
    public static final String GREETING_TAG = "shopGreeting";
    /** 閉店中か（NPCごと）と、閉店中に右クリックされたときのメッセージ */
    public static final String CLOSED_TAG = "shopClosed";
    public static final String CLOSED_MESSAGE_TAG = "shopClosedMessage";
    public static final String DEFAULT_CLOSED_MESSAGE = "ただいま準備中です。また来てね！";

    /** セリフの最大文字数 */
    public static final int MAX_GREETING = 1000;

    private ShopBinding() {}

    /** 紐づいているショップ名（無ければ空文字） */
    public static String getShopName(Entity entity) {
        return entity.getPersistentData().getString(TAG);
    }

    public static boolean hasShop(Entity entity) {
        return !getShopName(entity).isEmpty();
    }

    /** ショップを開く前のセリフ（無ければ空文字）。「|」でページ区切り、「\n」で改行 */
    public static String getGreeting(Entity entity) {
        return entity.getPersistentData().getString(GREETING_TAG);
    }

    public static void setGreeting(Entity entity, String greeting) {
        if (greeting == null || greeting.isBlank()) {
            entity.getPersistentData().remove(GREETING_TAG);
        } else {
            entity.getPersistentData().putString(GREETING_TAG,
                    greeting.length() > MAX_GREETING ? greeting.substring(0, MAX_GREETING) : greeting);
        }
    }

    public static boolean isClosed(Entity entity) {
        return entity.getPersistentData().getBoolean(CLOSED_TAG);
    }

    public static String getClosedMessage(Entity entity) {
        String msg = entity.getPersistentData().getString(CLOSED_MESSAGE_TAG);
        return msg.isEmpty() ? DEFAULT_CLOSED_MESSAGE : msg;
    }

    /** 開店（closed = false）・閉店。message が空なら既定のメッセージ */
    public static void setClosed(Entity entity, boolean closed, String message) {
        if (closed) {
            entity.getPersistentData().putBoolean(CLOSED_TAG, true);
            if (message == null || message.isBlank()) entity.getPersistentData().remove(CLOSED_MESSAGE_TAG);
            else entity.getPersistentData().putString(CLOSED_MESSAGE_TAG, message.strip());
        } else {
            entity.getPersistentData().remove(CLOSED_TAG);
            entity.getPersistentData().remove(CLOSED_MESSAGE_TAG);
        }
    }

    public static void setShopName(Entity entity, String shopName) {
        if (shopName == null || shopName.isEmpty()) {
            entity.getPersistentData().remove(TAG);
        } else {
            entity.getPersistentData().putString(TAG, shopName);
        }
    }
}
