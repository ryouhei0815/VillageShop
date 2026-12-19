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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
 * 左端: プレビュー（防具は自分が着た姿、それ以外はアイテムを大きく表示）
 * 中央: 商品（クリックで選択 / Shift+クリックで1個即購入）
 * 右: ページ切り替え・選択中の商品・購入ボタン（1個 / 10個 / 64個 / 買えるだけ）
 */
public class ShopScreen extends AbstractContainerScreen<ShopContainer> {
    private static final int VISIBLE_SLOTS = Main.SlotSize;
    private static final int VISIBLE_ROWS = Main.SlotRows;

    // 配置: 左から プレビュー / 商品（下に選んだ商品の説明）/ 購入パネルとその下に店番。高さはすべて TOTAL_H にそろえる
    private static final int SHOP_H = 24 + Main.SlotRows * Main.SlotPx;    // 132（商品スロットの部分の高さ）
    private static final int TOTAL_H = 200;                         // 画面全体の高さ
    /** 商品スロットの下の、選んだ商品の説明の枠（中央の枠の左上からの位置） */
    private static final int INFO_X = 7, INFO_Y = SHOP_H + 2, INFO_H = TOTAL_H - SHOP_H - 8;
    private static final int PANEL_GAP = 2;

    // 右側パネル（購入）
    private static final int PANEL_W = 76;
    private static final int PANEL_H = SHOP_H;

    // 左側のプレビューパネル
    private static final int PREVIEW_W = 64;
    private static final int PREVIEW_H = TOTAL_H;

    // コストアイコンの位置（スロット左上からの相対）: 左上, 右上, 左下, 右下
    private static final int[][] COST_ICON_POS = {{0, -1}, {16, -1}, {0, 15}, {16, 15}};
    /** スロットの内側の大きさ（ふちを除く） */
    private static final int CELL = Main.SlotPx - 2;   // 25

    /** マウスを乗せてからプレビューに切り替わるまでの時間（ミリ秒） */
    private static final long PREVIEW_HOVER_DELAY_MS = 500;

    /** プレビュー用：マウスを乗せている商品のスロット（全体の番号, -1 = なし）と乗せ始めた時刻 */
    private int hoverSlot = -1;
    private long hoverSince = 0;

    /** 店番の枠（購入パネルの真下） */
    private static final int KEEPER_W = PANEL_W;
    private static final int KEEPER_H = TOTAL_H - PANEL_H - PANEL_GAP;   // 66
    /** 店番のセリフの色（場面ごと） */
    private int lineColor = 0x303030;

    /** 最後に購入ボタンを押した時刻（吹き出しをお礼のセリフにする） */
    private long lastBuyTime = 0;
    /** テーマごとの動く演出 */
    private final ShopEffects effects = new ShopEffects();
    /** 商品の上のマウスの位置（浮き上がる演出に使う） */
    private int lastMouseX, lastMouseY;
    /** ショップ名の看板を出す余白（上に足りないときは出さない） */
    private static final int SIGN_SPACE = 22;

    /** 最後に購入・買い取りが断られた時刻（店番が残念そうにする） */
    private long lastFailTime = 0;

    // 検索・カテゴリ・買い取り
    private net.minecraft.client.gui.components.EditBox searchBox;

    // ===== 店番のセリフ（場面ごとにいくつか用意して、ランダムに選ぶ） =====
    public static final String[] LINES_IDLE = {
            "何買う？", "いらっしゃい！", "ゆっくり見ていってね", "今日は何にする？",
            "いいもの揃ってるよ", "気になるものはある？", "見るだけでもどうぞ"};
    public static final String[] LINES_SELECTED = {
            "それにする？", "お目が高いね！", "それ、おすすめだよ", "いい買い物だと思うよ", "それ人気なんだ"};
    public static final String[] LINES_POOR = {
            "お金が足りないみたい…", "ちょっと足りないね", "また貯めてから来てね"};
    public static final String[] LINES_SOLD_OUT = {
            "それはもう売り切れだよ", "それはおひとり様までなんだ", "ごめんね、もう売れないんだ"};
    public static final String[] LINES_BOUGHT = {
            "まいど！", "毎度あり！", "ありがとね！", "また来てね！", "大事に使ってね"};
    public static final String[] LINES_LOCKED = {"それはまだ売れないんだ", "もう少ししたら売ってあげる", "条件を満たしたらまた来てね"};
    private static final String[] LINES_SELL = {
            "何を売ってくれる？", "いいもの持ってる？", "高く買うよ！", "持ち物を見せて！"};
    private static final String[] LINES_SELL_SELECTED = {"それ、買い取るよ", "お、いいね！", "売ってくれるの？"};
    private static final String[] LINES_NO_ITEM = {"数が足りないみたい…", "持ってきたら買うよ", "まだ足りないね"};
    /** 何もしていないときにセリフを変える間隔（ミリ秒） */
    private static final long IDLE_LINE_MS = 6000;
    private static final java.util.Random LINE_RANDOM = new java.util.Random();

    private String lineSituation = "";
    private String currentLine = "";
    private long lineSince = 0;

    /** 選択中の商品（全体のスロット番号, -1 = なし） */
    private int selectedSlot = -1;

    private Button prevPageButton;
    private Button nextPageButton;
    private final List<Button> buyButtons = new ArrayList<>();
    private Button buy10Button;
    private Button buy64Button;
    /** 売却モードの「まとめて売る」。押し間違えないよう、2回押したら売る */
    private Button sellAllButton;
    private long sellAllArmedUntil = 0;
    private static final long SELL_ALL_CONFIRM_MS = 3000;

    public ShopScreen(ShopContainer container, Inventory playerInventory, Component title) {
        super(container, playerInventory, title);
        this.imageWidth = 14 + Main.SlotColumns * Main.SlotPx;   // 230
        // 自分のインベントリは表示しない（商品スロットだけ）
        this.imageHeight = TOTAL_H;   // 商品スロット（6段）＋その下の説明
    }

    private int panelX() {
        return leftPos + imageWidth + PANEL_GAP;
    }

    private int panelY() {
        return topPos;
    }

    private int previewX() {
        return leftPos - PANEL_GAP - PREVIEW_W;
    }

    @Override
    protected void init() {
        super.init();
        // 左のプレビューと右パネルを含めて中央に寄せる
        int totalW = PREVIEW_W + PANEL_GAP + imageWidth + PANEL_GAP + PANEL_W;
        this.leftPos = Math.max(PREVIEW_W + PANEL_GAP + 2, (this.width - totalW) / 2 + PREVIEW_W + PANEL_GAP);
        // 縦は、いちばん背の高い左右のパネルに合わせて中央に寄せる
        // 店番の枠（右パネルの下）があるときは、そのぶんも含めて縦に中央に寄せる
        // 上の看板のぶんも含めて縦に中央へ（入らなければ看板はなし）
        tabsShown = hasTabs();
        int tabs = tabsShown ? TAB_H : 0;
        this.topPos = Math.max(2 + tabs, (this.height - imageHeight + SIGN_SPACE + tabs) / 2);

        Player player = Minecraft.getInstance().player;
        // 編集ボタンは、編集できる人（OP かどうかはサーバーが判定して送ってくる）がクリエイティブのときだけ
        if (player != null && ClientShopData.canEdit() && player.isCreative()) {
            addRenderableWidget(new ThemedButton(leftPos + imageWidth - 36, topPos + 3, 32, 12, Component.literal("編集"), b ->
                    NetworkHandler.sendToServer(new RequestShopEditorPacket(ClientShopData.getCurrentShopName(), -1, ClientShopData.getNpcId())), null, ClientShopData::getTheme));
        }

        // 検索（商品の枠の上の列）
        String typed = searchBox == null ? "" : searchBox.getValue();
        searchBox = new net.minecraft.client.gui.components.EditBox(font, leftPos + imageWidth - 120, topPos + 3, 80, 12,
                Component.literal("検索"));
        searchBox.setHint(Component.literal("検索").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setMaxLength(32);
        searchBox.setValue(typed);
        // 検索は絞り込みに関係なく全商品から探す
        searchBox.setResponder(q -> ClientShopData.setFilter(q, q.isBlank() ? ClientShopData.getFilterCategory() : ""));
        addRenderableWidget(searchBox);
        int px = panelX();
        int py = panelY();

        // ページ切り替え
        prevPageButton = addRenderableWidget(new ThemedButton(px + 4, py + 4, 16, 16, Component.literal("◀"), b ->
                ClientShopData.stepPage(-1), null, ClientShopData::getTheme));
        nextPageButton = addRenderableWidget(new ThemedButton(px + PANEL_W - 20, py + 4, 16, 16, Component.literal("▶"), b ->
                ClientShopData.stepPage(1), null, ClientShopData::getTheme));

        // まとめて売る（売却モードだけ。ページ切り替えの場所に出す）
        sellAllButton = addRenderableWidget(new ThemedButton(px + 4, py + 4, PANEL_W - 8, 16, Component.literal("まとめて売る"), b -> sellEverything(),
                Tooltip.create(Component.literal("お店が買い取る持ち物を、種類に関係なく全部売ります（2回押すと売ります）")), ClientShopData::getTheme));

        // 購入ボタン
        buyButtons.clear();
        labelsForSell = null;
        addBuyButton("1個購入", 1, py + 46);
        buy10Button = addBuyButton("10個購入", 10, py + 66);
        buy64Button = addBuyButton("64個購入", 64, py + 86);
        addBuyButton("買えるだけ購入", ShopTransaction.BUY_MAX, py + 106);

        updateButtonStates();
    }

    private Button addBuyButton(String label, int times, int y) {
        Button button = new ThemedButton(panelX() + 4, y, PANEL_W - 8, 18, Component.literal(label), b -> tradeSelected(times),
                Tooltip.create(Component.literal(times == ShopTransaction.BUY_MAX
                        ? "支払える限り購入します（インベントリがいっぱいになると止まります）"
                        : "取引を " + times + " 回行います")), ClientShopData::getTheme);
        buyButtons.add(addRenderableWidget(button));
        return button;
    }

    /** 右のボタン：ふだんは買う、売却モードでは売る */
    private void tradeSelected(int times) {
        if (ClientShopData.isSellMode()) sellSelected(times);
        else buySelected(times);
    }

    /** 右のボタンの文字と説明（上から 1回・10回・64回・できるだけ） */
    private static final String[] BUY_LABELS = {"1個購入", "10個購入", "64個購入", "買えるだけ購入"};
    private static final String[] SELL_LABELS = {"1回売る", "10回売る", "64回売る", "全部売る"};
    private static final int[] TIMES = {1, 10, 64, ShopTransaction.BUY_MAX};
    private Boolean labelsForSell = null;

    private void updateButtonLabels() {
        boolean sell = ClientShopData.isSellMode();
        if (labelsForSell != null && labelsForSell == sell) return;
        labelsForSell = sell;
        for (int i = 0; i < buyButtons.size(); i++) {
            Button b = buyButtons.get(i);
            b.setMessage(Component.literal(sell ? SELL_LABELS[i] : BUY_LABELS[i]));
            boolean max = TIMES[i] == ShopTransaction.BUY_MAX;
            b.setTooltip(Tooltip.create(Component.literal(sell
                    ? (max ? "持っている分を全部売ります" : "販売数ぶんを1回として、" + TIMES[i] + " 回売ります")
                    : (max ? "支払える限り購入します（インベントリがいっぱいになると止まります）" : "取引を " + TIMES[i] + " 回行います"))));
        }
    }

    private void setSellMode(boolean on) {
        if (on == ClientShopData.isSellMode()) return;
        searchBox.setValue("");
        ClientShopData.setSellMode(on);
        selectedSlot = -1;
        listScroll = 0;
        draggingThumb = false;
        updateButtonStates();
    }

    private void buySelected(int times) {
        if (selectedSlot < 0 || ClientShopData.getShopItemAtSlot(selectedSlot).isEmpty()) return;
        NetworkHandler.sendToServer(new BuyItemPacket(selectedSlot, ClientShopData.getCurrentShopName(), times));
    }

    private void sellEverything() {
        long now = net.minecraft.Util.getMillis();
        if (now > sellAllArmedUntil) {
            sellAllArmedUntil = now + SELL_ALL_CONFIRM_MS;   // 1回目は確かめるだけ
            return;
        }
        sellAllArmedUntil = 0;
        NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SellAllPacket(ClientShopData.getCurrentShopName()));
    }

