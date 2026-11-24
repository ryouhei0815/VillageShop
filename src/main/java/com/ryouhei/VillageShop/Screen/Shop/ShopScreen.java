package com.ryouhei.VillageShop.Screen.Shop;

import com.mojang.blaze3d.systems.RenderSystem;
import com.ryouhei.VillageShop.Data.ShopData.ClientShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopCost;
import com.ryouhei.VillageShop.Data.ShopData.ShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopTransaction;
import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.Screen.Editor.EditorWidgets;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.BuyItemPacket;
import com.ryouhei.VillageShop.net.ShopPackets.RequestShopEditorPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * ショップ画面
 * 左: 商品（クリックで選択 / Shift+クリックで1個即購入）
 * 右: ページ切り替え・選択中の商品・購入ボタン（1個 / 10個 / 64個 / 買えるだけ）
 */
public class ShopScreen extends AbstractContainerScreen<ShopContainer> {
    private static final ResourceLocation CHEST_TEXTURE = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final int VISIBLE_SLOTS = Main.SlotSize;
    private static final int VISIBLE_ROWS = VISIBLE_SLOTS / 9;

    // 右側パネル
    private static final int PANEL_W = 84;
    private static final int PANEL_H = 140;
    private static final int PANEL_GAP = 2;

    // コストアイコンの位置（スロット左上からの相対）: 左上, 右上, 左下, 右下
    private static final int[][] COST_ICON_POS = {{-1, -2}, {11, -2}, {-1, 10}, {11, 10}};

    /** 選択中の商品（全体のスロット番号, -1 = なし） */
    private int selectedSlot = -1;

    private Button prevPageButton;
    private Button nextPageButton;
    private final List<Button> buyButtons = new ArrayList<>();
    private Button buy10Button;
    private Button buy64Button;

    public ShopScreen(ShopContainer container, Inventory playerInventory, Component title) {
        super(container, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 114 + (VISIBLE_ROWS * 18);
        this.inventoryLabelY = this.imageHeight - 94;
    }

    private int panelX() {
        return leftPos + imageWidth + PANEL_GAP;
    }

    private int panelY() {
        return topPos;
    }

    @Override
    protected void init() {
        super.init();
        // 右パネルを含めて中央に寄せる
        this.leftPos = (this.width - (imageWidth + PANEL_GAP + PANEL_W)) / 2;

        Player player = Minecraft.getInstance().player;
        if (player != null && ClientShopData.canEdit()) { // OP かどうかはサーバーが判定して送ってくる
            addRenderableWidget(Button.builder(Component.literal("編集"), b ->
                            NetworkHandler.sendToServer(new RequestShopEditorPacket(ClientShopData.getCurrentShopName())))
                    .bounds(leftPos + imageWidth - 36, topPos + 3, 32, 12).build());
        }

        int px = panelX();
        int py = panelY();

        // ページ切り替え
        prevPageButton = addRenderableWidget(Button.builder(Component.literal("◀"), b ->
                        ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() - 1))
                .bounds(px + 4, py + 4, 16, 16).build());
        nextPageButton = addRenderableWidget(Button.builder(Component.literal("▶"), b ->
                        ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() + 1))
                .bounds(px + PANEL_W - 20, py + 4, 16, 16).build());

        // 購入ボタン
        buyButtons.clear();
        addBuyButton("1個購入", 1, py + 48);
        buy10Button = addBuyButton("10個購入", 10, py + 70);
        buy64Button = addBuyButton("64個購入", 64, py + 92);
        addBuyButton("買えるだけ購入", ShopTransaction.BUY_MAX, py + 114);

