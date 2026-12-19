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
    private static boolean listLayout = false;
    /** お客さんに見せる名前（色付き） */
    private static String shownName = "";
    /** 購入条件を満たしていない商品（スロット番号 → 理由の JSON） */
    private static CompoundTag locked = new CompoundTag();
    /** 全員共通の在庫（スロット番号 → {left, restockIn}） */
    private static CompoundTag stock = new CompoundTag();
    /** ページの名前（カテゴリ） */
    private static CompoundTag pageNames = new CompoundTag();
    /** 店番のセリフ（場面 → セリフの一覧） */
    private static CompoundTag keeperLines = new CompoundTag();
    /** 検索・カテゴリで絞り込んでいるとき、表示する商品の全体スロット番号（null = 絞り込みなし） */
    private static List<Integer> filtered = null;
    private static String filterQuery = "";
    private static String filterCategory = "";
    /** 売却モード（お店が買い取る商品だけを並べて、売る画面） */
    private static boolean sellMode = false;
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
        listLayout = data.getBoolean("listLayout");
        locked = data.getCompound("locked").copy();
        stock = data.getCompound("stock").copy();
        keeperLines = data.getCompound("keeperLines").copy();
        pageNames = data.getCompound("pageNames").copy();

        currentShopName = data.contains("shopName") ?
                data.getString("shopName") : "unknown_shop";
        shownName = ServerShopData.shownName(data.getString("displayName"), currentShopName);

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
        filterQuery = query == null ? "" : searchKey(query.strip());
        filterCategory = category == null ? "" : category;
        currentPage = 0;
        rebuildFilter();
    }

    public static String getFilterCategory() {
        return filterCategory;
    }

    // ===== 売却モード =====

    public static boolean isSellMode() {
        return sellMode;
    }

    /** 売却モードに入る・出る。検索と絞り込みは消える */
    public static void setSellMode(boolean on) {
        sellMode = on;
        setFilter("", "");
        if (!on && isSellOnlyPage(currentPage)) stepPage(1);
    }

    /** お店が買い取る商品があるか（「売却」のタブを出すか） */
    public static boolean hasSellable() {
        for (ShopData d : currentShopItems) if (d != null && d.canBuyBack()) return true;
        return false;
    }

    /** ショップを開いたとき：買える商品が1つもなく、売れる商品だけなら売却モードで始める */
    public static void resetMode() {
        boolean buyable = false;
        for (ShopData d : currentShopItems) buyable |= d != null && d.canBuy();
        setSellMode(!buyable && hasSellable());
    }

    /** 持ち物のアイテムを買い取ってくれる商品（なければ空） */
    public static Optional<ShopData> findSellable(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        for (ShopData d : currentShopItems) {
            if (d != null && d.canBuyBack() && net.minecraft.world.item.ItemStack.isSameItemSameTags(d.getBaseItem(), stack)) return Optional.of(d);
        }
        return Optional.empty();
    }

    /** 売却モードの一覧に並べる商品のスロット番号（検索で絞り込んだあと） */
    public static List<Integer> getSellList() {
        return sellMode && filtered != null ? filtered : List.of();
    }

    /** 「売却のみ」の商品しかないページか（ふだんの画面では出さない） */
    public static boolean isSellOnlyPage(int page) {
        boolean any = false;
        for (int i = page * pageSize; i < Math.min(totalSlots, (page + 1) * pageSize); i++) {
            if (currentShopItems[i] == null) continue;
            if (currentShopItems[i].canBuy()) return false;
            any = true;
        }
        return any;
    }

    /** 前後のページの番号（なければ -1）。ふだんの画面では「売却のみ」のページを飛ばす */
    public static int neighborPage(int dir) {
        for (int p = currentPage + dir; p >= 0 && p < getPageCount(); p += dir) {
            if (filtered != null || !isSellOnlyPage(p)) return p;
        }
        return -1;
    }

    public static void stepPage(int dir) {
        int p = neighborPage(dir);
        if (p >= 0) setCurrentPage(p);
    }

    public static boolean isFiltering() {
        return filtered != null;
    }

    private static void rebuildFilter() {
        if (sellMode && !hasSellable()) sellMode = false;   // 開いている間に買い取りがなくなった
        if (!sellMode && filterQuery.isEmpty() && filterCategory.isEmpty()) {
            filtered = null;
            return;
        }
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < totalSlots; i++) {
            ShopData d = currentShopItems[i];
            if (d == null || !(sellMode ? d.canBuyBack() : d.canBuy())) continue;
            if (!filterCategory.isEmpty() && !filterCategory.equals(d.getCategory())) continue;
            if (!filterQuery.isEmpty()
                    && !searchKey(d.getBaseItem().getHoverName().getString()).contains(filterQuery)) continue;
            list.add(i);
        }
        filtered = list;
    }

    /** このショップの商品に付いているカテゴリ（重複なし・名前順） */
    public static List<String> getCategories() {
        java.util.TreeSet<String> set = new java.util.TreeSet<>();
        for (ShopData d : currentShopItems) {
            if (d != null && d.canBuy() && !d.getCategory().isEmpty()) set.add(d.getCategory());
        }
        return new ArrayList<>(set);
    }

    /** 自分がスロットの商品を買った回数（サーバーから送られた値） */
    public static int getPurchased(int slot) {
        return purchased.getInt(String.valueOf(slot));
    }

    /** お客さんに見せる名前（表示名がなければショップ名） */
    public static String getShownName() {
        return shownName;
    }

    /** ショップ名（サーバーとのやり取りに使う名前） */
    public static String getCurrentShopName() {
        return currentShopName;
    }

    // ===== ページ =====

    /** 商品が入っている最後のページまでのページ数（最低1）。絞り込み中は見つかった商品の数から */
    public static int getPageCount() {
        if (filtered != null) return Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        return getAllPageCount();
    }

    /** ページの名前（カテゴリ）。付いていなければ空文字 */
    public static String getPageName(int page) {
        return pageNames.getString(String.valueOf(page));
    }

    /** 絞り込みに関係ない、ショップ全体のページ数（最低1） */
    public static int getAllPageCount() {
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
        return getShopItemAtSlot(toGlobalSlot(pageIndex)).filter(d -> sellMode ? d.canBuyBack() : d.canBuy());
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
        sellMode = false;
        filtered = null;
        filterQuery = "";
        filterCategory = "";
        stock = new CompoundTag();
        pageNames = new CompoundTag();
        keeperLines = new CompoundTag();
        currentShopItems = new ShopData[totalSlots];
        rawData = new CompoundTag();
        scores = new CompoundTag();
        purchased = new CompoundTag();
        currentShopName = "";
        shownName = "";
        currentPage = 0;
        canEdit = false;
        theme = ShopTheme.DEFAULT;
        listLayout = false;
        locked = new CompoundTag();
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
    /** 購入条件を満たしていない商品の理由（買えるなら null） */
    public static net.minecraft.network.chat.Component getLockReason(int slot) {
        String json = locked.getString(String.valueOf(slot));
        return json.isEmpty() ? null : net.minecraft.network.chat.Component.Serializer.fromJson(json);
    }

    public static boolean isLocked(int slot) {
        return locked.contains(String.valueOf(slot));
    }

    /** 検索用にそろえた文字：大文字と小文字、全角と半角、カタカナとひらがなを区別しない */
    static String searchKey(String text) {
        String t = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).toLowerCase(java.util.Locale.ROOT);
        StringBuilder sb = new StringBuilder(t.length());
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            sb.append(c >= 'ァ' && c <= 'ヶ' ? (char) (c - 'ァ' + 'ぁ') : c);
        }
        return sb.toString();
    }

    /** 購入画面を縦のリストで並べるショップか */
    public static boolean isListLayout() {
        return listLayout;
    }

    public static ShopTheme getTheme() {
        return theme;
    }
}
