package com.ryouhei.VillageShop.Screen.Shop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/** ショップ画面用のボタン。見た目はテーマの buttons.png（200x20 の 通常 / ホバー / 押せない） */
public class ThemedButton extends Button {
    private final Supplier<ShopTheme> theme;

    public ThemedButton(int x, int y, int width, int height, Component message, OnPress onPress,
                        Tooltip tooltip, Supplier<ShopTheme> theme) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.theme = theme;
        if (tooltip != null) setTooltip(tooltip);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ShopTheme t = theme.get();
        int v = !this.active ? 40 : (this.isHoveredOrFocused() ? 20 : 0);
        g.blitNineSliced(t.buttons, getX(), getY(), getWidth(), getHeight(), 4, 4, 200, 20, 0, v);
        renderString(g, Minecraft.getInstance().font, (this.active ? t.buttonText : t.buttonTextOff) | 0xFF000000);
    }
}
