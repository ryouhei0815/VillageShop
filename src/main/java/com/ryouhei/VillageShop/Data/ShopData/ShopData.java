package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/**
 * ショップの1スロット分のデータ。
 * 販売アイテム + 最大4つのコスト + 支払い条件（すべて必要 / いずれか1つ）
 */
public class ShopData {
    public static final int MAX_COSTS = 4;
    public static final int MAX_SELL_COUNT = 6400;
    public static final int MAX_LIMIT = 999999;
    public static final int MAX_STOCK = 999999;
    public static final int MAX_RESTOCK_MINUTES = 100000;
    public static final int MAX_CATEGORY_LENGTH = 16;

    private final int slotNo;
    private final ItemStack itemStack;     // 販売アイテム（count は sellCount で管理）
    private final int sellCount;
    private final List<ShopCost> costs;    // 最大4つ
    private final boolean requiresAll;     // true: すべて必要 / false: いずれか1つ
    private final int limit;               // 1人あたりの購入回数の上限（0 = 無制限）
    private final int stock;               // 全員共通の在庫（取引の回数。0 = 無制限）
    private final int restockMinutes;      // 在庫を満タンに戻す間隔（分。0 = 自動で補充しない）
    private final int buybackRate;         // 買い取り率（%。0 = 買い取らない）
    private final String category;         // カテゴリ（空 = なし）
    /** この版が知らない項目（新しい版の MOD が書いたもの）。消さずにそのまま保存・送信する */
    private CompoundTag unknown = new CompoundTag();
    private static final Set<String> KNOWN_KEYS = Set.of("item", "sellCount", "costs", "requiresAll", "slot", "limit",
            "stock", "restock", "buyback", "category", "heroSale", "currency1", "currency2", "requiresBoth");

    private final boolean heroSale;        // 村の英雄の効果で値引きするか（レベル1ごとに5%）

    /** 村の英雄の効果1レベルあたりの値引き（%） */
    public static final int HERO_DISCOUNT_PER_LEVEL = 5;

    public ShopData(ItemStack itemStack, int sellCount, List<ShopCost> costs, boolean requiresAll, int slot) {
        this(itemStack, sellCount, costs, requiresAll, slot, 0);
    }

    public ShopData(ItemStack itemStack, int sellCount, List<ShopCost> costs, boolean requiresAll, int slot, int limit) {
        this(itemStack, sellCount, costs, requiresAll, slot, limit, 0, 0, 0, "");
    }

    public ShopData(ItemStack itemStack, int sellCount, List<ShopCost> costs, boolean requiresAll, int slot, int limit,
                    int stock, int restockMinutes, int buybackRate, String category) {
        this(itemStack, sellCount, costs, requiresAll, slot, limit, stock, restockMinutes, buybackRate, category, false);
    }

    public ShopData(ItemStack itemStack, int sellCount, List<ShopCost> costs, boolean requiresAll, int slot, int limit,
                    int stock, int restockMinutes, int buybackRate, String category, boolean heroSale) {
        ItemStack copy = itemStack.copy();
        copy.setCount(1);
        this.itemStack = copy;
        this.sellCount = Math.max(1, Math.min(MAX_SELL_COUNT, sellCount));
        List<ShopCost> list = new ArrayList<>();
        for (ShopCost c : costs) {
            if (c != null && c.isValid() && list.size() < MAX_COSTS) list.add(c);
        }
        this.costs = Collections.unmodifiableList(list);
        this.requiresAll = requiresAll;
        this.slotNo = slot;
        this.limit = Math.max(0, Math.min(MAX_LIMIT, limit));
        this.stock = Math.max(0, Math.min(MAX_STOCK, stock));
        this.restockMinutes = Math.max(0, Math.min(MAX_RESTOCK_MINUTES, restockMinutes));
        this.buybackRate = Math.max(0, Math.min(100, buybackRate));
        String cat = category == null ? "" : category.strip();
        this.category = cat.length() > MAX_CATEGORY_LENGTH ? cat.substring(0, MAX_CATEGORY_LENGTH) : cat;
        this.heroSale = heroSale;
    }

    /** 旧形式（通貨2つ）との互換コンストラクタ */
    public ShopData(ItemStack itemStack, ItemStack currencyStack1, ItemStack currencyStack2, boolean requiresBoth, int slot) {
        this(itemStack, itemStack.getCount(), legacyCosts(currencyStack1, currencyStack2), requiresBoth, slot);
    }

    private static List<ShopCost> legacyCosts(ItemStack c1, ItemStack c2) {
        List<ShopCost> list = new ArrayList<>();
        if (c1 != null && !c1.isEmpty()) list.add(ShopCost.ofItem(c1));
        if (c2 != null && !c2.isEmpty()) list.add(ShopCost.ofItem(c2));
        return list;
    }

