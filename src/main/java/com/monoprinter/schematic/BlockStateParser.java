package com.monoprinter.schematic;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * Parses Minecraft block states from Litematica NBT compounds, Sponge blockstate strings,
 * and legacy MCEdit numeric IDs into live 1.21.4 {@link BlockState} instances.
 */
public final class BlockStateParser {
    private BlockStateParser() {
    }

    /**
     * Parses a Litematica palette entry compound: {@code {Name: "minecraft:oak_stairs", Properties: {facing: "north"}}}.
     */
    public static BlockState fromNbt(NbtCompound tag) {
        if (tag == null || !tag.contains("Name")) {
            return Blocks.AIR.getDefaultState();
        }
        String rawName = tag.getString("Name");
        Block block = resolveBlock(rawName);
        if (block == Blocks.AIR) {
            return Blocks.AIR.getDefaultState();
        }

        BlockState state = block.getDefaultState();
        if (tag.contains("Properties", 10)) {
            NbtCompound props = tag.getCompound("Properties");
            for (String key : props.getKeys()) {
                state = applyProperty(state, key, props.getString(key));
            }
        }
        return state;
    }

    /**
     * Parses a Sponge schematic palette key such as {@code minecraft:oak_stairs[facing=north,half=top,shape=straight]}.
     */
    public static BlockState fromStateString(String stateString) {
        if (stateString == null || stateString.isBlank()) {
            return Blocks.AIR.getDefaultState();
        }
        String trimmed = stateString.trim();
        int bracketStart = trimmed.indexOf('[');
        String blockName = bracketStart >= 0 ? trimmed.substring(0, bracketStart) : trimmed;
        Block block = resolveBlock(blockName);
        if (block == Blocks.AIR) {
            return Blocks.AIR.getDefaultState();
        }

        BlockState state = block.getDefaultState();
        if (bracketStart >= 0) {
            int bracketEnd = trimmed.lastIndexOf(']');
            if (bracketEnd > bracketStart) {
                String propList = trimmed.substring(bracketStart + 1, bracketEnd);
                if (!propList.isBlank()) {
                    for (String pair : propList.split(",")) {
                        int eq = pair.indexOf('=');
                        if (eq > 0 && eq < pair.length() - 1) {
                            String key = pair.substring(0, eq).trim();
                            String val = pair.substring(eq + 1).trim();
                            state = applyProperty(state, key, val);
                        }
                    }
                }
            }
        }
        return state;
    }

