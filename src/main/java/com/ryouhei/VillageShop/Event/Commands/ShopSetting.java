package com.ryouhei.VillageShop.Event.Commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.ryouhei.VillageShop.Data.ShopData.*;
import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ObjectiveArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * slot は 0〜447（ページ番号*32 + ページ内の位置。1ページ目=0〜31、2ページ目=32〜63 ...。1ページは横8×縦4）
 * /villageShop bind <targets> <shopName>                       … エンティティに shopName タグを付ける
 * /villageShop unbind <targets>                                … shopName タグを外す
 * /villageShop open <targets>                                  … お店を開ける（NPCごと）
 * /villageShop close <targets> [message]                        … お店を閉める（右クリックするとメッセージだけ出る。{name} で相手の名前）
 * /villageShop greeting set <targets> <text>                    … ショップを開く前のセリフ（「|」でページ区切り、「\n」で改行）
 * /villageShop greeting clear <targets>                         … セリフを消す
 * /villageShop greeting show <target>                           … セリフを表示
 * /villageShop edit [shopName]                                  … 設定UIを開く
 * /villageShop shop create|delete|list
 * /villageShop shop copy <from> <to>                            … ショップを丸ごとコピー（購入回数・在庫の残りは除く）
 * /villageShop shop export <shop>                               … villageshop_exports/<shop>.snbt に書き出す
 * /villageShop shop import <file> <shop>                        … 書き出したファイルを読み込む（中身は置き換わる）
 * /villageShop setting <shop> clear
 * /villageShop setting <shop> remove <slot>
 * /villageShop setting <shop> info <slot>
 * /villageShop setting <shop> set <slot> <sellItem> <sellCount>  … 販売アイテムを設定（コストは維持）
 * /villageShop setting <shop> set <slot> <sellItem> <sellCount> score <objective> <amount> player|team  … スコアをコストにして設定
 * /villageShop setting <shop> set <slot> <sellItem> <sellCount> <buy1> <buy1count> [<buy2> <buy2count> <requiresBoth>]  … 旧形式
 * /villageShop setting <shop> add <sellItem> <sellCount> score <objective> <amount> player|team  … スコアをコストにして空きスロットへ追加
 * /villageShop setting <shop> add <sellItem> <sellCount> <buy1> <buy1count> [<buy2> <buy2count> <requiresBoth> <slot>] … 旧形式
 * /villageShop setting <shop> cost <slot> <1-4> item <item> <count>
 * /villageShop setting <shop> cost <slot> <1-4> score <objective> <amount> player|team
 * /villageShop setting <shop> cost <slot> <1-4> remove
 * /villageShop setting <shop> mode <slot> all|any
 * /villageShop setting <shop> limit <slot> <count>              … 1人あたりの購入回数の上限（0 = 無制限）
 * /villageShop setting <shop> resetcount <slot> [targets]       … 購入回数をリセット（省略で全員）
 * /villageShop setting <shop> stock <slot> <count> [minutes]     … 全員共通の在庫（0 = 無制限）と補充の間隔（分）
 * /villageShop setting <shop> restock <slot>                    … 在庫を今すぐ満タンにする
 * /villageShop setting <shop> buyback <slot> <percent>          … 買い取り率（0 = 買い取らない）
 * /villageShop setting <shop> trade <slot> buy|both|sell       … 売買の種類（購入のみ / 購入と売却 / 売却のみ）
 * /villageShop setting <shop> page <page> [name]               … ページ（1から）の名前 = カテゴリ（省略で外す）
 * /villageShop setting <shop> category <slot> [name]            … カテゴリ（省略で外す）
 * /villageShop setting <shop> swap <slotA> <slotB>              … 2つのスロットを入れ替える
 * /villageShop setting <shop> herosale <slot> <true|false>      … 村の英雄の効果で値引き（レベル1ごとに5%）
 * /villageShop stats <shop> [today|week|all]                   … 売り上げの集計（よく売れた商品・お客さん）
 * /villageShop log <shop> [count] [player]                      … 購入・買い取りの記録を表示
 * /villageShop setting <shop> theme <theme>                     … ショップ画面の見た目（wood / vanilla / villager / ...）
 */
public class ShopSetting {

    private static final int MAX_SLOT = Main.TotalSlots - 1;

    private static final SuggestionProvider<CommandSourceStack> SHOP_SUGGEST = (context, builder) -> {
        ShopDataManager.getInstance().getAllShopNames().forEach(builder::suggest);
        return builder.buildFuture();
    };

    /** 書き出したファイルの置き場所（サーバーのフォルダの villageshop_exports。ワールドをまたいで使える） */
    private static java.nio.file.Path exportDir(CommandSourceStack source) {
        return source.getServer().getServerDirectory().toPath().resolve("villageshop_exports");
    }

    private static final SuggestionProvider<CommandSourceStack> EXPORT_SUGGEST = (context, builder) -> {
        java.nio.file.Path dir = exportDir(context.getSource());
        if (java.nio.file.Files.isDirectory(dir)) {
            try (var files = java.nio.file.Files.list(dir)) {
                files.map(f -> f.getFileName().toString())
                        .filter(n -> n.endsWith(".snbt"))
                        .map(n -> n.substring(0, n.length() - 5))
                        .forEach(n -> builder.suggest(StringArgumentType.escapeIfRequired(n)));
            } catch (java.io.IOException ignored) {
            }
        }
        return builder.buildFuture();
    };

