package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.PurchaseResultPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;

import java.util.List;
import java.util.Optional;

/** サーバー側の購入処理 */
public class ShopTransaction {

    /** 「買えるだけ購入」を表す回数 */
    public static final int BUY_MAX = -1;
    /** 1回のリクエストで行う取引回数の上限 */
    public static final int MAX_TIMES = 2304; // 36スロット × 64
    /** コマンドの商品を1回のリクエストで買える回数 */
    public static final int MAX_COMMAND_TIMES = 64;

    public static void purchase(ServerPlayer player, String shopName, int slotIndex) {
        purchase(player, shopName, slotIndex, 1);
    }

    /**
     * 取引を times 回行う（BUY_MAX なら払える限り）。
     * 途中で払えなくなったらそこで止める。
     * 買えるだけ購入のときは、インベントリに入りきらなくなった時点でも止める。
     */
    public static void purchase(ServerPlayer player, String shopName, int slotIndex, int times) {
        Optional<ServerShopData> shopOpt = ShopDataManager.getInstance().getShop(shopName);
        if (shopOpt.isEmpty()) {
            player.sendSystemMessage(Component.literal("ショップが見つかりません").withStyle(ChatFormatting.RED));
            return;
        }
        ServerShopData shop = shopOpt.get();

        Optional<ShopData> shopDataOpt = shop.getShopItem(slotIndex);
        if (shopDataOpt.isEmpty() || !shopDataOpt.get().isSellable()) {
            player.sendSystemMessage(Component.literal("無効なアイテムです").withStyle(ChatFormatting.RED));
            return;
        }
        if (!shopDataOpt.get().canBuy()) {
            player.sendSystemMessage(Component.literal("この商品は売却専用です").withStyle(ChatFormatting.RED));
            fail(player);
            return;
        }
        // 購入条件（進捗・タグ）
        Component locked = ShopExtrasService.lockReason(player, shopDataOpt.get());
        if (locked != null) {
            player.sendSystemMessage(Component.literal("まだ買えません: ").append(locked).withStyle(ChatFormatting.RED));
            fail(player);
            shop.syncToPlayer(player);
            return;
        }
        // 村の英雄のセール対象なら、そのプレイヤーの値引き後の価格で取引する
        ShopData shopData = shopDataOpt.get().forPlayer(player);
        int discount = shopDataOpt.get().discountPercent(player);

        boolean command = shopData.isCommandProduct();   // アイテムは渡さず、コマンドを動かす
        int maxTimes = command ? MAX_COMMAND_TIMES : MAX_TIMES;
        boolean buyMax = times == BUY_MAX;
        int requested = buyMax ? maxTimes : Math.max(1, Math.min(times, maxTimes));

        // 1人あたりの購入上限
        int remaining = shopData.getRemaining(shop.getPurchased(player.getUUID(), slotIndex));
        if (remaining <= 0) {
            player.sendSystemMessage(Component.literal("この商品は購入上限（" + shopData.getLimit() + "回）に達しています").withStyle(ChatFormatting.RED));
            fail(player);
            shop.syncToPlayer(player);
            return;
        }
        // 全員共通の在庫
        int stockLeft = shop.getStockLeft(slotIndex);
        if (stockLeft <= 0) {
            long ms = shop.getMillisToRestock(slotIndex);
            player.sendSystemMessage(Component.literal("この商品は売り切れです"
                    + (ms >= 0 ? "（次の補充まで " + formatDuration(ms) + "）" : "")).withStyle(ChatFormatting.RED));
            fail(player);
            shop.syncToPlayer(player);
            return;
        }
        int limit = Math.min(requested, Math.min(remaining, stockLeft));
        boolean cappedByLimit = remaining < requested && remaining <= stockLeft;
        boolean cappedByStock = stockLeft < requested && stockLeft < remaining;
        ScoreProvider scores = ScoreProvider.server();

        int bought = 0;
        boolean inventoryFull = false;
        while (bought < limit) {
            if (buyMax && !command && !canFit(player, shopData.getBaseItem(), shopData.getSellCount())) {
                inventoryFull = true;
                break;
            }
            List<ShopCost> payment = shopData.selectPayment(player, scores);
            if (payment == null) break;

            ItemWallet wallet = shopData.newWallet(player);
            if (!wallet.pay(payment)) break;
            wallet.commit();
            player.getInventory().setChanged();
            for (ShopCost cost : payment) {
                consumeScore(player, cost);
            }
            if (!command) giveItem(player, shopData.getBaseItem(), shopData.getSellCount());
            bought++;
        }

        shop.addPurchased(player.getUUID(), slotIndex, shopData.hasLimit() ? bought : 0);
        shop.useStock(slotIndex, bought);

        if (bought == 0) {
            if (inventoryFull) {
                player.sendSystemMessage(Component.literal("インベントリに空きがありません").withStyle(ChatFormatting.RED));
            } else {
                sendNotEnough(player, shopData);
            }
            fail(player);
            shop.syncToPlayer(player);
            return;
        }

        playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1f);
        NetworkHandler.sendToPlayer(new PurchaseResultPacket(true), player);

