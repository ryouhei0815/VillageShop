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
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

public class ServerShopData {
    private static final int MAX_SLOTS = Main.TotalSlots;
    private final String shopName;
    private final ShopData[] shopItems;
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

    // スロットにアイテムを設定（nullで空欄）
    public void setShopItem(int slot, ShopData shopData) {
        if (slot < 0 || slot >= MAX_SLOTS) {
            Main.LOGGER.warn("Invalid slot: {} for shop {} (must be 0-{})", slot, shopName, MAX_SLOTS - 1);
            return;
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
