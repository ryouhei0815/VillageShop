package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.Main;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ShopDataManager {
    private static ShopDataManager instance;
    private final Map<String, ServerShopData> shops = new ConcurrentHashMap<>();
    private MinecraftServer server;
    private boolean isInitialized = false;
    private Path shopsDirectory;

    private ShopDataManager() {}

    public static ShopDataManager getInstance() {
        if (instance == null) {
            instance = new ShopDataManager();
        }
        return instance;
    }

    public void initialize(MinecraftServer server) {
        this.server = server;
        Path worldPath = server.getWorldPath(LevelResource.ROOT);
        this.shopsDirectory = worldPath.resolve("data").resolve("VillageShop");

        // ディレクトリ作成
        try {
            Files.createDirectories(shopsDirectory);
        } catch (IOException e) {
            Main.LOGGER.error("Failed to create shops directory", e);
        }

        // 既存のショップを読み込み
        loadExistingShops();



        isInitialized = true;
        Main.LOGGER.info("ShopDataManager initialized with {} shops", shops.size());
    }

    private void loadExistingShops() {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(shopsDirectory, "*.dat")) {
            for (Path path : stream) {
                String fileName = path.getFileName().toString();
                String shopName = fileName.substring(0, fileName.length() - 4); // .datを除去

                ServerShopData shop = new ServerShopData(shopName);
                shop.initialize(server);
                shops.put(shopName, shop);

                Main.LOGGER.debug("Loaded shop: {}", shopName);
            }
        } catch (IOException e) {
            Main.LOGGER.error("Failed to load existing shops", e);
        }
    }

    public ServerShopData createShop(String shopName) {
        if (shops.containsKey(shopName)) {
            Main.LOGGER.warn("Shop already exists: {}", shopName);
            return shops.get(shopName);
        }

        ServerShopData shop = new ServerShopData(shopName);
        shop.initialize(server);
        shops.put(shopName, shop);

        Main.LOGGER.info("Created new shop: {}", shopName);
        return shop;
    }

    public Optional<ServerShopData> getShop(String shopName) {
        return Optional.ofNullable(shops.get(shopName));
    }

    public ServerShopData getOrCreateShop(String shopName) {
        return shops.computeIfAbsent(shopName, name -> {
            ServerShopData shop = new ServerShopData(name);
            shop.initialize(server);
            return shop;
        });
    }

    public boolean deleteShop(String shopName) {
        ServerShopData shop = shops.remove(shopName);
        if (shop != null) {
            try {
                Path shopPath = shop.getShopDataPath();
                if (Files.exists(shopPath)) {
                    Files.delete(shopPath);
                }
                Main.LOGGER.info("Deleted shop: {}", shopName);
                return true;
            } catch (IOException e) {
                Main.LOGGER.error("Failed to delete shop file: {}", shopName, e);
                shops.put(shopName, shop); // 失敗した場合は戻す
                return false;
            }
        }
        return false;
    }

    public List<String> getAllShopNames() {
        return new ArrayList<>(shops.keySet());
    }

    public Map<String, ServerShopData> getAllShops() {
        return new HashMap<>(shops);
    }

    public boolean shopExists(String shopName) {
        return shops.containsKey(shopName);
    }

    public void saveAllShops() {
        for (ServerShopData shop : shops.values()) {
            shop.save();
        }
    }



    // サーバー停止時に全ショップを保存
    public void onServerStopping() {
        saveAllShops();
        Main.LOGGER.info("Saved all shops on server shutdown");
    }

    public boolean isInitialized() {
        return isInitialized;
    }

    public int getShopCount() {
        return shops.size();
    }
}
