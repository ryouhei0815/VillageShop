package com.ryouhei.VillageShop.Screen.Slots;

import com.ryouhei.VillageShop.Data.ShopData.ClientShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopData;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public class ShopSlot extends Slot {
    public ShopSlot(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack getItem() {
        Optional<ShopData> shopData = ClientShopData.getShopItemOnPage(getSlotIndex());
        return shopData.map(ShopData::getItemStack).orElse(ItemStack.EMPTY);
    }
    @Override
    public void setChanged() {
        // 何もしない（ショップスロットは変更されない）
    }

    @Override
    public int getMaxStackSize() {
        return 64; // 通常のアイテムと同じ
    }
}