    private static final SuggestionProvider<CommandSourceStack> THEME_SUGGEST = (context, builder) -> {
        for (ShopTheme t : ShopTheme.values()) builder.suggest(t.getId(), Component.literal(t.getDisplayName()));
        return builder.buildFuture();
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext pContext) {
        dispatcher.register(
                Commands.literal("villageShop")
                        .requires(source -> source.hasPermission(2))

                        // ===== 設定UI =====
                        .then(Commands.literal("edit")
                                .executes(ctx -> {
                                    ShopEditorService.openList(ctx.getSource().getPlayerOrException());
                                    return 1;
                                })
                                .then(Commands.argument("shopName", StringArgumentType.string())
                                        .suggests(SHOP_SUGGEST)
                                        .executes(ctx -> {
                                            ShopEditorService.openEditor(ctx.getSource().getPlayerOrException(),
                                                    StringArgumentType.getString(ctx, "shopName"));
                                            return 1;
                                        })))

                        // ===== エンティティへの紐づけ（NBT: ForgeData.shopName） =====
                        .then(Commands.literal("bind")
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .then(Commands.argument("shopName", StringArgumentType.string())
                                                .suggests(SHOP_SUGGEST)
                                                .executes(ctx -> {
                                                    String shopName = StringArgumentType.getString(ctx, "shopName");
                                                    if (!ShopEditorService.isValidName(shopName)) {
                                                        ctx.getSource().sendFailure(Component.literal("ショップ名が不正です"));
                                                        return 0;
                                                    }
                                                    Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
                                                    for (Entity e : targets) ShopBinding.setShopName(e, shopName);
                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                            targets.size() + " 体にショップ '" + shopName + "' を紐づけました"), true);
                                                    return targets.size();
                                                }))))
                        // ===== 開店・閉店（NPCごと） =====
                        .then(Commands.literal("open")
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(ctx -> {
                                            Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
                                            for (Entity e : targets) ShopBinding.setClosed(e, false, null);
                                            ctx.getSource().sendSuccess(() -> Component.literal(targets.size() + " 体のお店を開けました"), true);
                                            return targets.size();
                                        })))
                        .then(Commands.literal("close")
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(ctx -> closeShops(ctx, null))
                                        .then(Commands.argument("message", StringArgumentType.greedyString())
                                                .executes(ctx -> closeShops(ctx, StringArgumentType.getString(ctx, "message"))))))

                        // ===== ショップを開く前のセリフ =====
                        .then(Commands.literal("greeting")
                                .then(Commands.literal("set")
                                        .then(Commands.argument("targets", EntityArgument.entities())
                                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                                        .executes(ctx -> {
                                                            String text = StringArgumentType.getString(ctx, "text");
                                                            Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
                                                            for (Entity e : targets) ShopBinding.setGreeting(e, text);
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    targets.size() + " 体にセリフを設定しました"), true);
                                                            return targets.size();
                                                        }))))
                                .then(Commands.literal("clear")
                                        .then(Commands.argument("targets", EntityArgument.entities())
                                                .executes(ctx -> {
                                                    Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
                                                    for (Entity e : targets) ShopBinding.setGreeting(e, null);
                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                            targets.size() + " 体のセリフを消しました"), true);
                                                    return targets.size();
                                                })))
                                .then(Commands.literal("show")
                                        .then(Commands.argument("target", EntityArgument.entity())
                                                .executes(ctx -> {
                                                    Entity e = EntityArgument.getEntity(ctx, "target");
                                                    String g = ShopBinding.getGreeting(e);
                                                    ctx.getSource().sendSuccess(() -> Component.literal(g.isEmpty()
                                                            ? e.getName().getString() + " にはセリフがありません"
                                                            : e.getName().getString() + " のセリフ: " + g), false);
                                                    return 1;
                                                }))))

                        .then(Commands.literal("unbind")
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(ctx -> {
                                            Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
                                            for (Entity e : targets) ShopBinding.setShopName(e, null);
                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                    targets.size() + " 体のショップの紐づけを解除しました"), true);
                                            return targets.size();
                                        })))

                        // ===== ショップ管理 =====
                        // ===== 売り上げの集計 =====
                        .then(Commands.literal("stats")
                                .then(Commands.argument("shopName", StringArgumentType.string())
                                        .suggests(SHOP_SUGGEST)
                                        .executes(ctx -> showStats(ctx, 0))
                                        .then(Commands.literal("today").executes(ctx -> showStats(ctx, 1)))
                                        .then(Commands.literal("week").executes(ctx -> showStats(ctx, 7)))
                                        .then(Commands.literal("all").executes(ctx -> showStats(ctx, 0)))))

                        // ===== 購入・買い取りの記録 =====
                        .then(Commands.literal("log")
                                .then(Commands.argument("shopName", StringArgumentType.string())
                                        .suggests(SHOP_SUGGEST)
                                        .executes(ctx -> showLog(ctx, 10, null))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 50))
                                                .executes(ctx -> showLog(ctx, IntegerArgumentType.getInteger(ctx, "count"), null))
                                                .then(Commands.argument("player", StringArgumentType.word())
                                                        .executes(ctx -> showLog(ctx, IntegerArgumentType.getInteger(ctx, "count"),
                                                                StringArgumentType.getString(ctx, "player")))))))

                        .then(Commands.literal("shop")
                                .then(Commands.literal("create")
                                        .then(Commands.argument("shopName", StringArgumentType.string())
                                                .executes(ctx -> {
                                                    String shopName = StringArgumentType.getString(ctx, "shopName");
                                                    if (!ShopEditorService.isValidName(shopName)) {
                                                        ctx.getSource().sendFailure(Component.literal("ショップ名が不正です"));
                                                        return 0;
                                                    }
                                                    ShopDataManager.getInstance().createShop(shopName);
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("ショップ '" + shopName + "' を作成しました"), true);
                                                    return 1;
                                                })))

                                .then(Commands.literal("delete")
                                        .then(Commands.argument("shopName", StringArgumentType.string())
                                                .suggests(SHOP_SUGGEST)
                                                .executes(ctx -> {
                                                    String shopName = StringArgumentType.getString(ctx, "shopName");
                                                    if (ShopDataManager.getInstance().deleteShop(shopName)) {
                                                        ctx.getSource().sendSuccess(() ->
                                                                Component.literal("ショップ '" + shopName + "' を削除しました"), true);
                                                        return 1;
                                                    }
                                                    ctx.getSource().sendFailure(
                                                            Component.literal("ショップ '" + shopName + "' が見つかりません"));
                                                    return 0;
                                                })))

                                .then(Commands.literal("copy")
                                        .then(Commands.argument("from", StringArgumentType.string())
                                                .suggests(SHOP_SUGGEST)
                                                .then(Commands.argument("to", StringArgumentType.string())
                                                        .executes(ShopSetting::copyShop))))
                                .then(Commands.literal("export")
                                        .then(Commands.argument("shopName", StringArgumentType.string())
                                                .suggests(SHOP_SUGGEST)
                                                .executes(ShopSetting::exportShop)))
                                .then(Commands.literal("import")
                                        .then(Commands.argument("file", StringArgumentType.string())
                                                .suggests(EXPORT_SUGGEST)
                                                .then(Commands.argument("shopName", StringArgumentType.string())
                                                        .executes(ShopSetting::importShop))))
                                .then(Commands.literal("list")
                                        .executes(ctx -> {
                                            ShopDataManager shopManager = ShopDataManager.getInstance();
                                            List<String> shopNames = shopManager.getAllShopNames();
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal("ショップ一覧 (" + shopNames.size() + "件):"), false);
                                            for (String name : shopNames) {
                                                shopManager.getShop(name).ifPresent(shop -> {
                                                    int itemCount = shop.getShopItemCount();
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("  - " + name + " (アイテム: " + itemCount + "/" + Main.TotalSlots + ")"), false);
                                                });
                                            }
                                            return 1;
                                        })))

                        // ===== スロット設定 =====
                        .then(Commands.literal("setting")
                                .then(Commands.argument("shopName", StringArgumentType.string())
                                        .suggests(SHOP_SUGGEST)

                                        .then(Commands.literal("clear")
                                                .executes(ctx -> {
                                                    ServerShopData shop = shop(ctx);
                                                    shop.clearShop();
                                                    shop.syncToAllPlayers();
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("ショップ '" + shop.getShopName() + "' をクリアしました"), true);
                                                    return 1;
                                                }))

                                        .then(Commands.literal("remove")
                                                .then(slotArg()
                                                        .executes(ctx -> {
                                                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                                            ServerShopData shop = shop(ctx);
                                                            shop.removeShopItem(slot);
                                                            shop.syncToAllPlayers();
                                                            ctx.getSource().sendSuccess(() ->
                                                                    Component.literal("スロット " + slot + " のアイテムを削除しました"), true);
                                                            return 1;
                                                        })))

                                        .then(Commands.literal("info")
                                                .then(slotArg()
                                                        .executes(ctx -> {
                                                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                                            Optional<ShopData> data = shop(ctx).getShopItem(slot);
                                                            if (data.isEmpty()) {
                                                                ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
                                                                return 0;
                                                            }
                                                            ShopData d = data.get();
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    "スロット " + slot + ": " + d.getBaseItem().getHoverName().getString() + " × " + d.getSellCount()), false);
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    "  支払い: " + (d.requiresAllCosts() ? "すべて必要" : "いずれか1つ")), false);
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    "  購入上限: " + (d.hasLimit() ? "1人 " + d.getLimit() + " 回" : "なし")), false);
                                                            ServerShopData sh = shop(ctx);
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    "  在庫: " + (d.hasStock() ? "残り " + sh.getStockLeft(slot) + " / " + d.getStock() + " 回"
                                                                            + (d.getRestockMinutes() > 0 ? "（" + d.getRestockMinutes() + "分ごとに補充）" : "") : "無制限")), false);
                                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                                    "  売買: " + d.getTradeMode().label + "  買い取り: " + (d.canBuyBack() ? d.getBuybackRate() + "%" : "しない")
                                                                            + "  カテゴリ: " + (d.getCategory().isEmpty() ? "なし" : d.getCategory())), false);
                                                            ShopExtras x = d.getExtras();
                                                            if (x.hasCondition()) ctx.getSource().sendSuccess(() -> Component.literal("  購入条件: " + describeNeed(x)), false);
                                                            for (String c : x.commands()) ctx.getSource().sendSuccess(() -> Component.literal("  コマンド: /" + c), false);
                                                            List<ShopCost> costs = d.getCosts();
                                                            for (int i = 0; i < costs.size(); i++) {
                                                                String line = "  コスト" + (i + 1) + ": " + costs.get(i).getDescription();
                                                                ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                                                            }
                                                            return 1;
                                                        })))

                                        // add（空きスロットへ追加）
                                        .then(Commands.literal("add")
                                                .then(Commands.argument("sellItem", ItemArgument.item(pContext))
                                                        .then(Commands.argument("sellCount", IntegerArgumentType.integer(1, ShopData.MAX_SELL_COUNT))
                                                                // スコアをコストにして追加
                                                                .then(scoreCostNode(true))
                                                                // 旧形式（アイテムのコスト）
                                                                .then(Commands.argument("buy1", ItemArgument.item(pContext))
                                                                        .then(Commands.argument("buy1count", IntegerArgumentType.integer(1, ShopCost.MAX_AMOUNT))
                                                                                .executes(ctx -> {
                                                                                    ServerShopData shop = shop(ctx);
                                                                                    int emptySlot = shop.findEmptySlot();
                                                                                    if (emptySlot == -1) {
                                                                                        ctx.getSource().sendFailure(Component.literal(
                                                                                                "ショップが満杯です (" + Main.TotalSlots + "/" + Main.TotalSlots + ")"));
                                                                                        return 0;
                                                                                    }
                                                                                    return setLegacy(ctx, emptySlot, false);
                                                                                })
                                                                                .then(Commands.argument("buy2", ItemArgument.item(pContext))
                                                                                        .then(Commands.argument("buy2count", IntegerArgumentType.integer(1, ShopCost.MAX_AMOUNT))
                                                                                                .then(Commands.argument("requiresBoth", BoolArgumentType.bool())
                                                                                                        .then(slotArg()
                                                                                                                .executes(ctx -> setLegacy(ctx,
                                                                                                                        IntegerArgumentType.getInteger(ctx, "slot"), true)))))))))))

                                        // set
                                        .then(Commands.literal("set")
                                                .then(slotArg()
                                                        .then(Commands.argument("sellItem", ItemArgument.item(pContext))
                                                                .then(Commands.argument("sellCount", IntegerArgumentType.integer(1, ShopData.MAX_SELL_COUNT))
                                                                        // 販売アイテムだけ変更（コストは維持）
                                                                        .executes(ShopSetting::setSellOnly)
                                                                        // スコアをコストにして設定
                                                                        .then(scoreCostNode(false))
                                                                        // 旧形式（アイテムのコスト）
                                                                        .then(Commands.argument("buy1", ItemArgument.item(pContext))
                                                                                .then(Commands.argument("buy1count", IntegerArgumentType.integer(1, ShopCost.MAX_AMOUNT))
                                                                                        .executes(ctx -> setLegacy(ctx,
                                                                                                IntegerArgumentType.getInteger(ctx, "slot"), false))
                                                                                        .then(Commands.argument("buy2", ItemArgument.item(pContext))
                                                                                                .then(Commands.argument("buy2count", IntegerArgumentType.integer(1, ShopCost.MAX_AMOUNT))
                                                                                                        .then(Commands.argument("requiresBoth", BoolArgumentType.bool())
                                                                                                                .executes(ctx -> setLegacy(ctx,
                                                                                                                        IntegerArgumentType.getInteger(ctx, "slot"), true)))))))))))

                                        // cost（最大4つ）
                                        .then(Commands.literal("cost")
                                                .then(slotArg()
                                                        .then(Commands.argument("index", IntegerArgumentType.integer(1, ShopData.MAX_COSTS))
                                                                .then(Commands.literal("item")
                                                                        .then(Commands.argument("item", ItemArgument.item(pContext))
                                                                                .then(Commands.argument("count", IntegerArgumentType.integer(1, ShopCost.MAX_AMOUNT))
                                                                                        .executes(ctx -> {
                                                                                            ItemInput input = ItemArgument.getItem(ctx, "item");
                                                                                            int count = IntegerArgumentType.getInteger(ctx, "count");
                                                                                            ItemStack stack = input.createItemStack(1, false);
                                                                                            return setCost(ctx, ShopCost.ofItem(stack, count));
                                                                                        }))))
                                                                .then(Commands.literal("score")
                                                                        .then(Commands.argument("objective", ObjectiveArgument.objective())
                                                                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, ShopCost.MAX_AMOUNT))
                                                                                        .then(Commands.literal("player")
                                                                                                .executes(ctx -> setScoreCost(ctx, false)))
                                                                                        .then(Commands.literal("team")
                                                                                                .executes(ctx -> setScoreCost(ctx, true))))))
                                                                .then(Commands.literal("remove")
                                                                        .executes(ctx -> setCost(ctx, null))))))

                                        // mode
                                        .then(Commands.literal("mode")
                                                .then(slotArg()
                                                        .then(Commands.literal("all").executes(ctx -> setMode(ctx, true)))
                                                        .then(Commands.literal("any").executes(ctx -> setMode(ctx, false)))))

                                        // stock（全員共通の在庫）/ restock（今すぐ満タン）/ buyback（買い取り率）/ category
                                        .then(Commands.literal("stock")
                                                .then(slotArg()
                                                        .then(Commands.argument("count", IntegerArgumentType.integer(0, ShopData.MAX_STOCK))
                                                                .executes(ctx -> setStock(ctx, false))
                                                                .then(Commands.argument("minutes", IntegerArgumentType.integer(0, ShopData.MAX_RESTOCK_MINUTES))
                                                                        .executes(ctx -> setStock(ctx, true))))))
                                        .then(Commands.literal("restock")
                                                .then(slotArg()
                                                        .executes(ctx -> {
                                                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                                            ServerShopData sh = shop(ctx);
                                                            sh.restock(slot);
                                                            sh.syncToAllPlayers();
                                                            ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + " の在庫を満タンにしました"), true);
                                                            return 1;
                                                        })))
                                        .then(Commands.literal("buyback")
                                                .then(slotArg()
                                                        .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                                                .executes(ctx -> {
                                                                    int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                                                    int pct = IntegerArgumentType.getInteger(ctx, "percent");
                                                                    ServerShopData sh = shop(ctx);
                                                                    Optional<ShopData> cur = sh.getShopItem(slot);
                                                                    if (cur.isEmpty()) {
                                                                        ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
                                                                        return 0;
                                                                    }
                                                                    sh.setShopItem(slot, cur.get().withBuyback(pct));
                                                                    sh.syncToAllPlayers();
                                                                    ctx.getSource().sendSuccess(() -> Component.literal(pct > 0
                                                                            ? "スロット " + slot + " を価格の " + pct + "% で買い取るようにしました"
                                                                            : "スロット " + slot + " の買い取りをやめました"), true);
                                                                    return 1;
                                                                }))))
                                        .then(Commands.literal("swap")
                                                .then(Commands.argument("slotA", IntegerArgumentType.integer(0, MAX_SLOT))
                                                        .then(Commands.argument("slotB", IntegerArgumentType.integer(0, MAX_SLOT))
                                                                .executes(ctx -> {
                                                                    int a = IntegerArgumentType.getInteger(ctx, "slotA");
                                                                    int b = IntegerArgumentType.getInteger(ctx, "slotB");
                                                                    ServerShopData sh = shop(ctx);
                                                                    sh.swapSlots(a, b);
                                                                    sh.syncToAllPlayers();
                                                                    ctx.getSource().sendSuccess(() -> Component.literal("スロット " + a + " と " + b + " を入れ替えました"), true);
                                                                    return 1;
                                                                }))))
                                        .then(Commands.literal("trade")
                                                .then(slotArg()
                                                        .then(Commands.literal("buy").executes(ctx -> setTrade(ctx, ShopData.TradeMode.BUY)))
                                                        .then(Commands.literal("both").executes(ctx -> setTrade(ctx, ShopData.TradeMode.BOTH)))
                                                        .then(Commands.literal("sell").executes(ctx -> setTrade(ctx, ShopData.TradeMode.SELL)))))
                                        .then(keeperNode())
                                        .then(needNode())
                                        .then(runNode())
                                        .then(Commands.literal("name")
                                                .executes(ctx -> setDisplayName(ctx, ""))
                                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                                        .executes(ctx -> setDisplayName(ctx, StringArgumentType.getString(ctx, "name")))))
                                        .then(Commands.literal("layout")
                                                .then(Commands.literal("grid").executes(ctx -> setLayout(ctx, false)))
                                                .then(Commands.literal("list").executes(ctx -> setLayout(ctx, true))))
                                        .then(Commands.literal("page")
                                                .then(Commands.argument("page", IntegerArgumentType.integer(1, Main.MaxPages))
                                                        .executes(ctx -> setPageName(ctx, ""))
                                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                                .executes(ctx -> setPageName(ctx, StringArgumentType.getString(ctx, "name"))))))
                                        .then(Commands.literal("herosale")
                                                .then(slotArg()
                                                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                                .executes(ctx -> {
                                                                    int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                                                    boolean on = BoolArgumentType.getBool(ctx, "enabled");
                                                                    ServerShopData sh = shop(ctx);
                                                                    Optional<ShopData> cur = sh.getShopItem(slot);
                                                                    if (cur.isEmpty()) {
                                                                        ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
                                                                        return 0;
                                                                    }
                                                                    sh.setShopItem(slot, cur.get().withHeroSale(on));
                                                                    sh.syncToAllPlayers();
                                                                    ctx.getSource().sendSuccess(() -> Component.literal(on
                                                                            ? "スロット " + slot + " を村の英雄の割引の対象にしました（レベル1ごとに" + ShopData.HERO_DISCOUNT_PER_LEVEL + "%引き）"
                                                                            : "スロット " + slot + " を村の英雄の割引の対象から外しました"), true);
                                                                    return 1;
                                                                }))))
                                        .then(Commands.literal("category")
                                                .then(slotArg()
                                                        .executes(ctx -> setCategory(ctx, ""))
                                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                                .executes(ctx -> setCategory(ctx, StringArgumentType.getString(ctx, "name"))))))

                                        // limit（1人あたりの購入回数の上限）
                                        .then(Commands.literal("limit")
                                                .then(slotArg()
                                                        .then(Commands.argument("count", IntegerArgumentType.integer(0, ShopData.MAX_LIMIT))
                                                                .executes(ShopSetting::setLimit))))

                                        // resetcount（購入回数のリセット）
                                        .then(Commands.literal("resetcount")
                                                .then(slotArg()
                                                        .executes(ctx -> resetCount(ctx, false))
                                                        .then(Commands.argument("targets", EntityArgument.players())
                                                                .executes(ctx -> resetCount(ctx, true)))))

                                        // theme（ショップ画面の見た目）
                                        .then(Commands.literal("theme")
                                                .executes(ShopSetting::showTheme)
                                                .then(Commands.argument("theme", StringArgumentType.word())
                                                        .suggests(THEME_SUGGEST)
                                                        .executes(ShopSetting::setTheme)))
                                ))
        );
    }

    // ===== ヘルパー =====

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> slotArg() {
        return Commands.argument("slot", IntegerArgumentType.integer(0, MAX_SLOT));
    }

    /** add / set 共通：score <objective> <amount> player|team */
    private static LiteralArgumentBuilder<CommandSourceStack> scoreCostNode(boolean addMode) {
        return Commands.literal("score")
                .then(Commands.argument("objective", ObjectiveArgument.objective())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, ShopCost.MAX_AMOUNT))
                                .then(Commands.literal("player").executes(ctx -> setWithScore(ctx, addMode, false)))
                                .then(Commands.literal("team").executes(ctx -> setWithScore(ctx, addMode, true)))));
    }

    private static ServerShopData shop(CommandContext<CommandSourceStack> ctx) {
        return ShopDataManager.getInstance().getOrCreateShop(StringArgumentType.getString(ctx, "shopName"));
    }

    private static int setSellOnly(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ItemStack sell = ItemArgument.getItem(ctx, "sellItem").createItemStack(1, false);
        int sellCount = IntegerArgumentType.getInteger(ctx, "sellCount");

        ServerShopData shop = shop(ctx);
        ShopData current = shop.getShopItem(slot).orElse(null);
        ShopData data = current == null
                ? new ShopData(sell, sellCount, new ArrayList<>(), true, slot)
                : current.withSell(sell, sellCount);
        shop.setShopItem(slot, data);
        shop.syncToAllPlayers();

        ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + " の販売アイテムを設定しました"), true);
        return 1;
    }

    /** 販売アイテム + スコアコスト1つで設定（addMode なら空きスロットへ） */
    private static int setWithScore(CommandContext<CommandSourceStack> ctx, boolean addMode, boolean team) throws CommandSyntaxException {
        ServerShopData shop = shop(ctx);

        int slot;
        if (addMode) {
            slot = shop.findEmptySlot();
            if (slot == -1) {
                ctx.getSource().sendFailure(Component.literal(
                        "ショップが満杯です (" + Main.TotalSlots + "/" + Main.TotalSlots + ")"));
                return 0;
            }
        } else {
            slot = IntegerArgumentType.getInteger(ctx, "slot");
        }

        ItemStack sell = ItemArgument.getItem(ctx, "sellItem").createItemStack(1, false);
        int sellCount = IntegerArgumentType.getInteger(ctx, "sellCount");
        Objective objective = ObjectiveArgument.getObjective(ctx, "objective");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");

        List<ShopCost> costs = new ArrayList<>();
        costs.add(ShopCost.ofScore(objective.getName(), amount, team));

        ShopData data = new ShopData(sell, sellCount, costs, true, slot);
        shop.setShopItem(slot, data);
        shop.syncToAllPlayers();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "スロット " + slot + " に設定しました（価格: " + data.getCurrencyInfo() + "）"), true);
        return 1;
    }

    private static int setLegacy(CommandContext<CommandSourceStack> ctx, int slot, boolean withBuy2) throws CommandSyntaxException {
        ItemStack sell = ItemArgument.getItem(ctx, "sellItem").createItemStack(1, false);
        int sellCount = IntegerArgumentType.getInteger(ctx, "sellCount");
        ItemStack buy1 = ItemArgument.getItem(ctx, "buy1").createItemStack(1, false);
        int buy1Count = IntegerArgumentType.getInteger(ctx, "buy1count");

        List<ShopCost> costs = new ArrayList<>();
        costs.add(ShopCost.ofItem(buy1, buy1Count));
        boolean requiresBoth = false;

        if (withBuy2) {
            ItemStack buy2 = ItemArgument.getItem(ctx, "buy2").createItemStack(1, false);
            int buy2Count = IntegerArgumentType.getInteger(ctx, "buy2count");
            costs.add(ShopCost.ofItem(buy2, buy2Count));
            requiresBoth = BoolArgumentType.getBool(ctx, "requiresBoth");
        }

        ServerShopData shop = shop(ctx);
        shop.setShopItem(slot, new ShopData(sell, sellCount, costs, requiresBoth, slot));
        shop.syncToAllPlayers();

        ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + " にアイテムを設定しました"), true);
        return 1;
    }

    private static int setScoreCost(CommandContext<CommandSourceStack> ctx, boolean team) throws CommandSyntaxException {
        Objective objective = ObjectiveArgument.getObjective(ctx, "objective");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        return setCost(ctx, ShopCost.ofScore(objective.getName(), amount, team));
    }

    private static int setCost(CommandContext<CommandSourceStack> ctx, ShopCost cost) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        int index = IntegerArgumentType.getInteger(ctx, "index") - 1;

        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です。先に set で販売アイテムを設定してください"));
            return 0;
        }

        ShopData updated = current.get().withCost(index, cost);
        shop.setShopItem(slot, updated);
        shop.syncToAllPlayers();

        ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + " の価格: " + updated.getCurrencyInfo()), true);
        return 1;
    }

    private static int copyShop(CommandContext<CommandSourceStack> ctx) {
        String from = StringArgumentType.getString(ctx, "from");
        String to = StringArgumentType.getString(ctx, "to");
        Optional<ServerShopData> src = ShopDataManager.getInstance().getShop(from);
        if (src.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("ショップ '" + from + "' が見つかりません"));
            return 0;
        }
        if (!ShopEditorService.isValidName(to)) {
            ctx.getSource().sendFailure(Component.literal("ショップ名が不正です"));
            return 0;
        }
        if (ShopDataManager.getInstance().shopExists(to)) {
            ctx.getSource().sendFailure(Component.literal("ショップ '" + to + "' はもうあります（先に削除してください）"));
            return 0;
        }
        ServerShopData dst = ShopDataManager.getInstance().getOrCreateShop(to);
        dst.importTag(src.get().exportTag());
        ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + from + "' を '" + to + "' にコピーしました"), true);
        return 1;
    }

    private static int exportShop(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "shopName");
        Optional<ServerShopData> shop = ShopDataManager.getInstance().getShop(name);
        if (shop.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("ショップ '" + name + "' が見つかりません"));
            return 0;
        }
        java.nio.file.Path file = exportDir(ctx.getSource()).resolve(name + ".snbt");
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.writeString(file, shop.get().exportTag().toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            ctx.getSource().sendFailure(Component.literal("書き出しに失敗しました: " + e.getMessage()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + name + "' を villageshop_exports/" + name + ".snbt に書き出しました"), true);
        return 1;
    }

    private static int importShop(CommandContext<CommandSourceStack> ctx) {
        String fileName = StringArgumentType.getString(ctx, "file");
        String name = StringArgumentType.getString(ctx, "shopName");
        if (!ShopEditorService.isValidName(name) || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            ctx.getSource().sendFailure(Component.literal("名前が不正です"));
            return 0;
        }
        java.nio.file.Path file = exportDir(ctx.getSource()).resolve(fileName + ".snbt");
        if (!java.nio.file.Files.exists(file)) {
            ctx.getSource().sendFailure(Component.literal("villageshop_exports/" + fileName + ".snbt がありません"));
            return 0;
        }
        try {
            net.minecraft.nbt.CompoundTag tag = net.minecraft.nbt.TagParser.parseTag(
                    java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.UTF_8));
            ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(name);
            shop.importTag(tag);
            shop.syncToAllPlayers();
        } catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("読み込みに失敗しました: " + e.getMessage()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("villageshop_exports/" + fileName + ".snbt をショップ '" + name + "' に読み込みました（今の中身は置き換わります）"), true);
        return 1;
    }

    private static int closeShops(CommandContext<CommandSourceStack> ctx, String message) throws CommandSyntaxException {
        Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
        for (Entity e : targets) ShopBinding.setClosed(e, true, message);
        ctx.getSource().sendSuccess(() -> Component.literal(targets.size() + " 体のお店を閉めました"
                + (message == null ? "" : "（メッセージ: " + message + "）")), true);
        return targets.size();
    }

    private static int setStock(CommandContext<CommandSourceStack> ctx, boolean withMinutes) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        int count = IntegerArgumentType.getInteger(ctx, "count");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
            return 0;
        }
        int minutes = withMinutes ? IntegerArgumentType.getInteger(ctx, "minutes") : current.get().getRestockMinutes();
        shop.setShopItem(slot, current.get().withStock(count, minutes));
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(count > 0
                ? "スロット " + slot + " の在庫を " + count + " 回にしました" + (minutes > 0 ? "（" + minutes + "分ごとに補充）" : "（自動では補充しません）")
                : "スロット " + slot + " の在庫をなし（無制限）にしました"), true);
        return 1;
    }

    private static int setTrade(CommandContext<CommandSourceStack> ctx, ShopData.TradeMode mode) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
            return 0;
        }
        ShopData updated = current.get().withTradeMode(mode);
        shop.setShopItem(slot, updated);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + " を「" + mode.label + "」にしました"
                + (updated.canBuyBack() ? "（買い取り " + updated.getBuybackRate() + "%）" : "")), true);
        return 1;
    }

    /** 店番のセリフ：keeper（一覧） / keeper &lt;場面&gt; add &lt;セリフ&gt; / keeper &lt;場面&gt; clear */
    private static LiteralArgumentBuilder<CommandSourceStack> keeperNode() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("keeper").executes(ShopSetting::showKeeperLines);
        for (String situation : ShopEditorService.KEEPER_SITUATIONS) {
            node.then(Commands.literal(situation)
                    .then(Commands.literal("add")
                            .then(Commands.argument("text", StringArgumentType.greedyString())
                                    .executes(ctx -> addKeeperLine(ctx, situation))))
                    .then(Commands.literal("clear")
                            .executes(ctx -> clearKeeperLines(ctx, situation))));
        }
        return node;
    }

    private static String situationName(String key) {
        return switch (key) {
            case "idle" -> "何も選んでいないとき";
            case "selected" -> "商品を選んだとき";
            case "poor" -> "お金が足りないとき";
            case "soldout" -> "売り切れ・上限のとき";
            case "locked" -> "購入条件を満たしていないとき";
            default -> "買った直後";
        };
    }

    private static int showKeeperLines(CommandContext<CommandSourceStack> ctx) {
        net.minecraft.nbt.CompoundTag lines = shop(ctx).getKeeperLines();
        StringBuilder sb = new StringBuilder("店番のセリフ");
        for (String key : ShopEditorService.KEEPER_SITUATIONS) {
            net.minecraft.nbt.ListTag list = lines.getList(key, net.minecraft.nbt.Tag.TAG_STRING);
            sb.append("\n").append(key).append("（").append(situationName(key)).append("）: ");
            if (list.isEmpty()) sb.append("既定のセリフ");
            for (int i = 0; i < list.size(); i++) sb.append(i > 0 ? " / " : "").append(list.getString(i));
        }
        ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int addKeeperLine(CommandContext<CommandSourceStack> ctx, String situation) {
        String text = StringArgumentType.getString(ctx, "text").strip();
        if (text.isEmpty() || text.length() > ShopEditorService.MAX_KEEPER_LINE_LENGTH) {
            ctx.getSource().sendFailure(Component.literal("セリフは1〜" + ShopEditorService.MAX_KEEPER_LINE_LENGTH + "文字にしてください"));
            return 0;
        }
        ServerShopData shop = shop(ctx);
        net.minecraft.nbt.CompoundTag lines = shop.getKeeperLines();
        net.minecraft.nbt.ListTag list = lines.getList(situation, net.minecraft.nbt.Tag.TAG_STRING);
        if (list.size() >= ShopEditorService.MAX_KEEPER_LINES) {
            ctx.getSource().sendFailure(Component.literal("セリフは1つの場面に" + ShopEditorService.MAX_KEEPER_LINES + "個までです"));
            return 0;
        }
        list.add(net.minecraft.nbt.StringTag.valueOf(text));
        lines.put(situation, list);
        shop.setKeeperLines(lines);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(situationName(situation) + "のセリフに「" + text + "」を足しました（" + list.size() + "個）"), true);
        return 1;
    }

    private static int clearKeeperLines(CommandContext<CommandSourceStack> ctx, String situation) {
        ServerShopData shop = shop(ctx);
        net.minecraft.nbt.CompoundTag lines = shop.getKeeperLines();
        lines.remove(situation);
        shop.setKeeperLines(lines);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(situationName(situation) + "のセリフを既定に戻しました"), true);
        return 1;
    }

    private static final SuggestionProvider<CommandSourceStack> ADVANCEMENT_SUGGEST = (ctx, builder) ->
            net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                    ctx.getSource().getServer().getAdvancements().getAllAdvancements().stream()
                            .filter(a -> a.getDisplay() != null).map(net.minecraft.advancements.Advancement::getId), builder);

    /** 購入条件：need &lt;slot&gt; advancement|tag|text … / need &lt;slot&gt; clear */
    private static LiteralArgumentBuilder<CommandSourceStack> needNode() {
        return Commands.literal("need").then(slotArg()
                .then(Commands.literal("advancement")
                        .then(Commands.argument("id", net.minecraft.commands.arguments.ResourceLocationArgument.id()).suggests(ADVANCEMENT_SUGGEST)
                                .executes(ctx -> editExtras(ctx, x -> x.withCondition(
                                        net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "id").toString(), x.tag(), x.reason())))))
                .then(Commands.literal("tag")
                        .then(Commands.argument("tag", StringArgumentType.string())
                                .executes(ctx -> editExtras(ctx, x -> x.withCondition(x.advancement(), StringArgumentType.getString(ctx, "tag"), x.reason())))))
                .then(Commands.literal("text")
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(ctx -> editExtras(ctx, x -> x.withCondition(x.advancement(), x.tag(), StringArgumentType.getString(ctx, "text"))))))
                .then(Commands.literal("clear")
                        .executes(ctx -> editExtras(ctx, x -> x.withCondition("", "", "")))));
    }

    /** 買うと動くコマンド：run &lt;slot&gt; add &lt;command&gt; / run &lt;slot&gt; clear */
    private static LiteralArgumentBuilder<CommandSourceStack> runNode() {
        return Commands.literal("run").then(slotArg()
                .then(Commands.literal("add")
                        .then(Commands.argument("command", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Optional<ShopData> d = shop(ctx).getShopItem(IntegerArgumentType.getInteger(ctx, "slot"));
                                    if (d.isPresent() && d.get().getExtras().commands().size() >= ShopExtras.MAX_COMMANDS) {
                                        ctx.getSource().sendFailure(Component.literal("コマンドは1つの商品に" + ShopExtras.MAX_COMMANDS + "個までです"));
                                        return 0;
                                    }
                                    return editExtras(ctx, x -> {
                                        List<String> list = new ArrayList<>(x.commands());
                                        list.add(StringArgumentType.getString(ctx, "command"));
                                        return x.withCommands(list);
                                    });
                                })))
                .then(Commands.literal("clear")
                        .executes(ctx -> editExtras(ctx, x -> x.withCommands(List.of())))));
    }

    private static String describeNeed(ShopExtras x) {
        List<String> list = new ArrayList<>();
        if (!x.advancement().isEmpty()) list.add("進捗 " + x.advancement());
        if (!x.tag().isEmpty()) list.add("タグ " + x.tag());
        return (list.isEmpty() ? "なし" : String.join(" と ", list)) + (x.reason().isEmpty() ? "" : "（説明: " + x.reason() + "）");
    }

    /** 商品の条件・コマンドを変えて保存する。間違いがあれば変えない */
    private static int editExtras(CommandContext<CommandSourceStack> ctx, java.util.function.UnaryOperator<ShopExtras> change) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です。先に set で商品を置いてください"));
            return 0;
        }
        ShopExtras x = change.apply(current.get().getExtras());
        String error = ShopExtrasService.check(ctx.getSource().getServer(), x);
        if (error != null) {
            ctx.getSource().sendFailure(Component.literal(error));
            return 0;
        }
        shop.setShopItem(slot, current.get().withExtras(x));
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal("スロット " + slot + "  購入条件: " + describeNeed(x)
                + "  コマンド: " + (x.commands().isEmpty() ? "なし" : "/" + String.join(" , /", x.commands()))), true);
        return 1;
    }

    private static int setDisplayName(CommandContext<CommandSourceStack> ctx, String name) {
        if (name.strip().length() > ServerShopData.MAX_DISPLAY_NAME) {
            ctx.getSource().sendFailure(Component.literal("表示名は" + ServerShopData.MAX_DISPLAY_NAME + "文字までです（色の記号も数えます）"));
            return 0;
        }
        ServerShopData shop = shop(ctx);
        shop.setDisplayName(name);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + shop.getShopName() + "' の表示名を"
                + (shop.getDisplayName().isEmpty() ? "外しました" : "「" + shop.getShownName() + "§r」にしました")), true);
        return 1;
    }

    private static int setLayout(CommandContext<CommandSourceStack> ctx, boolean list) {
        ServerShopData shop = shop(ctx);
        shop.setListLayout(list);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "ショップ '" + shop.getShopName() + "' の購入画面を「" + (list ? "リスト" : "マス目") + "」にしました"), true);
        return 1;
    }

    private static int setPageName(CommandContext<CommandSourceStack> ctx, String name) {
        int page = IntegerArgumentType.getInteger(ctx, "page");
        ServerShopData shop = shop(ctx);
        shop.setPageName(page - 1, name);
        shop.syncToAllPlayers();
        String now = shop.getPageName(page - 1);
        ctx.getSource().sendSuccess(() -> Component.literal(page + "ページ目の名前を" + (now.isEmpty() ? "外しました" : "「" + now + "」にしました")), true);
        return 1;
    }

    private static int setCategory(CommandContext<CommandSourceStack> ctx, String name) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
            return 0;
        }
        ShopData updated = current.get().withCategory(name);
        shop.setShopItem(slot, updated);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(updated.getCategory().isEmpty()
                ? "スロット " + slot + " のカテゴリを外しました"
                : "スロット " + slot + " のカテゴリを「" + updated.getCategory() + "」にしました"), true);
        return 1;
    }

    private static int showStats(CommandContext<CommandSourceStack> ctx, int days) {
        String shopName = StringArgumentType.getString(ctx, "shopName");
        ShopLog.Stats st = ShopLog.stats(ctx.getSource().getServer(), shopName, days);
        String period = days == 1 ? "今日" : days == 7 ? "直近7日" : "全期間";
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.literal("ショップ '" + shopName + "' の集計（" + period + "）: 購入 " + st.buys()
                + " 件 / 買い取り " + st.sells() + " 件 / お客さん " + st.players() + " 人").withStyle(net.minecraft.ChatFormatting.GOLD), false);
        sendTop(src, "よく売れた商品", st.topBought(), "個");
        sendTop(src, "よく買い取った商品", st.topSold(), "個");
        sendTop(src, "よく来るお客さん", st.topPlayers(), "回");
        return st.buys() + st.sells();
    }

    private static void sendTop(CommandSourceStack src, String title, List<java.util.Map.Entry<String, Integer>> list, String unit) {
        if (list.isEmpty()) return;
        src.sendSuccess(() -> Component.literal(" " + title + ":").withStyle(net.minecraft.ChatFormatting.YELLOW), false);
        for (int i = 0; i < list.size(); i++) {
            var e = list.get(i);
            String line = "  " + (i + 1) + ". " + e.getKey() + " … " + e.getValue() + unit;
            src.sendSuccess(() -> Component.literal(line), false);
        }
    }

    private static int showLog(CommandContext<CommandSourceStack> ctx, int count, String player) {
        String shopName = StringArgumentType.getString(ctx, "shopName");
        List<String[]> rows = ShopLog.recent(ctx.getSource().getServer(), shopName, count, player);
        if (rows.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + shopName + "' の記録はありません"), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + shopName + "' の記録（新しい順 " + rows.size() + "件）:"), false);
        for (String[] c : rows) {
            // 日時 種類 プレイヤー UUID スロット アイテム 支払い
            String line = c[0].substring(5, 16) + " " + c[1] + " " + c[2] + " " + c[5] + "（" + c[6] + "）";
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return rows.size();
    }

    private static int setLimit(CommandContext<CommandSourceStack> ctx) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        int count = IntegerArgumentType.getInteger(ctx, "count");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
            return 0;
        }
        shop.setShopItem(slot, current.get().withLimit(count));
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(count > 0
                ? "スロット " + slot + " の購入上限を1人 " + count + " 回にしました"
                : "スロット " + slot + " の購入上限をなしにしました"), true);
        return 1;
    }

    private static int showTheme(CommandContext<CommandSourceStack> ctx) {
        ServerShopData shop = shop(ctx);
        ShopTheme current = shop.getTheme();
        StringBuilder sb = new StringBuilder();
        for (ShopTheme t : ShopTheme.values()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(t.getId()).append("(").append(t.getDisplayName()).append(")");
        }
        ctx.getSource().sendSuccess(() -> Component.literal("ショップ '" + shop.getShopName() + "' の見た目: "
                + current.getId() + "（" + current.getDisplayName() + "）"), false);
        ctx.getSource().sendSuccess(() -> Component.literal("選べる見た目: " + sb), false);
        return 1;
    }

    private static int setTheme(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "theme");
        if (!ShopTheme.isValidId(id)) {
            ctx.getSource().sendFailure(Component.literal("見た目 '" + id + "' はありません"));
            return 0;
        }
        ServerShopData shop = shop(ctx);
        ShopTheme theme = ShopTheme.byId(id);
        shop.setTheme(theme);
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "ショップ '" + shop.getShopName() + "' の見た目を「" + theme.getDisplayName() + "」にしました"), true);
        return 1;
    }

    private static int resetCount(CommandContext<CommandSourceStack> ctx, boolean withTargets) throws CommandSyntaxException {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ServerShopData shop = shop(ctx);
        int reset = 0;
        if (withTargets) {
            for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                reset += shop.resetPurchased(slot, p.getUUID());
            }
        } else {
            reset = shop.resetPurchased(slot, null);
        }
        shop.syncToAllPlayers();
        int n = reset;
        ctx.getSource().sendSuccess(() -> Component.literal(
                "スロット " + slot + " の購入回数をリセットしました（" + n + " 人）"), true);
        return n;
    }

    private static int setMode(CommandContext<CommandSourceStack> ctx, boolean all) {
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        ServerShopData shop = shop(ctx);
        Optional<ShopData> current = shop.getShopItem(slot);
        if (current.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("スロット " + slot + " は空です"));
            return 0;
        }
        shop.setShopItem(slot, current.get().withRequiresAll(all));
        shop.syncToAllPlayers();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "スロット " + slot + " の支払い条件を「" + (all ? "すべて必要" : "いずれか1つ") + "」にしました"), true);
        return 1;
    }
}