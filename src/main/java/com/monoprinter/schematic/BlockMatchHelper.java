package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;

import java.util.Set;

/**
 * Compares world block states against schematic target states while ignoring transient or neighbor-derived
 * properties (like stair visual shape, wall/fence connections, waterlogged, powered, lit, distance).
 */
public final class BlockMatchHelper {
    private static final Set<Property<?>> IGNORED_PROPERTIES = Set.of(
            Properties.WATERLOGGED,
            Properties.POWERED,
            Properties.TRIGGERED,
            Properties.LIT,
            Properties.DISTANCE_1_7,
            Properties.PERSISTENT,
            Properties.STAIR_SHAPE,
            Properties.NORTH,
            Properties.SOUTH,
            Properties.EAST,
            Properties.WEST,
            Properties.UP,
            Properties.DOWN,
            Properties.IN_WALL,
            Properties.HAS_BOTTLE_0,
            Properties.HAS_BOTTLE_1,
            Properties.HAS_BOTTLE_2,
            Properties.OCCUPIED,
            Properties.LOCKED,
            Properties.SNOWY
    );

    private BlockMatchHelper() {
    }

    public static boolean matches(BlockState actual, BlockState expected) {
        if (actual == null || expected == null) {
            return false;
        }
        if (actual.getBlock() != expected.getBlock()) {
            return false;
        }
        for (Property<?> prop : expected.getProperties()) {
            if (IGNORED_PROPERTIES.contains(prop)) {
                continue;
            }
            if (!actual.contains(prop)) {
                continue;
            }
            Object actualVal = actual.get(prop);
            Object expectedVal = expected.get(prop);
            if (!actualVal.equals(expectedVal)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks if {@code actual} is a single slab of the same block that can be combined into a DOUBLE slab.
     */
    public static boolean needsSecondSlabHalf(BlockState actual, BlockState expected) {
        if (!(expected.getBlock() instanceof SlabBlock) || actual.getBlock() != expected.getBlock()) {
            return false;
        }
        if (!expected.contains(Properties.SLAB_TYPE) || !actual.contains(Properties.SLAB_TYPE)) {
            return false;
        }
        return expected.get(Properties.SLAB_TYPE) == SlabType.DOUBLE
                && actual.get(Properties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    /**
     * Checks whether the block already has the right block type and orientation, and only needs
     * an interactive right-click tweak (repeater delay, comparator mode, open trapdoor/fence gate/door).
     */
    public static boolean needsInteractiveStateFix(BlockState actual, BlockState expected) {
        if (actual.getBlock() != expected.getBlock()) {
            return false;
        }
        if (matches(actual, expected)) {
            return false;
        }
        // Check that all orientation/structural properties already match
        for (Property<?> prop : expected.getProperties()) {
            if (IGNORED_PROPERTIES.contains(prop)
                    || prop == Properties.DELAY
                    || prop == Properties.COMPARATOR_MODE
                    || prop == Properties.OPEN) {
                continue;
            }
            if (actual.contains(prop) && !actual.get(prop).equals(expected.get(prop))) {
                return false;
            }
        }
        return (expected.contains(Properties.DELAY) && !actual.get(Properties.DELAY).equals(expected.get(Properties.DELAY)))
                || (expected.contains(Properties.COMPARATOR_MODE) && !actual.get(Properties.COMPARATOR_MODE).equals(expected.get(Properties.COMPARATOR_MODE)))
                || (expected.contains(Properties.OPEN) && !actual.get(Properties.OPEN).equals(expected.get(Properties.OPEN)));
    }
}
