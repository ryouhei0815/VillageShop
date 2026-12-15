package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.Data.ShopData.ShopCost;
import com.ryouhei.VillageShop.Data.ShopData.ShopData;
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
 * 左上 : ショップの1ページ分のスロット（横12×縦6。クリックで編集対象を選択）
 * 左下 : 自分のインベントリ（クリックで選択中の欄にアイテムを設定）
 * 右   : 販売アイテム / 支払い条件 / コスト1〜4 の設定
 */
@OnlyIn(Dist.CLIENT)
public class ShopEditorScreen extends Screen {
    private static final int W = 472;
    private static final int COLS = Main.SlotColumns;
    private static final int ROWS = Main.SlotRows;
    private static final int SLOTS = Main.SlotSize;        // 1ページのスロット数
    private static final int TOTAL = Main.TotalSlots;      // 全スロット数
    private static final int MAX_PAGES = Main.MaxPages;
    private static final int COSTS = ShopData.MAX_COSTS;

    // 座標（パネル左上からの相対）
    private static final int GRID_X = 8, GRID_Y = 20;
    // 自分のインベントリはスロットの下に 横9×縦4（上3段 = 9〜35、最下段 = ホットバー0〜8）
    private static final int INV_X = 8, INV_Y = GRID_Y + ROWS * 18 + 14;
    private static final int H = INV_Y + 108;
    private static final int PX = 232;
    private static final int SELL_Y = 32;
    private static final int MODE_Y = 54;
    private static final int ROW_Y = 78, ROW_H = 24;
    private static final int BTN_Y = 176;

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
    private boolean editAll = true;
    private final ShopCost.Type[] editTypes = new ShopCost.Type[COSTS]; // null = なし
    private final ItemStack[] editCostItems = new ItemStack[COSTS];
    private final String[] itemCountStrs = new String[COSTS];
    private final String[] objectiveStrs = new String[COSTS];
    private final String[] scoreAmountStrs = new String[COSTS];

    // ===== widget =====
    private EditBox sellCountBox;
    private EditBox limitBox;
    private Button modeButton;
    private final Button[] typeButtons = new Button[COSTS];
    private final EditBox[] itemCountBoxes = new EditBox[COSTS];
    private final EditBox[] objectiveBoxes = new EditBox[COSTS];
    private final Button[] objectiveCycleButtons = new Button[COSTS];
    private final EditBox[] scoreAmountBoxes = new EditBox[COSTS];

    private Component status = Component.empty();
    /** ショップ画面の見た目 */
    private ShopTheme theme = ShopTheme.DEFAULT;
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
        page = Math.max(0, Math.min(newPage, MAX_PAGES - 1));
        loadSlot(page * SLOTS);
        pushStateToWidgets();
        status = Component.empty();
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
        readData(data, objectives);
        loadSlot(selectedSlot);
        pushStateToWidgets();
    }

    private void readData(CompoundTag data, List<String> objectives) {
        this.objectives = new ArrayList<>(objectives);
        this.theme = ShopTheme.byId(data.getString("theme"));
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
            editAll = true;
            return;
        }

        editSell = d.getBaseItem();
        sellCountStr = String.valueOf(d.getSellCount());
        limitStr = String.valueOf(d.getLimit());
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
        }).bounds(px, top + MODE_Y, 232, 18).build());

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

        // ショップ画面の見た目（押すたびに次のテーマへ）
        themeButton = addRenderableWidget(Button.builder(Component.empty(), b ->
                        NetworkHandler.sendToServer(new SetShopThemePacket(shopName, theme.next().getId())))
                .bounds(left + INV_X, top + INV_Y + 92, 164, 12)
                .tooltip(Tooltip.create(Component.literal("ショップ画面の見た目を切り替えます（クリックで次へ）")))
                .build());

        // NPCのセリフ（右クリックしたときにショップより先に出るもの）
        greetingButton = addRenderableWidget(Button.builder(Component.literal("セリフを編集"), b -> {
                    if (npcId >= 0) minecraft.setScreen(new GreetingEditScreen(this, shopName, npcId, npcName, greeting));
                })
                .bounds(left + INV_X + 168, top + INV_Y + 92, 120, 12)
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
        themeButton.setMessage(Component.literal("見た目: " + theme.getDisplayName() + " ▶"));
        greetingButton.active = npcId >= 0;
        greetingButton.setTooltip(Tooltip.create(Component.literal(npcId >= 0
                ? npcName + " のセリフを編集します" + (greeting.isEmpty() ? "（今はなし）" : "")
                : "NPCをスニーク＋右クリック、またはショップ画面の「編集」から開いたときに使えます")));
        sellCountBox.setValue(sellCountStr);
        limitBox.setValue(limitStr);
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
        ShopData data = new ShopData(editSell, sellCount, costs, editAll, selectedSlot, limit);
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

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // ショップスロット
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * 18;
            int y = top + GRID_Y + (i / COLS) * 18;
            if (EditorWidgets.inside(mx, my, x, y, 18, 18)) {
                loadSlot(page * SLOTS + i);
                pushStateToWidgets();
                status = Component.empty();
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

        g.drawString(font, "ショップ編集: " + shopName + "  (" + (page + 1) + "ページ目)", left + 8, top + 7, 0x404040, false);

        // ---- ショップスロット ----
        for (int i = 0; i < SLOTS; i++) {
            int x = left + GRID_X + (i % COLS) * 18;
            int y = top + GRID_Y + (i / COLS) * 18;
            EditorWidgets.drawSlot(g, x, y);
            ShopData e = entries[page * SLOTS + i];
            if (e != null) {
                ItemStack s = e.getItemStack();
                g.renderItem(s, x + 1, y + 1);
                g.renderItemDecorations(font, s, x + 1, y + 1,
                        e.getSellCount() > 1 ? String.valueOf(e.getSellCount()) : null);
            }
        }
        if (selectedSlot / SLOTS == page) {
            int local = selectedSlot % SLOTS;
            int selX = left + GRID_X + (local % COLS) * 18;
            int selY = top + GRID_Y + (local / COLS) * 18;
            EditorWidgets.drawHighlight(g, selX, selY, 0xFFFFFF00);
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

        g.drawString(font, status, px, top + BTN_Y + 22, 0xFFFFFF, false);

        super.render(g, mouseX, mouseY, partialTick);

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
            int x = left + GRID_X + (i % COLS) * 18;
            int y = top + GRID_Y + (i / COLS) * 18;
            if (EditorWidgets.inside(mx, my, x, y, 18, 18) && entries[page * SLOTS + i] != null) {
                ShopData d = entries[page * SLOTS + i];
                List<Component> lines = new ArrayList<>();
                lines.add(d.getBaseItem().getHoverName().copy().append(" × " + d.getSellCount()));
                lines.add(Component.literal(d.requiresAllCosts() ? "すべて必要:" : "いずれか1つ:").withStyle(ChatFormatting.GRAY));
                for (ShopCost c : d.getCosts()) {
                    lines.add(Component.literal(" - " + c.getDescription()).withStyle(ChatFormatting.YELLOW));
                }
                if (d.getCosts().isEmpty()) lines.add(Component.literal(" 無料").withStyle(ChatFormatting.YELLOW));
                if (d.hasLimit()) lines.add(Component.literal("購入上限: 1人 " + d.getLimit() + " 回").withStyle(ChatFormatting.AQUA));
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
