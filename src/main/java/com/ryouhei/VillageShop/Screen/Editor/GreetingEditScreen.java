package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.Data.ShopData.ShopBinding;
import com.ryouhei.VillageShop.net.NetworkHandler;
import com.ryouhei.VillageShop.net.ShopPackets.SetGreetingPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * NPCのセリフ（右クリックしたときにショップより先に出るもの）を編集する画面。
 * 改行はそのまま改行、空の行でページ区切り。保存すると編集画面に戻る。
 */
@OnlyIn(Dist.CLIENT)
public class GreetingEditScreen extends Screen {
    private static final int W = 320, H = 190;

    private final Screen parent;
    private final String shopName;
    private final int npcId;
    private final String npcName;
    private final String initial;
    private MultiLineEditBox box;
    private int left, top;

    public GreetingEditScreen(Screen parent, String shopName, int npcId, String npcName, String greeting) {
        super(Component.literal("セリフの編集"));
        this.parent = parent;
        this.shopName = shopName;
        this.npcId = npcId;
        this.npcName = npcName;
        this.initial = toEditorText(greeting);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String current = box != null ? box.getValue() : initial;
        box = new MultiLineEditBox(font, left + 8, top + 40, W - 16, 112,
                Component.literal("いらっしゃい！\n\n今日は良い防具が入ってるよ。"), Component.literal("セリフ"));
        box.setCharacterLimit(ShopBinding.MAX_GREETING);
        box.setValue(current);
        addRenderableWidget(box);
        setInitialFocus(box);

        addRenderableWidget(Button.builder(Component.literal("保存"), b -> save(box.getValue()))
                .bounds(left + 8, top + H - 28, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("セリフを消す"), b -> save(""))
                .bounds(left + 112, top + H - 28, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("戻る"), b -> onClose())
                .bounds(left + W - 104, top + H - 28, 96, 20).build());
    }

    private void save(String editorText) {
        NetworkHandler.sendToServer(new SetGreetingPacket(shopName, npcId, fromEditorText(editorText)));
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
        g.drawString(font, "セリフの編集: " + npcName, left + 8, top + 8, 0x404040, false);
        g.drawString(font, "右クリックしたときに、ショップより先に出ます。", left + 8, top + 20, 0x606060, false);
        g.drawString(font, "改行はそのまま改行、空の行でページ。{name} は相手の名前に。", left + 8, top + 30, 0x606060, false);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 保存形式（「|」でページ、「\n」の文字で改行）→ 編集用（改行、空の行でページ） */
    static String toEditorText(String greeting) {
        if (greeting == null || greeting.isEmpty()) return "";
        List<String> pages = new ArrayList<>();
        for (String p : greeting.split("\\|")) pages.add(p.replace("\\n", "\n").strip());
        return String.join("\n\n", pages);
    }

    /** 編集用 → 保存形式 */
    static String fromEditorText(String text) {
        if (text == null) return "";
        List<String> pages = new ArrayList<>();
        for (String p : text.replace("\r", "").split("\n\\s*\n")) {
            String page = p.strip();
            if (!page.isEmpty()) pages.add(page.replace("|", "｜").replace("\n", "\\n"));
        }
        return String.join("|", pages);
    }
}
