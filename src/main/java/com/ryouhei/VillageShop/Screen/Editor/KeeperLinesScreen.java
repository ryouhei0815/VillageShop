package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.Screen.Shop.ShopScreen;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.SetKeeperLinesPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;

/**
 * 店番のセリフ（ショップ画面の吹き出し）を場面ごとに編集する画面。ショップごとの設定。
 * 1行に1つのセリフ。その場面になるたびに、この中からランダムに1つ選ばれる。空にすると既定のセリフに戻る。
 */
@OnlyIn(Dist.CLIENT)
public class KeeperLinesScreen extends Screen {
    private static final int W = 320, H = 200;
    private static final String[] KEYS = {"idle", "selected", "poor", "soldout", "bought", "locked"};
    private static final String[] NAMES = {"何も選んでいないとき", "商品を選んだとき", "お金が足りないとき", "売り切れ・上限のとき", "買った直後", "購入条件を満たしていないとき"};
    private static final String[][] DEFAULTS = {ShopScreen.LINES_IDLE, ShopScreen.LINES_SELECTED, ShopScreen.LINES_POOR,
            ShopScreen.LINES_SOLD_OUT, ShopScreen.LINES_BOUGHT, ShopScreen.LINES_LOCKED};

    private final Screen parent;
    private final String shopName;
    /** 場面 → 編集中のテキスト（1行1セリフ） */
    private final Map<String, String> texts = new HashMap<>();
    private int current = 0;
    private MultiLineEditBox box;
    private Button situationButton;
    private int left, top;

    public KeeperLinesScreen(Screen parent, String shopName, CompoundTag lines) {
        super(Component.literal("店番のセリフ"));
        this.parent = parent;
        this.shopName = shopName;
        for (String key : KEYS) {
            ListTag list = lines.getList(key, Tag.TAG_STRING);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(list.getString(i));
            }
            texts.put(key, sb.toString());
        }
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        situationButton = addRenderableWidget(Button.builder(Component.empty(), b -> switchTo((current + 1) % KEYS.length))
                .bounds(left + 8, top + 20, W - 16, 16).build());
        rebuildBox();

        addRenderableWidget(Button.builder(Component.literal("保存"), b -> save())
                .bounds(left + 8, top + H - 28, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("この場面を既定に戻す"), b -> {
                    texts.put(KEYS[current], "");
                    box.setValue("");
                })
                .bounds(left + 108, top + H - 28, 104, 20).build());
        addRenderableWidget(Button.builder(Component.literal("戻る"), b -> onClose())
                .bounds(left + W - 104, top + H - 28, 96, 20).build());
    }

    /** 今の場面の入力欄を作り直す（既定のセリフを薄く表示する） */
    private void rebuildBox() {
        if (box != null) removeWidget(box);
        box = new MultiLineEditBox(font, left + 8, top + 52, W - 16, 110,
                Component.literal(String.join("\n", DEFAULTS[current])), Component.literal("セリフ"));
        box.setCharacterLimit(800);
        box.setValue(texts.getOrDefault(KEYS[current], ""));
        box.setValueListener(v -> texts.put(KEYS[current], v));
        addRenderableWidget(box);
        setFocused(box);
        situationButton.setMessage(Component.literal("場面: " + NAMES[current] + "  ▶"));
    }

    private void switchTo(int index) {
        texts.put(KEYS[current], box.getValue());
        current = index;
        rebuildBox();
    }

    private void save() {
        texts.put(KEYS[current], box.getValue());
        CompoundTag tag = new CompoundTag();
        for (String key : KEYS) {
            ListTag list = new ListTag();
            for (String line : texts.getOrDefault(key, "").replace("\r", "").split("\n")) {
                if (!line.isBlank()) list.add(StringTag.valueOf(line.strip()));
            }
            if (!list.isEmpty()) tag.put(key, list);
        }
        NetworkHandler.sendToServer(new SetKeeperLinesPacket(shopName, tag));
        // サーバーが保存したあと編集画面を開き直してくれる
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        EditorWidgets.drawPanel(g, left, top, W, H);
        g.drawString(font, "店番のセリフ（このショップ）", left + 8, top + 8, 0x404040, false);
        g.drawString(font, "1行に1つ（ランダムに話す）。空なら既定。{name} は相手の名前に。", left + 8, top + 40, 0x606060, false);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