    private void updateSellAllButton() {
        if (sellAllButton == null) return;
        sellAllButton.visible = ClientShopData.isSellMode();
        if (!sellAllButton.visible) {
            sellAllArmedUntil = 0;
            return;
        }
        Player player = Minecraft.getInstance().player;
        sellAllButton.active = player != null && player.getInventory().items.stream().anyMatch(stack ->
                ClientShopData.findSellable(stack).filter(d -> sellableTimes(player, d) > 0).isPresent());
        boolean armed = net.minecraft.Util.getMillis() <= sellAllArmedUntil;
        sellAllButton.setMessage(Component.literal(armed ? "本当に売る？" : "まとめて売る").withStyle(armed ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
    }

    /** 購入条件を満たしていなくて、まだ買えない商品か */
    private static boolean isLocked(ShopData d) {
        return ClientShopData.isLocked(d.getSlotNo());
    }

    /** 鍵のマーク（8×9） */
    private static void drawLock(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        int edge = 0xFF1A1206, metal = 0xFFD8D8E0, body = 0xFFF0B830, shade = 0xFFC08418;
        g.fill(x + 1, y - 1, x + 7, y + 4, edge);
        g.fill(x - 1, y + 3, x + 9, y + 10, edge);
        g.fill(x + 2, y, x + 6, y + 4, metal);
        g.fill(x + 3, y + 1, x + 5, y + 4, edge);
        g.fill(x, y + 4, x + 8, y + 9, body);
        g.fill(x, y + 8, x + 8, y + 9, shade);
        g.fill(x + 3, y + 5, x + 5, y + 8, edge);
        g.pose().popPose();
    }

    /** サーバーから購入・買い取りの結果が届いた（成功ならお礼とおじぎ、失敗なら残念そうに） */
    public void onPurchaseResult(boolean success) {
        long now = net.minecraft.Util.getMillis();
        if (success) lastBuyTime = now;
        else lastFailTime = now;
    }

    private void sellSelected(int times) {
        if (selectedSlot < 0 || ClientShopData.getShopItemAtSlot(selectedSlot).isEmpty()) return;
        NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SellItemPacket(
                selectedSlot, ClientShopData.getCurrentShopName(), times));
    }

    private void updateButtonStates() {
        updateButtonLabels();
        updateSellAllButton();
        // 売却モードは縦のリストなので、ページはない
        if (prevPageButton != null) prevPageButton.visible = !ClientShopData.isSellMode();
        if (nextPageButton != null) nextPageButton.visible = !ClientShopData.isSellMode();
        if (prevPageButton != null) prevPageButton.active = ClientShopData.neighborPage(-1) >= 0;
        if (nextPageButton != null) nextPageButton.active = ClientShopData.neighborPage(1) >= 0;

        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        boolean hasSelection = selected.isPresent();
        if (!hasSelection) selectedSlot = -1;
        int remaining = hasSelection ? ClientShopData.getRemaining(selected.get()) : 0;
        for (Button b : buyButtons) b.active = hasSelection && remaining > 0 && selected.get().canBuy() && !isLocked(selected.get());

        // 10個・64個は、その回数ぶん払えない（または購入上限を超える）ときは押せない
        Player player = Minecraft.getInstance().player;
        int affordable = 0;
        if (hasSelection && player != null && selected.get().canBuy() && !isLocked(selected.get())) {
            affordable = Math.min(remaining, eff(selected.get()).countAffordable(player, ClientShopData.SCORES, 64));
        }
        if (ClientShopData.isSellMode()) {
            // 売却モード：持っている数で、その回数ぶん売れるときだけ押せる
            int can = hasSelection && player != null ? sellableTimes(player, selected.get()) : 0;
            for (int i = 0; i < buyButtons.size(); i++) buyButtons.get(i).active = can >= Math.max(1, TIMES[i]);
            return;
        }
        if (buy10Button != null) buy10Button.active = affordable >= 10;
        if (buy64Button != null) buy64Button.active = affordable >= 64;
    }

    // ===================== 描画 =====================

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        renderCustomBackground(guiGraphics, leftPos, topPos);
        int gx = previewX(), gw = panelX() + PANEL_W - gx;
        effects.render(guiGraphics, ClientShopData.getTheme(), gx + 3, topPos + 3, gw - 6, imageHeight - 6);
        renderSign(guiGraphics);
        renderTabs(guiGraphics, mouseX, mouseY);
        renderShopItems(guiGraphics, leftPos, topPos);
        renderItemInfo(guiGraphics);
        renderSidePanel(guiGraphics);
        if (!ClientShopData.isSellMode()) renderPreview(guiGraphics, mouseX, mouseY);
        renderShopkeeper(guiGraphics, mouseX, mouseY);
    }

    // ===================== ショップ名の看板 =====================

    private boolean showSign() {
        return topPos >= SIGN_SPACE + (tabsShown ? TAB_H : 0);
    }

    /** 商品の枠の上に、テーマの枠でショップ名の看板を吊るす */
    private void renderSign(GuiGraphics g) {
        if (!showSign()) return;
        ShopTheme theme = ClientShopData.getTheme();
        String name = font.plainSubstrByWidth(ClientShopData.getShownName(), imageWidth - 24);
        int w = Math.max(70, font.width(name) + 24), h = 17;
        int bottom = topPos - (tabsShown ? TAB_H : 0);   // ひもの下の端（タブがあればタブの上）
        int x = leftPos + (imageWidth - w) / 2, y = bottom - h - 4;
        // 吊るすひも（2本）
        int rope = 0xFF000000 | (theme.sub & 0xFFFFFF);
        for (int rx : new int[]{x + 10, x + w - 11}) {
            g.fill(rx, y + h - 2, rx + 1, bottom + 1, 0xFF2A2A2A);
            g.fill(rx + 1, y + h - 2, rx + 2, bottom + 1, rope);
        }
        g.blitNineSliced(theme.dialog, x, y, w, h, 5, 5, 200, 90, 0, 0);
        // 両はしに小さな飾り
        g.fill(x + 3, y + h / 2 - 1, x + 5, y + h / 2 + 1, 0xFF000000 | theme.selection);
        g.fill(x + w - 5, y + h / 2 - 1, x + w - 3, y + h / 2 + 1, 0xFF000000 | theme.selection);
        drawShopName(g, name, x + (w - font.width(name)) / 2, y + 5);
    }

