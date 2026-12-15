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
 * slot は 0〜431（ページ番号*72 + ページ内の位置。1ページ目=0〜71、2ページ目=72〜143 ...。1ページは横12×縦6）
 * /villageShop bind <targets> <shopName>                       … エンティティに shopName タグを付ける
 * /villageShop unbind <targets>                                … shopName タグを外す
 * /villageShop greeting set <targets> <text>                    … ショップを開く前のセリフ（「|」でページ区切り、「\n」で改行）
 * /villageShop greeting clear <targets>                         … セリフを消す
 * /villageShop greeting show <target>                           … セリフを表示
 * /villageShop edit [shopName]                                  … 設定UIを開く
 * /villageShop shop create|delete|list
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
 * /villageShop setting <shop> theme <theme>                     … ショップ画面の見た目（wood / vanilla / villager / ...）
 */
public class ShopSetting {

    private static final int MAX_SLOT = Main.TotalSlots - 1;

    private static final SuggestionProvider<CommandSourceStack> SHOP_SUGGEST = (context, builder) -> {
        ShopDataManager.getInstance().getAllShopNames().forEach(builder::suggest);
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