package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.ShopDataSyncPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.server.ServerLifecycleHooks;

import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

public class ServerShopData {
    private static final int MAX_SLOTS = Main.TotalSlots;
    private final String shopName;
    private final ShopData[] shopItems;
    /** プレイヤーごとの購入回数（UUID → スロット番号 → 回数）。購入上限の判定に使う */
    private final Map<UUID, Map<Integer, Integer>> purchases = new HashMap<>();
    /** 全員共通の在庫の残り（スロット番号 → 残り回数）と、最後に満タンにした時刻（ミリ秒） */
    private final Map<Integer, Integer> stockLeft = new HashMap<>();
    private final Map<Integer, Long> stockFilledAt = new HashMap<>();
    public static final int MAX_PAGE_NAME = 16;
    /** ページの名前（カテゴリ）。ページ番号（0から）→ 名前 */
    private CompoundTag pageNames = new CompoundTag();
    /** 店番のセリフ（場面 → セリフの一覧）。空の場面はコードにある既定のセリフを使う */
    private CompoundTag keeperLines = new CompoundTag();
    /** ショップ画面の見た目（ShopTheme の id） */
    private String theme = ShopTheme.DEFAULT.getId();
    /** 購入画面の商品の並べ方（true = 縦のリスト、false = マス目） */
    private boolean listLayout = false;
    /** お客さんに見せる名前（入力したまま。色は &6 の形。空ならショップ名をそのまま見せる） */
    private String displayName = "";
    public static final int MAX_DISPLAY_NAME = 40;
    private Path shopDataPath;
    private boolean isInitialized = false;

    public ServerShopData(String shopName) {
        this.shopName = shopName;
        this.shopItems = new ShopData[MAX_SLOTS];
    }

    public void initialize(MinecraftServer server) {
        Path worldPath = server.getWorldPath(LevelResource.ROOT);
        this.shopDataPath = worldPath.resolve("data").resolve("VillageShop").resolve(shopName + ".dat");
        load();
        isInitialized = true;
    }

