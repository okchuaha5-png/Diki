package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Native reader for Litematica {@code .litematic} files (multi-region + negative size + bit-packed long arrays).
 */
public final class LitematicReader {
    private LitematicReader() {
    }

    public static SchematicData read(NbtCompound root, Path sourcePath, String fallbackName) {
        String name = fallbackName;
        String author = "";
        if (root.contains("Metadata", NbtElement.COMPOUND_TYPE)) {
            NbtCompound meta = root.getCompound("Metadata");
            if (meta.contains("Name", NbtElement.STRING_TYPE) && !meta.getString("Name").isBlank()) {
                name = meta.getString("Name");
            }
            if (meta.contains("Author", NbtElement.STRING_TYPE)) {
                author = meta.getString("Author");
            }
        }

        if (!root.contains("Regions", NbtElement.COMPOUND_TYPE)) {
            throw new IllegalArgumentException("Invalid .litematic file: missing Regions compound");
        }

        NbtCompound regions = root.getCompound("Regions");
        Map<BlockPos, BlockState> rawBlocks = new HashMap<>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (String regionName : regions.getKeys()) {
            NbtCompound region = regions.getCompound(regionName);
            NbtCompound posTag = region.getCompound("Position");
            NbtCompound sizeTag = region.getCompound("Size");

            int rx = posTag.getInt("x");
            int ry = posTag.getInt("y");
            int rz = posTag.getInt("z");

            int sx = sizeTag.getInt("x");
            int sy = sizeTag.getInt("y");
            int sz = sizeTag.getInt("z");

            int absX = Math.abs(sx);
            int absY = Math.abs(sy);
            int absZ = Math.abs(sz);
            if (absX == 0 || absY == 0 || absZ == 0) {
                continue;
            }

            // Negative Litematica region dimensions extend negatively from Position.
            int baseX = sx < 0 ? rx + sx + 1 : rx;
            int baseY = sy < 0 ? ry + sy + 1 : ry;
            int baseZ = sz < 0 ? rz + sz + 1 : rz;

            NbtList paletteNbt = region.getList("BlockStatePalette", NbtElement.COMPOUND_TYPE);
            List<BlockState> palette = new ArrayList<>(paletteNbt.size());
            for (int i = 0; i < paletteNbt.size(); i++) {
                palette.add(BlockStateParser.fromNbt(paletteNbt.getCompound(i)));
            }
            if (palette.isEmpty()) {
                continue;
            }

            long[] states = region.getLongArray("BlockStates");
            int bitsPerEntry = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(palette.size() - 1));
            long volume = (long) absX * absY * absZ;

            for (int y = 0; y < absY; y++) {
                for (int z = 0; z < absZ; z++) {
                    for (int x = 0; x < absX; x++) {
                        long index = ((long) y * absZ + z) * absX + x;
                        if (index >= volume) {
                            continue;
                        }
                        int paletteIndex = readPackedBits(states, index, bitsPerEntry);
                        if (paletteIndex < 0 || paletteIndex >= palette.size()) {
                            continue;
                        }
                        BlockState state = palette.get(paletteIndex);
                        if (BlockStateParser.isIgnoredAir(state)) {
                            continue;
                        }
                        int wx = baseX + x;
                        int wy = baseY + y;
                        int wz = baseZ + z;
                        rawBlocks.put(new BlockPos(wx, wy, wz), state);

                        if (wx < minX) minX = wx;
                        if (wy < minY) minY = wy;
                        if (wz < minZ) minZ = wz;
                        if (wx > maxX) maxX = wx;
                        if (wy > maxY) maxY = wy;
                        if (wz > maxZ) maxZ = wz;
                    }
                }
            }
        }

        if (rawBlocks.isEmpty()) {
            return new SchematicData(name, author, "litematic", sourcePath, 1, 1, 1, Map.of());
        }

        Map<BlockPos, BlockState> normalized = new HashMap<>(rawBlocks.size());
        for (Map.Entry<BlockPos, BlockState> entry : rawBlocks.entrySet()) {
            BlockPos p = entry.getKey();
            normalized.put(new BlockPos(p.getX() - minX, p.getY() - minY, p.getZ() - minZ), entry.getValue());
        }

        return new SchematicData(
                name,
                author,
                "litematic",
                sourcePath,
                maxX - minX + 1,
                maxY - minY + 1,
                maxZ - minZ + 1,
                normalized
        );
    }

    /**
     * Exact Litematica packed bit-array extraction (entries span across adjacent 64-bit longs).
     */
    public static int readPackedBits(long[] data, long index, int bitsPerEntry) {
        if (data == null || data.length == 0 || bitsPerEntry <= 0) {
            return 0;
        }
        long bitOffset = index * bitsPerEntry;
        int startLong = (int) (bitOffset >>> 6);
        int endLong = (int) ((bitOffset + bitsPerEntry - 1) >>> 6);
        int startBit = (int) (bitOffset & 63L);
        long mask = (1L << bitsPerEntry) - 1L;

        if (startLong >= data.length) {
            return 0;
        }
        if (startLong == endLong) {
            return (int) ((data[startLong] >>> startBit) & mask);
        }
        int bitsInFirst = 64 - startBit;
        long low = data[startLong] >>> startBit;
        long high = endLong < data.length ? (data[endLong] << bitsInFirst) : 0L;
        return (int) ((low | high) & mask);
    }
}
