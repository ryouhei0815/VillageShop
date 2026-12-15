package com.ryouhei.VillageShop.Screen.Shop;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 枠の中にエンティティを描く（枠の外は切り取る・頭の上の名札は出さない）。
 * 向きはマウスに関係なく、ほぼ正面。ゆっくり首を動かしたり、軽く上下に揺れたりする控えめなアニメーション付き。
 */
public final class EntityPortrait {
    private EntityPortrait() {}

    /** 何もしていないときの動き（首をゆっくり左右に・少し上下に、体がわずかに上下） */
    public static float idleYaw() {
        float t = Util.getMillis() / 1000F;
        return 10F * Mth.sin(t * 0.7F) + 3F * Mth.sin(t * 1.9F);
    }

    public static float idlePitch() {
        float t = Util.getMillis() / 1000F;
        return 3F * Mth.sin(t * 1.1F);
    }

    /** 体の上下の揺れ（ピクセル）。整数に丸めると がくがく するので小数のまま使う */
    public static float idleBob() {
        float t = Util.getMillis() / 1000F;
        return Mth.sin(t * 2.0F) * 0.8F;
    }

    /**
     * @param x,y,w,h  枠の中（ここからはみ出した所は描かない）
     * @param headTop  頭のてっぺんを置く画面の y
     * @param scale    1ブロックあたりのピクセル数
     * @param yaw      首の左右の向き（度。0 = 正面）
     * @param pitch    首の上下の向き（度。プラス = 下を向く）
     * @param bob      体を上下にずらすピクセル数（小数でなめらかに動く）
     */
    public static void render(GuiGraphics g, int x, int y, int w, int h, LivingEntity entity,
                              int headTop, int scale, float yaw, float pitch, float bob) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        int cx = x + w / 2;
        // 頭の上（モデルは当たり判定より少し高いので余裕をとる）から足の位置を決める
        int feetY = headTop + (int) ((entity.getBbHeight() + 0.12F) * scale);

        // 名札は「狙っている」か「常に表示」のときに出るので、描く間だけ両方とも外す
        Entity pick = dispatcher.crosshairPickEntity;
        boolean nameVisible = entity.isCustomNameVisible();
        dispatcher.crosshairPickEntity = null;
        entity.setCustomNameVisible(false);
        g.enableScissor(x, y, x + w, y + h);
        g.pose().pushPose();
        g.pose().translate(0, bob, 0);   // 小数で動かす（画面の1ドットより細かく、なめらかに）
        try {
            // FollowsAngle: 首の向き = 180 + angleX*40 度、上下 = -angleY*20 度
            InventoryScreen.renderEntityInInventoryFollowsAngle(g, cx, feetY, scale,
                    yaw / 40F, -pitch / 20F, entity);
        } finally {
            g.pose().popPose();
            g.disableScissor();
            dispatcher.crosshairPickEntity = pick;
            entity.setCustomNameVisible(nameVisible);
        }
    }

    /** 何もしていないときの動きで描く */
    public static void renderIdle(GuiGraphics g, int x, int y, int w, int h, LivingEntity entity, int headTop, int scale) {
        render(g, x, y, w, h, entity, headTop, scale, idleYaw(), idlePitch(), idleBob());
    }
}