    /**
     * Resolves a namespaced block id (handling minor 1.20->1.21 renames such as grass -> short_grass).
     */
    public static Block resolveBlock(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return Blocks.AIR;
        }
        String normalized = rawId.trim().toLowerCase();
        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }
        if (normalized.equals("minecraft:grass")) {
            normalized = "minecraft:short_grass";
        } else if (normalized.equals("minecraft:chain_command_block")) {
            normalized = "minecraft:chain_command_block";
        }
        Identifier id = Identifier.tryParse(normalized);
        if (id == null || !Registries.BLOCK.containsId(id)) {
            return Blocks.AIR;
        }
        return Registries.BLOCK.get(id);
    }

    public static <T extends Comparable<T>> BlockState applyProperty(BlockState state, String name, String value) {
        Property<?> rawProp = state.getBlock().getStateManager().getProperty(name);
        if (rawProp == null) {
            return state;
        }
        @SuppressWarnings("unchecked")
        Property<T> prop = (Property<T>) rawProp;
        Optional<T> parsed = prop.parse(value);
        return parsed.map(v -> state.with(prop, v)).orElse(state);
    }

    public static boolean isIgnoredAir(BlockState state) {
        return state == null || state.isAir() || state.isOf(Blocks.CAVE_AIR) || state.isOf(Blocks.VOID_AIR);
    }

    /**
     * Legacy numeric ID + metadata fallback for classic pre-1.13 MCEdit {@code .schematic} files.
     */
    public static BlockState fromLegacyId(int id, int meta) {
        return switch (id) {
            case 0 -> Blocks.AIR.getDefaultState();
            case 1 -> switch (meta) {
                case 1 -> Blocks.GRANITE.getDefaultState();
                case 2 -> Blocks.POLISHED_GRANITE.getDefaultState();
                case 3 -> Blocks.DIORITE.getDefaultState();
                case 4 -> Blocks.POLISHED_DIORITE.getDefaultState();
                case 5 -> Blocks.ANDESITE.getDefaultState();
                case 6 -> Blocks.POLISHED_ANDESITE.getDefaultState();
                default -> Blocks.STONE.getDefaultState();
            };
            case 2 -> Blocks.GRASS_BLOCK.getDefaultState();
            case 3 -> meta == 1 ? Blocks.COARSE_DIRT.getDefaultState() : meta == 2 ? Blocks.PODZOL.getDefaultState() : Blocks.DIRT.getDefaultState();
            case 4 -> Blocks.COBBLESTONE.getDefaultState();
            case 5 -> switch (meta) {
                case 1 -> Blocks.SPRUCE_PLANKS.getDefaultState();
                case 2 -> Blocks.BIRCH_PLANKS.getDefaultState();
                case 3 -> Blocks.JUNGLE_PLANKS.getDefaultState();
                case 4 -> Blocks.ACACIA_PLANKS.getDefaultState();
                case 5 -> Blocks.DARK_OAK_PLANKS.getDefaultState();
                default -> Blocks.OAK_PLANKS.getDefaultState();
            };
            case 7 -> Blocks.BEDROCK.getDefaultState();
            case 12 -> meta == 1 ? Blocks.RED_SAND.getDefaultState() : Blocks.SAND.getDefaultState();
            case 13 -> Blocks.GRAVEL.getDefaultState();
            case 17 -> legacyLog(meta, false);
            case 18 -> Blocks.OAK_LEAVES.getDefaultState();
            case 20 -> Blocks.GLASS.getDefaultState();
            case 24 -> Blocks.SANDSTONE.getDefaultState();
            case 35 -> legacyWool(meta);
            case 41 -> Blocks.GOLD_BLOCK.getDefaultState();
            case 42 -> Blocks.IRON_BLOCK.getDefaultState();
            case 43 -> Blocks.SMOOTH_STONE_SLAB.getDefaultState();
            case 44 -> legacySlab(meta, false);
            case 45 -> Blocks.BRICKS.getDefaultState();
            case 46 -> Blocks.TNT.getDefaultState();
            case 47 -> Blocks.BOOKSHELF.getDefaultState();
            case 48 -> Blocks.MOSSY_COBBLESTONE.getDefaultState();
            case 49 -> Blocks.OBSIDIAN.getDefaultState();
            case 50 -> Blocks.TORCH.getDefaultState();
            case 53 -> legacyStairs(Blocks.OAK_STAIRS, meta);
            case 54 -> Blocks.CHEST.getDefaultState();
            case 57 -> Blocks.DIAMOND_BLOCK.getDefaultState();
            case 58 -> Blocks.CRAFTING_TABLE.getDefaultState();
            case 61 -> Blocks.FURNACE.getDefaultState();
            case 65 -> Blocks.LADDER.getDefaultState();
            case 67 -> legacyStairs(Blocks.COBBLESTONE_STAIRS, meta);
            case 79 -> Blocks.ICE.getDefaultState();
            case 80 -> Blocks.SNOW_BLOCK.getDefaultState();
            case 85 -> Blocks.OAK_FENCE.getDefaultState();
            case 87 -> Blocks.NETHERRACK.getDefaultState();
            case 89 -> Blocks.GLOWSTONE.getDefaultState();
            case 95 -> Blocks.WHITE_STAINED_GLASS.getDefaultState();
            case 98 -> Blocks.STONE_BRICKS.getDefaultState();
            case 102 -> Blocks.GLASS_PANE.getDefaultState();
            case 108 -> legacyStairs(Blocks.BRICK_STAIRS, meta);
            case 109 -> legacyStairs(Blocks.STONE_BRICK_STAIRS, meta);
            case 112 -> Blocks.NETHER_BRICKS.getDefaultState();
            case 114 -> legacyStairs(Blocks.NETHER_BRICK_STAIRS, meta);
            case 121 -> Blocks.END_STONE.getDefaultState();
            case 126 -> legacySlab(meta, true);
            case 128 -> legacyStairs(Blocks.SANDSTONE_STAIRS, meta);
            case 133 -> Blocks.EMERALD_BLOCK.getDefaultState();
            case 134 -> legacyStairs(Blocks.SPRUCE_STAIRS, meta);
            case 135 -> legacyStairs(Blocks.BIRCH_STAIRS, meta);
            case 136 -> legacyStairs(Blocks.JUNGLE_STAIRS, meta);
            case 152 -> Blocks.REDSTONE_BLOCK.getDefaultState();
            case 155 -> Blocks.QUARTZ_BLOCK.getDefaultState();
            case 156 -> legacyStairs(Blocks.QUARTZ_STAIRS, meta);
            case 159 -> legacyTerracotta(meta);
            case 162 -> legacyLog(meta, true);
            case 163 -> legacyStairs(Blocks.ACACIA_STAIRS, meta);
            case 164 -> legacyStairs(Blocks.DARK_OAK_STAIRS, meta);
            case 169 -> Blocks.SEA_LANTERN.getDefaultState();
            case 172 -> Blocks.TERRACOTTA.getDefaultState();
            case 173 -> Blocks.COAL_BLOCK.getDefaultState();
            case 174 -> Blocks.PACKED_ICE.getDefaultState();
            case 251 -> legacyConcrete(meta);
            default -> Blocks.STONE.getDefaultState();
        };
    }

    private static BlockState legacyLog(int meta, boolean log2) {
        int type = meta & 3;
        int axisBits = (meta >> 2) & 3;
        Block block = log2
                ? (type == 1 ? Blocks.DARK_OAK_LOG : Blocks.ACACIA_LOG)
                : switch (type) {
                    case 1 -> Blocks.SPRUCE_LOG;
                    case 2 -> Blocks.BIRCH_LOG;
                    case 3 -> Blocks.JUNGLE_LOG;
                    default -> Blocks.OAK_LOG;
                };
        String axis = switch (axisBits) {
            case 1 -> "x";
            case 2 -> "z";
            default -> "y";
        };
        return applyProperty(block.getDefaultState(), "axis", axis);
    }

    private static BlockState legacyStairs(Block block, int meta) {
        String facing = switch (meta & 3) {
            case 0 -> "east";
            case 1 -> "west";
            case 2 -> "south";
            default -> "north";
        };
        String half = (meta & 4) != 0 ? "top" : "bottom";
        BlockState s = applyProperty(block.getDefaultState(), "facing", facing);
        return applyProperty(s, "half", half);
    }

    private static BlockState legacySlab(int meta, boolean wood) {
        int variant = meta & 7;
        boolean top = (meta & 8) != 0;
        Block block = wood
                ? switch (variant) {
                    case 1 -> Blocks.SPRUCE_SLAB;
                    case 2 -> Blocks.BIRCH_SLAB;
                    case 3 -> Blocks.JUNGLE_SLAB;
                    case 4 -> Blocks.ACACIA_SLAB;
                    case 5 -> Blocks.DARK_OAK_SLAB;
                    default -> Blocks.OAK_SLAB;
                }
                : switch (variant) {
                    case 1 -> Blocks.SANDSTONE_SLAB;
                    case 3 -> Blocks.COBBLESTONE_SLAB;
                    case 4 -> Blocks.BRICK_SLAB;
                    case 5 -> Blocks.STONE_BRICK_SLAB;
                    case 6 -> Blocks.NETHER_BRICK_SLAB;
                    case 7 -> Blocks.QUARTZ_SLAB;
                    default -> Blocks.SMOOTH_STONE_SLAB;
                };
        return applyProperty(block.getDefaultState(), "type", top ? "top" : "bottom");
    }

    private static BlockState legacyWool(int meta) {
        Block[] wools = {
                Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL, Blocks.MAGENTA_WOOL, Blocks.LIGHT_BLUE_WOOL,
                Blocks.YELLOW_WOOL, Blocks.LIME_WOOL, Blocks.PINK_WOOL, Blocks.GRAY_WOOL,
                Blocks.LIGHT_GRAY_WOOL, Blocks.CYAN_WOOL, Blocks.PURPLE_WOOL, Blocks.BLUE_WOOL,
                Blocks.BROWN_WOOL, Blocks.GREEN_WOOL, Blocks.RED_WOOL, Blocks.BLACK_WOOL
        };
        return wools[meta & 15].getDefaultState();
    }

    private static BlockState legacyTerracotta(int meta) {
        Block[] blocks = {
                Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA,
                Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA,
                Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA, Blocks.BLUE_TERRACOTTA,
                Blocks.BROWN_TERRACOTTA, Blocks.GREEN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA
        };
        return blocks[meta & 15].getDefaultState();
    }

    private static BlockState legacyConcrete(int meta) {
        Block[] blocks = {
                Blocks.WHITE_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.MAGENTA_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE,
                Blocks.YELLOW_CONCRETE, Blocks.LIME_CONCRETE, Blocks.PINK_CONCRETE, Blocks.GRAY_CONCRETE,
                Blocks.LIGHT_GRAY_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.BLUE_CONCRETE,
                Blocks.BROWN_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.RED_CONCRETE, Blocks.BLACK_CONCRETE
        };
        return blocks[meta & 15].getDefaultState();
    }
}
