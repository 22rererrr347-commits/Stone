package com.livingstone;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

public final class Ground {
    private Ground() {}

    /** A free spot with something solid under it, up to 2 blocks above or 5 below y. */
    public static Vec3 find(ServerLevel level, double x, double y, double z) {
        int start = (int) Math.floor(y + 0.01);
        for (int dy : new int[]{0, 1, -1, 2, -2, -3, -4, -5}) {
            BlockPos p = BlockPos.containing(x, start + dy, z);
            if (empty(level, p) && !empty(level, p.below())) {
                return new Vec3(x, p.getY(), z);
            }
        }
        return null;
    }

    private static boolean empty(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }
}