        String itemName = shopData.getBaseItem().getHoverName().getString();
        int total = bought * shopData.getSellCount();
        ShopLog.add(player, shopName, "購入", slotIndex, itemName + "×" + total, bought + "回 " + shopData.getCurrencyInfo());
        player.sendSystemMessage(Component.literal("購入完了: " + itemName + (command ? "" : " × " + total)
                + (bought > 1 ? " (" + bought + "回)" : "")
                + (discount > 0 ? "（村の英雄の割引 " + discount + "%）" : "")).withStyle(ChatFormatting.GREEN));

        if (cappedByStock && bought == limit) {
            player.sendSystemMessage(Component.literal("在庫がなくなったため " + bought + " 回で終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (cappedByLimit && bought == limit) {
            player.sendSystemMessage(Component.literal("購入上限（" + shopData.getLimit() + "回）に達したため " + bought + " 回で終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (!buyMax && bought < limit) {
            player.sendSystemMessage(Component.literal("支払いが足りないため " + bought + "/" + limit + " 回で終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (buyMax && inventoryFull) {
            player.sendSystemMessage(Component.literal("インベントリがいっぱいになったため終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        }

        // コマンドは支払いと記録がすべて終わってから動かす（テレポートなどで途中の状態が変わらないように）
        if (command) ShopExtrasService.runCommands(player, shopName, shopData, bought);

        // スコア・購入回数の表示を更新するため再同期（全員共通の在庫が減ったときは、開いている全員に）
        if (shopData.hasStock()) shop.syncToAllPlayers();
        else shop.syncToPlayer(player);
    }

    // ===== 買い取り =====

    /**
     * 買い取り：販売アイテム（販売数ぶん）を times 回売って、コスト × 買い取り率 を受け取る。
     * times が BUY_MAX なら持っている分だけ売る。
     */
    public static void sell(ServerPlayer player, String shopName, int slotIndex, int times) {
        Optional<ServerShopData> shopOpt = ShopDataManager.getInstance().getShop(shopName);
        if (shopOpt.isEmpty()) return;
        ServerShopData shop = shopOpt.get();
        Optional<ShopData> dataOpt = shop.getShopItem(slotIndex);
        if (dataOpt.isEmpty() || !dataOpt.get().canBuyBack()) {
            player.sendSystemMessage(Component.literal("この商品は買い取りしていません").withStyle(ChatFormatting.RED));
            fail(player);
            return;
        }
        ShopData data = dataOpt.get();
        List<ShopCost> rewards = data.getBuybackRewards();
        ItemStack base = data.getBaseItem();
        int per = data.getSellCount();
        int possible = ShopData.countItem(player, base) / per;
        int count = times == BUY_MAX ? possible : Math.min(possible, Math.max(1, Math.min(times, MAX_TIMES)));
        if (count <= 0) {
            player.sendSystemMessage(Component.literal(base.getHoverName().getString() + " を " + per + " 個持っていません").withStyle(ChatFormatting.RED));
            fail(player);
            return;
        }

        if (!canReceive(player, rewards)) {
            player.sendSystemMessage(Component.literal("代金のスコアを受け取れないため、売れません（チームに入っていない、など）").withStyle(ChatFormatting.RED));
            fail(player);
            return;
        }

        consumeItem(player, base, per * count);
        List<ShopCost> got = new java.util.ArrayList<>();
        for (ShopCost reward : rewards) giveReward(player, reward, count, got);

        playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
        NetworkHandler.sendToPlayer(new PurchaseResultPacket(true), player);
        String itemName = base.getHoverName().getString();
        String gotText = describe(got);
        player.sendSystemMessage(Component.literal("買い取り: " + itemName + " × " + (per * count) + " → " + gotText).withStyle(ChatFormatting.GREEN));
        ShopLog.add(player, shopName, "売却", slotIndex, itemName + "×" + (per * count), gotText);
        shop.syncToPlayer(player);
    }

    /**
     * お店が買い取る持ち物を、まとめて全部売る。
     * 売る数は最初の持ち物から決めるので、代金としてもらった物までは売らない。代金が何ももらえない商品は売らない。
     */
    public static void sellAll(ServerPlayer player, String shopName) {
        Optional<ServerShopData> shopOpt = ShopDataManager.getInstance().getShop(shopName);
        if (shopOpt.isEmpty()) return;
        ServerShopData shop = shopOpt.get();

        // 先に、どの商品を何回売るかを全部決める（同じアイテムの商品が2つあるときは、残りを次の商品に回す）
        List<ItemStack> left = new java.util.ArrayList<>();
        for (ItemStack s : player.getInventory().items) left.add(s.copy());
        java.util.Map<ShopData, Integer> plan = new java.util.LinkedHashMap<>();
        for (int slot = 0; slot < com.ryouhei.VillageShop.Main.TotalSlots; slot++) {
            ShopData data = shop.getShopItem(slot).orElse(null);
            if (data == null || !data.canBuyBack()) continue;
            List<ShopCost> rewards = data.getBuybackRewards();
            if (rewards.isEmpty() || !canReceive(player, rewards)) continue;
            ItemStack base = data.getBaseItem();
            int have = 0;
            for (ItemStack s : left) if (ItemStack.isSameItemSameTags(s, base)) have += s.getCount();
            int times = have / data.getSellCount(), take = times * data.getSellCount();
            if (times <= 0) continue;
            for (ItemStack s : left) {
                if (take <= 0) break;
                if (!ItemStack.isSameItemSameTags(s, base)) continue;
                int n = Math.min(take, s.getCount());
                s.shrink(n);
                take -= n;
            }
            plan.put(data, times);
        }
        if (plan.isEmpty()) {
            player.sendSystemMessage(Component.literal("売れる物を持っていません").withStyle(ChatFormatting.RED));
            fail(player);
            return;
        }

        // 全部引いてから、代金をまとめて渡す
        plan.forEach((data, times) -> consumeItem(player, data.getBaseItem(), data.getSellCount() * times));
        List<ShopCost> total = new java.util.ArrayList<>();
        int items = 0;
        for (var e : plan.entrySet()) {
            ShopData data = e.getKey();
            List<ShopCost> got = new java.util.ArrayList<>();
            for (ShopCost reward : data.getBuybackRewards()) giveReward(player, reward, e.getValue(), got);
            for (ShopCost g : got) merge(total, g);
            int n = data.getSellCount() * e.getValue();
            items += n;
            ShopLog.add(player, shopName, "売却", data.getSlotNo(), data.getBaseItem().getHoverName().getString() + "×" + n, describe(got));
        }
        playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.3f);
        NetworkHandler.sendToPlayer(new PurchaseResultPacket(true), player);
        player.sendSystemMessage(Component.literal("まとめて買い取り: " + plan.size() + "種類 " + items + "個 → " + describe(total)).withStyle(ChatFormatting.GREEN));
        shop.syncToPlayer(player);
    }

    /** 代金のスコアを受け取れるか（チームに入っていない・objective がないときは false） */
    private static boolean canReceive(ServerPlayer player, List<ShopCost> rewards) {
        for (ShopCost r : rewards) {
            if (r.getType().isScore() && (r.getScoreHolder(player) == null || player.getScoreboard().getObjective(r.getObjective()) == null)) return false;
        }
        return true;
    }

    /** 代金を times 回ぶん渡して、渡した物を got に足す */
    private static void giveReward(ServerPlayer player, ShopCost reward, int times, List<ShopCost> got) {
        int amount = (int) Math.min(Integer.MAX_VALUE, (long) reward.getAmount() * times);
        if (reward.getType() == ShopCost.Type.ITEM) {
            giveItem(player, reward.getItem(), amount);
        } else {
            Objective objective = player.getScoreboard().getObjective(reward.getObjective());
            Score score = player.getScoreboard().getOrCreatePlayerScore(reward.getScoreHolder(player), objective);
            score.setScore(score.getScore() + amount);
        }
        merge(got, reward.withAmount(amount));
    }

    /** 同じ種類の代金は1つにまとめる */
    private static void merge(List<ShopCost> list, ShopCost add) {
        for (int i = 0; i < list.size(); i++) {
            ShopCost c = list.get(i);
            if (c.getType() == add.getType() && c.getObjective().equals(add.getObjective()) && ItemStack.isSameItemSameTags(c.getItem(), add.getItem())) {
                list.set(i, c.withAmount(c.getAmount() + add.getAmount()));
                return;
            }
        }
        list.add(add);
    }

    private static String describe(List<ShopCost> got) {
        return got.isEmpty() ? "なし" : got.stream().map(ShopCost::getDescription).collect(java.util.stream.Collectors.joining(" + "));
    }

    /** 失敗したとき：断りの音を鳴らして、クライアントに伝える（店番が首を振る） */
    private static void fail(ServerPlayer player) {
        playSound(player, SoundEvents.VILLAGER_NO, 0.5f, 1f);
        NetworkHandler.sendToPlayer(new PurchaseResultPacket(false), player);
    }

    private static void playSound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        Holder<SoundEvent> holder = Holder.direct(sound);
        player.connection.send(new ClientboundSoundPacket(holder, SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), volume, pitch, 1));
    }

    /** 「3分20秒」のような表示 */
    public static String formatDuration(long ms) {
        long sec = Math.max(0, (ms + 999) / 1000);
        long h = sec / 3600, m = sec % 3600 / 60, s = sec % 60;
        if (h > 0) return h + "時間" + m + "分";
        if (m > 0) return m + "分" + s + "秒";
        return s + "秒";
    }

    private static void sendNotEnough(ServerPlayer player, ShopData shopData) {
        player.sendSystemMessage(Component.literal(shopData.getCurrencyInfo() + " が足りません！").withStyle(ChatFormatting.RED));
        for (ShopCost cost : shopData.getCosts()) {
            if (cost.getType() == ShopCost.Type.SCORE_TEAM && cost.getScoreHolder(player) == null) {
                player.sendSystemMessage(Component.literal("※チームに所属していないためチームスコアで支払えません").withStyle(ChatFormatting.GRAY));
                break;
            }
        }
    }

    /** メインインベントリに base を count 個入れる空きがあるか */
    private static boolean canFit(ServerPlayer player, ItemStack base, int count) {
        int max = Math.max(1, Math.min(base.getMaxStackSize(), 64));
        int room = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.isEmpty()) {
                room += max;
            } else if (ItemStack.isSameItemSameTags(stack, base)) {
                room += Math.max(0, max - stack.getCount());
            }
            if (room >= count) return true;
        }
        return false;
    }

    private static void consumeScore(ServerPlayer player, ShopCost cost) {
        switch (cost.getType()) {
            case ITEM -> {
                // アイテムは ItemWallet でまとめて払う
            }
            case SCORE_PLAYER, SCORE_TEAM -> {
                String holder = cost.getScoreHolder(player);
                if (holder == null) return;
                Scoreboard scoreboard = player.getScoreboard();
                Objective objective = scoreboard.getObjective(cost.getObjective());
                if (objective == null) return;
                Score score = scoreboard.getOrCreatePlayerScore(holder, objective);
                score.setScore(score.getScore() - cost.getAmount());
            }
        }
    }

    private static void consumeItem(ServerPlayer player, ItemStack key, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().items.size() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().items.get(i);
            if (ItemStack.isSameItemSameTags(stack, key)) {
                int remove = Math.min(stack.getCount(), remaining);
                stack.shrink(remove);
                remaining -= remove;
                if (stack.isEmpty()) {
                    player.getInventory().items.set(i, ItemStack.EMPTY);
                }
            }
        }
        player.getInventory().setChanged();
    }

    private static void giveItem(ServerPlayer player, ItemStack base, int count) {
        int max = Math.max(1, base.getMaxStackSize());
        int remaining = count;
        while (remaining > 0) {
            ItemStack give = base.copy();
            int n = Math.min(max, remaining);
            give.setCount(n);
            remaining -= n;
            if (!player.getInventory().add(give)) {
                player.drop(give, false);
            }
        }
    }
}
