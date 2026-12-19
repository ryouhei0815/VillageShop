package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.Data.ShopData.ShopCost;
import com.ryouhei.VillageShop.Data.ShopData.ShopData;
import com.ryouhei.VillageShop.Data.ShopData.ShopExtras;
import com.ryouhei.VillageShop.Main;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.RequestShopEditorPacket;
import com.ryouhei.VillageShop.net.ShopPackets.SaveShopSlotPacket;
import com.ryouhei.VillageShop.net.ShopPackets.SetShopThemePacket;
import com.ryouhei.VillageShop.Screen.Shop.ShopTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * ショップ編集画面（OP用）
 *
 * 左上 : ショップの1ページ分のスロット（横8×縦4。クリックで編集対象を選択）
 * 左下 : 自分のインベントリ（クリックで選択中の欄にアイテムを設定）
 * 右   : 販売アイテム / 支払い条件 / コスト1〜4 の設定
 */
@OnlyIn(Dist.CLIENT)
public class ShopEditorScreen extends Screen {
    private static final int W = 472;
    private static final int COLS = Main.SlotColumns;
    private static final int ROWS = Main.SlotRows;
    private static final int CELL = Main.SlotPx;            // ショップのスロットの大きさ
    private static final int SLOTS = Main.SlotSize;        // 1ページのスロット数
    private static final int TOTAL = Main.TotalSlots;      // 全スロット数
    private static final int MAX_PAGES = Main.MaxPages;
    private static final int COSTS = ShopData.MAX_COSTS;

    // 座標（パネル左上からの相対）
    private static final int GRID_X = 8, GRID_Y = 20;
    // 自分のインベントリはスロットの下に 横9×縦4（上3段 = 9〜35、最下段 = ホットバー0〜8）
    private static final int INV_X = 8, INV_Y = GRID_Y + ROWS * CELL + 14;
    private static final int H = INV_Y + 108;
    private static final int PX = 232;
    private static final int SELL_Y = 32;
    private static final int MODE_Y = 54;
    private static final int ROW_Y = 78, ROW_H = 24;
    private static final int BTN_Y = 176;
    /** 在庫・補充・買い取り・カテゴリの2列（保存ボタンの下） */
    private static final int EXTRA_Y = 210, EXTRA2_Y = 229;

    private static final Predicate<String> DIGITS = s -> s.isEmpty() || s.matches("\\d{1,7}");

    private final String shopName;
    private final ShopData[] entries = new ShopData[TOTAL];
    private List<String> objectives = new ArrayList<>();

    private int left, top;
    private int selectedSlot = 0;   // 全体のスロット番号
    private int page = 0;           // 表示中のページ
    /** 0 = 販売アイテム, 1..4 = コストのアイテム欄 */
    private int focusedField = 0;

    // ===== 編集中の状態（画面リサイズで widget が作り直されても保持する） =====
    private ItemStack editSell = ItemStack.EMPTY;
    private String sellCountStr = "1";
    private String limitStr = "0";
    private String stockStr = "0";
    private String restockStr = "0";
    private String buybackStr = "0";
    private String categoryStr = "";
    private boolean editHeroSale = false;
    /** 購入条件と、買うと動くコマンド（別の画面で編集する） */
    private ShopExtras editExtras = ShopExtras.NONE;
    private Button extrasButton;
    private Button heroSaleButton;
    /** ドラッグで並べ替え中のスロット（全体の番号、-1 = なし）と、押したときのマウスの位置 */
    private int dragFrom = -1;
    private double dragStartX, dragStartY;
    private boolean dragging = false;
    private boolean editAll = true;
    private final ShopCost.Type[] editTypes = new ShopCost.Type[COSTS]; // null = なし
    private final ItemStack[] editCostItems = new ItemStack[COSTS];
    private final String[] itemCountStrs = new String[COSTS];
    private final String[] objectiveStrs = new String[COSTS];
    private final String[] scoreAmountStrs = new String[COSTS];

    // ===== widget =====
    private EditBox sellCountBox;
    private EditBox limitBox;
    private EditBox stockBox, restockBox, buybackBox;
    /** 売買の種類（購入のみ / 購入と売却 / 売却のみ） */
    private ShopData.TradeMode editTrade = ShopData.TradeMode.BUY;
    private Button tradeButton;
    /** ページの名前（カテゴリ）。入力を終えたとき（Enter・ページ移動・保存・画面を閉じる）に送る */
    private EditBox pageNameBox;
    /** お客さんに見せる名前（表示名）。送るのはページの名前と同じとき */
    private EditBox displayNameBox;
    private String displayName = "";
    private CompoundTag pageNames = new CompoundTag();
    /** 店番のセリフ（このショップの設定。空の場面は既定のセリフ） */
    private CompoundTag keeperLines = new CompoundTag();
    private Button modeButton;
    private final Button[] typeButtons = new Button[COSTS];
    private final EditBox[] itemCountBoxes = new EditBox[COSTS];
    private final EditBox[] objectiveBoxes = new EditBox[COSTS];
    private final Button[] objectiveCycleButtons = new Button[COSTS];
    private final EditBox[] scoreAmountBoxes = new EditBox[COSTS];

