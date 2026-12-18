package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.Team;

/**
 * 購入コスト1つ分。
 * ITEM         : アイテムを count 個消費
 * SCORE_PLAYER : スコアボード objective の「プレイヤー名」のスコアを amount 消費
 * SCORE_TEAM   : スコアボード objective の「所属チーム名」のスコアを amount 消費
 */
public class ShopCost {

    public enum Type {
        ITEM("item", "アイテム"),
        SCORE_PLAYER("score_player", "スコア(個人)"),
        SCORE_TEAM("score_team", "スコア(チーム)");

        private final String id;
        private final String label;

        Type(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public String getId() {
            return id;
        }

        public String getLabel() {
            return label;
        }

        public boolean isScore() {
            return this != ITEM;
        }

        public static Type byId(String id) {
            for (Type t : values()) {
                if (t.id.equals(id)) return t;
            }
            return ITEM;
        }
    }

    public static final int MAX_AMOUNT = 1_000_000;

    private final Type type;
    private final ItemStack item;     // ITEM のときのみ使用（count は amount で管理）
    private final String objective;   // SCORE_* のときのみ使用
    private final int amount;         // アイテム数 or スコア量

    private ShopCost(Type type, ItemStack item, String objective, int amount) {
        this.type = type;
        this.item = item;
        this.objective = objective;
        this.amount = amount;
    }

    public static ShopCost ofItem(ItemStack stack, int count) {
        ItemStack copy = stack.copy();
        copy.setCount(1);
        return new ShopCost(Type.ITEM, copy, "", Math.max(1, count));
    }

    public static ShopCost ofItem(ItemStack stack) {
        return ofItem(stack, stack.getCount());
    }

    public static ShopCost ofScore(String objective, int amount, boolean team) {
        return new ShopCost(team ? Type.SCORE_TEAM : Type.SCORE_PLAYER, ItemStack.EMPTY, objective, Math.max(0, amount));
    }

    public Type getType() {
        return type;
    }

    /** 1個分のアイテム（比較用） */
    public ItemStack getItem() {
        return item.copy();
    }

    /** 表示用：個数をセットしたアイテム */
    public ItemStack getDisplayStack() {
        if (type == Type.ITEM) {
            ItemStack s = item.copy();
            s.setCount(Math.min(amount, Math.max(1, s.getMaxStackSize())));
            return s;
        }
        return new ItemStack(type == Type.SCORE_TEAM ? Items.WHITE_BANNER : Items.PAPER);
    }

    public String getObjective() {
        return objective;
    }

    public int getAmount() {
        return amount;
    }

    /** 量だけ変えたコピー（買い取りのお返しの計算用） */
    public ShopCost withAmount(int newAmount) {
        return new ShopCost(type, item.copy(), objective, Math.max(0, Math.min(MAX_AMOUNT, newAmount)));
    }

    public boolean isValid() {
        if (type == Type.ITEM) return !item.isEmpty() && amount > 0;
        return objective != null && !objective.isEmpty();
    }

    /**
     * スコアの保持者名を返す。
     * 個人 → プレイヤー名 / チーム → 所属チーム名（未所属なら null）
     */
    public String getScoreHolder(Player player) {
        if (type == Type.SCORE_PLAYER) {
            return player.getScoreboardName();
        }
        if (type == Type.SCORE_TEAM) {
            Team team = player.getTeam();
            return team == null ? null : team.getName();
        }
        return null;
    }

    /** クライアント用スコアスナップショットのキー */
    public String getScoreKey() {
        return type.getId() + ":" + objective;
    }

    public String getDescription() {
        switch (type) {
            case ITEM:
                String durability = item.isDamaged() ? "（耐久" + (item.getMaxDamage() - item.getDamageValue()) + "以上）" : "";
                return item.getHoverName().getString() + durability + " × " + amount;
            case SCORE_PLAYER:
                return "スコア[" + objective + "] " + amount + " (個人)";
            case SCORE_TEAM:
                return "スコア[" + objective + "] " + amount + " (チーム)";
            default:
                return "?";
        }
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", type.getId());
        tag.putInt("amount", amount);
        if (type == Type.ITEM) {
            tag.put("item", item.save(new CompoundTag()));
        } else {
            tag.putString("objective", objective);
        }
        return tag;
    }

    public static ShopCost fromNbt(CompoundTag tag) {
        Type type = Type.byId(tag.getString("type"));
        int amount = tag.getInt("amount");
        if (type == Type.ITEM) {
            ItemStack stack = ItemStack.of(tag.getCompound("item"));
            return ofItem(stack, amount);
        }
        return ofScore(tag.getString("objective"), amount, type == Type.SCORE_TEAM);
    }
}
