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
    /** ショップ画面の見た目（ShopTheme の id） */
    private String theme = ShopTheme.DEFAULT.getId();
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
        theme = ShopTheme.DEFAULT.getId();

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

        // 商品が変わった（削除・別のアイテム）ときは、そのスロットの購入回数をリセットする
        ShopData old = shopItems[slot];
        if (old != null && (shopData == null || !ItemStack.isSameItemSameTags(old.getBaseItem(), shopData.getBaseItem()))) {
            clearPurchasedSlot(slot);
        }

        shopItems[slot] = shopData;
        if (isInitialized) {
            save();
        }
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
        if (isInitialized) {
            save();
        }
    }

    public void removeShopItem(int slot) {
        setShopItem(slot, null);
    }

    /** データ本体（スコア情報なし）。エディタ用 */
    public CompoundTag getDataTag() {
        CompoundTag syncData = new CompoundTag();
        syncData.put("items", itemsTag());
        syncData.putString("shopName", shopName);
        syncData.putString("theme", theme);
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

        // このプレイヤーの購入回数（上限のある商品だけ）
        CompoundTag purchased = new CompoundTag();
        for (ShopData data : shopItems) {
            if (data == null || !data.hasLimit()) continue;
            int count = getPurchased(player.getUUID(), data.getSlotNo());
            if (count > 0) purchased.putInt(String.valueOf(data.getSlotNo()), count);
        }
        tag.put("purchased", purchased);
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
