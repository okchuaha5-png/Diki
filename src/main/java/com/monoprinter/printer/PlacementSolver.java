package com.monoprinter.printer;

import com.monoprinter.schematic.BlockMatchHelper;
import net.minecraft.block.*;
import net.minecraft.block.enums.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Solves exact click side, hitVec offsets, sneak flag, and server-side look angles (yaw/pitch)
 * so every directional, axis-aligned, half-block, or wall-mounted block places in the exact
 * orientation specified by the schematic.
 */
public final class PlacementSolver {
    private static final double TOP_HIT_Y = 0.78;
    private static final double BOTTOM_HIT_Y = 0.22;

    private PlacementSolver() {
    }

    public static PlacementPlan solve(
            World world,
            PlayerEntity player,
            BlockPos targetPos,
            BlockState expected,
            double maxRange,
            boolean airPlace,
            boolean strictDirection,
            boolean autoRotate,
            boolean fixBlockStates
    ) {
        if (world == null || player == null || expected == null) {
            return null;
        }
        if (shouldSkipPart(expected)) {
            return null;
        }

        Vec3d eyePos = player.getEyePos();
        Vec3d center = Vec3d.ofCenter(targetPos);
        if (eyePos.squaredDistanceTo(center) > maxRange * maxRange) {
            return null;
        }

        BlockState current = world.getBlockState(targetPos);
        if (BlockMatchHelper.matches(current, expected)) {
            return null;
        }

        // Case 1: Interactive right-click tweak (repeater delay, comparator mode, open trapdoor/gate/door)
        if (fixBlockStates && BlockMatchHelper.needsInteractiveStateFix(current, expected)) {
            RotationMath.YawPitch angles = autoRotate
                    ? RotationMath.lookAt(eyePos, center)
                    : new RotationMath.YawPitch(player.getYaw(), player.getPitch());
            return new PlacementPlan(
                    targetPos, expected, targetPos, Direction.UP, center,
                    angles.yaw(), angles.pitch(), false, true
            );
        }

        // Case 2: Completing a DOUBLE slab onto an already-placed matching single slab
        if (BlockMatchHelper.needsSecondSlabHalf(current, expected)) {
            SlabType existingHalf = current.get(Properties.SLAB_TYPE);
            Direction clickSide = existingHalf == SlabType.BOTTOM ? Direction.UP : Direction.DOWN;
            Vec3d hitVec = new Vec3d(targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5);
            RotationMath.YawPitch angles = autoRotate
                    ? RotationMath.lookAt(eyePos, hitVec)
                    : new RotationMath.YawPitch(player.getYaw(), player.getPitch());
            return new PlacementPlan(
                    targetPos, expected, targetPos, clickSide, hitVec,
                    angles.yaw(), angles.pitch(), false, false
            );
        }

        // Otherwise targetPos must currently be replaceable (air, grass, water, etc.)
        if (!current.isAir() && !current.isReplaceable()) {
            return null;
        }

        // Skip blocks that cannot be placed as an item (fluids, fire, portals, bedrock in survival handled by inventory)
        if (expected.getBlock().asItem() == Items.AIR) {
            return null;
        }

        // Avoid placing solid blocks directly inside the player's own hitbox
        if (!expected.getCollisionShape(world, targetPos).isEmpty()) {
            Box blockBox = new Box(targetPos);
            if (player.getBoundingBox().intersects(blockBox)) {
                return null;
            }
        }

        // Compute side/hit constraints and required player look rotation for this block state
        PlacementConstraints constraints = analyzeBlock(expected);

        // Find a valid (clickPos, clickSide) candidate
        ClickCandidate chosen = pickClickCandidate(world, eyePos, targetPos, constraints, airPlace, strictDirection);
        if (chosen == null) {
            return null;
        }

        Vec3d hitVec = buildHitVec(chosen.clickPos(), chosen.clickSide(), targetPos, expected, constraints);
        boolean needSneak = shouldSneakWhenClicking(world.getBlockState(chosen.clickPos()), expected);

        float yaw;
        float pitch;
        if (autoRotate) {
            RotationMath.YawPitch desired = computeRequiredLook(expected, chosen.clickSide(), eyePos, hitVec, player.getYaw());
            yaw = desired.yaw();
            pitch = desired.pitch();
        } else {
            yaw = player.getYaw();
            pitch = player.getPitch();
        }

        return new PlacementPlan(
                targetPos,
                expected,
                chosen.clickPos(),
                chosen.clickSide(),
                hitVec,
                yaw,
                pitch,
                needSneak,
                false
        );
    }

