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
            int row = i / 9;
            int column = i % 9;
            this.addSlot(new ShopSlot(inventory, i, 8 + column * 18, 18 + row * 18));
        }

        // プレイヤーインベントリのオフセットを計算
        int inventoryStartY = 32 +(18*size/9); // ショップスロットの下+余白

        // メインインベントリ（3行）
        for(int row = 0; row < 3; ++row) {
            for(int column = 0; column < 9; ++column) {
                int index = column + row * 9 + 9;
                int x = 8 + column * 18;
                int y = inventoryStartY + row * 18;
                this.addSlot(new Slot(playerInventory, index, x, y));
            }
        }

        // ホットバー
        int hotbarY = inventoryStartY + 58; // メインインベントリの下
        for(int column = 0; column < 9; ++column) {
            int x = 8 + column * 18;
            this.addSlot(new Slot(playerInventory, column, x, hotbarY));
        }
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
            // プレイヤーインベントリのクリックは無視
            // 何もしない
        }
    }
}
