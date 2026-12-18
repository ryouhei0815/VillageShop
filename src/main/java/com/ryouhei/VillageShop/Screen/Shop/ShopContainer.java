package com.ryouhei.VillageShop.Screen.Shop;


import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.Screen.ModContainers;
import com.ryouhei.VillageShop.Screen.Slots.ShopSlot;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ShopContainer extends AbstractContainerMenu {
    private final Container inventory;
    public static final int size = Main.SlotSize;

    public ShopContainer(int id, Inventory playerInventory) {
        this(id, playerInventory, new SimpleContainer(size));
    }


    public ShopContainer(int id, Inventory playerInventory, Container inventory) {
        super(ModContainers.SHOP_CONTAINER.get(), id);
        this.inventory = inventory;

        for(int i = 0; i < size; ++i) {
            int row = i / Main.SlotColumns;
            int column = i % Main.SlotColumns;
            this.addSlot(new ShopSlot(inventory, i, 8 + column * Main.SlotPx, 18 + row * Main.SlotPx));
        }

        // プレイヤーのインベントリはショップ画面に表示しない
    }

    @Override
    public boolean stillValid(Player player) {
        return inventory.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY; // クイック移動を無効化
    }

    // ショップスロットのみをクリック可能にする
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // スロットIDの範囲チェックを強化
        if (slotId >= 0 && slotId < size && slotId < slots.size()) {
            // ショップスロットのクリック処理
            super.clicked(slotId, button, clickType, player);
        } else {
            // ショップスロット以外は何もしない
        }
    }
}