    // ===== ゲッター =====

    /** 表示用（個数はスタック上限まで） */
    public ItemStack getItemStack() {
        ItemStack s = itemStack.copy();
        s.setCount(Math.min(sellCount, Math.max(1, s.getMaxStackSize())));
        return s;
    }

    /** 1個分の販売アイテム */
    public ItemStack getBaseItem() {
        return itemStack.copy();
    }

    public int getSellCount() {
        return sellCount;
    }

    public List<ShopCost> getCosts() {
        return costs;
    }

    public boolean requiresAllCosts() {
        return requiresAll;
    }

    public int getSlotNo() {
        return slotNo;
    }

    /** 1人あたりの購入回数の上限（0 = 無制限） */
    public int getLimit() {
        return limit;
    }

    public boolean hasLimit() {
        return limit > 0;
    }

    /** あと何回買えるか（purchased = これまでに買った回数。無制限なら Integer.MAX_VALUE） */
    public int getRemaining(int purchased) {
        return hasLimit() ? Math.max(0, limit - purchased) : Integer.MAX_VALUE;
    }

    /** 全員共通の在庫（取引の回数。0 = 無制限） */
    public int getStock() {
        return stock;
    }

    public boolean hasStock() {
        return stock > 0;
    }

    /** 在庫を満タンに戻す間隔（分。0 = 自動で補充しない） */
    public int getRestockMinutes() {
        return restockMinutes;
    }

    /** 買い取り率（%。0 = 買い取らない） */
    public int getBuybackRate() {
        return buybackRate;
    }

    public boolean canBuyBack() {
        return buybackRate > 0;
    }

    /** 1回売ったときにもらえるもの（コストに買い取り率をかけたもの。いずれか1つのときは最初のコストだけ）。0個になるものは除く */
    public List<ShopCost> getBuybackRewards() {
        List<ShopCost> list = new ArrayList<>();
        if (!canBuyBack()) return list;
        List<ShopCost> base = requiresAll ? costs : (costs.isEmpty() ? costs : costs.subList(0, 1));
        for (ShopCost c : base) {
            int amount = c.getAmount() * buybackRate / 100;
            if (amount > 0) list.add(c.withAmount(amount));
        }
        return list;
    }

    /** カテゴリ（空 = なし） */
    public String getCategory() {
        return category;
    }

    public boolean isSellable() {
        return !itemStack.isEmpty();
    }

    // 新しい値で作り直すヘルパー
    public ShopData withSell(ItemStack item, int count) {
        return new ShopData(item, count, costs, requiresAll, slotNo, limit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withSlot(int slot) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slot, limit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withStock(int newStock, int newRestockMinutes) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slotNo, limit, newStock, newRestockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withBuyback(int rate) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slotNo, limit, stock, restockMinutes, rate, category, heroSale).keepUnknown(this);
    }

