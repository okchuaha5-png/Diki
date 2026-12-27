package com.monoprinter.printer;

import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Pure yaw/pitch calculation helpers matching Minecraft 1.21.4's server-side placement orientation math.
 */
public final class RotationMath {
    public record YawPitch(float yaw, float pitch) {
    }

    private RotationMath() {
    }

    public static float yawForHorizontal(Direction dir) {
        return switch (dir) {
            case SOUTH -> 0.0f;
            case WEST -> 90.0f;
            case NORTH -> 180.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
    }

    public static YawPitch lookDirection(Direction dir, float fallbackYaw) {
        return switch (dir) {
            case DOWN -> new YawPitch(fallbackYaw, 89.0f);
            case UP -> new YawPitch(fallbackYaw, -89.0f);
            case SOUTH -> new YawPitch(0.0f, 0.0f);
            case WEST -> new YawPitch(90.0f, 0.0f);
            case NORTH -> new YawPitch(180.0f, 0.0f);
            case EAST -> new YawPitch(-90.0f, 0.0f);
        };
    }

    public static float yawForDirectRotation16(int rotation) {
        int r = Math.floorMod(rotation, 16);
        return MathHelper.wrapDegrees(r * 22.5f);
    }

    public static float yawForRotation16(int rotation) {
        int r = Math.floorMod(rotation, 16);
        return MathHelper.wrapDegrees(r * 22.5f - 180.0f);
    }

    public static YawPitch lookAt(Vec3d eyePos, Vec3d target) {
        double dx = target.x - eyePos.x;
        double dy = target.y - eyePos.y;
        double dz = target.z - eyePos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        float pitch = MathHelper.clamp((float) (-Math.toDegrees(Math.atan2(dy, horiz))), -90.0f, 90.0f);
        return new YawPitch(yaw, pitch);
    }
}
