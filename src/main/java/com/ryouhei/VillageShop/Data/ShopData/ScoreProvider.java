package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

import java.util.OptionalInt;

/**
 * スコアコストの現在値を取得するためのインターフェース。
 * サーバーでは実際のスコアボード、クライアントではサーバーから送られたスナップショットを使う。
 */
@FunctionalInterface
public interface ScoreProvider {

    /** スコアが存在しない（未所属チーム・objective無し・未設定）場合は empty */
    OptionalInt getScore(ShopCost cost, Player player);

    /** サーバー側（実スコアボード参照） */
    static ScoreProvider server() {
        return (cost, player) -> {
            String holder = cost.getScoreHolder(player);
            if (holder == null) return OptionalInt.empty();
            Scoreboard scoreboard = player.level().getScoreboard();
            Objective objective = scoreboard.getObjective(cost.getObjective());
            if (objective == null) return OptionalInt.empty();
            if (!scoreboard.hasPlayerScore(holder, objective)) return OptionalInt.empty();
            return OptionalInt.of(scoreboard.getOrCreatePlayerScore(holder, objective).getScore());
        };
    }
}
