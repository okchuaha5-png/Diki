package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Native reader for Sponge {@code .schem} files (supports both Sponge v2 and v3 schemas).
 */
public final class SpongeSchemReader {
    private SpongeSchemReader() {
    }

    public static SchematicData read(NbtCompound root, Path sourcePath, String fallbackName) {
        NbtCompound container = root;
        boolean isV3 = false;
        if (root.contains("Schematic", NbtElement.COMPOUND_TYPE)) {
            container = root.getCompound("Schematic");
            isV3 = true;
        }

        String name = fallbackName;
        String author = "";
        if (container.contains("Metadata", NbtElement.COMPOUND_TYPE)) {
            NbtCompound meta = container.getCompound("Metadata");
            if (meta.contains("Name", NbtElement.STRING_TYPE) && !meta.getString("Name").isBlank()) {
                name = meta.getString("Name");
            }
            if (meta.contains("Author", NbtElement.STRING_TYPE)) {
                author = meta.getString("Author");
            }
        }

        int width = Short.toUnsignedInt(container.getShort("Width"));
        int height = Short.toUnsignedInt(container.getShort("Height"));
        int length = Short.toUnsignedInt(container.getShort("Length"));
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException("Invalid .schem dimensions: " + width + "x" + height + "x" + length);
        }

        NbtCompound paletteTag;
        byte[] blockData;
        if (isV3 && container.contains("Blocks", NbtElement.COMPOUND_TYPE)) {
            NbtCompound blocksTag = container.getCompound("Blocks");
            paletteTag = blocksTag.getCompound("Palette");
            blockData = blocksTag.getByteArray("Data");
        } else {
            paletteTag = container.getCompound("Palette");
            blockData = container.getByteArray("BlockData");
        }

        Map<Integer, BlockState> palette = new HashMap<>();
        for (String key : paletteTag.getKeys()) {
            int id = paletteTag.getInt(key);
            palette.put(id, BlockStateParser.fromStateString(key));
        }

        int[] decoded = decodeVarInts(blockData, width * height * length);
        Map<BlockPos, BlockState> blocks = new HashMap<>();

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        int idx = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    if (idx >= decoded.length) {
                        break;
                    }
                    int paletteId = decoded[idx++];
                    BlockState state = palette.get(paletteId);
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
            return new SchematicData(name, author, isV3 ? "schem-v3" : "schem-v2", sourcePath, width, height, length, Map.of());
        }

        Map<BlockPos, BlockState> normalized = new HashMap<>(blocks.size());
        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            BlockPos p = entry.getKey();
            normalized.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), entry.getValue());
        }

        return new SchematicData(
                name,
                author,
                isV3 ? "schem-v3" : "schem-v2",
                sourcePath,
                maxX - minX + 1,
                maxY - minY + 1,
                maxZ - minZ + 1,
                normalized
        );
    }

    /**
     * Decodes standard unsigned LEB128 varints used by Sponge schematic BlockData arrays.
     */
    public static int[] decodeVarInts(byte[] data, int maxEntries) {
        int[] out = new int[maxEntries];
        int outIdx = 0;
        int i = 0;
        while (i < data.length && outIdx < maxEntries) {
            int value = 0;
            int shift = 0;
            while (i < data.length) {
                int b = data[i++] & 0xFF;
                value |= (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 35) {
                    throw new IllegalArgumentException("Malformed varint in .schem BlockData");
                }
            }
            out[outIdx++] = value;
        }
        return out;
    }
}
