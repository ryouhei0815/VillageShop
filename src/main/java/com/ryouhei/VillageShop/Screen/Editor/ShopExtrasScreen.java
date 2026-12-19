package com.ryouhei.VillageShop.Screen.Editor;

import com.ryouhei.VillageShop.Data.ShopData.ShopExtras;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 商品の購入条件（進捗・タグ）と、買ったときに動くコマンドを編集する画面。「決定」で編集画面に戻り、そこで「保存」すると反映される */
@OnlyIn(Dist.CLIENT)
public class ShopExtrasScreen extends Screen {
    private static final int W = 320, H = 226;
    private static final int COMMAND_Y = 108;

    private final ShopEditorScreen parent;
    private final int slot;
    // 入力中の内容（画面の大きさが変わっても残す）
    private String advancement, tag, reason;
    private final String[] commands = new String[ShopExtras.MAX_COMMANDS];

    private EditBox advancementBox;
    /** Tab で入る進捗の ID の残りの部分 */
    private String completion = "";
    /** 入力した進捗の名前（見つからなければ空） */
    private String advancementTitle = "";
    private int left, top;

    public ShopExtrasScreen(ShopEditorScreen parent, int slot, ShopExtras extras) {
        super(Component.literal("購入条件とコマンド"));
        this.parent = parent;
        this.slot = slot;
        load(extras);
    }

    private void load(ShopExtras x) {
        advancement = x.advancement();
        tag = x.tag();
        reason = x.reason();
        Arrays.fill(commands, "");
        for (int i = 0; i < x.commands().size(); i++) commands[i] = x.commands().get(i);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;

        advancementBox = box(62, 36, W - 70, ShopExtras.MAX_NAME_LENGTH, advancement, "例: story/mine_diamond（空なら条件なし）",
                "この進捗を達成した人だけが買えます。\n候補が薄く出たら Tab で入ります");
        advancementBox.setResponder(v -> {
            advancement = v;
            updateCompletion();
        });
        box(62, 64, 96, ShopExtras.MAX_NAME_LENGTH, tag, "例: vip", "このタグが付いた人だけが買えます。\nタグは /tag <プレイヤー> add vip で付けます")
                .setResponder(v -> tag = v);
        box(212, 64, W - 220, ShopExtras.MAX_REASON_LENGTH, reason, "空なら自動", "買えない人に出す説明。空なら「進捗「…」を達成すると買えます」のように出ます")
                .setResponder(v -> reason = v);
        for (int i = 0; i < commands.length; i++) {
            final int n = i;
            box(20, COMMAND_Y + i * 20, W - 28, ShopExtras.MAX_COMMAND_LENGTH, commands[i],
                    i == 0 ? "例: effect give @s minecraft:speed 600 1" : "", null).setResponder(v -> commands[n] = v);
        }

        addRenderableWidget(Button.builder(Component.literal("決定"), b -> {
            parent.setExtras(new ShopExtras(advancement, tag, reason, List.of(commands), false));
            onClose();
        }).bounds(left + 8, top + H - 28, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("全部消す"), b -> {
            load(ShopExtras.NONE);
            rebuildWidgets();
        }).bounds(left + 108, top + H - 28, 104, 20).build());
        addRenderableWidget(Button.builder(Component.literal("やめる"), b -> onClose())
                .bounds(left + W - 104, top + H - 28, 96, 20).build());
        updateCompletion();
    }

    private EditBox box(int x, int y, int w, int max, String value, String hint, String tooltip) {
        EditBox b = new EditBox(font, left + x, top + y, w, 16, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
        b.setValue(value);
        b.moveCursorToStart();
        if (tooltip != null) b.setTooltip(Tooltip.create(Component.literal(tooltip)));
        return addRenderableWidget(b);
    }

    /** 進捗の候補（クライアントが知っているもの＝表示のある進捗）を探す */
    private void updateCompletion() {
        completion = "";
        advancementTitle = "";
        String typed = advancement.strip();
        if (!typed.isEmpty() && minecraft != null && minecraft.getConnection() != null) {
            List<String> ids = new ArrayList<>();
            for (Advancement a : minecraft.getConnection().getAdvancements().getAdvancements().getAllAdvancements()) {
                String full = a.getId().toString(), path = a.getId().getNamespace().equals("minecraft") ? a.getId().getPath() : full;
                if ((full.equals(typed) || path.equals(typed)) && a.getDisplay() != null) advancementTitle = a.getDisplay().getTitle().getString();
                ids.add(full);
                if (!path.equals(full)) ids.add(path);
            }
            ids.sort(null);
            for (String id : ids) {
                if (id.startsWith(typed) && id.length() > typed.length()) {
                    completion = id.substring(typed.length());
                    break;
                }
            }
        }
        if (advancementBox != null) advancementBox.setSuggestion(advancementTitle.isEmpty() && !completion.isEmpty() ? completion : null);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB && advancementBox.isFocused() && !completion.isEmpty() && advancementTitle.isEmpty()) {
            advancementBox.setValue(advancement.strip() + completion);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        EditorWidgets.drawPanel(g, left, top, W, H);
        g.drawString(font, "スロット " + slot + " の購入条件とコマンド", left + 8, top + 8, 0x404040, false);
        g.drawString(font, "■ 買える人（両方入れると、両方必要）", left + 8, top + 23, 0x404040, false);
        g.drawString(font, "進捗", left + 12, top + 40, 0x404040, false);
        if (!advancementTitle.isEmpty()) g.drawString(font, "→ " + advancementTitle, left + 62, top + 54, 0x2A6E30, false);
        g.drawString(font, "タグ", left + 12, top + 68, 0x404040, false);
        g.drawString(font, "説明文", left + 208 - font.width("説明文"), top + 68, 0x404040, false);
        g.drawString(font, "■ 買うと動くコマンド（入れると、アイテムは渡しません）", left + 8, top + 85, 0x404040, false);
        g.drawString(font, "@s か {player} が買った人。権限はコマンドブロックと同じです", left + 12, top + 96, 0x606060, false);
        for (int i = 0; i < commands.length; i++) g.drawString(font, String.valueOf(i + 1), left + 10, top + COMMAND_Y + 4 + i * 20, 0x404040, false);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
