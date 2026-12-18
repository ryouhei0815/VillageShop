package com.ryouhei.VillageShop.Screen.Editor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** エディタ用の簡単な描画ヘルパー（バニラ風の見た目） */
@OnlyIn(Dist.CLIENT)
public final class EditorWidgets {
    private EditorWidgets() {}

    public static void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, 0xFFFFFFFF);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF555555);
    }

    /** 18x18 のスロット枠（x,y は枠の左上） */
    public static void drawSlot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    /** 好きな大きさのスロット枠 */
    public static void drawSlot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xFF373737);
        g.fill(x + 1, y + 1, x + size, y + size, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF8B8B8B);
    }

    public static void drawHighlight(GuiGraphics g, int x, int y, int size, int color) {
        g.renderOutline(x - 1, y - 1, size + 2, size + 2, color);
        g.renderOutline(x, y, size, size, color);
    }

    public static void drawHighlight(GuiGraphics g, int x, int y, int color) {
        g.renderOutline(x - 1, y - 1, 20, 20, color);
        g.renderOutline(x, y, 18, 18, color);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
