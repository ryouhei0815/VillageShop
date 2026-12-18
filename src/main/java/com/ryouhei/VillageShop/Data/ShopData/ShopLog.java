package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.Main;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 購入・買い取りの記録。
 * <ワールド>/data/VillageShop/logs/<ショップ名>.log に 1行1件で追記する（タブ区切り）:
 * 日時  種類(購入/売却)  プレイヤー名  UUID  スロット  アイテム×個数  支払い/受け取り
 */
public final class ShopLog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ShopLog() {}

    private static Path file(MinecraftServer server, String shopName) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("VillageShop").resolve("logs").resolve(shopName + ".log");
    }

    public static void add(ServerPlayer player, String shopName, String kind, int slot, String item, String price) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        String line = String.join("\t", LocalDateTime.now().format(TIME), kind, player.getGameProfile().getName(),
                player.getStringUUID(), String.valueOf(slot), item, price) + System.lineSeparator();
        Path path = file(server, shopName);
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Main.LOGGER.error("Failed to write shop log: {}", shopName, e);
        }
    }

    /** 集計の結果 */
    public record Stats(int buys, int sells, int players, List<Map.Entry<String, Integer>> topBought,
                        List<Map.Entry<String, Integer>> topSold, List<Map.Entry<String, Integer>> topPlayers) {}

    /**
     * 記録を集計する。days = 0 なら全期間、1 なら今日、7 なら直近7日。
     * アイテムは「名前×個数」の個数を足し合わせる
     */
    public static Stats stats(MinecraftServer server, String shopName, int days) {
        Map<String, Integer> bought = new java.util.HashMap<>(), sold = new java.util.HashMap<>(), players = new java.util.HashMap<>();
        int buys = 0, sells = 0;
        Path path = file(server, shopName);
        LocalDateTime from = days <= 0 ? null : java.time.LocalDate.now().minusDays(days - 1L).atStartOfDay();
        if (Files.exists(path)) {
            try {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    String[] c = line.split("\t");
                    if (c.length < 7) continue;
                    if (from != null) {
                        try {
                            if (LocalDateTime.parse(c[0], TIME).isBefore(from)) continue;
                        } catch (Exception e) {
                            continue;
                        }
                    }
                    int x = c[5].lastIndexOf('×');
                    String item = x > 0 ? c[5].substring(0, x) : c[5];
                    int qty = 1;
                    try {
                        qty = x > 0 ? Integer.parseInt(c[5].substring(x + 1)) : 1;
                    } catch (NumberFormatException ignored) {
                    }
                    if (c[1].equals("売却")) {
                        sells++;
                        sold.merge(item, qty, Integer::sum);
                    } else {
                        buys++;
                        bought.merge(item, qty, Integer::sum);
                    }
                    players.merge(c[2], 1, Integer::sum);
                }
            } catch (IOException e) {
                Main.LOGGER.error("Failed to read shop log: {}", shopName, e);
            }
        }
        return new Stats(buys, sells, players.size(), top(bought), top(sold), top(players));
    }

    private static List<Map.Entry<String, Integer>> top(Map<String, Integer> map) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        return list.subList(0, Math.min(5, list.size()));
    }

    /** 新しい順に最大 count 件（playerName を指定するとその人だけ） */
    public static List<String[]> recent(MinecraftServer server, String shopName, int count, String playerName) {
        List<String[]> result = new ArrayList<>();
        Path path = file(server, shopName);
        if (!Files.exists(path)) return result;
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (int i = lines.size() - 1; i >= 0 && result.size() < count; i--) {
                String[] cols = lines.get(i).split("\t");
                if (cols.length < 7) continue;
                if (playerName != null && !cols[2].equalsIgnoreCase(playerName)) continue;
                result.add(cols);
            }
        } catch (IOException e) {
            Main.LOGGER.error("Failed to read shop log: {}", shopName, e);
        }
        return result;
    }
}
