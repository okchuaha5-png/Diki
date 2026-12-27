package com.monoprinter.schematic;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Discovers and loads {@code .litematic}, {@code .schem}, and {@code .schematic} files from the schematics folder.
 */
public final class SchematicLoader {
    private SchematicLoader() {
    }

    public static Path ensureSchematicsDir(Path gameDir) {
        Path dir = gameDir.resolve("schematics");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
        }
        return dir;
    }

    public static List<Path> listSchematicFiles(Path schematicsDir) {
        List<Path> results = new ArrayList<>();
        if (schematicsDir == null || !Files.isDirectory(schematicsDir)) {
            return results;
        }
        try (Stream<Path> walk = Files.walk(schematicsDir, 4)) {
            walk.filter(Files::isRegularFile)
                    .filter(SchematicLoader::isSupportedFile)
                    .sorted(Comparator.comparing(p -> schematicsDir.relativize(p).toString().toLowerCase(Locale.ROOT)))
                    .forEach(results::add);
        } catch (IOException ignored) {
        }
        return results;
    }

    public static boolean isSupportedFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".litematic") || name.endsWith(".schem") || name.endsWith(".schematic");
    }

    public static SchematicData load(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("File not found: " + path);
        }
        NbtCompound root = readNbtAuto(path);
        String fileName = path.getFileName().toString();
        String baseName = stripExtension(fileName);
        String lower = fileName.toLowerCase(Locale.ROOT);

        if (lower.endsWith(".litematic") || root.contains("Regions", NbtElement.COMPOUND_TYPE)) {
            return LitematicReader.read(root, path, baseName);
        }
        if (lower.endsWith(".schem")
                || root.contains("Schematic", NbtElement.COMPOUND_TYPE)
                || root.contains("Palette", NbtElement.COMPOUND_TYPE)) {
            return SpongeSchemReader.read(root, path, baseName);
        }
        if (root.contains("Blocks", NbtElement.BYTE_ARRAY_TYPE)) {
            return LegacySchematicReader.read(root, path, baseName);
        }
        throw new IOException("Unsupported or unrecognized schematic format: " + fileName);
    }

    private static NbtCompound readNbtAuto(Path path) throws IOException {
        try {
            return NbtIo.readCompressed(path, NbtSizeTracker.ofUnlimitedBytes());
        } catch (IOException compressedError) {
            try {
                NbtCompound uncompressed = NbtIo.read(path);
                if (uncompressed != null) {
                    return uncompressed;
                }
            } catch (IOException ignored) {
            }
            throw compressedError;
        }
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
