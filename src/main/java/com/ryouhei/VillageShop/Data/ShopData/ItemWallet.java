package com.ryouhei.VillageShop.Data.ShopData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 持ち物からアイテムのコストを払う計算。払えるかの判定と、実際に減らす処理の両方で同じものを使う。
 *
 * コストとして受け取れるアイテム:
 * - コストに NBT の指定がない（耐久以外の NBT がない）→ 同じ種類なら、名前・エンチャントなどが付いていてもよい
 * - コストに NBT の指定がある → 耐久以外の NBT が同じもの
 * - 耐久はどちらの場合も、残りがコストのアイテム以上あればよい
 */
public class ItemWallet {
    private final List<ItemStack> stacks;
    private final int[] left;
    private final ItemStack product;
    /** コスト → 使ってよいスロット（使う順） */
    private final Map<ShopCost, int[]> candidates = new HashMap<>();

    /** @param product 売っている商品。まとめ買いの途中で、今買った商品を材料に使ってしまわないために見る */
    public ItemWallet(List<ItemStack> stacks, ItemStack product) {
        this.stacks = stacks;
        this.product = product;
        this.left = new int[stacks.size()];
        for (int i = 0; i < left.length; i++) left[i] = stacks.get(i).getCount();
    }

    // ===== 判定 =====

    public static boolean accepts(ItemStack key, ItemStack stack) {
        if (key.isEmpty() || stack.isEmpty() || !stack.is(key.getItem())) return false;
        if (ItemStack.isSameItemSameTags(stack, key)) return true;
        if (remainingDurability(stack) < remainingDurability(key)) return false;

        CompoundTag want = withoutDamage(key);
        if (want.isEmpty()) return !hasContents(stack);   // 中身の入ったシュルカーボックスなどは、中身ごと消えるので使わない
        return want.equals(withoutDamage(stack)) && stack.areCapsCompatible(key);
    }

    private static int remainingDurability(ItemStack stack) {
        return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : Integer.MAX_VALUE;
    }

    private static CompoundTag withoutDamage(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return new CompoundTag();
        tag = tag.copy();
        tag.remove(ItemStack.TAG_DAMAGE);
        return tag;
    }

    private static boolean hasContents(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return false;
        return !tag.getList("Items", Tag.TAG_COMPOUND).isEmpty()
                || !tag.getCompound("BlockEntityTag").getList("Items", Tag.TAG_COMPOUND).isEmpty();
    }

    /** 使ってよいスロットを、なくなっても惜しくない順に並べる（指定どおり → 何も付いていない → 名前やエンチャント付き、それぞれ傷んだ物から） */
    private int[] slotsFor(ShopCost cost) {
        return candidates.computeIfAbsent(cost, c -> {
            ItemStack key = c.getItem();
            List<Integer> list = new ArrayList<>();
            for (int i = 0; i < left.length; i++) {
                ItemStack s = stacks.get(i);
                if (!accepts(key, s)) continue;
                boolean exact = ItemStack.isSameItemSameTags(s, key);
                if (!exact && ItemStack.isSameItemSameTags(s, product)) continue;
                list.add(i);
            }
            list.sort(Comparator.comparingInt((Integer i) -> ItemStack.isSameItemSameTags(stacks.get(i), key) ? 0
                            : withoutDamage(stacks.get(i)).isEmpty() ? 1 : 2)
                    .thenComparingInt(i -> remainingDurability(stacks.get(i))));
            return list.stream().mapToInt(Integer::intValue).toArray();
        });
    }

    /** このコストに使える個数 */
    public int count(ShopCost cost) {
        int n = 0;
        for (int i : slotsFor(cost)) n += left[i];
        return n;
    }

    // ===== 支払い =====

    /**
     * リストの中のアイテムのコストを全部払う。1つのアイテムを2つのコストに使うことはない。
     * 足りなければ何も減らさずに false
     */
    public boolean pay(List<ShopCost> costs) {
        List<ShopCost> items = new ArrayList<>();
        for (ShopCost c : costs) if (c.getType() == ShopCost.Type.ITEM) items.add(c);
        if (items.isEmpty()) return true;
        // 条件のきびしいコストから先に割り当てる（NBT 指定あり → 高い耐久が必要なもの）
        if (items.size() > 1) {
            items.sort(Comparator.comparingInt((ShopCost c) -> withoutDamage(c.getItem()).isEmpty() ? 1 : 0)
                    .thenComparing(c -> remainingDurability(c.getItem()), Comparator.reverseOrder()));
        }
        int[] before = left.clone();
        for (ShopCost c : items) {
            int need = c.getAmount();
            for (int i : slotsFor(c)) {
                int use = Math.min(need, left[i]);
                left[i] -= use;
                need -= use;
                if (need == 0) break;
            }
            if (need > 0) {
                System.arraycopy(before, 0, left, 0, left.length);
                return false;
            }
        }
        return true;
    }

    /** pay で払った分を、もとの持ち物から実際に減らす */
    public void commit() {
        for (int i = 0; i < left.length; i++) {
            ItemStack s = stacks.get(i);
            if (s.getCount() == left[i]) continue;
            if (left[i] <= 0) stacks.set(i, ItemStack.EMPTY);
            else s.setCount(left[i]);
        }
    }
}
