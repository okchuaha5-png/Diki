package com.monoprinter.schematic;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;

/**
 * Immutable in-memory representation of a loaded schematic normalized so its minimum corner is (0, 0, 0).
 */
public class SchematicData {
    private final String name;
    private final String author;
    private final String format;
    private final Path sourcePath;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final Map<BlockPos, BlockState> blocks;

    public SchematicData(
            String name,
            String author,
            String format,
            Path sourcePath,
            int sizeX,
            int sizeY,
            int sizeZ,
            Map<BlockPos, BlockState> blocks
    ) {
        this.name = name;
        this.author = author == null ? "" : author;
        this.format = format;
        this.sourcePath = sourcePath;
        this.sizeX = Math.max(1, sizeX);
        this.sizeY = Math.max(1, sizeY);
        this.sizeZ = Math.max(1, sizeZ);
        this.blocks = Collections.unmodifiableMap(blocks);
    }

    public String getName() {
        return name;
    }

    public String getAuthor() {
        return author;
    }

    public String getFormat() {
        return format;
    }

    public Path getSourcePath() {
        return sourcePath;
    }

    public int getSizeX() {
        return sizeX;
    }

    public int getSizeY() {
        return sizeY;
    }

    public int getSizeZ() {
        return sizeZ;
    }

    public Map<BlockPos, BlockState> getBlocks() {
        return blocks;
    }

    public int getBlockCount() {
        return blocks.size();
    }
}
