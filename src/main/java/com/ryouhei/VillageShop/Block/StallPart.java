package com.ryouhei.VillageShop.Block;

import net.minecraft.util.StringRepresentable;

/**
 * 屋台の12の部分（横2×奥2×高さ3段）。正面から見て 左/右・手前/奥・段（0 = 下）。
 * 手前の左下（FRONT_LEFT_0）が本体。
 */
public enum StallPart implements StringRepresentable {
    FRONT_LEFT_0(0, 0, 0), FRONT_RIGHT_0(1, 0, 0), BACK_LEFT_0(0, 1, 0), BACK_RIGHT_0(1, 1, 0),
    FRONT_LEFT_1(0, 0, 1), FRONT_RIGHT_1(1, 0, 1), BACK_LEFT_1(0, 1, 1), BACK_RIGHT_1(1, 1, 1),
    FRONT_LEFT_2(0, 0, 2), FRONT_RIGHT_2(1, 0, 2), BACK_LEFT_2(0, 1, 2), BACK_RIGHT_2(1, 1, 2);

    /** 0 = 左, 1 = 右 */
    public final int x;
    /** 0 = 手前, 1 = 奥 */
    public final int z;
    /** 段（0 = 下） */
    public final int y;

    StallPart(int x, int z, int y) {
        this.x = x;
        this.z = z;
        this.y = y;
    }

    public boolean isRight() {
        return x == 1;
    }

    public boolean isBack() {
        return z == 1;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
