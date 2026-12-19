package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * 商品の追加設定：購入条件（進捗・タグ）と、買ったときに動くコマンド。
 *
 * @param advancement 達成が必要な進捗の ID（空 = なし）
 * @param tag         付いている必要があるタグ（/tag で付けるもの。空 = なし）
 * @param reason      買えないときに出す説明（空 = 自動で作る）
 * @param commands    買ったときに動くコマンド。1つでもあれば、アイテムは渡さない（表示用になる）
 * @param hidden      コマンドの中身を伏せたデータか（OP 以外のクライアントに送るもの）
 */
public record ShopExtras(String advancement, String tag, String reason, List<String> commands, boolean hidden) {
    public static final int MAX_COMMANDS = 4;
    public static final int MAX_COMMAND_LENGTH = 256;
    public static final int MAX_REASON_LENGTH = 40;
    public static final int MAX_NAME_LENGTH = 128;
    public static final ShopExtras NONE = new ShopExtras("", "", "", List.of(), false);

    public ShopExtras {
        advancement = clean(advancement, MAX_NAME_LENGTH);
        tag = clean(tag, MAX_NAME_LENGTH);
        reason = clean(reason, MAX_REASON_LENGTH);
        List<String> list = new ArrayList<>();
        for (String c : commands) {
            String line = clean(c, MAX_COMMAND_LENGTH + 1);
            if (line.startsWith("/")) line = line.substring(1).strip();
            if (!line.isEmpty() && list.size() < MAX_COMMANDS) list.add(line);
        }
        commands = List.copyOf(list);
    }

    private static String clean(String s, int max) {
        String t = s == null ? "" : s.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

    public boolean hasCondition() {
        return !advancement.isEmpty() || !tag.isEmpty();
    }

    /** 買うとコマンドが動く商品か */
    public boolean isCommandProduct() {
        return hidden || !commands.isEmpty();
    }

    public boolean isEmpty() {
        return !hasCondition() && reason.isEmpty() && !isCommandProduct();
    }

    public ShopExtras withCondition(String newAdvancement, String newTag, String newReason) {
        return new ShopExtras(newAdvancement, newTag, newReason, commands, hidden);
    }

    public ShopExtras withCommands(List<String> newCommands) {
        return new ShopExtras(advancement, tag, reason, newCommands, false);
    }

    // ===== NBT（商品のデータに項目を足す） =====

    public void write(CompoundTag item) {
        if (hasCondition() || !reason.isEmpty()) {
            CompoundTag need = new CompoundTag();
            if (!advancement.isEmpty()) need.putString("advancement", advancement);
            if (!tag.isEmpty()) need.putString("tag", tag);
            if (!reason.isEmpty()) need.putString("reason", reason);
            item.put("need", need);
        }
        if (!commands.isEmpty()) {
            ListTag list = new ListTag();
            for (String c : commands) list.add(StringTag.valueOf(c));
            item.put("commands", list);
        }
        if (hidden) item.putBoolean("hasCommands", true);
    }

    public static ShopExtras read(CompoundTag item) {
        CompoundTag need = item.getCompound("need");
        ListTag list = item.getList("commands", Tag.TAG_STRING);
        List<String> commands = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) commands.add(list.getString(i));
        return new ShopExtras(need.getString("advancement"), need.getString("tag"), need.getString("reason"),
                commands, commands.isEmpty() && item.getBoolean("hasCommands"));
    }

    /** お客さんに送るデータから、コマンドの中身を消す（コマンドの商品だということだけ残す） */
    public static void hideCommands(CompoundTag item) {
        if (item.getList("commands", Tag.TAG_STRING).isEmpty()) return;
        item.remove("commands");
        item.putBoolean("hasCommands", true);
    }
}
