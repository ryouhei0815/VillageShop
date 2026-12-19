package com.ryouhei.VillageShop.Data.ShopData;

import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.OpenShopEditorPacket;
import com.ryouhei.VillageShop.net.ShopPackets.OpenShopListPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;

import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;

import java.util.ArrayList;
import java.util.List;

/** 設定UIまわりのサーバー処理 */
public class ShopEditorService {

    public static final int PERMISSION_LEVEL = 2;

    public static boolean canEdit(ServerPlayer player) {
        return player.hasPermissions(PERMISSION_LEVEL);
    }

    /** ショップ一覧画面を開く */
    public static void openList(ServerPlayer player) {
        openList(player, -1);
    }

    /**
     * ショップ一覧画面を開く。
     * bindEntityId >= 0 のときは「選んだショップをそのエンティティに紐づける」モードで開く。
     */
    public static void openList(ServerPlayer player, int bindEntityId) {
        if (!canEdit(player)) return;
        List<String> names = new ArrayList<>(ShopDataManager.getInstance().getAllShopNames());
        names.sort(String::compareTo);
        NetworkHandler.sendToPlayer(new OpenShopListPacket(names, bindEntityId), player);
    }

    /** エンティティに shopName タグを付けてからエディタを開く */
    public static void bindAndOpen(ServerPlayer player, int entityId, String shopName) {
        if (!canEdit(player) || !isValidName(shopName)) return;
        Entity entity = player.level().getEntity(entityId);
        if (entity == null || entity.distanceToSqr(player) > 16 * 16) {
            player.sendSystemMessage(Component.literal("対象のエンティティが見つかりません").withStyle(ChatFormatting.RED));
            return;
        }
        ShopBinding.setShopName(entity, shopName);
        player.sendSystemMessage(Component.literal(entity.getName().getString() + " にショップ '" + shopName + "' を紐づけました").withStyle(ChatFormatting.GREEN));
        openEditor(player, shopName, entity);
    }

    /** エディタ画面を開く（ショップが無ければ作成） */
    public static void openEditor(ServerPlayer player, String shopName) {
        openEditor(player, shopName, null);
    }

