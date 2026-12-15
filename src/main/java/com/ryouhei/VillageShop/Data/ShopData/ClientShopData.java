package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.Main;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

public class ClientShopData {
    private static final int totalSlots = Main.TotalSlots;
    private static final int pageSize = Main.SlotSize;

    private static ShopData[] currentShopItems = new ShopData[totalSlots];
    private static CompoundTag rawData = new CompoundTag();
    private static CompoundTag scores = new CompoundTag();
    private static CompoundTag purchased = new CompoundTag();
    private static String currentShopName;
    private static int currentPage = 0;
    private static boolean canEdit = false;
    private static ShopTheme theme = ShopTheme.DEFAULT;
    /** ショップを開くときにクリックした NPC のエンティティ id（-1 = なし。コマンドで開いたときなど） */
    private static int npcId = -1;

    /** サーバーから送られたスコアのスナップショットを使う ScoreProvider */
    public static final ScoreProvider SCORES = (cost, player) -> {
        if (cost.getScoreHolder(player) == null) return OptionalInt.empty();
        String key = cost.getScoreKey();
        return scores.contains(key) ? OptionalInt.of(scores.getInt(key)) : OptionalInt.empty();
    };

    public static void setShopData(CompoundTag data) {
        currentShopItems = new ShopData[totalSlots];
        rawData = data.copy();
        scores = data.getCompound("scores").copy();
        purchased = data.getCompound("purchased").copy();
        canEdit = data.getBoolean("canEdit");
        theme = ShopTheme.byId(data.getString("theme"));

        currentShopName = data.contains("shopName") ?
                data.getString("shopName") : "unknown_shop";

        ListTag items = data.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag itemTag = items.getCompound(i);
            ShopData shopData = ShopData.fromNbt(itemTag);
            int slot = shopData.getSlotNo();

            if (slot >= 0 && slot < totalSlots) {
                currentShopItems[slot] = shopData;
            }
        }
        currentPage = Math.min(currentPage, getPageCount() - 1);
    }

    public static CompoundTag getShopData() {
        return rawData.copy();
    }

    /** 編集ボタンを出してよいか（サーバーが OP 判定した結果） */
    public static boolean canEdit() {
        return canEdit;
    }

    /** 自分がこの商品をあと何回買えるか（上限なしなら Integer.MAX_VALUE） */
    public static int getRemaining(ShopData data) {
        return data.getRemaining(getPurchased(data.getSlotNo()));
    }

    /** 自分がスロットの商品を買った回数（サーバーから送られた値） */
    public static int getPurchased(int slot) {
        return purchased.getInt(String.valueOf(slot));
    }

    public static String getCurrentShopName() {
        return currentShopName;
    }

    // ===== ページ =====

    /** 商品が入っている最後のページまでのページ数（最低1） */
    public static int getPageCount() {
        int last = -1;
        for (int i = 0; i < totalSlots; i++) {
            if (currentShopItems[i] != null) last = i;
        }
        return last < 0 ? 1 : last / pageSize + 1;
    }

    public static int getCurrentPage() {
        return currentPage;
    }

    public static void setCurrentPage(int page) {
        currentPage = Math.max(0, Math.min(page, getPageCount() - 1));
    }

    /** 現在のページ内の位置 → 全体のスロット番号 */
    public static int toGlobalSlot(int pageIndex) {
        return currentPage * pageSize + pageIndex;
    }

    // ===== 取得 =====

    public static ShopData[] getAllShopItems() {
        ShopData[] copy = new ShopData[totalSlots];
        System.arraycopy(currentShopItems, 0, copy, 0, totalSlots);
        return copy;
    }

    public static List<ShopData> getShopItems() {
        List<ShopData> list = new ArrayList<>();
        for (ShopData data : currentShopItems) {
            if (data != null) list.add(data);
        }
        return list;
    }

    /** 全体のスロット番号で取得 */
    public static Optional<ShopData> getShopItemAtSlot(int slot) {
        if (slot < 0 || slot >= totalSlots) {
            return Optional.empty();
        }
        return Optional.ofNullable(currentShopItems[slot]);
    }

    /** 現在のページ内の位置で取得 */
    public static Optional<ShopData> getShopItemOnPage(int pageIndex) {
        return getShopItemAtSlot(toGlobalSlot(pageIndex));
    }

    public static int getShopItemCount() {
        int count = 0;
        for (ShopData data : currentShopItems) {
            if (data != null) count++;
        }
        return count;
    }

    public static int getItemCount() {
        return getShopItemCount();
    }

    public static ListTag getItems() {
        return rawData.getList("items", Tag.TAG_COMPOUND);
    }

    public static void clear() {
        currentShopItems = new ShopData[totalSlots];
        rawData = new CompoundTag();
        scores = new CompoundTag();
        purchased = new CompoundTag();
        currentShopName = "";
        currentPage = 0;
        canEdit = false;
        theme = ShopTheme.DEFAULT;
        npcId = -1;
    }

    public static int getNpcId() {
        return npcId;
    }

    /** ショップを開いたときだけ設定する（同期データには入っていないので setShopData では変えない） */
    public static void setNpcId(int id) {
        npcId = id;
    }

    /** このショップの画面の見た目 */
    public static ShopTheme getTheme() {
        return theme;
    }
}
