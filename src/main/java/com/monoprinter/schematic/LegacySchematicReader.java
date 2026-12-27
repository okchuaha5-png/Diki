package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Native reader for classic MCEdit / WorldEdit {@code .schematic} files.
 */
public final class LegacySchematicReader {
    private LegacySchematicReader() {
    }

    public static SchematicData read(NbtCompound root, Path sourcePath, String fallbackName) {
        int width = Short.toUnsignedInt(root.getShort("Width"));
        int height = Short.toUnsignedInt(root.getShort("Height"));
        int length = Short.toUnsignedInt(root.getShort("Length"));
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException("Invalid .schematic dimensions: " + width + "x" + height + "x" + length);
        }

        byte[] blockIds = root.getByteArray("Blocks");
        byte[] blockData = root.getByteArray("Data");
        byte[] addBlocks = root.contains("AddBlocks") ? root.getByteArray("AddBlocks") : new byte[0];

        Map<BlockPos, BlockState> blocks = new HashMap<>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    int index = (y * length + z) * width + x;
                    if (index >= blockIds.length) {
                        continue;
                    }
                    int id = blockIds[index] & 0xFF;
                    if (addBlocks.length > 0 && (index >> 1) < addBlocks.length) {
                        int addByte = addBlocks[index >> 1] & 0xFF;
                        int addNibble = (index & 1) == 0 ? (addByte & 0x0F) : ((addByte >> 4) & 0x0F);
                        id |= (addNibble << 8);
                    }
                    int meta = index < blockData.length ? (blockData[index] & 0x0F) : 0;
                    BlockState state = BlockStateParser.fromLegacyId(id, meta);
                    if (BlockStateParser.isIgnoredAir(state)) {
                        continue;
                    }
                    blocks.put(new BlockPos(x, y, z), state);
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (z < minZ) minZ = z;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                    if (z > maxZ) maxZ = z;
                }
            }
        }

        if (blocks.isEmpty()) {
            return new SchematicData(fallbackName, "", "schematic", sourcePath, width, height, length, Map.of());
        }

        Map<BlockPos, BlockState> normalized = new HashMap<>(blocks.size());
        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            BlockPos p = entry.getKey();
            normalized.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), entry.getValue());
        }

        return new SchematicData(
                fallbackName,
                "",
                "schematic",
                sourcePath,
                maxX - minX + 1,
                maxY - minY + 1,
                maxZ - minZ + 1,
                normalized
        );
    }
}