    /**
     * Skips secondary multi-block halves that Minecraft places automatically with their primary half.
     */
    public static boolean shouldSkipPart(BlockState state) {
        if (state.contains(Properties.DOUBLE_BLOCK_HALF)
                && state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return true;
        }
        if (state.contains(Properties.BED_PART)
                && state.get(Properties.BED_PART) == BedPart.HEAD) {
            return true;
        }
        return false;
    }

    public record PlacementConstraints(
            List<Direction> allowedClickSides,
            Double forcedLocalHitY,
            boolean requiresSupportBelow
    ) {
    }

    private record ClickCandidate(BlockPos clickPos, Direction clickSide) {
    }

    /**
     * Analyzes the target block state to restrict click sides and Y hit offset so vanilla placement produces the exact state.
     */
    public static PlacementConstraints analyzeBlock(BlockState state) {
        Block block = state.getBlock();
        List<Direction> sides = new ArrayList<>();
        Double forcedHitY = null;
        boolean requiresBelow = false;

        // 1. Axis blocks (logs, pillars, chains, hay bales, basalt, bamboo block)
        if (state.contains(Properties.AXIS)) {
            Direction.Axis axis = state.get(Properties.AXIS);
            for (Direction d : Direction.values()) {
                if (d.getAxis() == axis) {
                    sides.add(d);
                }
            }
            return new PlacementConstraints(sides, null, false);
        }

        // 2. Slabs (top vs bottom vs first half of double)
        if (block instanceof SlabBlock && state.contains(Properties.SLAB_TYPE)) {
            SlabType type = state.get(Properties.SLAB_TYPE);
            if (type == SlabType.TOP) {
                sides.add(Direction.DOWN);
                for (Direction d : Direction.Type.HORIZONTAL) {
                    sides.add(d);
                }
                forcedHitY = TOP_HIT_Y;
            } else {
                // BOTTOM or initial half of DOUBLE
                sides.add(Direction.UP);
                for (Direction d : Direction.Type.HORIZONTAL) {
                    sides.add(d);
                }
                forcedHitY = BOTTOM_HIT_Y;
            }
            return new PlacementConstraints(sides, forcedHitY, false);
        }

        // 3. Stairs (facing + top/bottom half)
        if (block instanceof StairsBlock && state.contains(Properties.BLOCK_HALF)) {
            BlockHalf half = state.get(Properties.BLOCK_HALF);
            if (half == BlockHalf.TOP) {
                sides.add(Direction.DOWN);
                for (Direction d : Direction.Type.HORIZONTAL) {
                    sides.add(d);
                }
                forcedHitY = TOP_HIT_Y;
            } else {
                sides.add(Direction.UP);
                for (Direction d : Direction.Type.HORIZONTAL) {
                    sides.add(d);
                }
                forcedHitY = BOTTOM_HIT_Y;
            }
            return new PlacementConstraints(sides, forcedHitY, false);
        }

        // 4. Trapdoors (clicking UP/DOWN uses player facing opposite; clicking side sets facing=side)
        if (block instanceof TrapdoorBlock && state.contains(Properties.BLOCK_HALF) && state.contains(Properties.HORIZONTAL_FACING)) {
            BlockHalf half = state.get(Properties.BLOCK_HALF);
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            if (half == BlockHalf.TOP) {
                sides.add(Direction.DOWN);
                sides.add(facing);
                forcedHitY = TOP_HIT_Y;
            } else {
                sides.add(Direction.UP);
                sides.add(facing);
                forcedHitY = BOTTOM_HIT_Y;
            }
            return new PlacementConstraints(sides, forcedHitY, false);
        }

        // 5. Doors (must click UP on floor block so door hinge math is predictable)
        if (block instanceof DoorBlock) {
            sides.add(Direction.UP);
            return new PlacementConstraints(sides, null, true);
        }

        // 6. Hoppers (FACING = side.getOpposite(), or DOWN when clicking UP/DOWN)
        if (block instanceof HopperBlock && state.contains(Properties.HOPPER_FACING)) {
            Direction facing = state.get(Properties.HOPPER_FACING);
            if (facing == Direction.DOWN) {
                sides.add(Direction.UP);
                sides.add(Direction.DOWN);
            } else {
                sides.add(facing.getOpposite());
            }
            return new PlacementConstraints(sides, null, false);
        }

        // 7. Side-facing 6-way blocks: End Rod, Lightning Rod, Amethyst Cluster, Shulker Box
        if ((block instanceof EndRodBlock
                || block instanceof LightningRodBlock
                || block instanceof AmethystClusterBlock
                || block instanceof ShulkerBoxBlock)
                && state.contains(Properties.FACING)) {
            sides.add(state.get(Properties.FACING));
            return new PlacementConstraints(sides, null, false);
        }

        // 8. Wall-mounted blocks (Button, Lever, Grindstone) using BLOCK_FACE
        if (state.contains(Properties.BLOCK_FACE) && state.contains(Properties.HORIZONTAL_FACING)) {
            BlockFace face = state.get(Properties.BLOCK_FACE);
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            switch (face) {
                case FLOOR -> sides.add(Direction.UP);
                case CEILING -> sides.add(Direction.DOWN);
                case WALL -> sides.add(facing);
            }
            return new PlacementConstraints(sides, null, face == BlockFace.FLOOR);
        }

        // 9. Bell (ATTACHMENT + HORIZONTAL_FACING)
        if (block instanceof BellBlock && state.contains(Properties.ATTACHMENT) && state.contains(Properties.HORIZONTAL_FACING)) {
            Attachment attachment = state.get(Properties.ATTACHMENT);
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            switch (attachment) {
                case FLOOR -> sides.add(Direction.UP);
                case CEILING -> sides.add(Direction.DOWN);
                case SINGLE_WALL, DOUBLE_WALL -> sides.add(facing.getOpposite());
            }
            return new PlacementConstraints(sides, null, attachment == Attachment.FLOOR);
        }

        // 10. Cocoa (attached to jungle log in direction FACING)
        if (block instanceof CocoaBlock && state.contains(Properties.HORIZONTAL_FACING)) {
            sides.add(state.get(Properties.HORIZONTAL_FACING).getOpposite());
            return new PlacementConstraints(sides, null, false);
        }

        // 11. Wall-only attached blocks (wall torch, wall sign, wall banner, wall skull, ladder, tripwire hook, wall coral)
        if (isWallAttachedBlock(block) && state.contains(Properties.HORIZONTAL_FACING)) {
            sides.add(state.get(Properties.HORIZONTAL_FACING));
            return new PlacementConstraints(sides, null, false);
        }

        // 12. Floor-standing thin/mounted blocks (torches, repeaters, comparators, carpets, pressure plates, rails, signs, redstone, beds)
        if (needsFloorSupport(block)) {
            sides.add(Direction.UP);
            return new PlacementConstraints(sides, null, true);
        }

        // Default: any face works; prefer UP (placing on floor) first
        sides.add(Direction.UP);
        sides.add(Direction.NORTH);
        sides.add(Direction.SOUTH);
        sides.add(Direction.EAST);
        sides.add(Direction.WEST);
        sides.add(Direction.DOWN);
        return new PlacementConstraints(sides, null, false);
    }

