package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Active schematic placed in the world with origin, rotation, mirror, and layer filtering.
 * Caches transformed world-space coordinates and rotated {@link BlockState}s for fast rendering and printing.
 */
public class SchematicPlacement {
    public enum LayerMode {
        ALL("TẤT CẢ"),
        SINGLE("1 TẦNG"),
        UP_TO("ĐẾN TẦNG");

        private final String label;

        LayerMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public LayerMode next() {
            LayerMode[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    public record BuildStats(int total, int placed, int wrongState, int missing) {
        public float progressPercent() {
            return total <= 0 ? 100f : (placed * 100f) / total;
        }
    }

    private final SchematicData schematic;
    private BlockPos origin;
    private BlockRotation rotation = BlockRotation.NONE;
    private BlockMirror mirror = BlockMirror.NONE;
    private LayerMode layerMode = LayerMode.ALL;
    private int currentLayer = 0;

    private Map<BlockPos, BlockState> worldBlocks = new HashMap<>();
    private Box boundingBox;

    public SchematicPlacement(SchematicData schematic, BlockPos origin) {
        this.schematic = schematic;
        this.origin = origin.toImmutable();
        rebuildCache();
    }

    public SchematicData getSchematic() {
        return schematic;
    }

    public BlockPos getOrigin() {
        return origin;
    }

    public void setOrigin(BlockPos origin) {
        this.origin = origin.toImmutable();
        rebuildCache();
    }

    public void nudge(int dx, int dy, int dz) {
        this.origin = this.origin.add(dx, dy, dz);
        rebuildCache();
    }

    public BlockRotation getRotation() {
        return rotation;
    }

    public void setRotation(BlockRotation rotation) {
        this.rotation = rotation;
        rebuildCache();
    }

    public void rotateClockwise() {
        this.rotation = this.rotation.rotate(BlockRotation.CLOCKWISE_90);
        rebuildCache();
    }

    public BlockMirror getMirror() {
        return mirror;
    }

    public void cycleMirror() {
        this.mirror = switch (this.mirror) {
            case NONE -> BlockMirror.LEFT_RIGHT;
            case LEFT_RIGHT -> BlockMirror.FRONT_BACK;
            case FRONT_BACK -> BlockMirror.NONE;
        };
        rebuildCache();
    }

    public LayerMode getLayerMode() {
        return layerMode;
    }

    public void setLayerMode(LayerMode layerMode) {
        this.layerMode = layerMode;
    }

    public void cycleLayerMode() {
        this.layerMode = this.layerMode.next();
    }

    public int getCurrentLayer() {
        return currentLayer;
    }

    public void setCurrentLayer(int layer) {
        this.currentLayer = Math.max(0, Math.min(Math.max(0, schematic.getSizeY() - 1), layer));
    }

    public void stepLayer(int delta) {
        setCurrentLayer(this.currentLayer + delta);
    }

    public boolean isLayerVisible(int worldY) {
        int localY = worldY - origin.getY();
        return switch (layerMode) {
            case ALL -> true;
            case SINGLE -> localY == currentLayer;
            case UP_TO -> localY <= currentLayer;
        };
    }

    public Map<BlockPos, BlockState> getWorldBlocks() {
        return worldBlocks;
    }

    public Box getBoundingBox() {
        return boundingBox;
    }

    public int getRotationDegrees() {
        return switch (rotation) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 90;
            case CLOCKWISE_180 -> 180;
            case COUNTERCLOCKWISE_90 -> 270;
        };
    }

    public String getMirrorLabel() {
        return switch (mirror) {
            case NONE -> "KHÔNG";
            case LEFT_RIGHT -> "Z (L/R)";
            case FRONT_BACK -> "X (F/B)";
        };
    }

    public BuildStats computeStats(World world) {
        if (world == null) {
            return new BuildStats(worldBlocks.size(), 0, 0, worldBlocks.size());
        }
        int total = 0;
        int placed = 0;
        int wrong = 0;
        int missing = 0;

        for (Map.Entry<BlockPos, BlockState> entry : worldBlocks.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!isLayerVisible(pos.getY())) {
                continue;
            }
            total++;
            BlockState expected = entry.getValue();
            BlockState actual = world.getBlockState(pos);
            if (BlockMatchHelper.matches(actual, expected)) {
                placed++;
            } else if (actual.isAir() || actual.isReplaceable()) {
                missing++;
            } else {
                wrong++;
            }
        }
        return new BuildStats(total, placed, wrong, missing);
    }

    private void rebuildCache() {
        Map<BlockPos, BlockState> map = new HashMap<>(schematic.getBlockCount());
        int maxLocalX = schematic.getSizeX() - 1;
        int maxLocalZ = schematic.getSizeZ() - 1;

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (Map.Entry<BlockPos, BlockState> entry : schematic.getBlocks().entrySet()) {
            BlockPos local = entry.getKey();
            BlockPos transformed = transformLocalPos(local, maxLocalX, maxLocalZ, mirror, rotation);
            BlockPos worldPos = origin.add(transformed);

            BlockState state = entry.getValue().mirror(mirror).rotate(rotation);
            map.put(worldPos, state);

            if (worldPos.getX() < minX) minX = worldPos.getX();
            if (worldPos.getY() < minY) minY = worldPos.getY();
            if (worldPos.getZ() < minZ) minZ = worldPos.getZ();
            if (worldPos.getX() > maxX) maxX = worldPos.getX();
            if (worldPos.getY() > maxY) maxY = worldPos.getY();
            if (worldPos.getZ() > maxZ) maxZ = worldPos.getZ();
        }

        this.worldBlocks = map;
        if (map.isEmpty()) {
            this.boundingBox = new Box(origin);
        } else {
            this.boundingBox = new Box(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0);
        }
    }

    public static BlockPos transformLocalPos(BlockPos local, int maxX, int maxZ, BlockMirror mirror, BlockRotation rotation) {
        int x = local.getX();
        int y = local.getY();
        int z = local.getZ();

        if (mirror == BlockMirror.LEFT_RIGHT) {
            z = maxZ - z;
        } else if (mirror == BlockMirror.FRONT_BACK) {
            x = maxX - x;
        }

        return switch (rotation) {
            case NONE -> new BlockPos(x, y, z);
            case CLOCKWISE_90 -> new BlockPos(maxZ - z, y, x);
            case CLOCKWISE_180 -> new BlockPos(maxX - x, y, maxZ - z);
            case COUNTERCLOCKWISE_90 -> new BlockPos(z, y, maxX - x);
        };
    }
}
