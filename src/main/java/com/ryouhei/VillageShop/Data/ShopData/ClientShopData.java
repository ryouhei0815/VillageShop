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
    /** 全員共通の在庫（スロット番号 → {left, restockIn}） */
    private static CompoundTag stock = new CompoundTag();
    /** 店番のセリフ（場面 → セリフの一覧） */
    private static CompoundTag keeperLines = new CompoundTag();
    /** 検索・カテゴリで絞り込んでいるとき、表示する商品の全体スロット番号（null = 絞り込みなし） */
    private static List<Integer> filtered = null;
    private static String filterQuery = "";
    private static String filterCategory = "";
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
        stock = data.getCompound("stock").copy();
        keeperLines = data.getCompound("keeperLines").copy();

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
        rebuildFilter();   // 商品が変わっても絞り込みは続ける
        currentPage = Math.min(currentPage, getPageCount() - 1);
    }

    public static CompoundTag getShopData() {
        return rawData.copy();
    }

    /** 編集ボタンを出してよいか（サーバーが OP 判定した結果） */
    public static boolean canEdit() {
        return canEdit;
    }

    /** 自分がこの商品をあと何回買えるか（購入上限と全員共通の在庫の少ない方。どちらもなしなら Integer.MAX_VALUE） */
    public static int getRemaining(ShopData data) {
        int byLimit = data.getRemaining(getPurchased(data.getSlotNo()));
        int left = getStockLeft(data.getSlotNo());
        return left < 0 ? byLimit : Math.min(byLimit, left);
    }

    /** 全員共通の在庫の残り（在庫なしの商品は -1） */
    public static int getStockLeft(int slot) {
        String key = String.valueOf(slot);
        return stock.contains(key) ? stock.getCompound(key).getInt("left") : -1;
    }

    /** 次の補充までのミリ秒（補充しないなら -1） */
    public static long getRestockIn(int slot) {
        String key = String.valueOf(slot);
        return stock.contains(key) ? stock.getCompound(key).getLong("restockIn") : -1;
    }

    /** 店番のセリフ（このショップで設定されていなければ空） */
    public static List<String> getKeeperLines(String situation) {
        List<String> list = new ArrayList<>();
        ListTag tag = keeperLines.getList(situation, Tag.TAG_STRING);
        for (int i = 0; i < tag.size(); i++) {
            String line = tag.getString(i).strip();
            if (!line.isEmpty()) list.add(line);
        }
        return list;
    }

    // ===== 検索・カテゴリ =====

    /** 商品の名前（の一部）とカテゴリで絞り込む。どちらも空なら絞り込みなし */
    public static void setFilter(String query, String category) {
        filterQuery = query == null ? "" : query.strip().toLowerCase(java.util.Locale.ROOT);
        filterCategory = category == null ? "" : category;
        currentPage = 0;
        rebuildFilter();
    }

    public static String getFilterCategory() {
        return filterCategory;
    }

    public static boolean isFiltering() {
        return filtered != null;
    }

    private static void rebuildFilter() {
        if (filterQuery.isEmpty() && filterCategory.isEmpty()) {
            filtered = null;
            return;
        }
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < totalSlots; i++) {
            ShopData d = currentShopItems[i];
            if (d == null) continue;
            if (!filterCategory.isEmpty() && !filterCategory.equals(d.getCategory())) continue;
            if (!filterQuery.isEmpty()
                    && !d.getBaseItem().getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains(filterQuery)) continue;
            list.add(i);
        }
        filtered = list;
    }

    /** このショップの商品に付いているカテゴリ（重複なし・名前順） */
    public static List<String> getCategories() {
        java.util.TreeSet<String> set = new java.util.TreeSet<>();
        for (ShopData d : currentShopItems) {
            if (d != null && !d.getCategory().isEmpty()) set.add(d.getCategory());
        }
        return new ArrayList<>(set);
    }

    /** 自分がスロットの商品を買った回数（サーバーから送られた値） */
    public static int getPurchased(int slot) {
        return purchased.getInt(String.valueOf(slot));
    }

    public static String getCurrentShopName() {
        return currentShopName;
    }

    // ===== ページ =====

    /** 商品が入っている最後のページまでのページ数（最低1）。絞り込み中は見つかった商品の数から */
    public static int getPageCount() {
        if (filtered != null) return Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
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

    /** 現在のページ内の位置 → 全体のスロット番号（絞り込み中で何もない位置は -1） */
    public static int toGlobalSlot(int pageIndex) {
        if (filtered != null) {
            int i = currentPage * pageSize + pageIndex;
            return i < filtered.size() ? filtered.get(i) : -1;
        }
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
        filtered = null;
        filterQuery = "";
        filterCategory = "";
        stock = new CompoundTag();
        keeperLines = new CompoundTag();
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