    /** ショップの名前。色が付いている名前は、どのテーマの上でも読めるように黒いふちを付ける */
    private void drawShopName(GuiGraphics g, String name, int x, int y) {
        int color = ClientShopData.getTheme().title;
        if (name.indexOf(ChatFormatting.PREFIX_CODE) < 0) {
            g.drawString(font, name, x, y, color, false);
            return;
        }
        g.flush();
        font.drawInBatch8xOutline(Component.literal(name).getVisualOrderText(), x, y, 0xFFFFF4DC, 0xFF2A1A0A,
                g.pose().last().pose(), g.bufferSource(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        g.flush();
    }

    // ===================== 店番（クリックした NPC） =====================

    private static boolean hasKeeper() {
        Minecraft mc = Minecraft.getInstance();
        int id = ClientShopData.getNpcId();
        return id >= 0 && mc.level != null && mc.level.getEntity(id) instanceof LivingEntity;
    }

    /**
     * 店番：購入パネルの真下の枠に、クリックした NPC の頭から胸までを映す。
     * NPC の頭の上に吹き出しでセリフ（場面ごとにランダム）。
     * 控えめなアニメーション：ふだんはゆっくり首を動かして軽く揺れる、買った直後はおじぎ、
     * 村人は「お金が足りない・売り切れ」のときに首を横に振る。
     */
    private void renderShopkeeper(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (!hasKeeper()) return;
        LivingEntity npc = (LivingEntity) mc.level.getEntity(ClientShopData.getNpcId());
        ShopTheme theme = ClientShopData.getTheme();
        String situation = updateLine();

        int bx = panelX(), by = topPos + PANEL_H + PANEL_GAP;
        g.blitNineSliced(theme.dialog, bx, by, KEEPER_W, KEEPER_H, 8, 8, 200, 90, 0, 0);
        int fx = bx + 4, fy = by + 4, fw = KEEPER_W - 8, fh = KEEPER_H - 8;
        g.blitNineSliced(theme.dialog, fx, fy, fw, fh, 2, 2, 68, 68, 0, 96);

        // アニメーション
        long now = net.minecraft.Util.getMillis();
        float yaw = EntityPortrait.idleYaw();
        float pitch = EntityPortrait.idlePitch();
        float sinceBuy = (now - lastBuyTime) / 600F;
        if (sinceBuy < 1F) {
            // おじぎ（0.6 秒で下を向いて戻る）
            yaw *= 1F - sinceBuy;
            pitch += 25F * net.minecraft.util.Mth.sin(sinceBuy * (float) Math.PI);
        }
        if (npc instanceof net.minecraft.world.entity.npc.AbstractVillager villager
                && (situation.startsWith("poor") || situation.startsWith("soldout") || situation.startsWith("failed"))
                && !situation.equals(shookFor)) {
            villager.setUnhappyCounter(40);   // 村人のいつもの「首を横に振る」動き
            shookFor = situation;
        }

        // 頭の上に吹き出しの場所を空けて、頭から胸までを映す
        int ix = fx + 1, iy = fy + 1, iw = fw - 2, ih = fh - 2;
        int headTop = iy + 18;
        int scale = (int) (ih / 1.45F);
        EntityPortrait.render(g, ix, iy, iw, ih, npc, headTop, scale, yaw, pitch, EntityPortrait.idleBob());

        renderSpeechBubble(g, bx + KEEPER_W / 2, headTop - 2);
    }

    /** 自分が実際に払う価格（村の英雄のセール対象なら値引き後） */
    private static ShopData eff(ShopData d) {
        return d.forPlayer(Minecraft.getInstance().player);
    }

    /** このショップで設定された店番のセリフ（なければ既定のセリフ） */
    private static String[] keeperLines(String situation, String[] defaults) {
        List<String> custom = ClientShopData.getKeeperLines(situation);
        return custom.isEmpty() ? defaults : custom.toArray(new String[0]);
    }

    /** 村人が首を振ったときの場面（同じ場面で何度も振らない） */
    private String shookFor = "";

    /** 今の場面に合わせてセリフを選ぶ（場面が変わったとき・何もしていないときは一定時間ごと）。場面の名前を返す */
    private String updateLine() {
        String[] lines;
        String situation;
        int color = 0x303030;
        long now = net.minecraft.Util.getMillis();
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        Player player = Minecraft.getInstance().player;
        boolean soldOut = selected.isPresent() && ClientShopData.getRemaining(selected.get()) <= 0;
        if (now - lastBuyTime < 2500 && lastBuyTime >= lastFailTime) {
            lines = keeperLines("bought", LINES_BOUGHT); situation = "bought" + lastBuyTime; color = 0xC04010;
        } else if (ClientShopData.isSellMode()) {
            boolean none = selected.isPresent() && player != null && sellableTimes(player, selected.get()) <= 0;
            lines = selected.isEmpty() ? LINES_SELL : none ? LINES_NO_ITEM : LINES_SELL_SELECTED;
            situation = selected.isEmpty() ? "idle" : (none ? "noitem" : "sell") + selectedSlot;
            color = none ? 0xA02020 : 0x303030;
        } else if (selected.isPresent() && isLocked(selected.get())) {
            lines = keeperLines("locked", LINES_LOCKED); situation = "locked" + selectedSlot; color = 0x8A5A10;
        } else if (now - lastFailTime < 2500) {
            lines = soldOut ? keeperLines("soldout", LINES_SOLD_OUT) : keeperLines("poor", LINES_POOR);
            situation = "failed" + lastFailTime; color = 0xA02020;
        } else if (soldOut) {
            lines = keeperLines("soldout", LINES_SOLD_OUT); situation = "soldout" + selectedSlot; color = 0xA02020;
        } else if (selected.isPresent() && player != null && !eff(selected.get()).canAfford(player, ClientShopData.SCORES)) {
            lines = keeperLines("poor", LINES_POOR); situation = "poor" + selectedSlot; color = 0xA02020;
        } else if (selected.isPresent()) {
            lines = keeperLines("selected", LINES_SELECTED); situation = "selected" + selectedSlot;
        } else {
            lines = keeperLines("idle", LINES_IDLE); situation = "idle";
        }
        boolean idleTimeout = situation.equals("idle") && now - lineSince > IDLE_LINE_MS;
        if (!situation.equals(lineSituation) || idleTimeout) {
            String next = lines[LINE_RANDOM.nextInt(lines.length)];
            if (lines.length > 1) {
                while (next.equals(currentLine)) next = lines[LINE_RANDOM.nextInt(lines.length)];
            }
            currentLine = next;
            lineSituation = situation;
            lineSince = now;
        }
        lineColor = color;
        return situation;
    }

    /** 吹き出し（下の先 = tipX, tipY が NPC の頭を指す。箱はその上。横にはみ出しても画面内に収める） */
    private void renderSpeechBubble(GuiGraphics g, int tipX, int tipY) {
        String text = GreetingScreen.withPlayerName(currentLine);
        int w = font.width(text) + 12, h = 15;
        // 左は店番の枠より外に出さない（商品にかぶらないように）。長いセリフは右にはみ出す
        int x = Math.max(panelX(), Math.min(tipX - w / 2, this.width - w - 2));
        int y = tipY - 4 - h;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        int outline = 0xFF2A2A2A, fill = 0xFFFFFFFF;
        // 角を丸めた箱
        g.fill(x + 2, y, x + w - 2, y + h, outline);
        g.fill(x, y + 2, x + w, y + h - 2, outline);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, outline);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, fill);
        // しっぽ（下向きの三角）
        for (int k = 0; k < 5; k++) {
            int ty = y + h - 1 + k;
            int half = 4 - k;
            g.fill(tipX - half - 1, ty, tipX + half + 1, ty + 1, outline);
            if (half > 0) g.fill(tipX - half, ty, tipX + half, ty + 1, fill);
        }
        g.drawString(font, text, x + 6, y + 4, lineColor, false);
        g.pose().popPose();
    }

    // ===================== プレビュー =====================

    /**
     * プレビューする商品：マウスを一定時間乗せている商品、なければ選択中の商品。
     * どちらもなければ空（プレイヤーをそのまま表示する）
     */
    private Optional<ShopData> previewTarget(int mouseX, int mouseY) {
        Optional<ShopData> hovered = hoveredShopData(mouseX, mouseY);
        int slot = hovered.map(ShopData::getSlotNo).orElse(-1);
        long now = net.minecraft.Util.getMillis();
        if (slot != hoverSlot) {
            hoverSlot = slot;
            hoverSince = now;
        }
        if (hovered.isPresent() && now - hoverSince >= PREVIEW_HOVER_DELAY_MS) return hovered;
        return selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
    }

    /** 防具（頭・胴・脚・足に着けられるもの）か */
    private static boolean isWearable(ItemStack stack) {
        return !stack.isEmpty() && Mob.getEquipmentSlotForItem(stack).getType() == EquipmentSlot.Type.ARMOR;
    }