    public void load() {
        if (shopDataPath == null) {
            Main.LOGGER.warn("Shop data path not set for: {}", shopName);
            return;
        }

        Arrays.fill(shopItems, null);
        purchases.clear();
        stockLeft.clear();
        stockFilledAt.clear();
        keeperLines = new CompoundTag();
        pageNames = new CompoundTag();
        theme = ShopTheme.DEFAULT.getId();
        listLayout = false;
        displayName = "";

        try {
            if (Files.exists(shopDataPath)) {
                byte[] data = Files.readAllBytes(shopDataPath);
                CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(data));
                ListTag items = root.getList("items", Tag.TAG_COMPOUND);

                for (int i = 0; i < items.size(); i++) {
                    CompoundTag itemTag = items.getCompound(i);
                    ShopData shopData = ShopData.fromNbt(itemTag);
                    int slot = shopData.getSlotNo();

                    if (slot >= 0 && slot < MAX_SLOTS) {
                        shopItems[slot] = shopData;
                    }
                }

                readPurchases(root.getCompound("purchases"));
                if (root.contains("theme")) theme = ShopTheme.byId(root.getString("theme")).getId();
                listLayout = root.getBoolean("listLayout");
                displayName = root.getString("displayName");
                readStock(root.getCompound("stock"));
                keeperLines = root.getCompound("keeperLines").copy();
                pageNames = root.getCompound("pageNames").copy();

                int loadedCount = (int) Arrays.stream(shopItems).filter(Objects::nonNull).count();
                Main.LOGGER.info("Loaded {} items for shop: {} ({} slots)", loadedCount, shopName, MAX_SLOTS);
            } else {
                Main.LOGGER.info("Shop data file not found, creating new: {}", shopName);
                save();
            }
        } catch (IOException e) {
            Main.LOGGER.error("Failed to load shop data: {}", shopName, e);
        }
    }

    public void save() {
        if (shopDataPath == null) {
            Main.LOGGER.warn("Cannot save shop {}: path not set", shopName);
            return;
        }

        try {
            Path directory = shopDataPath.getParent();
            if (!Files.exists(directory)) {
                Files.createDirectories(directory);
            }

            CompoundTag root = new CompoundTag();
            root.put("items", itemsTag());
            root.put("purchases", purchasesTag());
            root.putString("theme", theme);
            root.putBoolean("listLayout", listLayout);
            root.putString("displayName", displayName);
            root.put("stock", stockTag());
            root.put("keeperLines", keeperLines.copy());
            root.put("pageNames", pageNames.copy());
            root.putInt("maxSlots", MAX_SLOTS);
            root.putString("shopName", shopName);
            root.putInt("version", 2);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            NbtIo.writeCompressed(root, baos);
            Files.write(shopDataPath, baos.toByteArray());

            Main.LOGGER.debug("Saved {} items for shop: {}", getShopItemCount(), shopName);
        } catch (IOException e) {
            Main.LOGGER.error("Failed to save shop data: {}", shopName, e);
        }
    }

    private ListTag itemsTag() {
        ListTag items = new ListTag();
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (shopItems[i] != null) {
                items.add(shopItems[i].toNbt());
            }
        }
        return items;
    }

    // ===== 購入回数 =====

    private void readPurchases(CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            UUID uuid;
            try {
                uuid = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            CompoundTag slots = tag.getCompound(key);
            Map<Integer, Integer> map = new HashMap<>();
            for (String slotKey : slots.getAllKeys()) {
                try {
                    int count = slots.getInt(slotKey);
                    if (count > 0) map.put(Integer.parseInt(slotKey), count);
                } catch (NumberFormatException ignored) {
                }
            }
            if (!map.isEmpty()) purchases.put(uuid, map);
        }
    }

    private CompoundTag purchasesTag() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<UUID, Map<Integer, Integer>> e : purchases.entrySet()) {
            CompoundTag slots = new CompoundTag();
            e.getValue().forEach((slot, count) -> slots.putInt(String.valueOf(slot), count));
            if (!slots.isEmpty()) tag.put(e.getKey().toString(), slots);
        }
        return tag;
    }

    /** このプレイヤーがスロットの商品を何回買ったか */
    public int getPurchased(UUID player, int slot) {
        Map<Integer, Integer> map = purchases.get(player);
        return map == null ? 0 : map.getOrDefault(slot, 0);
    }

    public void addPurchased(UUID player, int slot, int times) {
        if (times <= 0) return;
        purchases.computeIfAbsent(player, k -> new HashMap<>()).merge(slot, times, Integer::sum);
        if (isInitialized) save();
    }

    /** スロットの購入回数をリセット（player が null なら全員分）。リセットした人数を返す */
    public int resetPurchased(int slot, UUID player) {
        int count = 0;
        for (Map.Entry<UUID, Map<Integer, Integer>> e : purchases.entrySet()) {
            if (player != null && !player.equals(e.getKey())) continue;
            if (e.getValue().remove(slot) != null) count++;
        }
        purchases.values().removeIf(Map::isEmpty);
        if (count > 0 && isInitialized) save();
        return count;
    }

    private void clearPurchasedSlot(int slot) {
        for (Map<Integer, Integer> map : purchases.values()) map.remove(slot);
        purchases.values().removeIf(Map::isEmpty);
    }

    // スロットにアイテムを設定（nullで空欄）
    public void setShopItem(int slot, ShopData shopData) {
        if (slot < 0 || slot >= MAX_SLOTS) {
            Main.LOGGER.warn("Invalid slot: {} for shop {} (must be 0-{})", slot, shopName, MAX_SLOTS - 1);
            return;
        }

        // 商品が変わった（削除・別のアイテム）ときは、そのスロットの購入回数と在庫をリセットする
        ShopData old = shopItems[slot];
        if (old != null && (shopData == null || !ItemStack.isSameItemSameTags(old.getBaseItem(), shopData.getBaseItem()))) {
            clearPurchasedSlot(slot);
            stockLeft.remove(slot);
            stockFilledAt.remove(slot);
        }
        // 在庫の数・補充の間隔を変えたときは満タンからやり直す
        if (old != null && shopData != null
                && (old.getStock() != shopData.getStock() || old.getRestockMinutes() != shopData.getRestockMinutes())) {
            stockLeft.remove(slot);
            stockFilledAt.remove(slot);
        }

        shopItems[slot] = shopData;
        if (isInitialized) {
            save();
        }
    }

    // ===== コピー・書き出し・読み込み =====

    /** ショップの中身（商品・見た目・店番のセリフ）。購入回数・在庫の残りは含まない */
    public CompoundTag exportTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putString("shopName", shopName);
        tag.put("items", itemsTag());
        tag.putString("theme", theme);
        tag.putBoolean("listLayout", listLayout);
        tag.putString("displayName", displayName);
        tag.put("keeperLines", keeperLines.copy());
        tag.put("pageNames", pageNames.copy());
        return tag;
    }

    /** exportTag の中身で置き換える（購入回数・在庫はリセット） */
    public void importTag(CompoundTag tag) {
        Arrays.fill(shopItems, null);
        purchases.clear();
        stockLeft.clear();
        stockFilledAt.clear();
        ListTag items = tag.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ShopData d = ShopData.fromNbt(items.getCompound(i));
            if (d.getSlotNo() >= 0 && d.getSlotNo() < MAX_SLOTS) shopItems[d.getSlotNo()] = d;
        }
        theme = ShopTheme.byId(tag.getString("theme")).getId();
        listLayout = tag.getBoolean("listLayout");
        displayName = tag.getString("displayName");
        keeperLines = tag.getCompound("keeperLines").copy();
        pageNames = tag.getCompound("pageNames").copy();
        if (isInitialized) save();
    }

    /** 2つのスロットを入れ替える（商品・購入回数・在庫ごと） */
    public void swapSlots(int a, int b) {
        if (a == b || a < 0 || b < 0 || a >= MAX_SLOTS || b >= MAX_SLOTS) return;
        ShopData da = shopItems[a], db = shopItems[b];
        shopItems[a] = db == null ? null : db.withSlot(a);
        shopItems[b] = da == null ? null : da.withSlot(b);
        for (Map<Integer, Integer> map : purchases.values()) swapKeys(map, a, b);
        swapKeys(stockLeft, a, b);
        swapKeys(stockFilledAt, a, b);
        if (isInitialized) save();
    }

    private static <V> void swapKeys(Map<Integer, V> map, int a, int b) {
        V va = map.remove(a), vb = map.remove(b);
        if (vb != null) map.put(a, vb);
        if (va != null) map.put(b, va);
    }

    public ShopData[] getAllShopItems() {
        return Arrays.copyOf(shopItems, MAX_SLOTS);
    }

    public Optional<ShopData> getShopItem(int slot) {
        if (slot < 0 || slot >= MAX_SLOTS) {
            return Optional.empty();
        }
        return Optional.ofNullable(shopItems[slot]);
    }

    /** 空きスロット番号（無ければ -1） */
    public int findEmptySlot() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (shopItems[i] == null) return i;
        }
        return -1;
    }

    public void clearShop() {
        Arrays.fill(shopItems, null);
        purchases.clear();
        stockLeft.clear();
        stockFilledAt.clear();
        if (isInitialized) {
            save();
        }
    }

    public void removeShopItem(int slot) {
        setShopItem(slot, null);
    }

    // ===== 全員共通の在庫 =====

    /** 在庫の残り（在庫なしの商品は Integer.MAX_VALUE）。補充の時間が来ていたら満タンに戻す */
    public int getStockLeft(int slot) {
        ShopData data = slot >= 0 && slot < MAX_SLOTS ? shopItems[slot] : null;
        if (data == null || !data.hasStock()) return Integer.MAX_VALUE;
        long now = System.currentTimeMillis();
        if (!stockLeft.containsKey(slot)) {
            stockLeft.put(slot, data.getStock());
            stockFilledAt.put(slot, now);
        } else if (data.getRestockMinutes() > 0) {
            long interval = data.getRestockMinutes() * 60_000L;
            long filled = stockFilledAt.getOrDefault(slot, now);
            if (now - filled >= interval) {
                stockLeft.put(slot, data.getStock());
                // 補充の時刻は間隔ごとにそろえる（遅れて開いても次の補充がずれない）
                stockFilledAt.put(slot, filled + (now - filled) / interval * interval);
                if (isInitialized) save();
            }
        }
        return stockLeft.get(slot);
    }

    /** 次に補充されるまでのミリ秒（補充しない・在庫なしなら -1） */
    public long getMillisToRestock(int slot) {
        ShopData data = slot >= 0 && slot < MAX_SLOTS ? shopItems[slot] : null;
        if (data == null || !data.hasStock() || data.getRestockMinutes() <= 0) return -1;
        getStockLeft(slot);
        long next = stockFilledAt.getOrDefault(slot, System.currentTimeMillis()) + data.getRestockMinutes() * 60_000L;
        return Math.max(0, next - System.currentTimeMillis());
    }

    public void useStock(int slot, int times) {
        if (times <= 0) return;
        ShopData data = shopItems[slot];
        if (data == null || !data.hasStock()) return;
        stockLeft.put(slot, Math.max(0, getStockLeft(slot) - times));
        if (isInitialized) save();
    }

    /** 在庫を今すぐ満タンにする */
    public void restock(int slot) {
        stockLeft.remove(slot);
        stockFilledAt.remove(slot);
        getStockLeft(slot);
        if (isInitialized) save();
    }

    private void readStock(CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            try {
                int slot = Integer.parseInt(key);
                CompoundTag e = tag.getCompound(key);
                stockLeft.put(slot, e.getInt("left"));
                stockFilledAt.put(slot, e.getLong("filled"));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private CompoundTag stockTag() {
        CompoundTag tag = new CompoundTag();
        for (Map.Entry<Integer, Integer> e : stockLeft.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("left", e.getValue());
            t.putLong("filled", stockFilledAt.getOrDefault(e.getKey(), 0L));
            tag.put(String.valueOf(e.getKey()), t);
        }
        return tag;
    }

    // ===== ページの名前（カテゴリ） =====

    public void setPageName(int page, String name) {
        if (page < 0 || page >= Main.MaxPages) return;
        String n = name == null ? "" : name.strip();
        if (n.length() > MAX_PAGE_NAME) n = n.substring(0, MAX_PAGE_NAME);
        if (n.isEmpty()) pageNames.remove(String.valueOf(page));
        else pageNames.putString(String.valueOf(page), n);
        if (isInitialized) save();
    }

    public String getPageName(int page) {
        return pageNames.getString(String.valueOf(page));
    }

    // ===== 店番のセリフ =====

    public CompoundTag getKeeperLines() {
        return keeperLines.copy();
    }

    public void setKeeperLines(CompoundTag lines) {
        this.keeperLines = lines == null ? new CompoundTag() : lines.copy();
        if (isInitialized) save();
    }

    /** データ本体（スコア情報なし）。エディタ用 */
    public CompoundTag getDataTag() {
        CompoundTag syncData = new CompoundTag();
        syncData.put("items", itemsTag());
        syncData.putString("shopName", shopName);
        syncData.putString("theme", theme);
        syncData.putBoolean("listLayout", listLayout);
        syncData.putString("displayName", displayName);
        syncData.put("keeperLines", keeperLines.copy());
        syncData.put("pageNames", pageNames.copy());
        syncData.putInt("maxSlots", MAX_SLOTS);
        return syncData;
    }

    /**
     * プレイヤー向けのデータ。
     * スコアボードはクライアントに全部は同期されないので、
     * このショップで使うスコアの現在値をスナップショットとして同梱する。
     */
    public CompoundTag getDataTagFor(ServerPlayer player) {
        CompoundTag tag = getDataTag();
        CompoundTag scores = new CompoundTag();
        ScoreProvider provider = ScoreProvider.server();

        for (ShopData data : shopItems) {
            if (data == null) continue;
            for (ShopCost cost : data.getCosts()) {
                if (!cost.getType().isScore()) continue;
                String key = cost.getScoreKey();
                if (scores.contains(key)) continue;
                OptionalInt value = provider.getScore(cost, player);
                if (value.isPresent()) {
                    scores.putInt(key, value.getAsInt());
                }
            }
        }
        tag.put("scores", scores);

        // コマンドの中身はお客さんに送らない
        ListTag items = tag.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) ShopExtras.hideCommands(items.getCompound(i));

        // 購入条件を満たしていない商品と、その理由
        CompoundTag locked = new CompoundTag();
        for (ShopData data : shopItems) {
            if (data == null) continue;
            net.minecraft.network.chat.Component why = ShopExtrasService.lockReason(player, data);
            if (why != null) locked.putString(String.valueOf(data.getSlotNo()), net.minecraft.network.chat.Component.Serializer.toJson(why));
        }
        tag.put("locked", locked);

        // このプレイヤーの購入回数（上限のある商品だけ）
        CompoundTag purchased = new CompoundTag();
        for (ShopData data : shopItems) {
            if (data == null || !data.hasLimit()) continue;
            int count = getPurchased(player.getUUID(), data.getSlotNo());
            if (count > 0) purchased.putInt(String.valueOf(data.getSlotNo()), count);
        }
        tag.put("purchased", purchased);

        // 全員共通の在庫の残りと、次の補充までの時間
        CompoundTag stock = new CompoundTag();
        for (ShopData data : shopItems) {
            if (data == null || !data.hasStock()) continue;
            CompoundTag t = new CompoundTag();
            t.putInt("left", getStockLeft(data.getSlotNo()));
            t.putLong("restockIn", getMillisToRestock(data.getSlotNo()));
            stock.put(String.valueOf(data.getSlotNo()), t);
        }
        tag.put("stock", stock);
        tag.putBoolean("canEdit", ShopEditorService.canEdit(player));
        return tag;
    }

    public void syncToPlayer(ServerPlayer player) {
        NetworkHandler.sendToPlayer(new ShopDataSyncPacket(getDataTagFor(player)), player);
    }

    public void syncToAllPlayers() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                syncToPlayer(player);
            }
        }
    }

    /** 入力したままの表示名（編集用。付いていなければ空） */
    public String getDisplayName() {
        return displayName;
    }

    /** お客さんに見せる名前（色付き。表示名がなければショップ名） */
    public String getShownName() {
        return shownName(displayName, shopName);
    }

    public void setDisplayName(String name) {
        String n = name == null ? "" : name.strip();
        this.displayName = n.length() > MAX_DISPLAY_NAME ? n.substring(0, MAX_DISPLAY_NAME) : n;
        if (isInitialized) save();
    }

    /** 表示名の &6 などを色に変える（「&」そのものは「&&」と書く）。色だけで文字がなければ、ショップ名を見せる */
    public static String shownName(String displayName, String shopName) {
        StringBuilder sb = new StringBuilder();
        boolean text = false;
        for (int i = 0; i < displayName.length(); i++) {
            char c = displayName.charAt(i), next = i + 1 < displayName.length() ? displayName.charAt(i + 1) : 0;
            if (c == '&' && next == '&') {
                i++;
            } else if (c == '&' && next != 0 && net.minecraft.ChatFormatting.getByCode(next) != null) {
                sb.append(net.minecraft.ChatFormatting.PREFIX_CODE).append(next);
                i++;
                continue;
            }
            sb.append(c);
            text |= !Character.isWhitespace(c);
        }
        return text ? sb.toString() : shopName;
    }

    public boolean isListLayout() {
        return listLayout;
    }

    public void setListLayout(boolean list) {
        this.listLayout = list;
        if (isInitialized) save();
    }

    public ShopTheme getTheme() {
        return ShopTheme.byId(theme);
    }

    public void setTheme(ShopTheme newTheme) {
        this.theme = newTheme.getId();
        if (isInitialized) save();
    }

    public String getShopName() {
        return shopName;
    }

    public int getMaxSlots() {
        return MAX_SLOTS;
    }

    public boolean isInitialized() {
        return isInitialized;
    }

    public Path getShopDataPath() {
        return shopDataPath;
    }

    public int getShopItemCount() {
        int count = 0;
        for (ShopData item : shopItems) {
            if (item != null) count++;
        }
        return count;
    }
}
