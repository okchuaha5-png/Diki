package com.monoprinter.printer;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Fully resolved placement instruction including clicked block face, exact hit coordinates,
 * look angles (yaw/pitch), and sneak requirement.
 */
public record PlacementPlan(
        BlockPos targetPos,
        BlockState expectedState,
        BlockPos clickPos,
        Direction clickSide,
        Vec3d hitVec,
        float yaw,
        float pitch,
        boolean sneak,
        boolean stateFixOnly
) {
}
