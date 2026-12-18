package com.ryouhei.VillageShop.Screen.Shop;

import com.ryouhei.VillageShop.Screen.ScreenManager;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * ショップを開く前のセリフ画面。
 * 左にNPCの顔、右に名前とセリフ。クリック（またはスペース・Enter）で次へ、最後のページのあとにショップを開く。
 */
public class GreetingScreen extends Screen {
    private static final int BOX_H = 84;
    private static final int FACE = 68;
    private static final int TEXT_X = 8 + FACE + 8;   // 箱の左端からの文字の位置
    private static final int LINE_H = 10;
    private static final int MAX_LINES = 5;
    private static final long MS_PER_CHAR = 30;

    private final ShopTheme theme;
    private final int npcId;
    private final String npcName;
    /** ページごとの、折り返し済みの行 */
    private final List<List<String>> pages = new ArrayList<>();
    private final List<String> rawPages = new ArrayList<>();

    private int page = 0;
    private long pageStart;
    private boolean pageDone = false;
    private int boxX, boxY, boxW;

    public GreetingScreen(String greeting, int npcId, String npcName, ShopTheme theme) {
        super(Component.literal(npcName));
        this.theme = theme;
        this.npcId = npcId;
        this.npcName = npcName;
        for (String p : greeting.split("\\|")) {
            String text = withPlayerName(p.replace("\\n", "\n")).strip();
            if (!text.isEmpty()) rawPages.add(text);
        }
        if (rawPages.isEmpty()) rawPages.add("……");
    }

    /** セリフの中の {name}（{player} でも可）を、自分の名前にする */
    public static String withPlayerName(String text) {
        net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
        String name = p == null ? "" : p.getName().getString();
        return text.replace("{name}", name).replace("{player}", name);
    }

    @Override
    protected void init() {
        boxW = Math.min(340, width - 20);
        boxX = (width - boxW) / 2;
        boxY = height - BOX_H - 24;

        // 画面サイズに合わせて折り返し直す
        pages.clear();
        int textW = boxW - TEXT_X - 10;
        for (String raw : rawPages) {
            List<String> lines = new ArrayList<>();
            for (FormattedText line : font.getSplitter().splitLines(raw, textW, Style.EMPTY)) {
                lines.add(line.getString());
            }
            // 1ページに入りきらない分は次のページへ
            for (int i = 0; i < lines.size(); i += MAX_LINES) {
                pages.add(new ArrayList<>(lines.subList(i, Math.min(lines.size(), i + MAX_LINES))));
            }
        }
        if (pages.isEmpty()) pages.add(List.of("……"));
        page = Math.min(page, pages.size() - 1);
        if (pageStart == 0) pageStart = Util.getMillis();

        addRenderableWidget(new ThemedButton(boxX + boxW - 54, boxY - 14, 50, 12,
                Component.literal("スキップ ▶▶"), b -> openShop(), null, () -> theme));
    }

    private int pageLength() {
        int n = 0;
        for (String l : pages.get(page)) n += l.length();
        return n;
    }

    private int visibleChars() {
        if (pageDone) return Integer.MAX_VALUE;
        int shown = (int) ((Util.getMillis() - pageStart) / MS_PER_CHAR);
        if (shown >= pageLength()) pageDone = true;
        return shown;
    }

    /** 文字送りの途中なら全部出す、出し終わっていたら次のページ（最後ならショップへ） */
    private void advance() {
        if (!pageDone) {
            pageDone = true;
            return;
        }
        if (page + 1 < pages.size()) {
            page++;
            pageStart = Util.getMillis();
            pageDone = false;
        } else {
            openShop();
        }
    }

    private void openShop() {
        ScreenManager.shopUI();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);

        g.blitNineSliced(theme.dialog, boxX, boxY, boxW, BOX_H, 8, 8, 200, 90, 0, 0);

        // 顔
        int fx = boxX + 8, fy = boxY + (BOX_H - FACE) / 2;
        g.blit(theme.dialog, fx, fy, 0, 96, FACE, FACE, 256, 256);
        renderFace(g, fx + 1, fy + 1, FACE - 2, mouseX, mouseY);

        // 名前
        int tx = boxX + TEXT_X;
        g.drawString(font, npcName, tx, boxY + 9, theme.title, false);
        g.fill(tx, boxY + 19, boxX + boxW - 10, boxY + 20, 0x40000000 | (theme.sub & 0xFFFFFF));

        // セリフ（文字送り）
        int remain = visibleChars();
        List<String> lines = pages.get(page);
        for (int i = 0; i < lines.size() && remain > 0; i++) {
            String line = lines.get(i);
            String shown = remain >= line.length() ? line : line.substring(0, remain);
            remain -= line.length();
            g.drawString(font, shown, tx, boxY + 24 + i * LINE_H, theme.text, false);
        }

        // 次へ / ショップへ の合図
        if (pageDone && (Util.getMillis() / 400) % 2 == 0) {
            String hint = page + 1 < pages.size() ? "▼" : "クリックでお店へ ▼";
            g.drawString(font, hint, boxX + boxW - 10 - font.width(hint), boxY + BOX_H - 13, theme.sub, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    /** NPC の顔（頭のあたり）を枠の中に大きく描く。マウスの方を向く */
    private void renderFace(GuiGraphics g, int x, int y, int size, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(npcId);
        if (!(entity instanceof LivingEntity living)) return;

        EntityPortrait.renderIdle(g, x, y, size, size, living, y + 4, (int) (size / 0.95F));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button == 0) {
            advance();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            advance();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
