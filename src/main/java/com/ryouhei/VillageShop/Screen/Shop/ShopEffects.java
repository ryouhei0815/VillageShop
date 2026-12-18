package com.ryouhei.VillageShop.Screen.Shop;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * ショップ画面の、テーマごとの動く演出（花びら・泡・火の粉・きらめき など）。
 * 画面の枠の中に小さな粒を浮かべるだけ（クライアントだけ・ゲームには影響しない）。
 */
public class ShopEffects {
    private static final Random RANDOM = new Random();

    /** 粒の動き方 */
    private enum Motion { FALL, RISE, DRIFT, TWINKLE }

    private record Style(Motion motion, int[] colors, int max, float speed, int size) {}

    private static final class Bit {
        float x, y, vx, vy, age, life, phase;
        int color, size;
    }

    private final List<Bit> bits = new ArrayList<>();
    private Style style;
    private ShopTheme theme;
    private long last = 0;

    private static Style styleFor(ShopTheme t) {
        return switch (t) {
            case CHERRY -> new Style(Motion.FALL, new int[]{0xF4B8C8, 0xE890A8, 0xFBD8E2}, 28, 14f, 2);
            case OCEAN -> new Style(Motion.RISE, new int[]{0xBFF4FF, 0x9FE4F4, 0xDFFAFF}, 26, 16f, 2);
            case NETHER -> new Style(Motion.RISE, new int[]{0xFF9A3A, 0xFFD060, 0xE25432}, 26, 20f, 1);
            case ANCIENT -> new Style(Motion.TWINKLE, new int[]{0x29DFEB, 0x8AF6FF, 0x1FB8C8}, 22, 0f, 1);
            case JUNGLE -> new Style(Motion.FALL, new int[]{0x4A8A2A, 0x6DB33C, 0x2E5E1C}, 18, 10f, 2);
            case DESERT -> new Style(Motion.DRIFT, new int[]{0xE8D7A4, 0xD9C38A, 0xF2E3B0}, 30, 26f, 1);
            case LUXURY -> new Style(Motion.TWINKLE, new int[]{0xFFE9A0, 0xF3D77A, 0xFFFFFF}, 18, 0f, 1);
            case CAVE -> new Style(Motion.TWINKLE, new int[]{0x5DECF5, 0xFCEE4B, 0xFF4040, 0x17DD62}, 14, 0f, 1);
            case PURPUR -> new Style(Motion.RISE, new int[]{0xD0A8D0, 0xA97AA9, 0xF0E0FF}, 16, 6f, 1);
            case WOOD, STONE, COPPER -> new Style(Motion.FALL, new int[]{0xFFF4DC, 0xE0D0B0}, 10, 3f, 1);
            default -> null;   // バニラは何もしない
        };
    }

    /** 毎フレーム呼ぶ。x, y, w, h = 粒を浮かべる範囲 */
    public void render(GuiGraphics g, ShopTheme t, int x, int y, int w, int h) {
        if (t != theme) {
            theme = t;
            style = styleFor(t);
            bits.clear();
        }
        if (style == null) return;
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
        last = now;

        while (bits.size() < style.max()) bits.add(spawn(x, y, w, h, true));
        for (int i = 0; i < bits.size(); i++) {
            Bit b = bits.get(i);
            b.age += dt;
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            if (style.motion() == Motion.FALL) b.x += Mth.sin(b.age * 2f + b.phase) * 6f * dt;   // ゆらゆら
            boolean out = b.x < x - 4 || b.x > x + w + 4 || b.y < y - 4 || b.y > y + h + 4;
            if (b.age >= b.life || out) bits.set(i, spawn(x, y, w, h, false));
        }

        g.pose().pushPose();
        g.pose().translate(0, 0, 50);   // 枠の上・商品の下
        for (Bit b : bits) {
            float fade = Math.min(1f, Math.min(b.age / 0.6f, (b.life - b.age) / 0.6f));
            if (style.motion() == Motion.TWINKLE) fade *= 0.5f + 0.5f * Mth.sin(b.age * 5f + b.phase);
            int alpha = (int) (Mth.clamp(fade, 0f, 1f) * 200);
            if (alpha <= 8) continue;
            int c = (alpha << 24) | b.color;
            int px = Math.round(b.x), py = Math.round(b.y);
            g.fill(px, py, px + b.size, py + b.size, c);
            if (style.motion() == Motion.TWINKLE && b.size == 1 && fade > 0.7f) {   // きらっと十字に
                int c2 = ((alpha / 2) << 24) | b.color;
                g.fill(px - 1, py, px, py + 1, c2);
                g.fill(px + 1, py, px + 2, py + 1, c2);
                g.fill(px, py - 1, px + 1, py, c2);
                g.fill(px, py + 1, px + 1, py + 2, c2);
            }
        }
        g.pose().popPose();
    }

    private Bit spawn(int x, int y, int w, int h, boolean anywhere) {
        Bit b = new Bit();
        Style s = style;
        b.color = s.colors()[RANDOM.nextInt(s.colors().length)];
        b.size = s.size() > 1 && RANDOM.nextInt(3) == 0 ? 1 : s.size();
        b.phase = RANDOM.nextFloat() * 6.28f;
        float sp = s.speed() * (0.6f + RANDOM.nextFloat() * 0.8f);
        b.x = x + RANDOM.nextFloat() * w;
        switch (s.motion()) {
            case FALL -> {
                b.y = anywhere ? y + RANDOM.nextFloat() * h : y - 2;
                b.vy = sp;
                b.vx = (RANDOM.nextFloat() - 0.5f) * 4f;
                b.life = h / Math.max(1f, sp) + 1f;
            }
            case RISE -> {
                b.y = anywhere ? y + RANDOM.nextFloat() * h : y + h + 2;
                b.vy = -sp;
                b.vx = (RANDOM.nextFloat() - 0.5f) * 3f;
                b.life = h / Math.max(1f, sp) + 1f;
            }
            case DRIFT -> {
                b.x = anywhere ? x + RANDOM.nextFloat() * w : x - 2;
                b.y = y + RANDOM.nextFloat() * h;
                b.vx = sp;
                b.vy = (RANDOM.nextFloat() - 0.5f) * 3f;
                b.life = w / Math.max(1f, sp) + 1f;
            }
            case TWINKLE -> {
                b.y = y + RANDOM.nextFloat() * h;
                b.life = 1.5f + RANDOM.nextFloat() * 2.5f;
            }
        }
        if (anywhere) b.age = RANDOM.nextFloat() * Math.min(b.life, 2f);
        return b;
    }
}