    /** 落ちているアイテムのように、くるくる回りながらゆっくり上下するアイテムを描く（cx, cy = 真ん中） */
    private void renderSpinningItem(GuiGraphics g, ItemStack stack, int cx, int cy) {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.resources.model.BakedModel model =
                mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        boolean block = model.isGui3d();
        float t = (net.minecraft.Util.getMillis() % 3_600_000L) / 1000F;
        float size = block ? 140F : 92F;   // GROUND 表示はブロック 1/4・アイテム 1/2 の大きさになる
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy + net.minecraft.util.Mth.sin(t * 2F) * 3F, 150);
        g.pose().mulPoseMatrix(new org.joml.Matrix4f().scaling(1F, -1F, 1F));
        g.pose().scale(size, size, size);
        g.pose().mulPose(com.mojang.math.Axis.XP.rotationDegrees(block ? 20F : 8F));
        g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(t * 72F % 360F));   // 5秒で1回転
        g.pose().translate(0, block ? -0.1875F : -0.125F, 0);   // GROUND 表示の持ち上げを打ち消して真ん中で回す
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        mc.getItemRenderer().render(stack, net.minecraft.world.item.ItemDisplayContext.GROUND, false, g.pose(), g.bufferSource(),
                net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, model);
        g.flush();
        g.pose().popPose();
    }

    private void renderPreview(GuiGraphics g, int mouseX, int mouseY) {
        int x = previewX();
        int y = topPos;
        ShopTheme theme = ClientShopData.getTheme();
        g.blit(theme.side, x, y, 0, 0, PREVIEW_W, PREVIEW_H, 256, 256);
        g.drawString(font, "プレビュー", x + (PREVIEW_W - font.width("プレビュー")) / 2, y + 5, theme.title, false);

        Optional<ShopData> target = previewTarget(mouseX, mouseY);
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        int cx = x + PREVIEW_W / 2;

        if (target.isEmpty()) {
            // 何も選んでいないときは、今の自分の姿
            int feetY = y + 146;
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx, feetY, 44,
                    (float) cx - mouseX, (float) (feetY - 64) - mouseY, player);
            String name = player.getName().getString();
            g.drawString(font, name, cx - font.width(name) / 2, y + 157, theme.text, false);
            return;
        }

        ItemStack stack = target.get().getBaseItem();

        if (isWearable(stack)) {
            // 自分がその防具を着た姿（描画の間だけ一時的に着せ替える。サーバーには送らない）
            EquipmentSlot slot = Mob.getEquipmentSlotForItem(stack);
            int armorIndex = slot.getIndex();
            ItemStack original = player.getInventory().armor.get(armorIndex);
            int feetY = y + 146;
            try {
                player.getInventory().armor.set(armorIndex, stack);
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx, feetY, 44,
                        (float) cx - mouseX, (float) (feetY - 64) - mouseY, player);
            } finally {
                player.getInventory().armor.set(armorIndex, original);
            }
        } else {
            renderSpinningItem(g, stack, cx, y + 92);
        }

        // 名前（2行まで）
        List<FormattedCharSequence> lines = font.split(stack.getHoverName(), PREVIEW_W - 8);
        for (int i = 0; i < lines.size() && i < 3; i++) {
            FormattedCharSequence line = lines.get(i);
            g.drawString(font, line, cx - font.width(line) / 2, y + 156 + i * 9, theme.text, false);
        }
    }

    private void renderCustomBackground(GuiGraphics guiGraphics, int x, int y) {
        if (ClientShopData.isSellMode()) {
            // 売却モードはプレビューを出さず、その場所まで枠を広げる
            ShopTheme theme = ClientShopData.getTheme();
            guiGraphics.blitNineSliced(theme.dialog, previewX(), y, sellW(), TOTAL_H, 8, 8, 200, 90, 0, 0);
            guiGraphics.blitNineSliced(theme.dialog, listX(), y + OWN_Y, listW(), OWN_H, 2, 2, 68, 68, 0, 96);
            guiGraphics.drawString(font, "お店が買い取る物", previewX() + 9, y + 5, theme.title, false);
            guiGraphics.drawString(font, "持ち物", listX() + (ownX(0) - listX() - font.width("持ち物")) / 2, y + OWN_Y + OWN_H / 2 - 4, 0xFFFFFF, true);
            return;
        }
        guiGraphics.blit(ClientShopData.getTheme().main, x, y, 0, 0, this.imageWidth, this.imageHeight, 256, 256);
    }

    private void renderShopItems(GuiGraphics guiGraphics, int x, int y) {
        if (isListView()) {
            resetScrollOnPageChange();
            renderList(guiGraphics);
            return;
        }
        Player player = Minecraft.getInstance().player;

        for (int i = 0; i < VISIBLE_SLOTS; i++) {
            Optional<ShopData> shopDataOpt = ClientShopData.getShopItemOnPage(i);
            if (shopDataOpt.isEmpty()) continue;
            ShopData shopData = shopDataOpt.get();

            int slotX = x + 8 + (i % Main.SlotColumns) * Main.SlotPx;
            int slotY = y + 18 + (i / Main.SlotColumns) * Main.SlotPx;
            int end = CELL;   // 内側の右下

            // 購入上限に達したものは灰色、買えないものは赤くする
            boolean locked = isLocked(shopData);
            boolean poor = false;
            if (locked || ClientShopData.getRemaining(shopData) <= 0) {
                guiGraphics.fill(slotX, slotY, slotX + end, slotY + end, 0x90404040);
            } else if (player != null && !eff(shopData).canAfford(player, ClientShopData.SCORES)) {
                poor = true;
                guiGraphics.fill(slotX, slotY, slotX + end, slotY + end, 0xA0700000);
            }

            ItemStack itemStack = shopData.getItemStack();
            boolean hovered = lastMouseX >= slotX - 1 && lastMouseX <= slotX + end && lastMouseY >= slotY - 1 && lastMouseY <= slotY + end;
            int glow = ClientShopData.getTheme().selection;
            if (hovered) {
                // マウスを乗せた商品：ふちが光る
                float pulse = 0.6f + 0.4f * net.minecraft.util.Mth.sin(net.minecraft.Util.getMillis() / 150f);
                int a = (int) (pulse * 160);
                guiGraphics.fill(slotX - 1, slotY - 1, slotX + end + 1, slotY + end + 1, (a / 3 << 24) | glow);
                guiGraphics.renderOutline(slotX - 1, slotY - 1, end + 2, end + 2, (a << 24) | glow);
            }
            // 商品はふつうの1.5倍。マウスを乗せるとさらに大きくなって、まわりの商品より手前に出る
            float scale = hovered ? 1.75f : 1.5f;
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(slotX + end / 2f, slotY + end / 2f, hovered ? 100 : 0);
            guiGraphics.pose().scale(scale, scale, 1f);
            guiGraphics.pose().translate(-8, -8, 0);
            guiGraphics.renderItem(itemStack, 0, 0);
            guiGraphics.renderItemDecorations(this.font, itemStack, 0, 0,
                    shopData.getSellCount() > 1 ? String.valueOf(shopData.getSellCount()) : null);
            guiGraphics.pose().popPose();

            // コスト（最大4つ）を小さく表示
            List<ShopCost> costs = shopData.getCosts();
            for (int c = 0; c < costs.size() && c < COST_ICON_POS.length; c++) {
                renderCurrencyItem(guiGraphics, costs.get(c).getDisplayStack(),
                        slotX + COST_ICON_POS[c][0], slotY + COST_ICON_POS[c][1], 0.6f);
            }

            // 金額が足りない商品：アイテムごと少し暗くする（マウスを乗せている間は見やすいように戻す）
            if (poor && !hovered) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 240);
                guiGraphics.fill(slotX, slotY, slotX + end, slotY + end, 0x70100000);
                guiGraphics.pose().popPose();
            }

            // 購入条件を満たしていない商品：暗くして鍵を付ける
            if (locked) {
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 240);
                guiGraphics.fill(slotX, slotY, slotX + end, slotY + end, 0x90101018);
                guiGraphics.pose().popPose();
                drawLock(guiGraphics, slotX + (end - 8) / 2, slotY + (end - 9) / 2);
            }

            // 選択中：ふちがゆっくり明滅し、四隅がきらっと光る
            if (ClientShopData.toGlobalSlot(i) == selectedSlot) {
                float t = net.minecraft.Util.getMillis() / 1000f;
                int a = (int) ((0.7f + 0.3f * net.minecraft.util.Mth.sin(t * 4f)) * 255);
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 300);
                guiGraphics.renderOutline(slotX - 1, slotY - 1, end + 2, end + 2, (a << 24) | glow);
                guiGraphics.renderOutline(slotX - 2, slotY - 2, end + 4, end + 4, ((a / 3) << 24) | glow);
                int sp = (int) ((t * 2) % 4);   // 四隅を順番に光らせる
                int lo = -2, hi = end + 1;
                int[][] corners = {{lo, lo}, {hi, lo}, {hi, hi}, {lo, hi}};
                guiGraphics.fill(slotX + corners[sp][0], slotY + corners[sp][1], slotX + corners[sp][0] + 1, slotY + corners[sp][1] + 1, 0xFFFFFFFF);
                guiGraphics.pose().popPose();
            }
        }
    }

    /** 今持っている分で何回売れるか */
    private static int sellableTimes(Player player, ShopData d) {
        return ShopData.countItem(player, d.getBaseItem()) / d.getSellCount();
    }

    // ===================== 売却モードの商品のリスト（縦に並べてスクロール） =====================

    private static final int LIST_Y = 17, ROW_H = 21, BAR_W = 6;
    /** 売却は下に持ち物を出すので4行、購入はマス目と同じ高さで5行 */
    private static final int SELL_LIST_H = 4 * ROW_H + 3, BUY_LIST_H = Main.SlotRows * Main.SlotPx;
    /** リストの一番上に出ている行 */
    private int listScroll = 0;
    /** スクロールバーのつまみをつかんでいるか */
    private boolean draggingThumb = false;

    /** 売却モードの枠の幅（プレビューの左端から商品の枠の右端まで） */
    private int sellW() {
        return leftPos + imageWidth - previewX();
    }

    /** 商品を縦のリストで出すか（売却モードはいつも、購入はショップの設定しだい） */
    private static boolean isListView() {
        return ClientShopData.isSellMode() || ClientShopData.isListLayout();
    }

    /** リストに並べる商品のスロット番号。購入なら今のページの商品（空きは詰める） */
    private static List<Integer> listSlots() {
        if (ClientShopData.isSellMode()) return ClientShopData.getSellList();
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < VISIBLE_SLOTS; i++) if (ClientShopData.getShopItemOnPage(i).isPresent()) list.add(ClientShopData.toGlobalSlot(i));
        return list;
    }

    private static int listH() {
        return ClientShopData.isSellMode() ? SELL_LIST_H : BUY_LIST_H;
    }

    private static int listRows() {
        return (listH() - 3) / ROW_H;
    }

    /** 出しているページ。変わったらリストを一番上に戻す */
    private String listKey = "";

    private void resetScrollOnPageChange() {
        String key = ClientShopData.isSellMode() ? "sell" : ClientShopData.getCurrentPage() + "|" + ClientShopData.isFiltering() + "|" + ClientShopData.getFilterCategory();
        if (!key.equals(listKey)) listScroll = 0;
        listKey = key;
    }

    private int listX() {
        if (!ClientShopData.isSellMode()) return leftPos + INFO_X;
        return previewX() + 7;
    }

    private int listW() {
        return ClientShopData.isSellMode() ? sellW() - 14 : Main.SlotColumns * Main.SlotPx;
    }

    private static int maxListScroll() {
        return Math.max(0, listSlots().size() - listRows());
    }

    private void scrollList(int to) {
        listScroll = net.minecraft.util.Mth.clamp(to, 0, maxListScroll());
    }

    private int rowX() {
        return listX() + 2;
    }

    private int rowY(int row) {
        return topPos + LIST_Y + 2 + row * ROW_H;
    }

    private int rowW() {
        return listW() - 4 - (maxListScroll() > 0 ? BAR_W + 2 : 0);
    }

    private int barX() {
        return listX() + listW() - 2 - BAR_W;
    }

    /** マウスの下の行の商品のスロット番号（なければ -1） */
    private int listRowAt(double mouseX, double mouseY) {
        List<Integer> list = listSlots();
        for (int row = 0; row < listRows() && listScroll + row < list.size(); row++) {
            if (EditorWidgets.inside(mouseX, mouseY, rowX(), rowY(row), rowW(), ROW_H - 1)) return list.get(listScroll + row);
        }
        return -1;
    }

    /** その商品の行が見えるところまでスクロールする */
    private void revealInList(int slot) {
        int i = listSlots().indexOf(slot);
        if (i >= 0) scrollList(net.minecraft.util.Mth.clamp(listScroll, i - listRows() + 1, i));
    }

    /** 1行に1つ：アイテム・名前・何個で1回か・所持数・もらえるもの */
    private void renderList(GuiGraphics g) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        ShopTheme theme = ClientShopData.getTheme();
        scrollList(listScroll);   // 検索などで数が減ったとき
        g.blitNineSliced(theme.dialog, listX(), topPos + LIST_Y, listW(), listH(), 2, 2, 68, 68, 0, 96);

        List<Integer> list = listSlots();
        if (list.isEmpty()) g.drawString(font, ClientShopData.isFiltering() ? "見つかりませんでした" : "商品がありません", rowX() + 6, rowY(0) + 6, 0xE0E0E0, true);
        int over = listRowAt(lastMouseX, lastMouseY), w = rowW(), x = rowX();
        for (int row = 0; row < listRows() && listScroll + row < list.size(); row++) {
            int slot = list.get(listScroll + row), y = rowY(row), h = ROW_H - 1;
            Optional<ShopData> item = ClientShopData.getShopItemAtSlot(slot);
            if (item.isEmpty()) continue;
            ShopData d = item.get();
            if (!ClientShopData.isSellMode()) {
                renderBuyRow(g, player, d, x, y, w, h, slot == over);
                continue;
            }
            boolean can = sellableTimes(player, d) > 0;
            g.fill(x, y, x + w, y + h, slot == over ? 0x30FFFFFF : 0x58000000);
            if (slot == selectedSlot) g.renderOutline(x, y, w, h, 0xFF000000 | theme.selection);

            g.renderItem(d.getBaseItem(), x + 3, y + 2);
            // もらえるもの（右寄せ、2つまで。全部はマウスを乗せると出る）
            int rx = x + w - 3;
            List<ShopCost> rewards = d.getBuybackRewards();
            for (int i = Math.min(2, rewards.size()) - 1; i >= 0; i--) {
                rx -= 18;
                ItemStack icon = rewards.get(i).getDisplayStack();
                g.renderItem(icon, rx, y + 2);
                g.renderItemDecorations(font, icon, rx, y + 2, String.valueOf(rewards.get(i).getAmount()));
            }
            rx -= 11;
            g.drawString(font, "→", rx, y + 6, 0xE0E0E0, true);
            int textW = rx - 4 - (x + 23);
            g.drawString(font, font.plainSubstrByWidth(d.getBaseItem().getHoverName().getString(), textW), x + 23, y + 1, can ? 0xFFFFFF : 0xC8C8C8, true);
            String count = d.getSellCount() + "個で1回  所持" + ShopData.countItem(player, d.getBaseItem());
            g.drawString(font, font.plainSubstrByWidth(count, textW), x + 23, y + 11, can ? 0xA0FFA0 : 0xBCB4AC, true);
        }

        int max = maxListScroll();
        if (max > 0) {
            int top = topPos + LIST_Y + 2, h = listH() - 4, thumb = thumbH(), ty = top + (h - thumb) * listScroll / max;
            boolean hot = draggingThumb || EditorWidgets.inside(lastMouseX, lastMouseY, barX(), top, BAR_W, h);
            g.fill(barX(), top, barX() + BAR_W, top + h, 0x70000000);
            g.fill(barX() + 1, ty, barX() + BAR_W - 1, ty + thumb, 0xFF000000 | (hot ? theme.selection : theme.buttonTextOff));
        }
    }

    /** 購入のリストの1行：アイテム・名前・値段（買えないときは赤、売り切れは灰色） */
    private void renderBuyRow(GuiGraphics g, Player player, ShopData d, int x, int y, int w, int h, boolean over) {
        ShopTheme theme = ClientShopData.getTheme();
        ShopData mine = eff(d);
        int remaining = ClientShopData.getRemaining(d);
        Component why = ClientShopData.getLockReason(d.getSlotNo());
        boolean soldOut = remaining <= 0, can = why == null && !soldOut && mine.canAfford(player, ClientShopData.SCORES);
        g.fill(x, y, x + w, y + h, over ? 0x30FFFFFF : can ? 0x58000000 : 0x88000000);   // 買えない行は暗くする
        if (d.getSlotNo() == selectedSlot) g.renderOutline(x, y, w, h, 0xFF000000 | theme.selection);
        g.renderItem(d.getItemStack(), x + 3, y + 2);
        g.renderItemDecorations(font, d.getItemStack(), x + 3, y + 2, "");   // 耐久のバーだけ。個数は名前の横に出す

        if (why != null) drawLock(g, x + 12, y + 9);

        // 値段のアイテム（右寄せ、2つまで。全部はマウスを乗せると出る）
        List<ShopCost> costs = mine.getCosts();
        int rx = x + w - 3;
        for (int i = Math.min(2, costs.size()) - 1; i >= 0; i--) {
            rx -= 18;
            ItemStack icon = costs.get(i).getDisplayStack();
            g.renderItem(icon, rx, y + 2);
            g.renderItemDecorations(font, icon, rx, y + 2, String.valueOf(costs.get(i).getAmount()));
        }

        int textW = rx - 5 - (x + 23);
        String name = d.getBaseItem().getHoverName().getString(), count = d.getSellCount() > 1 ? " ×" + d.getSellCount() : "";
        g.drawString(font, font.plainSubstrByWidth(name, textW - font.width(count)) + count, x + 23, y + 1, can ? 0xFFFFFF : 0xC8C8C8, true);

        StringBuilder sb = new StringBuilder();
        if (why != null) {
            sb.append(why.getString());
        } else if (soldOut) {
            sb.append(ClientShopData.getStockLeft(d.getSlotNo()) == 0 ? "売り切れ" : "購入上限まで買いました");
        } else {
            int discount = d.discountPercent(player);
            if (discount > 0) sb.append("英雄割").append(discount).append("% ");
            if (d.hasLimit() || ClientShopData.getStockLeft(d.getSlotNo()) >= 0) sb.append("残り").append(remaining).append(" ");
            if (costs.isEmpty()) sb.append("無料");
            for (int i = 0; i < costs.size(); i++) {
                if (i > 0) sb.append(d.requiresAllCosts() ? " + " : " / ");
                sb.append(costs.get(i).getDescription());
            }
        }
        g.drawString(font, font.plainSubstrByWidth(sb.toString(), textW), x + 23, y + 11, why != null ? 0xFFC070 : soldOut ? 0xBCB4AC : can ? 0xFFE070 : 0xFF9C9C, true);
    }

    private static int thumbH() {
        return Math.max(12, (listH() - 4) * listRows() / Math.max(1, listSlots().size()));
    }

    /** つまみの真ん中がマウスの高さに来るようにスクロールする */
    private void dragThumbTo(double mouseY) {
        double room = listH() - 4 - thumbH();
        scrollList((int) Math.round((mouseY - (topPos + LIST_Y + 2) - thumbH() / 2.0) / room * maxListScroll()));
    }

    /** リストをクリック：商品を選ぶ（Shift なら1回売る）。スクロールバーならつかむ */
    private boolean clickList(double mouseX, double mouseY) {
        if (!isListView()) return false;
        if (maxListScroll() > 0 && EditorWidgets.inside(mouseX, mouseY, barX(), topPos + LIST_Y, BAR_W, listH())) {
            draggingThumb = true;
            dragThumbTo(mouseY);
            return true;
        }
        int slot = listRowAt(mouseX, mouseY);
        if (slot < 0) return false;
        selectedSlot = slot;
        if (Screen.hasShiftDown()) tradeSelected(1);
        updateButtonStates();
        return true;
    }

    // ===================== ページ（カテゴリ）のタブ =====================

    private static final int TAB_H = 15, TAB_MAX_W = 76, TAB_ARROW_W = 12;
    /** タブを出しているか（出すとショップ全体が少し下がるので、変わったら並べ直す） */
    private boolean tabsShown = false;
    /** タブが並びきらないとき、左端に出すタブの番号 */
    private int tabScroll = 0;
    private int lastCurrentTab = -1;

    /** 1つのタブ。page >= 0 ならそのページへ飛び、そうでなければ category で絞り込む */
    private record Tab(String label, int page, String category, int x, int w) {}

    /** 画面に並べるタブと、左右の矢印の位置（並びきるなら矢印はなし） */
    private record TabBar(List<Tab> tabs, int left, int right, boolean arrowLeft, boolean arrowRight) {}

    /** ページが1つだけで名前もカテゴリもなければ、タブは出さない */
    private static boolean hasTabs() {
        return ClientShopData.hasSellable() || ClientShopData.getAllPageCount() > 1 || !ClientShopData.getPageName(0).isEmpty() || !ClientShopData.getCategories().isEmpty();
    }

    private TabBar tabBar() {
        List<Tab> all = new ArrayList<>();
        int total = 0, current = -1;
        for (int i = 0; i < ClientShopData.getAllPageCount(); i++) {
            if (ClientShopData.isSellOnlyPage(i)) continue;   // 売却タブにだけ出る
            String name = ClientShopData.getPageName(i);
            if (!ClientShopData.isFiltering() && i == ClientShopData.getCurrentPage()) current = all.size();
            all.add(new Tab(name.isEmpty() ? String.valueOf(i + 1) : name, i, "", 0, 0));
        }
        for (String c : ClientShopData.getCategories()) {
            if (c.equals(ClientShopData.getFilterCategory())) current = all.size();
            all.add(new Tab("◆" + c, -1, c, 0, 0));
        }
        int[] w = new int[all.size()];
        for (int i = 0; i < w.length; i++) total += w[i] = Math.max(18, Math.min(TAB_MAX_W, font.width(all.get(i).label) + 10));

        // ふつうは商品の枠の左から。入りきらなければプレビューの上から全体の幅を使い、それでもだめなら矢印で送る
        int end = panelX() + PANEL_W;
        int left = total <= end - leftPos || ClientShopData.hasSellable() ? leftPos : previewX();   // プレビューの上は「売却」の場所
        boolean scroll = total > end - left;
        int x0 = left + (scroll ? TAB_ARROW_W : 0), room = end - left - (scroll ? TAB_ARROW_W * 2 : 0);
        if (!scroll) tabScroll = 0;
        tabScroll = Math.max(0, Math.min(tabScroll, w.length - 1));
        if (scroll && current != lastCurrentTab && current >= 0) {   // 今のページのタブが見えるところまで送る
            tabScroll = Math.min(tabScroll, current);
            while (sum(w, tabScroll, current + 1) > room) tabScroll++;
        }
        lastCurrentTab = current;
        while (tabScroll > 0 && sum(w, tabScroll - 1, w.length) <= room) tabScroll--;   // 右に余りを作らない

        List<Tab> shown = new ArrayList<>();
        int x = x0, i = tabScroll;
        for (; i < w.length && x + w[i] <= x0 + room; i++) {
            Tab t = all.get(i);
            shown.add(new Tab(t.label, t.page, t.category, x, w[i]));
            x += w[i];
        }
        return new TabBar(shown, left, end, scroll && tabScroll > 0, scroll && i < w.length);
    }

    /** 「売却」の大きなボタン（左上、プレビューの真上）の高さ。画面が低いときは入る分だけ */
    private int sellButtonH() {
        return Math.min(26, topPos - 1);
    }

    private boolean overSellButton(double mouseX, double mouseY) {
        return ClientShopData.hasSellable() && EditorWidgets.inside(mouseX, mouseY, previewX(), topPos - sellButtonH(), PREVIEW_W, sellButtonH());
    }

    private void renderSellButton(GuiGraphics g, int mouseX, int mouseY) {
        if (!ClientShopData.hasSellable()) return;
        ShopTheme theme = ClientShopData.getTheme();
        boolean on = ClientShopData.isSellMode();
        int h = sellButtonH(), x = previewX(), y = topPos - h;
        g.blitNineSliced(theme.buttons, x, y, PREVIEW_W, h + 1, 4, 4, 200, 20, 0, on || overSellButton(mouseX, mouseY) ? 20 : 0);
        if (on) g.fill(x + 2, topPos - 2, x + PREVIEW_W - 2, topPos, 0xFF40D060);
        float scale = h >= 22 ? 1.5F : 1F;
        float textW = font.width("売却") * scale, left = x + (PREVIEW_W - 16 - 3 - textW) / 2F;
        g.renderItem(new ItemStack(net.minecraft.world.item.Items.EMERALD), (int) left, y + (h - 16) / 2);
        g.pose().pushPose();
        g.pose().translate(left + 19, y + (h - 8 * scale) / 2F, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, "売却", 0, 0, on ? 0x90FF90 : theme.buttonText, true);
        g.pose().popPose();
    }

    private static int sum(int[] w, int from, int to) {
        int n = 0;
        for (int i = from; i < to; i++) n += w[i];
        return n;
    }

    private static boolean isCurrent(Tab t) {
        if (t.page >= 0) return !ClientShopData.isFiltering() && t.page == ClientShopData.getCurrentPage();
        return t.category.equals(ClientShopData.getFilterCategory());
    }

    private void renderTabs(GuiGraphics g, int mouseX, int mouseY) {
        if (!tabsShown) return;
        TabBar bar = tabBar();
        ShopTheme theme = ClientShopData.getTheme();
        int y = topPos - TAB_H;
        for (Tab t : bar.tabs) {
            boolean current = isCurrent(t), hover = EditorWidgets.inside(mouseX, mouseY, t.x, y, t.w, TAB_H);
            int top = current ? y : y + 2;   // 今のページのタブだけ少し高い
            g.blitNineSliced(theme.buttons, t.x, top, t.w, topPos + 1 - top, 4, 4, 200, 20, 0, hover || current ? 20 : 0);
            if (current) g.fill(t.x + 2, topPos - 2, t.x + t.w - 2, topPos, 0xFF000000 | theme.selection);
            String text = font.plainSubstrByWidth(t.label, t.w - 8);
            g.drawString(font, text, t.x + (t.w - font.width(text)) / 2, top + 3, current ? theme.selection : theme.buttonText, true);
        }
        renderSellButton(g, mouseX, mouseY);
        if (bar.arrowLeft) g.drawString(font, "◀", bar.left + 2, y + 5, 0xFFFFFF, true);
        if (bar.arrowRight) g.drawString(font, "▶", bar.right - TAB_ARROW_W + 3, y + 5, 0xFFFFFF, true);
    }

    /** タブの列の上にマウスがあるか */
    private boolean overTabs(double mouseX, double mouseY) {
        return tabsShown && EditorWidgets.inside(mouseX, mouseY, previewX(), topPos - TAB_H, panelX() + PANEL_W - previewX(), TAB_H);
    }

    private boolean clickTab(double mouseX, double mouseY) {
        if (overSellButton(mouseX, mouseY)) {
            setSellMode(true);
            playClick();
            return true;
        }
        if (!overTabs(mouseX, mouseY)) return false;
        TabBar bar = tabBar();
        if (bar.arrowLeft && mouseX >= bar.left && mouseX < bar.left + TAB_ARROW_W) tabScroll--;
        else if (bar.arrowRight && mouseX >= bar.right - TAB_ARROW_W && mouseX < bar.right) tabScroll++;
        else {
            Tab hit = null;
            for (Tab t : bar.tabs) if (mouseX >= t.x && mouseX < t.x + t.w) hit = t;
            if (hit == null) return false;
            setSellMode(false);
            searchBox.setValue("");
            ClientShopData.setFilter("", hit.category);
            if (hit.page >= 0) ClientShopData.setCurrentPage(hit.page);
        }
        playClick();
        return true;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    /** 長くて切れている名前は、マウスを乗せると全部出す */
    private void renderTabTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (!overTabs(mouseX, mouseY)) return;
        for (Tab t : tabBar().tabs) {
            if (mouseX >= t.x && mouseX < t.x + t.w && font.width(t.label) > t.w - 8) {
                g.renderTooltip(font, Component.literal(t.label), mouseX, mouseY);
            }
        }
    }

    /** 商品スロットの下に、選んでいる商品の名前・価格・購入上限を出す */
    private void renderItemInfo(GuiGraphics g) {
        if (ClientShopData.isSellMode()) {
            renderSellInventory(g);
            return;
        }
        int x = leftPos + INFO_X + 4, y = topPos + INFO_Y + 4, w = imageWidth - INFO_X * 2 - 8;
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        if (selected.isEmpty()) {
            g.drawString(font, "商品をクリックすると、ここに", x, y + 14, 0xE0E0E0, true);
            g.drawString(font, "名前と値段が出ます", x, y + 25, 0xE0E0E0, true);
            return;
        }
        ShopData d = selected.get();
        g.renderItem(d.getItemStack(), x, y);
        String name = d.getBaseItem().getHoverName().getString() + (d.isCommandProduct() ? "" : " ×" + d.getSellCount());
        g.drawString(font, font.plainSubstrByWidth(name, w - 20), x + 20, y + 4, 0xFFFFFF, true);

        List<ShopCost> costs = eff(d).getCosts();
        int discount = d.discountPercent(Minecraft.getInstance().player);
        String price;
        if (costs.isEmpty()) {
            price = "価格: 無料";
        } else {
            StringBuilder sb = new StringBuilder(discount > 0 ? "英雄割" + discount + "%: " : "価格: ");
            for (int i = 0; i < costs.size(); i++) {
                if (i > 0) sb.append(d.requiresAllCosts() ? " + " : " / ");
                sb.append(costs.get(i).getDescription());
            }
            price = sb.toString();
        }
        g.drawString(font, font.plainSubstrByWidth(price, w), x, y + 17, 0xFFE070, true);

        // 購入上限と在庫
        StringBuilder status = new StringBuilder();
        boolean empty = false;
        if (d.hasLimit()) {
            int left = d.getRemaining(ClientShopData.getPurchased(d.getSlotNo()));
            status.append("上限 残り").append(left).append("/").append(d.getLimit()).append("回");
            empty |= left <= 0;
        }
        int stockLeft = ClientShopData.getStockLeft(d.getSlotNo());
        if (stockLeft >= 0) {
            if (status.length() > 0) status.append("  ");
            status.append("在庫 ").append(stockLeft).append("/").append(d.getStock());
            long restock = ClientShopData.getRestockIn(d.getSlotNo());
            if (restock >= 0) status.append("（補充まで ").append(ShopTransaction.formatDuration(restock)).append("）");
            empty |= stockLeft <= 0;
        }
        if (status.length() > 0) {
            g.drawString(font, font.plainSubstrByWidth(status.toString(), w), x, y + 28, empty ? 0xFF7070 : 0x80E0FF, true);
        }

        Component why = ClientShopData.getLockReason(d.getSlotNo());
        if (why != null) {
            drawLock(g, x, y + 40);
            g.drawString(font, font.plainSubstrByWidth(why.getString(), w - 13), x + 13, y + 41, 0xFFC070, true);
        } else if (d.isCommandProduct()) g.drawString(font, "買うと、すぐに効果が出ます", x, y + 41, 0xFFB0FF, true);
        else if (d.canBuyBack()) g.drawString(font, "上の「売却」から、お店に売ることもできます", x, y + 41, 0xA0FFA0, true);
    }

    // ===================== 売却モードの下の枠（自分の持ち物） =====================

    private static final int OWN_COLS = 9, OWN_ROWS = 4;
    /** 持ち物の枠の位置と高さ（リストのすぐ下から、全体の枠の下まで） */
    private static final int OWN_Y = LIST_Y + SELL_LIST_H + 4, OWN_H = TOTAL_H - 6 - OWN_Y;

    /** 下の枠の i 番目に出す持ち物の番号（上からメインの27個、最後の9個がホットバー） */
    private static int ownIndex(int i) {
        return i < 27 ? i + 9 : i - 27;
    }

    private int ownX(int i) {
        return listX() + (listW() - OWN_COLS * 18) / 2 + (i % OWN_COLS) * 18;
    }

    private int ownY(int i) {
        int gap = i >= 27 ? 4 : 0;   // ホットバーは少し離す
        return topPos + OWN_Y + (OWN_H - OWN_ROWS * 18 - 4) / 2 + (i / OWN_COLS) * 18 + gap;
    }

    /** マウスの下の持ち物（下の枠の何番目か。なければ -1） */
    private int ownAt(double mouseX, double mouseY) {
        if (!ClientShopData.isSellMode()) return -1;
        for (int i = 0; i < OWN_COLS * OWN_ROWS; i++) if (EditorWidgets.inside(mouseX, mouseY, ownX(i), ownY(i), 18, 18)) return i;
        return -1;
    }

    /** 自分の持ち物を並べる。お店が買い取るものは明るく、買い取らないものは暗くする */
    private void renderSellInventory(GuiGraphics g) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        int glow = ClientShopData.getTheme().selection;
        int over = ownAt(lastMouseX, lastMouseY);
        for (int i = 0; i < OWN_COLS * OWN_ROWS; i++) {
            int x = ownX(i), y = ownY(i);
            g.fill(x, y, x + 18, y + 18, 0x50000000);
            g.fill(x + 1, y + 1, x + 17, y + 17, 0x30FFFFFF);
            ItemStack stack = player.getInventory().items.get(ownIndex(i));
            if (stack.isEmpty()) continue;
            Optional<ShopData> match = ClientShopData.findSellable(stack);
            g.renderItem(stack, x + 1, y + 1);
            g.renderItemDecorations(font, stack, x + 1, y + 1);
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            if (match.isEmpty()) g.fill(x + 1, y + 1, x + 17, y + 17, 0xB0201810);
            else if (match.get().getSlotNo() == selectedSlot) g.renderOutline(x, y, 18, 18, 0xFF000000 | glow);
            else if (i == over) g.renderOutline(x, y, 18, 18, 0x90000000 | glow);
            g.pose().popPose();
        }
    }

    /** 持ち物をクリック：買い取ってくれる商品を選ぶ（Shift なら1回売る） */
    private boolean clickOwn(double mouseX, double mouseY) {
        int i = ownAt(mouseX, mouseY);
        Player player = Minecraft.getInstance().player;
        if (i < 0 || player == null) return false;
        Optional<ShopData> match = ClientShopData.findSellable(player.getInventory().items.get(ownIndex(i)));
        if (match.isEmpty()) return true;
        selectedSlot = match.get().getSlotNo();
        searchBox.setValue("");
        revealInList(selectedSlot);
        if (Screen.hasShiftDown()) sellSelected(1);
        updateButtonStates();
        return true;
    }

    private void renderSidePanel(GuiGraphics g) {
        int px = panelX();
        int py = panelY();
        ShopTheme theme = ClientShopData.getTheme();
        g.blit(theme.side, px, py, 68, 0, PANEL_W, PANEL_H, 256, 256);

        // ページ表示
        String pageText = ClientShopData.isSellMode() ? "" : (ClientShopData.getCurrentPage() + 1) + " / " + ClientShopData.getPageCount();
        if (font.width(pageText) > PANEL_W - 44) pageText = pageText.replace(" ", "");   // 2けたのページは矢印に重ならないように詰める
        g.drawString(font, pageText, px + (PANEL_W - font.width(pageText)) / 2, py + 8, theme.text, false);

        // 選択中の商品
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        if (selected.isPresent()) {
            ShopData d = selected.get();
            g.renderItem(d.getItemStack(), px + 5, py + 26);
            if (ClientShopData.isSellMode()) {
                // 売る数 → もらえるもの（2つまで。全部はマウスを乗せると出る）
                Player player = Minecraft.getInstance().player;
                int times = player == null ? 0 : sellableTimes(player, d);
                g.drawString(font, "×" + d.getSellCount() + "→", px + 24, py + 26, theme.text, false);
                g.drawString(font, times + "回分", px + 24, py + 35, times > 0 ? theme.ok : theme.ng, false);
                List<ShopCost> rewards = d.getBuybackRewards();
                for (int i = 0; i < rewards.size() && i < 2; i++) {
                    int rx = px + PANEL_W - 21 - i * 17;
                    if (i > 0 && rx < px + 24 + font.width("×" + d.getSellCount() + "→")) break;
                    g.renderItem(rewards.get(i).getDisplayStack(), rx, py + 26);
                    g.renderItemDecorations(font, rewards.get(i).getDisplayStack(), rx, py + 26, String.valueOf(rewards.get(i).getAmount()));
                }
                return;
            }
            g.drawString(font, d.isCommandProduct() ? "効果" : "×" + d.getSellCount() + "/回", px + 25, py + 26, theme.text, false);
            if (isLocked(d)) {
                drawLock(g, px + 26, py + 35);
            } else if (d.hasLimit()) {
                int remaining = ClientShopData.getRemaining(d);
                g.drawString(font, "残り" + remaining + "回", px + 25, py + 35, remaining > 0 ? theme.ok : theme.ng, false);
            }
        } else {
            g.drawString(font, ClientShopData.isSellMode() ? "売る物を" : "商品を", px + 25, py + 26, theme.sub, false);
            g.drawString(font, "クリック", px + 25, py + 35, theme.sub, false);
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

    /** マウスを乗せている商品（商品スロットか、右パネルの選択中の欄） */
    private Optional<ShopData> hoveredShopData(int mouseX, int mouseY) {
        Optional<ShopData> hovered = Optional.empty();
        boolean list = isListView();
        int row = list ? listRowAt(mouseX, mouseY) : -1;
        if (row >= 0) return ClientShopData.getShopItemAtSlot(row);
        for (int i = 0; i < VISIBLE_SLOTS && !list; i++) {
            Slot slot = menu.slots.get(i);
            if (isHovering(slot.x, slot.y, CELL, CELL, mouseX, mouseY)) {
                hovered = ClientShopData.getShopItemOnPage(i);
                break;
            }
        }
        // 右パネルの選択中アイテム
        if (hovered.isEmpty() && selectedSlot >= 0
                && EditorWidgets.inside(mouseX, mouseY, panelX() + 4, panelY() + 25, 18, 18)) {
            hovered = ClientShopData.getShopItemAtSlot(selectedSlot);
        }
        return hovered;
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        Optional<ShopData> hovered = hoveredShopData(mouseX, mouseY);
        if (hovered.isEmpty()) {
            // 売却モードの持ち物
            int own = ownAt(mouseX, mouseY);
            ItemStack stack = own < 0 ? ItemStack.EMPTY : player.getInventory().items.get(ownIndex(own));
            Optional<ShopData> match = ClientShopData.findSellable(stack);
            if (match.isPresent()) renderSellTooltip(guiGraphics, player, match.get(), mouseX, mouseY);
            else if (!stack.isEmpty()) {
                List<Component> lines = new ArrayList<>(this.getTooltipFromContainerItem(stack));
                lines.add(Component.literal("このお店では買い取っていません").withStyle(ChatFormatting.GRAY));
                guiGraphics.renderTooltip(this.font, lines, stack.getTooltipImage(), stack, mouseX, mouseY);
            }
            return;
        }
        ShopData original = hovered.get();
        ShopData shopData = eff(original);   // 村の英雄のセール対象なら値引き後の価格
        int discount = original.discountPercent(player);

        boolean canAfford = shopData.canAfford(player, ClientShopData.SCORES);
        int remaining = ClientShopData.getRemaining(shopData);

        if (ClientShopData.isSellMode()) {
            renderSellTooltip(guiGraphics, player, original, mouseX, mouseY);
            return;
        }

        List<Component> price = new ArrayList<>();
        price.add(Component.literal("価格 ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(shopData.getCosts().size() <= 1 ? "" :
                        (shopData.requiresAllCosts() ? "(すべて必要)" : "(いずれか1つ)")).withStyle(ChatFormatting.GRAY)));

        if (discount > 0) {
            price.add(Component.literal(" 村の英雄の割引 " + discount + "%（元の価格: " + original.getCurrencyInfo() + "）")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (original.hasHeroSale()) {
            price.add(Component.literal(" 村の英雄の効果があると、レベル1ごとに" + ShopData.HERO_DISCOUNT_PER_LEVEL + "%引き")
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (shopData.getCosts().isEmpty()) {
            price.add(Component.literal(" 無料").withStyle(ChatFormatting.YELLOW));
        }
        for (ShopCost cost : shopData.getCosts()) {
            boolean ok = shopData.canAffordSingle(player, ClientShopData.SCORES, cost);
            price.add(Component.literal(ok ? " ✔ " : " ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
                    .append(Component.literal(cost.getDescription() + haveText(player, shopData, cost)).withStyle(ChatFormatting.YELLOW)));
        }
        if (shopData.hasLimit()) {
            price.add(Component.literal("購入上限: 残り " + remaining + " / " + shopData.getLimit() + " 回")
                    .withStyle(remaining > 0 ? ChatFormatting.AQUA : ChatFormatting.RED));
        }
        int stockLeft = ClientShopData.getStockLeft(shopData.getSlotNo());
        if (stockLeft >= 0) {
            price.add(Component.literal("在庫: 残り " + stockLeft + " / " + shopData.getStock() + " 回（みんなで共通）")
                    .withStyle(stockLeft > 0 ? ChatFormatting.AQUA : ChatFormatting.RED));
        }
        if (shopData.canBuyBack()) {
            price.add(Component.literal("買い取りあり（" + shopData.getBuybackRate() + "%）").withStyle(ChatFormatting.GREEN));
        }
        if (shopData.isCommandProduct()) {
            price.add(Component.literal("買うとすぐに効果が出ます（アイテムはもらえません）").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        Component why = ClientShopData.getLockReason(shopData.getSlotNo());
        if (why != null) {
            price.add(Component.literal("まだ買えません: ").append(why).withStyle(ChatFormatting.GOLD));
        } else if (stockLeft == 0) {
            price.add(Component.literal("売り切れです").withStyle(ChatFormatting.RED));
        } else if (remaining <= 0) {
            price.add(Component.literal("購入上限に達しています").withStyle(ChatFormatting.RED));
        } else {
            price.add(Component.literal(canAfford ? "購入可能" : "金額不足")
                    .withStyle(canAfford ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        price.add(Component.literal("クリックで選択 / Shift+クリックで1個購入").withStyle(ChatFormatting.DARK_GRAY));

        // アイテムの説明と価格を1つにまとめて、マウスの横に出す（画面からはみ出す位置はマイクラ側がずらしてくれる）
        ItemStack itemstack = shopData.getItemStack();
        List<Component> tooltip = new ArrayList<>(this.getTooltipFromContainerItem(itemstack));
        tooltip.add(Component.empty());
        tooltip.addAll(price);
        guiGraphics.renderTooltip(this.font, tooltip, itemstack.getTooltipImage(), itemstack, mouseX, mouseY);
    }

    /** 売却モードの説明：1回の個数・もらえるもの・何回売れるか */
    private void renderSellTooltip(GuiGraphics g, Player player, ShopData d, int mouseX, int mouseY) {
        ItemStack stack = d.getItemStack();
        int owned = ShopData.countItem(player, d.getBaseItem()), times = sellableTimes(player, d);
        List<Component> lines = new ArrayList<>(this.getTooltipFromContainerItem(stack));
        lines.add(Component.empty());
        lines.add(Component.literal(d.getSellCount() + " 個売ると").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("（所持 " + owned + "）").withStyle(ChatFormatting.GRAY)));
        List<ShopCost> rewards = d.getBuybackRewards();
        if (rewards.isEmpty()) lines.add(Component.literal(" 何ももらえません").withStyle(ChatFormatting.RED));
        for (ShopCost reward : rewards) lines.add(Component.literal(" " + reward.getDescription()).withStyle(ChatFormatting.YELLOW));
        lines.add(times > 0 ? Component.literal(times + " 回売れます").withStyle(ChatFormatting.GREEN)
                : Component.literal("数が足りません").withStyle(ChatFormatting.RED));
        lines.add(Component.literal("クリックで選択 / Shift+クリックで1回売る").withStyle(ChatFormatting.DARK_GRAY));
        g.renderTooltip(this.font, lines, stack.getTooltipImage(), stack, mouseX, mouseY);
    }

    /** 所持数/所持スコアの表示 */
    private String haveText(Player player, ShopData shopData, ShopCost cost) {
        if (cost.getType() == ShopCost.Type.ITEM) {
            return " (所持 " + shopData.countPayable(player, cost) + ")";
        }
        if (cost.getScoreHolder(player) == null) {
            return " (チーム未所属)";
        }
        OptionalInt score = ClientShopData.SCORES.getScore(cost, player);
        return score.isPresent() ? " (所持 " + score.getAsInt() + ")" : " (スコアなし)";
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // ショップ名は上の看板に出す（看板を出せないほど画面が低いときだけ、ここに出す）
        if (showSign()) return;
        String name = font.plainSubstrByWidth(ClientShopData.getShownName(), imageWidth - 120 - this.titleLabelX - 4);
        drawShopName(guiGraphics, name, this.titleLabelX, this.titleLabelY);
    }

    // ===================== 入力 =====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && (clickTab(mouseX, mouseY) || clickOwn(mouseX, mouseY))) return true;
        // ボタン（ページ・購入・編集）
        for (GuiEventListener child : this.children()) {
            if (child.mouseClicked(mouseX, mouseY, button)) {
                this.setFocused(child);
                return true;
            }
        }

        this.setFocused(null);   // 検索欄の外をクリックしたら入力を終える
        if (button == 0 && clickList(mouseX, mouseY)) return true;
        if (button == 0 && !isListView()) {
            for (int i = 0; i < VISIBLE_SLOTS; i++) {
                Slot slot = menu.slots.get(i);
                if (isHovering(slot.x, slot.y, CELL, CELL, mouseX, mouseY)) {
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 検索欄に入力中は、E キーなどで画面を閉じない（Esc だけは閉じる）
        if (searchBox != null && searchBox.isFocused() && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            return searchBox.keyPressed(keyCode, scanCode, modifiers) || searchBox.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (overTabs(mouseX, mouseY)) {
            tabScroll -= (int) Math.signum(delta);
            return true;
        }
        // リストはホイールでスクロール（全部見えている購入のリストなら、ページを切り替える）
        if (ClientShopData.isSellMode() || ClientShopData.isListLayout() && maxListScroll() > 0) {
            scrollList(listScroll - (int) Math.signum(delta));
            return true;
        }
        // ホイールでページ切り替え
        if (delta > 0) ClientShopData.stepPage(-1);
        else if (delta < 0) ClientShopData.stepPage(1);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingThumb = false;
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingThumb) {
            dragThumbTo(mouseY);
            return true;
        }
        return false;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (tabsShown != hasTabs()) rebuildWidgets();   // 開いている間にタブが増えた・なくなった
        updateButtonStates();
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
        renderTabTooltip(guiGraphics, mouseX, mouseY);
    }
}