    public ShopData withHeroSale(boolean on) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slotNo, limit, stock, restockMinutes, buybackRate, category, on).keepUnknown(this);
    }

    /** 村の英雄の効果で値引きするか */
    public boolean hasHeroSale() {
        return heroSale;
    }

    /** プレイヤーの村の英雄のレベル（効果がなければ 0） */
    public static int heroLevel(Player player) {
        net.minecraft.world.effect.MobEffectInstance e = player.getEffect(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE);
        return e == null ? 0 : e.getAmplifier() + 1;
    }

    /** このプレイヤーへの値引き（%。セール対象外や効果なしなら 0） */
    public int discountPercent(Player player) {
        return heroSale && player != null ? Math.min(100, heroLevel(player) * HERO_DISCOUNT_PER_LEVEL) : 0;
    }

    /** このプレイヤーが実際に払う価格にしたもの（値引きがなければ自分自身） */
    public ShopData forPlayer(Player player) {
        int pct = discountPercent(player);
        if (pct <= 0) return this;
        List<ShopCost> list = new ArrayList<>();
        for (ShopCost c : costs) {
            int amount = (int) Math.ceil(c.getAmount() * (100 - pct) / 100.0);
            list.add(c.withAmount(Math.max(c.getAmount() > 0 ? 1 : 0, amount)));
        }
        return new ShopData(itemStack, sellCount, list, requiresAll, slotNo, limit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withCategory(String newCategory) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slotNo, limit, stock, restockMinutes, buybackRate, newCategory, heroSale).keepUnknown(this);
    }

    public ShopData withCost(int index, ShopCost cost) {
        List<ShopCost> list = new ArrayList<>(costs);
        if (index < list.size()) {
            if (cost == null) list.remove(index);
            else list.set(index, cost);
        } else if (cost != null) {
            list.add(cost);
        }
        return new ShopData(itemStack, sellCount, list, requiresAll, slotNo, limit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withRequiresAll(boolean all) {
        return new ShopData(itemStack, sellCount, costs, all, slotNo, limit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    public ShopData withLimit(int newLimit) {
        return new ShopData(itemStack, sellCount, costs, requiresAll, slotNo, newLimit, stock, restockMinutes, buybackRate, category, heroSale).keepUnknown(this);
    }

    // ===== NBT =====

    /** もとの商品が持っていた、この版が知らない項目を引き継ぐ（もとがなければ何もしない） */
    public ShopData keepUnknown(ShopData from) {
        if (from != null) this.unknown = from.unknown.copy();
        return this;
    }

    private ShopData readUnknown(CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            if (!KNOWN_KEYS.contains(key)) unknown.put(key, tag.get(key).copy());
        }
        return this;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = unknown.copy();
        tag.put("item", itemStack.save(new CompoundTag()));
        tag.putInt("sellCount", sellCount);
        ListTag list = new ListTag();
        for (ShopCost c : costs) list.add(c.toNbt());
        tag.put("costs", list);
        tag.putBoolean("requiresAll", requiresAll);
        tag.putInt("slot", slotNo);
        if (limit > 0) tag.putInt("limit", limit);
        if (stock > 0) tag.putInt("stock", stock);
        if (restockMinutes > 0) tag.putInt("restock", restockMinutes);
        if (buybackRate > 0) tag.putInt("buyback", buybackRate);
        if (!category.isEmpty()) tag.putString("category", category);
        if (heroSale) tag.putBoolean("heroSale", true);
        return tag;
    }

    public static ShopData fromNbt(CompoundTag tag) {
        ItemStack itemStack = ItemStack.of(tag.getCompound("item"));
        int slotNo = tag.getInt("slot");

        // 新形式
        if (tag.contains("costs", Tag.TAG_LIST)) {
            int sellCount = tag.contains("sellCount") ? tag.getInt("sellCount") : itemStack.getCount();
            List<ShopCost> costs = new ArrayList<>();
            ListTag list = tag.getList("costs", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                costs.add(ShopCost.fromNbt(list.getCompound(i)));
            }
            return new ShopData(itemStack, sellCount, costs, tag.getBoolean("requiresAll"), slotNo, tag.getInt("limit"),
                    tag.getInt("stock"), tag.getInt("restock"), tag.getInt("buyback"), tag.getString("category"),
                    tag.getBoolean("heroSale")).readUnknown(tag);
        }

        // 旧形式（currency1 / currency2 / requiresBoth）
        ItemStack c1 = ItemStack.of(tag.getCompound("currency1"));
        ItemStack c2 = tag.contains("currency2") ? ItemStack.of(tag.getCompound("currency2")) : ItemStack.EMPTY;
        return new ShopData(itemStack, c1, c2, tag.getBoolean("requiresBoth"), slotNo);
    }

    // ===== 表示 =====

    public String getCurrencyInfo() {
        if (costs.isEmpty()) return "無料";
        StringBuilder sb = new StringBuilder();
        String sep = requiresAll ? " + " : " または ";
        for (int i = 0; i < costs.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(costs.get(i).getDescription());
        }
        return sb.toString();
    }

    // ===== 支払い判定 =====

    /**
     * 支払いに使うコストを選ぶ。
     * すべて必要 → 全コスト（同じアイテム/同じスコアは合算して判定）
     * いずれか1つ → 払える最初のコスト1つ
     * 払えない場合は null。コストが無ければ空リスト（無料）。
     */
    public List<ShopCost> selectPayment(Player player, ScoreProvider scores) {
        if (costs.isEmpty()) return Collections.emptyList();

        if (requiresAll) {
            return canAffordAll(player, scores, costs) ? costs : null;
        }
        for (ShopCost c : costs) {
            if (canAffordAll(player, scores, Collections.singletonList(c))) {
                return Collections.singletonList(c);
            }
        }
        return null;
    }

    public boolean canAfford(Player player, ScoreProvider scores) {
        return selectPayment(player, scores) != null;
    }

    /** 個別のコストを払えるか（ツールチップの✔✘表示用） */
    public static boolean canAffordSingle(Player player, ScoreProvider scores, ShopCost cost) {
        return canAffordAll(player, scores, Collections.singletonList(cost));
    }

    private static boolean canAffordAll(Player player, ScoreProvider scores, List<ShopCost> list) {
        // アイテムは同種をまとめて必要数を合算
        List<ItemStack> itemKeys = new ArrayList<>();
        List<Integer> itemNeeds = new ArrayList<>();
        // スコアは種類+objectiveで合算
        Map<String, Integer> scoreNeeds = new LinkedHashMap<>();
        Map<String, ShopCost> scoreSample = new HashMap<>();

        for (ShopCost c : list) {
            if (c.getType() == ShopCost.Type.ITEM) {
                ItemStack key = c.getItem();
                int idx = -1;
                for (int i = 0; i < itemKeys.size(); i++) {
                    if (ItemStack.isSameItemSameTags(itemKeys.get(i), key)) {
                        idx = i;
                        break;
                    }
                }
                if (idx < 0) {
                    itemKeys.add(key);
                    itemNeeds.add(c.getAmount());
                } else {
                    itemNeeds.set(idx, itemNeeds.get(idx) + c.getAmount());
                }
            } else {
                scoreNeeds.merge(c.getScoreKey(), c.getAmount(), Integer::sum);
                scoreSample.putIfAbsent(c.getScoreKey(), c);
            }
        }

        for (int i = 0; i < itemKeys.size(); i++) {
            if (countItem(player, itemKeys.get(i)) < itemNeeds.get(i)) return false;
        }

        for (Map.Entry<String, Integer> e : scoreNeeds.entrySet()) {
            ShopCost sample = scoreSample.get(e.getKey());
            OptionalInt have = scores.getScore(sample, player);
            if (have.isEmpty()) return false;
            if (have.getAsInt() < e.getValue()) return false;
        }
        return true;
    }

    /**
     * 今の所持品・スコアで、この取引を最大何回できるか（limit で打ち切り）。
     * サーバーの購入処理と同じ順番で支払いを選び、仮想的に差し引きながら数える。
     */
    public int countAffordable(Player player, ScoreProvider scores, int limit) {
        if (!isSellable() || limit <= 0) return 0;
        if (costs.isEmpty()) return limit;

        Wallet wallet = new Wallet();
        for (ShopCost c : costs) {
            if (c.getType() == ShopCost.Type.ITEM) {
                if (wallet.itemIndex(c.getItem()) < 0) {
                    wallet.itemKeys.add(c.getItem());
                    wallet.itemHave.add(countItem(player, c.getItem()));
                }
            } else if (!wallet.scoreHave.containsKey(c.getScoreKey())) {
                OptionalInt v = scores.getScore(c, player);
                if (v.isPresent()) wallet.scoreHave.put(c.getScoreKey(), (long) v.getAsInt());
            }
        }

        int count = 0;
        while (count < limit) {
            List<ShopCost> pay = null;
            if (requiresAll) {
                if (wallet.canPay(costs)) pay = costs;
            } else {
                for (ShopCost c : costs) {
                    List<ShopCost> one = Collections.singletonList(c);
                    if (wallet.canPay(one)) {
                        pay = one;
                        break;
                    }
                }
            }
            if (pay == null) break;
            wallet.pay(pay);
            count++;
        }
        return count;
    }

    /** countAffordable 用の仮想財布 */
    private static class Wallet {
        final List<ItemStack> itemKeys = new ArrayList<>();
        final List<Integer> itemHave = new ArrayList<>();
        final Map<String, Long> scoreHave = new HashMap<>();

        int itemIndex(ItemStack key) {
            for (int i = 0; i < itemKeys.size(); i++) {
                if (ItemStack.isSameItemSameTags(itemKeys.get(i), key)) return i;
            }
            return -1;
        }

        boolean canPay(List<ShopCost> list) {
            int[] needItems = new int[itemKeys.size()];
            Map<String, Long> needScores = new HashMap<>();
            for (ShopCost c : list) {
                if (c.getType() == ShopCost.Type.ITEM) {
                    needItems[itemIndex(c.getItem())] += c.getAmount();
                } else {
                    needScores.merge(c.getScoreKey(), (long) c.getAmount(), Long::sum);
                }
            }
            for (int i = 0; i < needItems.length; i++) {
                if (itemHave.get(i) < needItems[i]) return false;
            }
            for (Map.Entry<String, Long> e : needScores.entrySet()) {
                Long have = scoreHave.get(e.getKey());
                if (have == null || have < e.getValue()) return false;
            }
            return true;
        }

        void pay(List<ShopCost> list) {
            for (ShopCost c : list) {
                if (c.getType() == ShopCost.Type.ITEM) {
                    int i = itemIndex(c.getItem());
                    itemHave.set(i, itemHave.get(i) - c.getAmount());
                } else {
                    scoreHave.merge(c.getScoreKey(), -(long) c.getAmount(), Long::sum);
                }
            }
        }
    }

    public static int countItem(Player player, ItemStack key) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (ItemStack.isSameItemSameTags(stack, key)) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