    private Component status = Component.empty();
    /** ショップ画面の見た目 */
    private ShopTheme theme = ShopTheme.DEFAULT;
    /** 購入画面を縦のリストで並べるか */
    private boolean listLayout = false;
    private Button layoutButton;
    /** 右クリックした NPC（セリフを編集できる）。-1 = なし（コマンドで開いたときなど） */
    private int npcId = -1;
    private String npcName = "";
    private String greeting = "";
    private Button greetingButton;
    private Button themeButton;

    public ShopEditorScreen(CompoundTag data, List<String> objectives) {
        super(Component.literal("ショップ編集"));
        this.shopName = data.getString("shopName");
        for (int i = 0; i < COSTS; i++) {
            editCostItems[i] = ItemStack.EMPTY;
            itemCountStrs[i] = "1";
            objectiveStrs[i] = "";
            scoreAmountStrs[i] = "1";
        }
        readData(data, objectives);
        loadSlot(0);
    }

    public String getShopName() {
        return shopName;
    }

    // ===================== ページ =====================

    /** 商品がある最後のページと表示中のページの大きい方までをページ数とする */
    private int pageCount() {
        int last = -1;
        for (int i = 0; i < TOTAL; i++) {
            if (entries[i] != null) last = i;
        }
        int used = last < 0 ? 1 : last / SLOTS + 1;
        return Math.max(used, page + 1);
    }

    private void goToPage(int newPage) {
        sendPageName();
        page = Math.max(0, Math.min(newPage, MAX_PAGES - 1));
        if (pageNameBox != null) pageNameBox.setValue(pageNames.getString(String.valueOf(page)));
        loadSlot(page * SLOTS);
        pushStateToWidgets();
        status = Component.empty();
    }

