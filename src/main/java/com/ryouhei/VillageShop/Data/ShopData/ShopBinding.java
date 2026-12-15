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

    public static void setShopName(Entity entity, String shopName) {
        if (shopName == null || shopName.isEmpty()) {
            entity.getPersistentData().remove(TAG);
        } else {
            entity.getPersistentData().putString(TAG, shopName);
        }
    }
}