    /**
     * Computes exact player (yaw, pitch) required so Minecraft 1.21.4's server-side {@code getPlacementState}
     * produces the schematic's exact orientation.
     */
    public static RotationMath.YawPitch computeRequiredLook(
            BlockState expected,
            Direction clickSide,
            Vec3d eyePos,
            Vec3d hitVec,
            float currentYaw
    ) {
        Block block = expected.getBlock();

        // CrafterBlock: 2-axis ORIENTATION (front + top)
        if (block instanceof CrafterBlock && expected.contains(Properties.ORIENTATION)) {
            Orientation orientation = expected.get(Properties.ORIENTATION);
            Direction front = orientation.getFacing();
            Direction top = orientation.getRotation();
            if (front == Direction.UP) {
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(top.getOpposite()), 89.0f);
            } else if (front == Direction.DOWN) {
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(top), -89.0f);
            } else {
                return RotationMath.lookDirection(front.getOpposite(), currentYaw);
            }
        }

        // 6-way FACING blocks driven by player look direction
        if (expected.contains(Properties.FACING)
                && !(block instanceof EndRodBlock)
                && !(block instanceof LightningRodBlock)
                && !(block instanceof AmethystClusterBlock)
                && !(block instanceof ShulkerBoxBlock)) {
            Direction facing = expected.get(Properties.FACING);
            if (block instanceof ObserverBlock) {
                // Verified from MC 1.21.4 bytecode: ObserverBlock sets FACING = getPlayerLookDirection()
                return RotationMath.lookDirection(facing, currentYaw);
            }
            // Piston, Sticky Piston, Dispenser, Dropper, Barrel, Command Block: FACING = getPlayerLookDirection().getOpposite()
            return RotationMath.lookDirection(facing.getOpposite(), currentYaw);
        }

        // 16-way Rotation blocks: SkullBlock uses fromYaw(yaw); SignBlock/BannerBlock use fromYaw(yaw + 180)
        if (expected.contains(Properties.ROTATION)) {
            int rot = expected.get(Properties.ROTATION);
            float yaw = (block instanceof SkullBlock)
                    ? RotationMath.yawForDirectRotation16(rot)
                    : RotationMath.yawForRotation16(rot);
            float pitch = RotationMath.lookAt(eyePos, hitVec).pitch();
            return new RotationMath.YawPitch(yaw, pitch);
        }

        // Horizontal facing blocks
        if (expected.contains(Properties.HORIZONTAL_FACING)) {
            Direction facing = expected.get(Properties.HORIZONTAL_FACING);
            float basePitch = RotationMath.lookAt(eyePos, hitVec).pitch();

            // Wall-attached blocks get their facing from clickSide, not player yaw
            if (isWallAttachedBlock(block) || block instanceof CocoaBlock) {
                return RotationMath.lookAt(eyePos, hitVec);
            }

            // WallMountedBlock (Button / Lever / Grindstone)
            if (expected.contains(Properties.BLOCK_FACE)) {
                BlockFace face = expected.get(Properties.BLOCK_FACE);
                if (face == BlockFace.WALL) {
                    return RotationMath.lookAt(eyePos, hitVec);
                }
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(facing), basePitch);
            }

            // Trapdoor: when clicked on horizontal side, facing comes from side; on UP/DOWN, opposite of player facing
            if (block instanceof TrapdoorBlock) {
                if (clickSide.getAxis().isHorizontal()) {
                    return RotationMath.lookAt(eyePos, hitVec);
                }
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(facing.getOpposite()), basePitch);
            }

            // Anvil: FACING = getHorizontalPlayerFacing().rotateYClockwise()
            if (block instanceof AnvilBlock) {
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(facing.rotateYCounterclockwise()), basePitch);
            }

            // Blocks where FACING equals getHorizontalPlayerFacing() (same direction as player looks)
            if (usesSameHorizontalFacing(block)) {
                return new RotationMath.YawPitch(RotationMath.yawForHorizontal(facing), basePitch);
            }

            // Default for HorizontalFacingBlock (Furnace, Chest, Repeater, Comparator, Glazed Terracotta, Loom, Lectern, etc.):
            // FACING = getHorizontalPlayerFacing().getOpposite()
            return new RotationMath.YawPitch(RotationMath.yawForHorizontal(facing.getOpposite()), basePitch);
        }

        return RotationMath.lookAt(eyePos, hitVec);
    }

    public static boolean usesSameHorizontalFacing(Block block) {
        return block instanceof StairsBlock
                || block instanceof DoorBlock
                || block instanceof BedBlock
                || block instanceof FenceGateBlock
                || block instanceof CampfireBlock
                || block instanceof BellBlock;
    }

    private static boolean isWallAttachedBlock(Block block) {
        return block instanceof WallTorchBlock
                || block instanceof WallRedstoneTorchBlock
                || block instanceof WallSignBlock
                || block instanceof WallBannerBlock
                || block instanceof WallSkullBlock
                || block instanceof WallPlayerSkullBlock
                || block instanceof WallPiglinHeadBlock
                || block instanceof LadderBlock
                || block instanceof TripwireHookBlock
                || block instanceof DeadCoralWallFanBlock
                || block instanceof CoralWallFanBlock
                || block instanceof WallHangingSignBlock;
    }

    private static boolean needsFloorSupport(Block block) {
        return block instanceof TorchBlock
                || block instanceof RedstoneTorchBlock
                || block instanceof AbstractRedstoneGateBlock
                || block instanceof RedstoneWireBlock
                || block instanceof AbstractRailBlock
                || block instanceof AbstractPressurePlateBlock
                || block instanceof CarpetBlock
                || block instanceof SignBlock
                || block instanceof BannerBlock
                || block instanceof BedBlock
                || block instanceof FlowerPotBlock
                || block instanceof LanternBlock;
    }

    private static ClickCandidate pickClickCandidate(
            World world,
            Vec3d eyePos,
            BlockPos targetPos,
            PlacementConstraints constraints,
            boolean airPlace,
            boolean strictDirection
    ) {
        ClickCandidate fallbackLoose = null;

        for (Direction clickSide : constraints.allowedClickSides()) {
            BlockPos supportPos = targetPos.offset(clickSide.getOpposite());
            BlockState supportState = world.getBlockState(supportPos);
            if (!isSolidSupport(supportState)) {
                continue;
            }
            if (!strictDirection || isFaceVisibleFromEye(eyePos, supportPos, clickSide)) {
                return new ClickCandidate(supportPos, clickSide);
            }
            if (fallbackLoose == null) {
                fallbackLoose = new ClickCandidate(supportPos, clickSide);
            }
        }

        // If strict direction filtered out all faces and airPlace is OFF, don't force an impossible face
        if (!strictDirection && fallbackLoose != null) {
            return fallbackLoose;
        }

        // Air-place mode: click targetPos itself with the first valid clickSide
        if (airPlace && !constraints.allowedClickSides().isEmpty()) {
            return new ClickCandidate(targetPos, constraints.allowedClickSides().get(0));
        }

        return null;
    }

    private static boolean isSolidSupport(BlockState state) {
        return !state.isAir() && !state.isReplaceable() && state.getFluidState().isEmpty();
    }

    /**
     * Checks that the player's eye is on the visible side of the clicked face (required by strict anti-cheat servers).
     */
    private static boolean isFaceVisibleFromEye(Vec3d eyePos, BlockPos supportPos, Direction face) {
        Vec3d faceCenter = Vec3d.ofCenter(supportPos).add(
                face.getOffsetX() * 0.5,
                face.getOffsetY() * 0.5,
                face.getOffsetZ() * 0.5
        );
        Vec3d toEye = eyePos.subtract(faceCenter);
        double dot = toEye.x * face.getOffsetX() + toEye.y * face.getOffsetY() + toEye.z * face.getOffsetZ();
        return dot >= -0.05;
    }

    private static Vec3d buildHitVec(
            BlockPos clickPos,
            Direction clickSide,
            BlockPos targetPos,
            BlockState expected,
            PlacementConstraints constraints
    ) {
        double lx = 0.5 + clickSide.getOffsetX() * 0.5;
        double ly = 0.5 + clickSide.getOffsetY() * 0.5;
        double lz = 0.5 + clickSide.getOffsetZ() * 0.5;

        // Top/bottom half precision for stairs, slabs, and trapdoors when clicking horizontal sides
        if (constraints.forcedLocalHitY() != null && clickSide.getAxis().isHorizontal()) {
            ly = constraints.forcedLocalHitY();
        }

        // Door hinge precision: offset horizontally on the floor face according to DoorBlock.getHinge()
        if (expected.getBlock() instanceof DoorBlock
                && expected.contains(Properties.HORIZONTAL_FACING)
                && expected.contains(Properties.DOOR_HINGE)) {
            Direction facing = expected.get(Properties.HORIZONTAL_FACING);
            boolean right = expected.get(Properties.DOOR_HINGE) == DoorHinge.RIGHT;
            Direction rightDir = facing.rotateYClockwise();
            double offset = right ? 0.25 : -0.25;
            lx = 0.5 + rightDir.getOffsetX() * offset;
            lz = 0.5 + rightDir.getOffsetZ() * offset;
        }

        // For air-place where clickPos == targetPos, keep hitVec inside the target block bounds
        if (clickPos.equals(targetPos)) {
            lx = Math.max(0.05, Math.min(0.95, lx));
            ly = Math.max(0.05, Math.min(0.95, ly));
            lz = Math.max(0.05, Math.min(0.95, lz));
        }

        return new Vec3d(clickPos.getX() + lx, clickPos.getY() + ly, clickPos.getZ() + lz);
    }

    private static boolean shouldSneakWhenClicking(BlockState supportState, BlockState expected) {
        Block b = supportState.getBlock();
        // Always sneak when clicking interactable blocks so we place the block instead of opening a UI or flipping a switch
        if (b instanceof BlockWithEntity
                || b instanceof CraftingTableBlock
                || b instanceof AnvilBlock
                || b instanceof GrindstoneBlock
                || b instanceof LoomBlock
                || b instanceof StonecutterBlock
                || b instanceof CartographyTableBlock
                || b instanceof SmithingTableBlock
                || b instanceof TrapdoorBlock
                || b instanceof DoorBlock
                || b instanceof FenceGateBlock
                || b instanceof ButtonBlock
                || b instanceof LeverBlock
                || b instanceof AbstractRedstoneGateBlock
                || b instanceof NoteBlock
                || b instanceof BellBlock
                || b instanceof BedBlock) {
            return true;
        }
        // Sneak when placing a single chest next to another chest if schematic explicitly specifies ChestType.SINGLE
        return expected.getBlock() instanceof ChestBlock
                && expected.contains(Properties.CHEST_TYPE)
                && expected.get(Properties.CHEST_TYPE) == ChestType.SINGLE;
    }
}