    /** 今のページの名前が変わっていたらサーバーに送る */
    private void sendPageName() {
        if (pageNameBox == null) return;
        String key = String.valueOf(page), name = pageNameBox.getValue().strip();
        if (name.equals(pageNames.getString(key))) return;
        pageNames.putString(key, name);
        NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SetPageNamePacket(shopName, page, name));
    }

    /** 表示名が変わっていたらサーバーに送る */
    private void sendDisplayName() {
        if (displayNameBox == null) return;
        String name = displayNameBox.getValue().strip();
        if (name.equals(displayName)) return;
        displayName = name;
        NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SetDisplayNamePacket(shopName, name));
    }

    /** 画面を閉じた・別の画面に変わった */
    @Override
    public void removed() {
        sendPageName();
        sendDisplayName();
        super.removed();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pageNameBox != null && pageNameBox.isFocused()
                && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            sendPageName();
            setFocused(null);
            setStatus("ページの名前を保存しました", ChatFormatting.DARK_GREEN);
            return true;
        }
        if (displayNameBox != null && displayNameBox.isFocused()
                && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            sendDisplayName();
            setFocused(null);
            setStatus("表示名を保存しました", ChatFormatting.DARK_GREEN);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private Button prevPageButton, nextPageButton, addPageButton;

    private void updatePageButtons() {
        if (prevPageButton == null) return;
        prevPageButton.active = page > 0;
        nextPageButton.active = page < pageCount() - 1;
        addPageButton.active = pageCount() < MAX_PAGES;
    }

    /** サーバーから最新データを受け取った */
    public void updateData(CompoundTag data, List<String> objectives) {
        // 条件やコマンドに間違いがあって保存されなかった：入力した内容は残して、理由を出す
        if (data.contains("saveError")) {
            setStatus(data.getString("saveError"), ChatFormatting.RED);
            return;
        }
        readData(data, objectives);
        loadSlot(selectedSlot);
        pushStateToWidgets();
    }

    /** 条件・コマンドの画面で「決定」した */
    public void setExtras(ShopExtras extras) {
        if (extras.equals(editExtras)) return;
        editExtras = extras;
        setStatus("「保存」を押すと、条件とコマンドが反映されます", ChatFormatting.DARK_BLUE);
    }

    private void readData(CompoundTag data, List<String> objectives) {
        this.objectives = new ArrayList<>(objectives);
        this.theme = ShopTheme.byId(data.getString("theme"));
        this.listLayout = data.getBoolean("listLayout");
        // 入力の途中でなければ、届いた表示名に合わせる
        String newName = data.getString("displayName");
        if (displayNameBox != null && displayNameBox.getValue().strip().equals(displayName)) displayNameBox.setValue(newName);
        this.displayName = newName;
        this.keeperLines = data.getCompound("keeperLines").copy();
        this.pageNames = data.getCompound("pageNames").copy();
        // スロット保存のあとの更新では NPC の情報は来ないので、来たときだけ書き換える
        if (data.contains("npcId")) {
            this.npcId = data.getInt("npcId");
            this.npcName = data.getString("npcName");
            this.greeting = data.getString("greeting");
        }
        for (int i = 0; i < TOTAL; i++) entries[i] = null;
        ListTag items = data.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ShopData d = ShopData.fromNbt(items.getCompound(i));
            if (d.getSlotNo() >= 0 && d.getSlotNo() < TOTAL) entries[d.getSlotNo()] = d;
        }
    }

    /** スロットの内容を編集状態に読み込む */
    private void loadSlot(int slot) {
        selectedSlot = slot;
        focusedField = 0;
        ShopData d = entries[slot];

        for (int i = 0; i < COSTS; i++) {
            editTypes[i] = null;
            editCostItems[i] = ItemStack.EMPTY;
            itemCountStrs[i] = "1";
            objectiveStrs[i] = "";
            scoreAmountStrs[i] = "1";
        }

        if (d == null) {
            editSell = ItemStack.EMPTY;
            sellCountStr = "1";
            limitStr = "0";
            stockStr = "0";
            restockStr = "0";
            buybackStr = "0";
            editTrade = ShopData.TradeMode.BUY;
            categoryStr = "";
            editHeroSale = false;
            editExtras = ShopExtras.NONE;
            editAll = true;
            return;
        }

        editSell = d.getBaseItem();
        sellCountStr = String.valueOf(d.getSellCount());
        limitStr = String.valueOf(d.getLimit());
        stockStr = String.valueOf(d.getStock());
        restockStr = String.valueOf(d.getRestockMinutes());
        buybackStr = String.valueOf(d.getBuybackRate());
        editTrade = d.getTradeMode();
        categoryStr = d.getCategory();
        editHeroSale = d.hasHeroSale();
        editExtras = d.getExtras();
        editAll = d.requiresAllCosts();
        List<ShopCost> costs = d.getCosts();
        for (int i = 0; i < costs.size() && i < COSTS; i++) {
            ShopCost c = costs.get(i);
            editTypes[i] = c.getType();
            if (c.getType() == ShopCost.Type.ITEM) {
                editCostItems[i] = c.getItem();
                itemCountStrs[i] = String.valueOf(c.getAmount());
            } else {
                objectiveStrs[i] = c.getObjective();
                scoreAmountStrs[i] = String.valueOf(c.getAmount());
            }
        }
    }

    // ===================== init =====================

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int px = left + PX;

        // ページ切り替え（右パネル上部）
        prevPageButton = addRenderableWidget(Button.builder(Component.literal("◀"), b -> goToPage(page - 1))
                .bounds(px + 112, top + 16, 14, 14).build());
        nextPageButton = addRenderableWidget(Button.builder(Component.literal("▶"), b -> goToPage(page + 1))
                .bounds(px + 160, top + 16, 14, 14).build());
        addPageButton = addRenderableWidget(Button.builder(Component.literal("+ページ"), b -> goToPage(pageCount()))
                .bounds(px + 178, top + 16, 56, 14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("新しい空のページへ移動します（最大" + MAX_PAGES + "ページ）")))
                .build());

        sellCountBox = numberBox(px + 64, top + SELL_Y + 1, 44, "個数");
        sellCountBox.setResponder(s -> sellCountStr = s);

        limitBox = numberBox(px + 191, top + SELL_Y + 1, 44, "無制限");
        limitBox.setResponder(s -> limitStr = s);
        limitBox.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal("1人あたりの購入回数の上限（0 または空欄 = 無制限）")));

        modeButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            editAll = !editAll;
            updateWidgetStates();
        }).bounds(px, top + MODE_Y, 128, 18).build());
        extrasButton = addRenderableWidget(Button.builder(Component.empty(), b ->
                        minecraft.setScreen(new ShopExtrasScreen(this, selectedSlot, editExtras)))
                .bounds(px + 132, top + MODE_Y, 100, 18)
                .tooltip(Tooltip.create(Component.literal("買える人の条件（進捗・タグ）と、買ったときに動くコマンドを決めます")))
                .build());

        for (int i = 0; i < COSTS; i++) {
            final int idx = i;
            int y = top + ROW_Y + i * ROW_H;

            typeButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> cycleType(idx))
                    .bounds(px + 36, y, 74, 18).build());

            itemCountBoxes[i] = numberBox(px + 136, y + 1, 44, "個数");
            itemCountBoxes[i].setResponder(s -> itemCountStrs[idx] = s);

            objectiveBoxes[i] = new EditBox(font, px + 114, y + 1, 70, 16, Component.literal("objective"));
            objectiveBoxes[i].setMaxLength(64);
            objectiveBoxes[i].setHint(Component.literal("objective").withStyle(ChatFormatting.DARK_GRAY));
            objectiveBoxes[i].setResponder(s -> objectiveStrs[idx] = s);
            addRenderableWidget(objectiveBoxes[i]);

            objectiveCycleButtons[i] = addRenderableWidget(Button.builder(Component.literal("▼"), b -> cycleObjective(idx))
                    .bounds(px + 185, y, 14, 18).build());

            scoreAmountBoxes[i] = numberBox(px + 201, y + 1, 34, "量");
            scoreAmountBoxes[i].setResponder(s -> scoreAmountStrs[idx] = s);
        }

        addRenderableWidget(Button.builder(Component.literal("保存"), b -> save())
                .bounds(px, top + BTN_Y, 56, 20).build());
        addRenderableWidget(Button.builder(Component.literal("削除"), b -> delete())
                .bounds(px + 59, top + BTN_Y, 56, 20).build());
        addRenderableWidget(Button.builder(Component.literal("一覧"), b ->
                        NetworkHandler.sendToServer(new RequestShopEditorPacket("")))
                .bounds(px + 118, top + BTN_Y, 56, 20).build());
        addRenderableWidget(Button.builder(Component.literal("閉じる"), b -> onClose())
                .bounds(px + 177, top + BTN_Y, 56, 20).build());

        // 在庫（全員共通）・補充の間隔・買い取り率・カテゴリ
        stockBox = numberBox(px + 26, top + EXTRA_Y, 44, "無制限");
        stockBox.setResponder(s -> stockStr = s);
        stockBox.setTooltip(Tooltip.create(Component.literal("全員共通の在庫（取引の回数）。なくなると売り切れになります。0 か空欄で無制限")));
        restockBox = numberBox(px + 128, top + EXTRA_Y, 40, "しない");
        restockBox.setResponder(s -> restockStr = s);
        restockBox.setTooltip(Tooltip.create(Component.literal("この分数ごとに在庫を満タンに戻します（現実の時間）。0 か空欄で自動では戻しません")));
        heroSaleButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    editHeroSale = !editHeroSale;
                    pushStateToWidgets();
                })
                .bounds(px + 172, top + EXTRA_Y, 62, 16)
                .tooltip(Tooltip.create(Component.literal("村の英雄の効果があるプレイヤーには、レベル1ごとに"
                        + ShopData.HERO_DISCOUNT_PER_LEVEL + "%値引きします")))
                .build());
        buybackBox = numberBox(px + 44, top + EXTRA2_Y, 30, "0");
        buybackBox.setMaxLength(3);
        buybackBox.setResponder(s -> buybackStr = s);
        buybackBox.setTooltip(Tooltip.create(Component.literal("プレイヤーがこの商品を売ったとき、価格の何%を返すか。「購入のみ」のときは使いません")));
        tradeButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    editTrade = editTrade.next();
                    if (editTrade == ShopData.TradeMode.BUY) buybackStr = "0";
                    else if (parse(buybackStr, 0, 0, 100) == 0 || editTrade == ShopData.TradeMode.SELL) buybackStr = String.valueOf(editTrade.defaultRate());
                    pushStateToWidgets();
                })
                .bounds(px + 82, top + EXTRA2_Y, 152, 16)
                .tooltip(Tooltip.create(Component.literal("購入のみ: プレイヤーは買うだけ\n購入と売却: 買うことも、お店に売ることもできる\n売却のみ: プレイヤーはお店に売るだけ")))
                .build());

        // お客さんに見せる名前
        String shown = displayNameBox != null ? displayNameBox.getValue() : displayName;
        displayNameBox = new EditBox(font, px + 40, top + 3, 194, 11, Component.literal("表示名"));
        displayNameBox.setMaxLength(com.ryouhei.VillageShop.Data.ShopData.ServerShopData.MAX_DISPLAY_NAME);
        displayNameBox.setHint(Component.literal("空ならショップ名").withStyle(ChatFormatting.DARK_GRAY));
        displayNameBox.setTooltip(Tooltip.create(Component.literal("ショップ画面の看板と屋台の屋根に出る名前。\n色は &6（金）&a（緑）&c（赤）&l（太字）のように、文字の前に付けます")));
        displayNameBox.setValue(shown);
        displayNameBox.moveCursorToStart();
        addRenderableWidget(displayNameBox);

        // ページの名前（カテゴリ）
        String typed = pageNameBox != null ? pageNameBox.getValue() : pageNames.getString(String.valueOf(page));
        pageNameBox = new EditBox(font, left + GRID_X + COLS * CELL - 91, top + 5, 90, 12, Component.literal("ページの名前"));
        pageNameBox.setMaxLength(com.ryouhei.VillageShop.Data.ShopData.ServerShopData.MAX_PAGE_NAME);
        pageNameBox.setHint(Component.literal("ページの名前").withStyle(ChatFormatting.DARK_GRAY));
        pageNameBox.setTooltip(Tooltip.create(Component.literal("このページのカテゴリ名（例: 武器・防具・食べ物）。ショップ画面の上のタブから、このページに飛べるようになります")));
        pageNameBox.setValue(typed);
        addRenderableWidget(pageNameBox);

        // ショップ画面の見た目（押すたびに次のテーマへ）
        themeButton = addRenderableWidget(Button.builder(Component.empty(), b ->
                        NetworkHandler.sendToServer(new SetShopThemePacket(shopName, theme.next().getId())))
                .bounds(left + INV_X, top + INV_Y + 92, 92, 12)
                .tooltip(Tooltip.create(Component.literal("ショップ画面の見た目を切り替えます（クリックで次へ）")))
                .build());

        // 購入画面の並べ方（マス目・リスト）
        layoutButton = addRenderableWidget(Button.builder(Component.empty(), b ->
                        NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SetShopLayoutPacket(shopName, !listLayout)))
                .bounds(left + INV_X + 94, top + INV_Y + 92, 48, 12)
                .tooltip(Tooltip.create(Component.literal("購入画面の商品の並べ方\nマス目: 1ページ 8×4\nリスト: 1行に1つ、名前と値段つき")))
                .build());

        // NPCのセリフ（右クリックしたときにショップより先に出るもの）
        greetingButton = addRenderableWidget(Button.builder(Component.literal("セリフ"), b -> {
                    if (npcId >= 0) minecraft.setScreen(new GreetingEditScreen(this, shopName, npcId, npcName, greeting));
                })
                .bounds(left + INV_X + 144, top + INV_Y + 92, 40, 12)
                .build());

        // 店番のセリフ（ショップ画面の吹き出し。ショップごと）
        addRenderableWidget(Button.builder(Component.literal("店番"), b ->
                        minecraft.setScreen(new KeeperLinesScreen(this, shopName, keeperLines)))
                .bounds(left + INV_X + 186, top + INV_Y + 92, 30, 12)
                .tooltip(Tooltip.create(Component.literal("ショップ画面の店番が吹き出しで話すセリフを、場面ごとに編集します")))
                .build());

        pushStateToWidgets();
    }

    private EditBox numberBox(int x, int y, int w, String hint) {
        EditBox box = new EditBox(font, x, y, w, 16, Component.literal(hint));
        box.setMaxLength(7);
        box.setFilter(DIGITS);
        box.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(box);
        return box;
    }

    /** 編集状態 → widget に反映 */
    private void pushStateToWidgets() {
        if (sellCountBox == null) return; // init 前
        extrasButton.setMessage(Component.literal(editExtras.isEmpty() ? "条件・コマンド ▶" : "条件・コマンド ●"));
        layoutButton.setMessage(Component.literal(listLayout ? "リスト ▶" : "マス目 ▶"));
        themeButton.setMessage(Component.literal("見た目: " + theme.getDisplayName() + " ▶"));
        greetingButton.active = npcId >= 0;
        greetingButton.setTooltip(Tooltip.create(Component.literal(npcId >= 0
                ? npcName + " のセリフを編集します" + (greeting.isEmpty() ? "（今はなし）" : "")
                : "NPCをスニーク＋右クリック、またはショップ画面の「編集」から開いたときに使えます")));
        sellCountBox.setValue(sellCountStr);
        limitBox.setValue(limitStr);
        stockBox.setValue(stockStr);
        restockBox.setValue(restockStr);
        buybackBox.setValue(buybackStr);
        buybackBox.setEditable(editTrade != ShopData.TradeMode.BUY);
        tradeButton.setMessage(Component.literal("売買: " + editTrade.label + " ▶"));
        heroSaleButton.setMessage(Component.literal(editHeroSale ? "英雄割 ON" : "英雄割 OFF"));
        for (int i = 0; i < COSTS; i++) {
            itemCountBoxes[i].setValue(itemCountStrs[i]);
            objectiveBoxes[i].setValue(objectiveStrs[i]);
            scoreAmountBoxes[i].setValue(scoreAmountStrs[i]);
        }
        updateWidgetStates();
    }

    /** ボタンの文字と表示/非表示を更新 */
    private void updateWidgetStates() {
        if (modeButton == null) return;
        updatePageButtons();
        modeButton.setMessage(Component.literal(editAll ? "支払い: すべて必要" : "支払い: いずれか1つ"));
        for (int i = 0; i < COSTS; i++) {
            ShopCost.Type t = editTypes[i];
            typeButtons[i].setMessage(Component.literal(t == null ? "なし" : t.getLabel()));
            boolean item = t == ShopCost.Type.ITEM;
            boolean score = t != null && t.isScore();
            itemCountBoxes[i].setVisible(item);
            objectiveBoxes[i].setVisible(score);
            objectiveCycleButtons[i].visible = score;
            objectiveCycleButtons[i].active = score && !objectives.isEmpty();
            scoreAmountBoxes[i].setVisible(score);
        }
    }

    private void cycleType(int idx) {
        ShopCost.Type t = editTypes[idx];
        ShopCost.Type next;
        if (t == null) next = ShopCost.Type.ITEM;
        else if (t == ShopCost.Type.ITEM) next = ShopCost.Type.SCORE_PLAYER;
        else if (t == ShopCost.Type.SCORE_PLAYER) next = ShopCost.Type.SCORE_TEAM;
        else next = null;
        editTypes[idx] = next;

        if (next == ShopCost.Type.ITEM) focusedField = idx + 1;
        if (next != null && next.isScore() && objectiveStrs[idx].isEmpty() && !objectives.isEmpty()) {
            objectiveStrs[idx] = objectives.get(0);
            objectiveBoxes[idx].setValue(objectiveStrs[idx]);
        }
        updateWidgetStates();
    }

    private void cycleObjective(int idx) {
        if (objectives.isEmpty()) return;
        int cur = objectives.indexOf(objectiveStrs[idx]);
        String next = objectives.get((cur + 1) % objectives.size());
        objectiveStrs[idx] = next;
        objectiveBoxes[idx].setValue(next);
    }

    // ===================== 保存 / 削除 =====================

    private static int parse(String s, int def, int min, int max) {
        try {
            int v = Integer.parseInt(s);
            return Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void save() {
        if (editSell.isEmpty()) {
            setStatus("販売アイテムを設定してください", ChatFormatting.RED);
            return;
        }
        int sellCount = parse(sellCountStr, 1, 1, ShopData.MAX_SELL_COUNT);

        List<ShopCost> costs = new ArrayList<>();
        for (int i = 0; i < COSTS; i++) {
            ShopCost.Type t = editTypes[i];
            if (t == null) continue;
            if (t == ShopCost.Type.ITEM) {
                if (editCostItems[i].isEmpty()) {
                    setStatus("コスト" + (i + 1) + " のアイテムが空です", ChatFormatting.RED);
                    return;
                }
                costs.add(ShopCost.ofItem(editCostItems[i], parse(itemCountStrs[i], 1, 1, ShopCost.MAX_AMOUNT)));
            } else {
                String obj = objectiveStrs[i].trim();
                if (obj.isEmpty()) {
                    setStatus("コスト" + (i + 1) + " のobjectiveが空です", ChatFormatting.RED);
                    return;
                }
                if (!objectives.isEmpty() && !objectives.contains(obj)) {
                    setStatus("objective '" + obj + "' は存在しません", ChatFormatting.RED);
                    return;
                }
                costs.add(ShopCost.ofScore(obj, parse(scoreAmountStrs[i], 0, 0, ShopCost.MAX_AMOUNT), t == ShopCost.Type.SCORE_TEAM));
            }
        }

        int limit = parse(limitStr, 0, 0, ShopData.MAX_LIMIT);
        int stock = parse(stockStr, 0, 0, ShopData.MAX_STOCK);
        int restock = parse(restockStr, 0, 0, ShopData.MAX_RESTOCK_MINUTES);
        sendPageName();
        sendDisplayName();
        int buyback = editTrade == ShopData.TradeMode.BUY ? 0 : parse(buybackStr, editTrade.defaultRate(), 1, 100);
        ShopData data = new ShopData(editSell, sellCount, costs, editAll, selectedSlot, limit, stock, restock, buyback, categoryStr, editHeroSale, editTrade == ShopData.TradeMode.SELL)
                .keepUnknown(entries[selectedSlot])   // 新しい版の設定を消さない
                .withExtras(editExtras);
        NetworkHandler.sendToServer(new SaveShopSlotPacket(shopName, selectedSlot, data.toNbt()));
        setStatus("スロット " + selectedSlot + " を保存しました", ChatFormatting.DARK_GREEN);
    }

    private void delete() {
        NetworkHandler.sendToServer(new SaveShopSlotPacket(shopName, selectedSlot, null));
        setStatus("スロット " + selectedSlot + " を削除しました", ChatFormatting.DARK_RED);
    }

    private void setStatus(String text, ChatFormatting color) {
        status = Component.literal(text).withStyle(color);
    }

    // ===================== 入力 =====================

    /** グリッド上のスロット（ページ内の位置）。なければ -1 */
    private int gridSlotAt(double mx, double my) {
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * CELL;
            int y = top + GRID_Y + (i / COLS) * CELL;
            if (EditorWidgets.inside(mx, my, x, y, CELL, CELL)) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragFrom >= 0 && button == 0) {
            if (Math.abs(mx - dragStartX) + Math.abs(my - dragStartY) > 4) dragging = true;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragFrom >= 0 && button == 0) {
            int from = dragFrom;
            boolean wasDragging = dragging;
            dragFrom = -1;
            dragging = false;
            int local = gridSlotAt(mx, my);
            if (wasDragging && local >= 0) {
                int to = page * SLOTS + local;
                if (to != from) {
                    NetworkHandler.sendToServer(new com.ryouhei.VillageShop.net.ShopPackets.SwapSlotsPacket(shopName, from, to));
                    loadSlot(to);
                    pushStateToWidgets();
                }
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // ショップスロット
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * CELL;
            int y = top + GRID_Y + (i / COLS) * CELL;
            if (EditorWidgets.inside(mx, my, x, y, CELL, CELL)) {
                loadSlot(page * SLOTS + i);
                pushStateToWidgets();
                status = Component.empty();
                // 商品があればドラッグで並べ替えられる
                if (button == 0 && entries[page * SLOTS + i] != null) {
                    dragFrom = page * SLOTS + i;
                    dragStartX = mx;
                    dragStartY = my;
                    dragging = false;
                }
                return true;
            }
        }

        // インベントリ → 選択中の欄へ
        Inventory inv = minecraft.player.getInventory();
        for (int i = 0; i < 36; i++) {
            int[] pos = invSlotPos(i);
            if (EditorWidgets.inside(mx, my, pos[0], pos[1], 18, 18)) {
                ItemStack stack = inv.items.get(i);
                if (!stack.isEmpty()) applyItemToFocused(stack);
                return true;
            }
        }

        // 販売アイテム欄
        if (EditorWidgets.inside(mx, my, left + PX + 40, top + SELL_Y, 18, 18)) {
            if (button == 1) editSell = ItemStack.EMPTY;
            focusedField = 0;
            return true;
        }

        // コストのアイテム欄
        for (int i = 0; i < COSTS; i++) {
            if (editTypes[i] != ShopCost.Type.ITEM) continue;
            if (EditorWidgets.inside(mx, my, left + PX + 114, top + ROW_Y + i * ROW_H, 18, 18)) {
                if (button == 1) editCostItems[i] = ItemStack.EMPTY;
                focusedField = i + 1;
                return true;
            }
        }

        return super.mouseClicked(mx, my, button);
    }

    private void applyItemToFocused(ItemStack stack) {
        ItemStack one = stack.copy();
        one.setCount(1);
        if (focusedField == 0) {
            editSell = one;
            sellCountStr = String.valueOf(stack.getCount());
            sellCountBox.setValue(sellCountStr);
            // 次はコスト1へ（コスト1がアイテム/なしの場合）
            if (editTypes[0] == null) editTypes[0] = ShopCost.Type.ITEM;
            if (editTypes[0] == ShopCost.Type.ITEM) focusedField = 1;
            updateWidgetStates();
        } else {
            int idx = focusedField - 1;
            editTypes[idx] = ShopCost.Type.ITEM;
            editCostItems[idx] = one;
            itemCountStrs[idx] = String.valueOf(stack.getCount());
            itemCountBoxes[idx].setValue(itemCountStrs[idx]);
            updateWidgetStates();
        }
    }

    /** インベントリのスロット位置（上3段 = 9〜35、最下段 = ホットバー0〜8） */
    private int[] invSlotPos(int invIndex) {
        int row, col;
        if (invIndex < 9) {
            row = 3;
            col = invIndex;
        } else {
            row = (invIndex - 9) / 9;
            col = (invIndex - 9) % 9;
        }
        int x = left + INV_X + col * 18;
        int y = top + INV_Y + row * 18 + (row == 3 ? 4 : 0);
        return new int[]{x, y};
    }

    // ===================== 描画 =====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        EditorWidgets.drawPanel(g, left, top, W, H);

        g.drawString(font, font.plainSubstrByWidth("編集: " + shopName, COLS * CELL - 96), left + 8, top + 7, 0x404040, false);

        // ---- ショップスロット ----
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * CELL;
            int y = top + GRID_Y + (i / COLS) * CELL;
            EditorWidgets.drawSlot(g, x, y, CELL);
            ShopData e = entries[page * SLOTS + i];
            if (e != null) {
                ItemStack s = e.getItemStack();
                g.pose().pushPose();
                g.pose().translate(x + CELL / 2f, y + CELL / 2f, 0);
                g.pose().scale(1.5f, 1.5f, 1f);
                g.pose().translate(-8, -8, 0);
                g.renderItem(s, 0, 0);
                g.renderItemDecorations(font, s, 0, 0,
                        e.getSellCount() > 1 ? String.valueOf(e.getSellCount()) : null);
                g.pose().popPose();
            }
        }
        if (selectedSlot / SLOTS == page) {
            int local = selectedSlot % SLOTS;
            int selX = left + GRID_X + (local % COLS) * CELL;
            int selY = top + GRID_Y + (local / COLS) * CELL;
            EditorWidgets.drawHighlight(g, selX, selY, CELL, 0xFFFFFF00);
        }

        // ---- インベントリ ----
        g.drawString(font, "インベントリ（クリックで選択欄に設定）", left + INV_X, top + INV_Y - 11, 0x404040, false);
        Inventory inv = minecraft.player.getInventory();
        for (int i = 0; i < 36; i++) {
            int[] pos = invSlotPos(i);
            EditorWidgets.drawSlot(g, pos[0], pos[1]);
            ItemStack s = inv.items.get(i);
            if (!s.isEmpty()) {
                g.renderItem(s, pos[0] + 1, pos[1] + 1);
                g.renderItemDecorations(font, s, pos[0] + 1, pos[1] + 1);
            }
        }
        g.drawString(font, "右クリックで欄をクリア", left + INV_X, top + INV_Y + 80, 0x606060, false);

        // ---- 右パネル ----
        int px = left + PX;
        g.drawString(font, "スロット " + selectedSlot + (entries[selectedSlot] == null ? " (空)" : ""), px, top + 19, 0x404040, false);
        String pageText = (page + 1) + "/" + pageCount();
        g.drawString(font, pageText, px + 143 - font.width(pageText) / 2, top + 19, 0x404040, false);

        g.drawString(font, "表示名", px, top + 5, 0x404040, false);
        g.drawString(font, "販売", px, top + SELL_Y + 5, 0x404040, false);
        drawItemField(g, px + 40, top + SELL_Y, editSell, focusedField == 0);
        g.drawString(font, "×", px + 59, top + SELL_Y + 5, 0x404040, false);
        g.drawString(font, "購入上限", px + 188 - font.width("購入上限"), top + SELL_Y + 5, 0x404040, false);

        for (int i = 0; i < COSTS; i++) {
            int y = top + ROW_Y + i * ROW_H;
            g.drawString(font, "コスト" + (i + 1), px, y + 5, 0x404040, false);
            if (editTypes[i] == ShopCost.Type.ITEM) {
                drawItemField(g, px + 114, y, editCostItems[i], focusedField == i + 1);
                g.drawString(font, "×", px + 133, y + 5, 0x404040, false);
            }
        }

        g.drawString(font, font.width(status) <= 234 ? status : Component.literal(font.plainSubstrByWidth(status.getString(), 226) + "…").withStyle(status.getStyle()),
                px, top + BTN_Y + 22, 0xFFFFFF, false);

        g.drawString(font, "在庫", px, top + EXTRA_Y + 4, 0x404040, false);
        g.drawString(font, "補充(分)", px + 124 - font.width("補充(分)"), top + EXTRA_Y + 4, 0x404040, false);
        g.drawString(font, "買取(%)", px, top + EXTRA2_Y + 4, 0x404040, false);

        super.render(g, mouseX, mouseY, partialTick);

        // ドラッグ中の商品をマウスに付けて表示
        if (dragging && dragFrom >= 0 && entries[dragFrom] != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.renderItem(entries[dragFrom].getItemStack(), mouseX - 8, mouseY - 8);
            g.pose().popPose();
            int local = gridSlotAt(mouseX, mouseY);
            if (local >= 0) {
                EditorWidgets.drawHighlight(g, left + GRID_X + (local % COLS) * CELL, top + GRID_Y + (local / COLS) * CELL, CELL, 0xFF40C0FF);
            }
            return;
        }
        renderHoverTooltip(g, mouseX, mouseY);
    }

    private void drawItemField(GuiGraphics g, int x, int y, ItemStack stack, boolean focused) {
        EditorWidgets.drawSlot(g, x, y);
        if (!stack.isEmpty()) g.renderItem(stack, x + 1, y + 1);
        if (focused) EditorWidgets.drawHighlight(g, x, y, 0xFF00FF00);
    }

    private void renderHoverTooltip(GuiGraphics g, int mx, int my) {
        // ショップスロット
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * CELL;
            int y = top + GRID_Y + (i / COLS) * CELL;
            if (EditorWidgets.inside(mx, my, x, y, CELL, CELL) && entries[page * SLOTS + i] != null) {
                ShopData d = entries[page * SLOTS + i];
                List<Component> lines = new ArrayList<>();
                lines.add(d.getBaseItem().getHoverName().copy().append(" × " + d.getSellCount()));
                lines.add(Component.literal(d.requiresAllCosts() ? "すべて必要:" : "いずれか1つ:").withStyle(ChatFormatting.GRAY));
                for (ShopCost c : d.getCosts()) {
                    lines.add(Component.literal(" - " + c.getDescription()).withStyle(ChatFormatting.YELLOW));
                }
                if (d.getCosts().isEmpty()) lines.add(Component.literal(" 無料").withStyle(ChatFormatting.YELLOW));
                if (d.hasLimit()) lines.add(Component.literal("購入上限: 1人 " + d.getLimit() + " 回").withStyle(ChatFormatting.AQUA));
                if (d.hasStock()) lines.add(Component.literal("在庫: " + d.getStock() + " 回"
                        + (d.getRestockMinutes() > 0 ? "（" + d.getRestockMinutes() + "分ごとに補充）" : "")).withStyle(ChatFormatting.AQUA));
                if (d.canBuyBack()) lines.add(Component.literal(d.getTradeMode().label + "（買い取り " + d.getBuybackRate() + "%）").withStyle(ChatFormatting.GREEN));
                if (!d.getCategory().isEmpty()) lines.add(Component.literal("カテゴリ: " + d.getCategory()).withStyle(ChatFormatting.GRAY));
                ShopExtras extras = d.getExtras();
                if (!extras.advancement().isEmpty()) lines.add(Component.literal("条件: 進捗 " + extras.advancement()).withStyle(ChatFormatting.GOLD));
                if (!extras.tag().isEmpty()) lines.add(Component.literal("条件: タグ " + extras.tag()).withStyle(ChatFormatting.GOLD));
                for (String c : extras.commands()) lines.add(Component.literal("コマンド: /" + font.plainSubstrByWidth(c, 200)).withStyle(ChatFormatting.LIGHT_PURPLE));
                if (d.hasHeroSale()) lines.add(Component.literal("村の英雄の割引あり").withStyle(ChatFormatting.LIGHT_PURPLE));
                g.renderComponentTooltip(font, lines, mx, my);
                return;
            }
        }
        // インベントリ
        Inventory inv = minecraft.player.getInventory();
        for (int i = 0; i < 36; i++) {
            int[] pos = invSlotPos(i);
            if (EditorWidgets.inside(mx, my, pos[0], pos[1], 18, 18) && !inv.items.get(i).isEmpty()) {
                g.renderTooltip(font, inv.items.get(i), mx, my);
                return;
            }
        }
        // 編集欄
        if (EditorWidgets.inside(mx, my, left + PX + 40, top + SELL_Y, 18, 18)) {
            if (!editSell.isEmpty()) g.renderTooltip(font, editSell, mx, my);
            else g.renderTooltip(font, Component.literal("クリックで選択 → インベントリのアイテムをクリック"), mx, my);
            return;
        }
        for (int i = 0; i < COSTS; i++) {
            if (editTypes[i] != ShopCost.Type.ITEM) continue;
            if (EditorWidgets.inside(mx, my, left + PX + 114, top + ROW_Y + i * ROW_H, 18, 18)) {
                if (!editCostItems[i].isEmpty()) g.renderTooltip(font, editCostItems[i], mx, my);
                else g.renderTooltip(font, Component.literal("クリックで選択 → インベントリのアイテムをクリック"), mx, my);
                return;
            }
        }
        // スコア欄の説明
        for (int i = 0; i < COSTS; i++) {
            if (editTypes[i] != null && editTypes[i].isScore() && typeButtons[i].isMouseOver(mx, my)) {
                String who = editTypes[i] == ShopCost.Type.SCORE_TEAM ? "購入者の所属チーム名" : "購入者のプレイヤー名";
                g.renderTooltip(font, Component.literal("スコアの対象: " + who), mx, my);
                return;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