        updateButtonStates();
    }

    private Button addBuyButton(String label, int times, int y) {
        Button button = Button.builder(Component.literal(label), b -> buySelected(times))
                .bounds(panelX() + 4, y, PANEL_W - 8, 20)
                .tooltip(Tooltip.create(Component.literal(times == ShopTransaction.BUY_MAX
                        ? "支払える限り購入します（インベントリがいっぱいになると止まります）"
                        : "取引を " + times + " 回行います")))
                .build();
        buyButtons.add(addRenderableWidget(button));
        return button;
    }

    private void buySelected(int times) {
        if (selectedSlot < 0 || ClientShopData.getShopItemAtSlot(selectedSlot).isEmpty()) return;
        NetworkHandler.sendToServer(new BuyItemPacket(selectedSlot, ClientShopData.getCurrentShopName(), times));
    }

    private void updateButtonStates() {
        int page = ClientShopData.getCurrentPage();
        int pages = ClientShopData.getPageCount();
        if (prevPageButton != null) prevPageButton.active = page > 0;
        if (nextPageButton != null) nextPageButton.active = page < pages - 1;

        boolean hasSelection = selectedSlot >= 0 && ClientShopData.getShopItemAtSlot(selectedSlot).isPresent();
        if (!hasSelection) selectedSlot = -1;
        for (Button b : buyButtons) b.active = hasSelection;

        // 10個・64個は、その回数ぶん払えないときは押せない
        Player player = Minecraft.getInstance().player;
        int affordable = 0;
        if (hasSelection && player != null) {
            affordable = ClientShopData.getShopItemAtSlot(selectedSlot).get()
                    .countAffordable(player, ClientShopData.SCORES, 64);
        }
        if (buy10Button != null) buy10Button.active = affordable >= 10;
        if (buy64Button != null) buy64Button.active = affordable >= 64;
    }

    // ===================== 描画 =====================

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        renderCustomBackground(guiGraphics, leftPos, topPos);
        renderShopItems(guiGraphics, leftPos, topPos);
        renderSidePanel(guiGraphics);
    }

    private void renderCustomBackground(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.blit(CHEST_TEXTURE, x, y, 0, 0, this.imageWidth, VISIBLE_ROWS * 18 + 17);
        int inventoryY = y + VISIBLE_ROWS * 18 + 17;
        guiGraphics.blit(CHEST_TEXTURE, x, inventoryY, 0, 125, this.imageWidth, 97);
    }

    private void renderShopItems(GuiGraphics guiGraphics, int x, int y) {
        Player player = Minecraft.getInstance().player;

        for (int i = 0; i < VISIBLE_SLOTS; i++) {
            Optional<ShopData> shopDataOpt = ClientShopData.getShopItemOnPage(i);
            if (shopDataOpt.isEmpty()) continue;
            ShopData shopData = shopDataOpt.get();

            int slotX = x + 8 + (i % 9) * 18;
            int slotY = y + 18 + (i / 9) * 18;

            // 買えないものは赤くする
            if (player != null && !shopData.canAfford(player, ClientShopData.SCORES)) {
                guiGraphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0x60FF0000);
            }

            ItemStack itemStack = shopData.getItemStack();
            guiGraphics.renderItem(itemStack, slotX, slotY);
            guiGraphics.renderItemDecorations(this.font, itemStack, slotX, slotY,
                    shopData.getSellCount() > 1 ? String.valueOf(shopData.getSellCount()) : null);

            // コスト（最大4つ）を小さく表示
            List<ShopCost> costs = shopData.getCosts();
            for (int c = 0; c < costs.size() && c < COST_ICON_POS.length; c++) {
                renderCurrencyItem(guiGraphics, costs.get(c).getDisplayStack(),
                        slotX + COST_ICON_POS[c][0], slotY + COST_ICON_POS[c][1], 0.4f);
            }

            // 選択中
            if (ClientShopData.toGlobalSlot(i) == selectedSlot) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 300);
                guiGraphics.renderOutline(slotX - 1, slotY - 1, 18, 18, 0xFFFFFF00);
                guiGraphics.pose().popPose();
            }
        }
    }

    private void renderSidePanel(GuiGraphics g) {
        int px = panelX();
        int py = panelY();
        EditorWidgets.drawPanel(g, px, py, PANEL_W, PANEL_H);

        // ページ表示
        String pageText = (ClientShopData.getCurrentPage() + 1) + " / " + ClientShopData.getPageCount();
        g.drawString(font, pageText, px + (PANEL_W - font.width(pageText)) / 2, py + 8, 0x404040, false);

        // 選択中の商品
        EditorWidgets.drawSlot(g, px + 4, py + 25);
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        if (selected.isPresent()) {
            ShopData d = selected.get();
            g.renderItem(d.getItemStack(), px + 5, py + 26);
            g.drawString(font, "×" + d.getSellCount(), px + 25, py + 26, 0x404040, false);
            g.drawString(font, "/回", px + 25, py + 35, 0x606060, false);
        } else {
            g.drawString(font, "商品を", px + 25, py + 26, 0x606060, false);
            g.drawString(font, "クリック", px + 25, py + 35, 0x606060, false);
        }
    }

    private void renderCurrencyItem(GuiGraphics guiGraphics, ItemStack currencyStack, int x, int y, float scale) {
        guiGraphics.pose().pushPose();
        RenderSystem.disableDepthTest();
        guiGraphics.pose().translate(x, y, 201);
        guiGraphics.pose().scale(scale, scale, scale);
        guiGraphics.renderItem(currencyStack, 0, 0);
        RenderSystem.enableDepthTest();
        guiGraphics.pose().popPose();
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        Optional<ShopData> hovered = Optional.empty();
        for (int i = 0; i < VISIBLE_SLOTS; i++) {
            Slot slot = menu.slots.get(i);
            if (isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) {
                hovered = ClientShopData.getShopItemOnPage(i);
                break;
            }
        }
        // 右パネルの選択中アイテム
        if (hovered.isEmpty() && selectedSlot >= 0
                && EditorWidgets.inside(mouseX, mouseY, panelX() + 4, panelY() + 25, 18, 18)) {
            hovered = ClientShopData.getShopItemAtSlot(selectedSlot);
        }
        if (hovered.isEmpty()) return;
        ShopData shopData = hovered.get();

        boolean canAfford = shopData.canAfford(player, ClientShopData.SCORES);

        List<Component> price = new ArrayList<>();
        price.add(Component.literal("価格 ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(shopData.getCosts().size() <= 1 ? "" :
                        (shopData.requiresAllCosts() ? "(すべて必要)" : "(いずれか1つ)")).withStyle(ChatFormatting.GRAY)));

        if (shopData.getCosts().isEmpty()) {
            price.add(Component.literal(" 無料").withStyle(ChatFormatting.YELLOW));
        }
        for (ShopCost cost : shopData.getCosts()) {
            boolean ok = ShopData.canAffordSingle(player, ClientShopData.SCORES, cost);
            price.add(Component.literal(ok ? " ✔ " : " ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
                    .append(Component.literal(cost.getDescription() + haveText(player, cost)).withStyle(ChatFormatting.YELLOW)));
        }
        price.add(Component.literal(canAfford ? "購入可能" : "金額不足")
                .withStyle(canAfford ? ChatFormatting.GREEN : ChatFormatting.RED));
        price.add(Component.literal("クリックで選択 / Shift+クリックで1個購入").withStyle(ChatFormatting.DARK_GRAY));

        guiGraphics.renderComponentTooltip(this.font, price, mouseX, mouseY - 10 - price.size() * 10);

        ItemStack itemstack = shopData.getItemStack();
        List<Component> tooltip = this.getTooltipFromContainerItem(itemstack);
        guiGraphics.renderTooltip(this.font, tooltip, itemstack.getTooltipImage(), itemstack, mouseX, mouseY + 20);
    }

    /** 所持数/所持スコアの表示 */
    private String haveText(Player player, ShopCost cost) {
        if (cost.getType() == ShopCost.Type.ITEM) {
            return " (所持 " + ShopData.countItem(player, cost.getItem()) + ")";
        }
        if (cost.getScoreHolder(player) == null) {
            return " (チーム未所属)";
        }
        OptionalInt score = ClientShopData.SCORES.getScore(cost, player);
        return score.isPresent() ? " (所持 " + score.getAsInt() + ")" : " (スコアなし)";
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, ClientShopData.getCurrentShopName(), this.titleLabelX, this.titleLabelY, 0x404040, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0x404040, false);
    }

    // ===================== 入力 =====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // ボタン（ページ・購入・編集）
        for (GuiEventListener child : this.children()) {
            if (child.mouseClicked(mouseX, mouseY, button)) {
                this.setFocused(child);
                return true;
            }
        }

        if (button == 0) {
            for (int i = 0; i < VISIBLE_SLOTS; i++) {
                Slot slot = menu.slots.get(i);
                if (isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY) && slot.isActive()) {
                    if (ClientShopData.getShopItemOnPage(i).isPresent()) {
                        int global = ClientShopData.toGlobalSlot(i);
                        if (Screen.hasShiftDown()) {
                            NetworkHandler.sendToServer(new BuyItemPacket(global, ClientShopData.getCurrentShopName(), 1));
                        }
                        selectedSlot = global;
                        updateButtonStates();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        // ホイールでページ切り替え
        if (delta > 0) ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() - 1);
        else if (delta < 0) ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() + 1);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return false;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        updateButtonStates();
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
