package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.RequestShopEditorPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/** ショップ一覧（選択して編集 / 新規作成） */
@OnlyIn(Dist.CLIENT)
public class ShopListScreen extends Screen {
    private static final int W = 220;
    private static final int H = 236;
    private static final int PER_PAGE = 6;

    private final List<String> shopNames;
    private final int bindEntityId; // >= 0 なら紐づけモード
    private int page = 0;
    private int left, top;
    private EditBox nameBox;
    private String nameValue = "";

    public ShopListScreen(List<String> shopNames) {
        this(shopNames, -1);
    }

    public ShopListScreen(List<String> shopNames, int bindEntityId) {
        super(Component.literal("ショップ一覧"));
        this.shopNames = new ArrayList<>(shopNames);
        this.bindEntityId = bindEntityId;
    }

    private int maxPage() {
        return Math.max(0, (shopNames.size() - 1) / PER_PAGE);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        page = Math.min(page, maxPage());

        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < shopNames.size(); i++) {
            String name = shopNames.get(start + i);
            addRenderableWidget(Button.builder(Component.literal(name), b -> open(name))
                    .bounds(left + 10, top + 24 + i * 22, W - 20, 20).build());
        }

        Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            page--;
            rebuildWidgets();
        }).bounds(left + 10, top + 160, 30, 20).build());
        prev.active = page > 0;

        Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            page++;
            rebuildWidgets();
        }).bounds(left + W - 40, top + 160, 30, 20).build());
        next.active = page < maxPage();

        nameBox = new EditBox(font, left + 10, top + 188, 130, 18, Component.literal("ショップ名"));
        nameBox.setMaxLength(64);
        nameBox.setHint(Component.literal("新しいショップ名"));
        nameBox.setValue(nameValue);
        nameBox.setResponder(s -> nameValue = s);
        addRenderableWidget(nameBox);

        addRenderableWidget(Button.builder(Component.literal("作成/編集"), b -> {
            String n = nameValue.trim();
            if (!n.isEmpty()) open(n);
        }).bounds(left + 144, top + 187, 66, 20).build());

        addRenderableWidget(Button.builder(Component.literal("閉じる"), b -> onClose())
                .bounds(left + W / 2 - 40, top + 210, 80, 20).build());
    }

    private void open(String name) {
        NetworkHandler.sendToServer(new RequestShopEditorPacket(name, bindEntityId));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        EditorWidgets.drawPanel(g, left, top, W, H);
        String title = bindEntityId >= 0 ? "紐づけるショップを選択" : "ショップ一覧 (" + shopNames.size() + "件)";
        g.drawString(font, title + "  " + (page + 1) + "/" + (maxPage() + 1), left + 10, top + 8, 0x404040, false);
        if (shopNames.isEmpty()) {
            g.drawString(font, "ショップがありません", left + 10, top + 30, 0x606060, false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
