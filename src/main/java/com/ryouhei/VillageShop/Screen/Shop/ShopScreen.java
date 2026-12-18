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
    private static final int SHOP_H = 24 + Main.SlotRows * 18;    // 132（商品スロットの部分の高さ）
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
    private static final int[][] COST_ICON_POS = {{-1, -2}, {11, -2}, {-1, 10}, {11, 10}};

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
    private Button categoryButton;
    private Button sellButton;
    private Button sellAllButton;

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

    public ShopScreen(ShopContainer container, Inventory playerInventory, Component title) {
        super(container, playerInventory, title);
        this.imageWidth = 14 + Main.SlotColumns * 18;   // 230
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
        this.topPos = Math.max(2, (this.height - imageHeight + SIGN_SPACE) / 2);

        Player player = Minecraft.getInstance().player;
        // 編集ボタンは、編集できる人（OP かどうかはサーバーが判定して送ってくる）がクリエイティブのときだけ
        if (player != null && ClientShopData.canEdit() && player.isCreative()) {
            addRenderableWidget(new ThemedButton(leftPos + imageWidth - 36, topPos + 3, 32, 12, Component.literal("編集"), b ->
                    NetworkHandler.sendToServer(new RequestShopEditorPacket(ClientShopData.getCurrentShopName(), -1, ClientShopData.getNpcId())), null, ClientShopData::getTheme));
        }

        // 検索と、カテゴリの切り替え（商品の枠の上の列）
        searchBox = new net.minecraft.client.gui.components.EditBox(font, leftPos + imageWidth - 168, topPos + 3, 70, 12,
                Component.literal("検索"));
        searchBox.setHint(Component.literal("検索").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setMaxLength(32);
        searchBox.setResponder(q -> ClientShopData.setFilter(q, ClientShopData.getFilterCategory()));
        addRenderableWidget(searchBox);
        categoryButton = addRenderableWidget(new ThemedButton(leftPos + imageWidth - 96, topPos + 3, 58, 12,
                Component.literal("すべて"), b -> cycleCategory(),
                Tooltip.create(Component.literal("カテゴリで絞り込みます（クリックで次へ）")), ClientShopData::getTheme));

        // 買い取り（選んだ商品の説明の右下）
        int sx = leftPos + imageWidth - INFO_X - 4 - 92, sy = topPos + INFO_Y + INFO_H - 16;
        sellButton = addRenderableWidget(new ThemedButton(sx, sy, 44, 12, Component.literal("1回売る"), b -> sellSelected(1),
                Tooltip.create(Component.literal("この商品を、販売数ぶん1回お店に売ります")), ClientShopData::getTheme));
        sellAllButton = addRenderableWidget(new ThemedButton(sx + 48, sy, 44, 12, Component.literal("全部売る"),
                b -> sellSelected(ShopTransaction.BUY_MAX),
                Tooltip.create(Component.literal("持っている分を全部お店に売ります")), ClientShopData::getTheme));

        int px = panelX();
        int py = panelY();

        // ページ切り替え
        prevPageButton = addRenderableWidget(new ThemedButton(px + 4, py + 4, 16, 16, Component.literal("◀"), b ->
                ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() - 1), null, ClientShopData::getTheme));
        nextPageButton = addRenderableWidget(new ThemedButton(px + PANEL_W - 20, py + 4, 16, 16, Component.literal("▶"), b ->
                ClientShopData.setCurrentPage(ClientShopData.getCurrentPage() + 1), null, ClientShopData::getTheme));

        // 購入ボタン
        buyButtons.clear();
        addBuyButton("1個購入", 1, py + 46);
        buy10Button = addBuyButton("10個購入", 10, py + 66);
        buy64Button = addBuyButton("64個購入", 64, py + 86);
        addBuyButton("買えるだけ購入", ShopTransaction.BUY_MAX, py + 106);

        updateButtonStates();
    }

    private Button addBuyButton(String label, int times, int y) {
        Button button = new ThemedButton(panelX() + 4, y, PANEL_W - 8, 18, Component.literal(label), b -> buySelected(times),
                Tooltip.create(Component.literal(times == ShopTransaction.BUY_MAX
                        ? "支払える限り購入します（インベントリがいっぱいになると止まります）"
                        : "取引を " + times + " 回行います")), ClientShopData::getTheme);
        buyButtons.add(addRenderableWidget(button));
        return button;
    }

    private void buySelected(int times) {
        if (selectedSlot < 0 || ClientShopData.getShopItemAtSlot(selectedSlot).isEmpty()) return;
        NetworkHandler.sendToServer(new BuyItemPacket(selectedSlot, ClientShopData.getCurrentShopName(), times));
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

    /** カテゴリの切り替え（すべて → カテゴリ1 → カテゴリ2 → … → すべて） */
    private void cycleCategory() {
        List<String> cats = ClientShopData.getCategories();
        String cur = ClientShopData.getFilterCategory();
        int i = cats.indexOf(cur);
        String next = i + 1 < cats.size() ? cats.get(i + 1) : "";
        ClientShopData.setFilter(searchBox.getValue(), next);
    }

    private void updateButtonStates() {
        int page = ClientShopData.getCurrentPage();
        int pages = ClientShopData.getPageCount();
        if (prevPageButton != null) prevPageButton.active = page > 0;
        if (nextPageButton != null) nextPageButton.active = page < pages - 1;

        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        boolean hasSelection = selected.isPresent();
        if (!hasSelection) selectedSlot = -1;
        int remaining = hasSelection ? ClientShopData.getRemaining(selected.get()) : 0;
        for (Button b : buyButtons) b.active = hasSelection && remaining > 0;

        // 10個・64個は、その回数ぶん払えない（または購入上限を超える）ときは押せない
        Player player = Minecraft.getInstance().player;
        int affordable = 0;
        if (hasSelection && player != null) {
            affordable = Math.min(remaining, eff(selected.get()).countAffordable(player, ClientShopData.SCORES, 64));
        }
        if (sellButton != null) {
            boolean canSell = hasSelection && selected.get().canBuyBack();
            sellButton.visible = canSell;
            sellAllButton.visible = canSell;
            int owned = canSell && player != null ? ShopData.countItem(player, selected.get().getBaseItem()) : 0;
            sellButton.active = canSell && owned >= selected.get().getSellCount();
            sellAllButton.active = sellButton.active;
        }
        if (categoryButton != null) {
            categoryButton.visible = !ClientShopData.getCategories().isEmpty();
            String cat = ClientShopData.getFilterCategory();
            categoryButton.setMessage(Component.literal(cat.isEmpty() ? "すべて" : cat));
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
        renderShopItems(guiGraphics, leftPos, topPos);
        renderItemInfo(guiGraphics);
        renderSidePanel(guiGraphics);
        renderPreview(guiGraphics, mouseX, mouseY);
        renderShopkeeper(guiGraphics, mouseX, mouseY);
    }

    // ===================== ショップ名の看板 =====================

    private boolean showSign() {
        return topPos >= SIGN_SPACE;
    }

    /** 商品の枠の上に、テーマの枠でショップ名の看板を吊るす */
    private void renderSign(GuiGraphics g) {
        if (!showSign()) return;
        ShopTheme theme = ClientShopData.getTheme();
        String name = ClientShopData.getCurrentShopName();
        int w = Math.max(70, font.width(name) + 24), h = 17;
        int x = leftPos + (imageWidth - w) / 2, y = topPos - h - 4;
        // 吊るすひも（2本）
        int rope = 0xFF000000 | (theme.sub & 0xFFFFFF);
        for (int rx : new int[]{x + 10, x + w - 11}) {
            g.fill(rx, y + h - 2, rx + 1, topPos + 1, 0xFF2A2A2A);
            g.fill(rx + 1, y + h - 2, rx + 2, topPos + 1, rope);
        }
        g.blitNineSliced(theme.dialog, x, y, w, h, 5, 5, 200, 90, 0, 0);
        // 両はしに小さな飾り
        g.fill(x + 3, y + h / 2 - 1, x + 5, y + h / 2 + 1, 0xFF000000 | theme.selection);
        g.fill(x + w - 5, y + h / 2 - 1, x + w - 3, y + h / 2 + 1, 0xFF000000 | theme.selection);
        g.drawString(font, name, x + (w - font.width(name)) / 2, y + 5, theme.title, false);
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
        guiGraphics.blit(ClientShopData.getTheme().main, x, y, 0, 0, this.imageWidth, this.imageHeight, 256, 256);
    }

    private void renderShopItems(GuiGraphics guiGraphics, int x, int y) {
        Player player = Minecraft.getInstance().player;

        for (int i = 0; i < VISIBLE_SLOTS; i++) {
            Optional<ShopData> shopDataOpt = ClientShopData.getShopItemOnPage(i);
            if (shopDataOpt.isEmpty()) continue;
            ShopData shopData = shopDataOpt.get();

            int slotX = x + 8 + (i % Main.SlotColumns) * 18;
            int slotY = y + 18 + (i / Main.SlotColumns) * 18;

            // 購入上限に達したものは灰色、買えないものは赤くする
            if (ClientShopData.getRemaining(shopData) <= 0) {
                guiGraphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0x90404040);
            } else if (player != null && !eff(shopData).canAfford(player, ClientShopData.SCORES)) {
                guiGraphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0x60FF0000);
            }

            ItemStack itemStack = shopData.getItemStack();
            boolean hovered = lastMouseX >= slotX - 1 && lastMouseX < slotX + 17 && lastMouseY >= slotY - 1 && lastMouseY < slotY + 17;
            int glow = ClientShopData.getTheme().selection;
            if (hovered) {
                // マウスを乗せた商品：少し浮き上がって大きくなり、ふちが光る
                float pulse = 0.6f + 0.4f * net.minecraft.util.Mth.sin(net.minecraft.Util.getMillis() / 150f);
                int a = (int) (pulse * 160);
                guiGraphics.fill(slotX - 1, slotY - 1, slotX + 17, slotY + 17, (a / 3 << 24) | glow);
                guiGraphics.renderOutline(slotX - 1, slotY - 1, 18, 18, (a << 24) | glow);
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(slotX + 8, slotY + 7, 100);   // まわりの商品より手前
                guiGraphics.pose().scale(1.2f, 1.2f, 1f);
                guiGraphics.pose().translate(-8, -8, 0);
                guiGraphics.renderItem(itemStack, 0, 0);
                guiGraphics.renderItemDecorations(this.font, itemStack, 0, 0,
                        shopData.getSellCount() > 1 ? String.valueOf(shopData.getSellCount()) : null);
                guiGraphics.pose().popPose();
            } else {
                guiGraphics.renderItem(itemStack, slotX, slotY);
                guiGraphics.renderItemDecorations(this.font, itemStack, slotX, slotY,
                        shopData.getSellCount() > 1 ? String.valueOf(shopData.getSellCount()) : null);
            }

            // コスト（最大4つ）を小さく表示
            List<ShopCost> costs = shopData.getCosts();
            for (int c = 0; c < costs.size() && c < COST_ICON_POS.length; c++) {
                renderCurrencyItem(guiGraphics, costs.get(c).getDisplayStack(),
                        slotX + COST_ICON_POS[c][0], slotY + COST_ICON_POS[c][1], 0.4f);
            }

            // 選択中：ふちがゆっくり明滅し、四隅がきらっと光る
            if (ClientShopData.toGlobalSlot(i) == selectedSlot) {
                float t = net.minecraft.Util.getMillis() / 1000f;
                int a = (int) ((0.7f + 0.3f * net.minecraft.util.Mth.sin(t * 4f)) * 255);
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(0, 0, 300);
                guiGraphics.renderOutline(slotX - 1, slotY - 1, 18, 18, (a << 24) | glow);
                guiGraphics.renderOutline(slotX - 2, slotY - 2, 20, 20, ((a / 3) << 24) | glow);
                int sp = (int) ((t * 2) % 4);   // 四隅を順番に光らせる
                int[][] corners = {{slotX - 2, slotY - 2}, {slotX + 17, slotY - 2}, {slotX + 17, slotY + 17}, {slotX - 2, slotY + 17}};
                guiGraphics.fill(corners[sp][0], corners[sp][1], corners[sp][0] + 1, corners[sp][1] + 1, 0xFFFFFFFF);
                guiGraphics.pose().popPose();
            }
        }
    }

    /** 商品スロットの下に、選んでいる商品の名前・価格・購入上限を出す */
    private void renderItemInfo(GuiGraphics g) {
        int x = leftPos + INFO_X + 4, y = topPos + INFO_Y + 4, w = imageWidth - INFO_X * 2 - 8;
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        if (selected.isEmpty()) {
            g.drawString(font, "商品をクリックすると、ここに", x, y + 14, 0xE0E0E0, true);
            g.drawString(font, "名前と値段が出ます", x, y + 25, 0xE0E0E0, true);
            return;
        }
        ShopData d = selected.get();
        g.renderItem(d.getItemStack(), x, y);
        String name = d.getBaseItem().getHoverName().getString() + " ×" + d.getSellCount();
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

        // 買い取り
        if (d.canBuyBack()) {
            StringBuilder sb = new StringBuilder("買い取り: ");
            List<ShopCost> rewards = d.getBuybackRewards();
            if (rewards.isEmpty()) sb.append("なし");
            for (int i = 0; i < rewards.size(); i++) {
                if (i > 0) sb.append(" + ");
                sb.append(rewards.get(i).getDescription());
            }
            g.drawString(font, font.plainSubstrByWidth(sb.toString(), w - 96), x, y + 41, 0xA0FFA0, true);
        }
    }

    private void renderSidePanel(GuiGraphics g) {
        int px = panelX();
        int py = panelY();
        ShopTheme theme = ClientShopData.getTheme();
        g.blit(theme.side, px, py, 68, 0, PANEL_W, PANEL_H, 256, 256);

        // ページ表示
        String pageText = (ClientShopData.getCurrentPage() + 1) + " / " + ClientShopData.getPageCount();
        g.drawString(font, pageText, px + (PANEL_W - font.width(pageText)) / 2, py + 8, theme.text, false);

        // 選択中の商品
        Optional<ShopData> selected = selectedSlot >= 0 ? ClientShopData.getShopItemAtSlot(selectedSlot) : Optional.empty();
        if (selected.isPresent()) {
            ShopData d = selected.get();
            g.renderItem(d.getItemStack(), px + 5, py + 26);
            g.drawString(font, "×" + d.getSellCount() + "/回", px + 25, py + 26, theme.text, false);
            if (d.hasLimit()) {
                int remaining = ClientShopData.getRemaining(d);
                g.drawString(font, "残り" + remaining + "回", px + 25, py + 35, remaining > 0 ? theme.ok : theme.ng, false);
            }
        } else {
            g.drawString(font, "商品を", px + 25, py + 26, theme.sub, false);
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
        return hovered;
    }

    @Override
    protected void renderTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;

        Optional<ShopData> hovered = hoveredShopData(mouseX, mouseY);
        if (hovered.isEmpty()) return;
        ShopData original = hovered.get();
        ShopData shopData = eff(original);   // 村の英雄のセール対象なら値引き後の価格
        int discount = original.discountPercent(player);

        boolean canAfford = shopData.canAfford(player, ClientShopData.SCORES);
        int remaining = ClientShopData.getRemaining(shopData);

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
            boolean ok = ShopData.canAffordSingle(player, ClientShopData.SCORES, cost);
            price.add(Component.literal(ok ? " ✔ " : " ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
                    .append(Component.literal(cost.getDescription() + haveText(player, cost)).withStyle(ChatFormatting.YELLOW)));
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
        if (stockLeft == 0) {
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
        // ショップ名は上の看板に出す（看板を出せないほど画面が低いときだけ、ここに出す）
        if (showSign()) return;
        String name = font.plainSubstrByWidth(ClientShopData.getCurrentShopName(), imageWidth - 168 - this.titleLabelX - 4);
        guiGraphics.drawString(this.font, name, this.titleLabelX, this.titleLabelY, ClientShopData.getTheme().title, false);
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

        this.setFocused(null);   // 検索欄の外をクリックしたら入力を終える
        if (button == 0) {
            for (int i = 0; i < VISIBLE_SLOTS; i++) {
                Slot slot = menu.slots.get(i);
                if (isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) {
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
