package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.world.entity.Entity;

/**
 * エンティティとショップの紐づけ。
 * エンティティの NBT（Forge の永続データ = ForgeData）に shopName を保存する。
 *
 * 例: /summon minecraft:villager ~ ~ ~ {ForgeData:{shopName:"武器屋"}}
 *     /data merge entity @e[type=villager,limit=1,sort=nearest] {ForgeData:{shopName:"武器屋"}}
 */
public final class ShopBinding {
    public static final String TAG = "shopName";

    private ShopBinding() {}

    /** 紐づいているショップ名（無ければ空文字） */
    public static String getShopName(Entity entity) {
        return entity.getPersistentData().getString(TAG);
    }

    public static boolean hasShop(Entity entity) {
        return !getShopName(entity).isEmpty();
    }

    public static void setShopName(Entity entity, String shopName) {
        if (shopName == null || shopName.isEmpty()) {
            entity.getPersistentData().remove(TAG);
        } else {
            entity.getPersistentData().putString(TAG, shopName);
        }
    }
}
