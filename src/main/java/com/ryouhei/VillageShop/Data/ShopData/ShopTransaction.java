package com.ryouhei.VillageShop.Data.ShopData;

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
        ShopData shopData = shopDataOpt.get();

        boolean buyMax = times == BUY_MAX;
        int requested = buyMax ? MAX_TIMES : Math.max(1, Math.min(times, MAX_TIMES));

        // 1人あたりの購入上限
        int remaining = shopData.getRemaining(shop.getPurchased(player.getUUID(), slotIndex));
        if (remaining <= 0) {
            player.sendSystemMessage(Component.literal("この商品は購入上限（" + shopData.getLimit() + "回）に達しています").withStyle(ChatFormatting.RED));
            shop.syncToPlayer(player);
            return;
        }
        int limit = Math.min(requested, remaining);
        boolean cappedByLimit = limit < requested;
        ScoreProvider scores = ScoreProvider.server();

        int bought = 0;
        boolean inventoryFull = false;
        while (bought < limit) {
            if (buyMax && !canFit(player, shopData.getBaseItem(), shopData.getSellCount())) {
                inventoryFull = true;
                break;
            }
            List<ShopCost> payment = shopData.selectPayment(player, scores);
            if (payment == null) break;

            for (ShopCost cost : payment) {
                consume(player, cost);
            }
            giveItem(player, shopData.getBaseItem(), shopData.getSellCount());
            bought++;
        }

        shop.addPurchased(player.getUUID(), slotIndex, shopData.hasLimit() ? bought : 0);

        if (bought == 0) {
            if (inventoryFull) {
                player.sendSystemMessage(Component.literal("インベントリに空きがありません").withStyle(ChatFormatting.RED));
            } else {
                sendNotEnough(player, shopData);
            }
            return;
        }

        Holder<SoundEvent> holder = Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP);
        player.connection.send(new ClientboundSoundPacket(holder, SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 0.6f, 1, 1));

        String itemName = shopData.getBaseItem().getHoverName().getString();
        int total = bought * shopData.getSellCount();
        player.sendSystemMessage(Component.literal("購入完了: " + itemName + " × " + total
                + (bought > 1 ? " (" + bought + "回)" : "")).withStyle(ChatFormatting.GREEN));

        if (cappedByLimit && bought == limit) {
            player.sendSystemMessage(Component.literal("購入上限（" + shopData.getLimit() + "回）に達したため " + bought + " 回で終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (!buyMax && bought < limit) {
            player.sendSystemMessage(Component.literal("支払いが足りないため " + bought + "/" + limit + " 回で終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (buyMax && inventoryFull) {
            player.sendSystemMessage(Component.literal("インベントリがいっぱいになったため終了しました")
                    .withStyle(ChatFormatting.YELLOW));
        }

        // スコア・購入回数の表示を更新するため再同期
        shop.syncToPlayer(player);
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

    private static void consume(ServerPlayer player, ShopCost cost) {
        switch (cost.getType()) {
            case ITEM -> consumeItem(player, cost.getItem(), cost.getAmount());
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