    /**
     * エディタを開く。npc を渡すと（右クリックした NPC など）、そのNPCのセリフもエディタで編集できる
     */
    public static void openEditor(ServerPlayer player, String shopName, Entity npc) {
        if (!canEdit(player)) return;
        if (!isValidName(shopName)) {
            player.sendSystemMessage(Component.literal("ショップ名が不正です").withStyle(ChatFormatting.RED));
            return;
        }
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        CompoundTag data = shop.getDataTag();
        if (npc != null && npc.distanceToSqr(player) <= 16 * 16) {
            data.putInt("npcId", npc.getId());
            data.putString("npcName", npc.getName().getString());
            data.putString("greeting", ShopBinding.getGreeting(npc));
        }
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(data, getObjectiveNames(player)), player);
    }

    /** エディタからNPCのセリフを変更（空なら消す）。保存したらエディタに戻す */
    public static void setGreeting(ServerPlayer player, String shopName, int entityId, String greeting) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        Entity entity = player.level().getEntity(entityId);
        if (entity == null || entity.distanceToSqr(player) > 16 * 16) {
            player.sendSystemMessage(Component.literal("対象のNPCが見つかりません（近くで開き直してください）").withStyle(ChatFormatting.RED));
            return;
        }
        ShopBinding.setGreeting(entity, greeting);
        boolean cleared = ShopBinding.getGreeting(entity).isEmpty();
        player.displayClientMessage(Component.literal(entity.getName().getString()
                + (cleared ? " のセリフを消しました" : " のセリフを保存しました")).withStyle(ChatFormatting.GREEN), true);
        openEditor(player, shopName, entity);
    }

    /** UI からのスロット保存（entry が null なら削除） */
    public static void saveSlot(ServerPlayer player, String shopName, int slot, CompoundTag entry) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (slot < 0 || slot >= Main.TotalSlots || !isValidName(shopName)) return;

        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);

        if (entry == null) {
            shop.setShopItem(slot, null);
            player.displayClientMessage(Component.literal("スロット " + slot + " を削除しました").withStyle(ChatFormatting.YELLOW), true);
        } else {
            ShopData parsed = ShopData.fromNbt(entry);
            if (!parsed.isSellable()) {
                player.displayClientMessage(Component.literal("販売アイテムが空です").withStyle(ChatFormatting.RED), true);
                return;
            }
            // 条件・コマンドを変えたときだけ、間違いがないか確かめる
            ShopExtras before = shop.getShopItem(slot).map(ShopData::getExtras).orElse(ShopExtras.NONE);
            String error = parsed.getExtras().equals(before) ? null : ShopExtrasService.check(player.server, parsed.getExtras());
            if (error != null) {
                player.sendSystemMessage(Component.literal("スロット " + slot + " は保存していません。" + error).withStyle(ChatFormatting.RED));
                CompoundTag data = shop.getDataTag();
                data.putString("saveError", error);
                NetworkHandler.sendToPlayer(new OpenShopEditorPacket(data, getObjectiveNames(player)), player);
                return;
            }
            ShopData fixed = parsed.withSlot(slot);
            shop.setShopItem(slot, fixed);
            player.displayClientMessage(Component.literal("スロット " + slot + " を保存しました").withStyle(ChatFormatting.GREEN), true);
        }

        shop.syncToAllPlayers();
        // エディタに最新状態を返す
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(shop.getDataTag(), getObjectiveNames(player)), player);
    }

    /** エディタから見た目（テーマ）を変更 */
    public static void setTheme(ServerPlayer player, String shopName, String themeId) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName) || !ShopTheme.isValidId(themeId)) return;

        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        ShopTheme theme = ShopTheme.byId(themeId);
        shop.setTheme(theme);
        player.displayClientMessage(Component.literal("見た目を「" + theme.getDisplayName() + "」にしました").withStyle(ChatFormatting.GREEN), true);
        shop.syncToAllPlayers();
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(shop.getDataTag(), getObjectiveNames(player)), player);
    }

    /** エディタから購入画面の並べ方（マス目・リスト）を変更 */
    public static void setListLayout(ServerPlayer player, String shopName, boolean list) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName)) return;
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        shop.setListLayout(list);
        player.displayClientMessage(Component.literal("購入画面を「" + (list ? "リスト" : "マス目") + "」にしました").withStyle(ChatFormatting.GREEN), true);
        shop.syncToAllPlayers();
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(shop.getDataTag(), getObjectiveNames(player)), player);
    }

    /** エディタから表示名を変更。編集画面を閉じるときにも届くので、画面は開き直さない */
    public static void setDisplayName(ServerPlayer player, String shopName, String name) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName)) return;
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        shop.setDisplayName(name);
        shop.syncToAllPlayers();
    }

    /** エディタからページの名前（カテゴリ）を変更。編集画面を閉じるときにも届くので、画面は開き直さない */
    public static void setPageName(ServerPlayer player, String shopName, int page, String name) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName) || page < 0 || page >= Main.MaxPages) return;
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        shop.setPageName(page, name);
        shop.syncToAllPlayers();
    }

    /** エディタでスロットを入れ替える（ドラッグ＆ドロップ） */
    public static void swapSlots(ServerPlayer player, String shopName, int a, int b) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName) || a < 0 || b < 0 || a >= Main.TotalSlots || b >= Main.TotalSlots) return;
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        shop.swapSlots(a, b);
        player.displayClientMessage(Component.literal("スロット " + a + " と " + b + " を入れ替えました").withStyle(ChatFormatting.GREEN), true);
        shop.syncToAllPlayers();
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(shop.getDataTag(), getObjectiveNames(player)), player);
    }

    /** 店番のセリフの場面（キー） */
    public static final String[] KEEPER_SITUATIONS = {"idle", "selected", "poor", "soldout", "bought", "locked"};
    public static final int MAX_KEEPER_LINES = 20;
    public static final int MAX_KEEPER_LINE_LENGTH = 40;

    /** エディタから店番のセリフを保存（場面ごとに最大20個・1つ40文字まで） */
    public static void setKeeperLines(ServerPlayer player, String shopName, CompoundTag lines) {
        if (!canEdit(player)) {
            player.sendSystemMessage(Component.literal("権限がありません").withStyle(ChatFormatting.RED));
            return;
        }
        if (!isValidName(shopName) || lines == null) return;
        CompoundTag clean = new CompoundTag();
        for (String key : KEEPER_SITUATIONS) {
            net.minecraft.nbt.ListTag src = lines.getList(key, net.minecraft.nbt.Tag.TAG_STRING);
            net.minecraft.nbt.ListTag dst = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < src.size() && dst.size() < MAX_KEEPER_LINES; i++) {
                String line = src.getString(i).strip();
                if (line.isEmpty()) continue;
                if (line.length() > MAX_KEEPER_LINE_LENGTH) line = line.substring(0, MAX_KEEPER_LINE_LENGTH);
                dst.add(net.minecraft.nbt.StringTag.valueOf(line));
            }
            if (!dst.isEmpty()) clean.put(key, dst);
        }
        ServerShopData shop = ShopDataManager.getInstance().getOrCreateShop(shopName);
        shop.setKeeperLines(clean);
        player.displayClientMessage(Component.literal("店番のセリフを保存しました").withStyle(ChatFormatting.GREEN), true);
        shop.syncToAllPlayers();
        NetworkHandler.sendToPlayer(new OpenShopEditorPacket(shop.getDataTag(), getObjectiveNames(player)), player);
    }

    public static List<String> getObjectiveNames(ServerPlayer player) {
        List<String> list = new ArrayList<>();
        for (Objective o : player.getScoreboard().getObjectives()) {
            list.add(o.getName());
        }
        list.sort(String::compareTo);
        return list;
    }

    // ファイル名として使うので最低限チェック
    public static boolean isValidName(String name) {
        return name != null && !name.isBlank() && name.length() <= 64
                && !name.contains("/") && !name.contains("\\") && !name.contains("..")
                && !name.contains(":") && !name.contains("*") && !name.contains("?")
                && !name.contains("\"") && !name.contains("<") && !name.contains(">") && !name.contains("|");
    }
}
