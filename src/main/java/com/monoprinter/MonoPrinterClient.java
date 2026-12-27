package com.monoprinter;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.monoprinter.config.KeybindAction;
import com.monoprinter.config.MonoConfig;
import com.monoprinter.gui.MonoHudOverlay;
import com.monoprinter.gui.MonoMenuScreen;
import com.monoprinter.input.KeybindManager;
import com.monoprinter.printer.PrinterEngine;
import com.monoprinter.render.SchematicRenderer;
import com.monoprinter.schematic.SchematicData;
import com.monoprinter.schematic.SchematicLoader;
import com.monoprinter.schematic.SchematicPlacement;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Main Fabric 1.21.4 client entrypoint for MonoPrinter.
 */
public class MonoPrinterClient implements ClientModInitializer {
    public static final String MOD_ID = "monoprinter";
    private static final Logger LOGGER = LoggerFactory.getLogger("MonoPrinter");

    private static Path configPath;
    private static Path schematicsDir;
    private static MonoConfig config;
    private static SchematicPlacement placement;
    private static final PrinterEngine PRINTER = new PrinterEngine();
    private static final KeybindManager KEYBINDS = new KeybindManager();

    @Override
    public void onInitializeClient() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        Path gameDir = FabricLoader.getInstance().getGameDir();
        configPath = configDir.resolve("monoprinter.json");
        schematicsDir = SchematicLoader.ensureSchematicsDir(gameDir);
        config = MonoConfig.load(configPath);

        // Start client tick: Easy Place preview + Strict Auto Printer placement
        ClientTickEvents.START_CLIENT_TICK.register(client ->
                PRINTER.onStartTick(client, config, placement)
        );

        // End client tick: keybind handling + printer cooldown/classic tick
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            KEYBINDS.tick(client, config, action -> handleKeybind(client, action));
            PRINTER.tick(client, config, placement);
        });

        // World hologram renderer
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context ->
                SchematicRenderer.render(context, config, placement, PRINTER)
        );

        // Monochrome top-left HUD
        HudRenderCallback.EVENT.register(MonoHudOverlay::render);

        // Optional convenience commands (/mp menu, /mp toggle, /mp load <file>, /mp pos, /mp rotate)
        registerCommands();

        LOGGER.info("MonoPrinter 1.21.4 initialized. Schematics directory: {}", schematicsDir);
    }

    private void handleKeybind(MinecraftClient client, KeybindAction action) {
        switch (action) {
            case OPEN_MENU -> client.setScreen(new MonoMenuScreen());
            case TOGGLE_PRINTER -> togglePrinter();
            case TOGGLE_RENDER -> {
                config.renderHologram = !config.renderHologram;
                saveConfig();
                notifyPlayer("Hologram: " + (config.renderHologram ? "BẬT" : "TẮT"));
            }
            case SET_ORIGIN_HERE -> {
                if (placement != null) {
                    setOriginAtPlayer();
                    notifyPlayer("Đã đặt schematic tại " + placement.getOrigin().toShortString());
                } else {
                    notifyPlayer("Chưa tải schematic nào! Nhấn "
                            + KeybindAction.formatKeyCode(config.getKeybind(KeybindAction.OPEN_MENU)) + " để mở menu.");
                }
            }
            case ROTATE_SCHEMATIC -> {
                if (placement != null) {
                    placement.rotateClockwise();
                    notifyPlayer("Xoay schematic: " + placement.getRotationDegrees() + "°");
                }
            }
            case LAYER_UP -> {
                if (placement != null) {
                    placement.stepLayer(1);
                    notifyPlayer("Tầng Y: " + placement.getCurrentLayer());
                }
            }
            case LAYER_DOWN -> {
                if (placement != null) {
                    placement.stepLayer(-1);
                    notifyPlayer("Tầng Y: " + placement.getCurrentLayer());
                }
            }
            case CYCLE_LAYER_MODE -> {
                if (placement != null) {
                    placement.cycleLayerMode();
                    notifyPlayer("Chế độ tầng: " + placement.getLayerMode().getLabel());
                }
            }
        }
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("mp")
                        .executes(ctx -> {
                            MinecraftClient client = MinecraftClient.getInstance();
                            client.send(() -> client.setScreen(new MonoMenuScreen()));
                            return 1;
                        })
                        .then(ClientCommandManager.literal("menu").executes(ctx -> {
                            MinecraftClient client = MinecraftClient.getInstance();
                            client.send(() -> client.setScreen(new MonoMenuScreen()));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("toggle").executes(ctx -> {
                            togglePrinter();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("pos").executes(ctx -> {
                            if (placement != null) {
                                setOriginAtPlayer();
                                notifyPlayer("Đã đặt vị trí tại " + placement.getOrigin().toShortString());
                            } else {
                                notifyPlayer("Chưa tải schematic nào.");
                            }
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("rotate").executes(ctx -> {
                            if (placement != null) {
                                placement.rotateClockwise();
                                notifyPlayer("Xoay schematic: " + placement.getRotationDegrees() + "°");
                            }
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("unload").executes(ctx -> {
                            unloadSchematic();
                            notifyPlayer("Đã gỡ bỏ schematic.");
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("load")
                                .then(ClientCommandManager.argument("filename", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "filename");
                                            Path target = schematicsDir.resolve(name);
                                            String err = loadSchematicFile(target);
                                            if (err == null) {
                                                notifyPlayer("Đã tải schematic: " + name);
                                            } else {
                                                notifyPlayer("Lỗi tải file: " + err);
                                            }
                                            return 1;
                                        })))
                )
        );
    }

    public static MonoConfig getConfig() {
        return config;
    }

    public static void saveConfig() {
        if (config != null && configPath != null) {
            config.save(configPath);
        }
    }

    public static Path getSchematicsDir() {
        return schematicsDir;
    }

    public static SchematicPlacement getPlacement() {
        return placement;
    }

    public static PrinterEngine getPrinter() {
        return PRINTER;
    }

    public static KeybindManager getKeybindManager() {
        return KEYBINDS;
    }

    public static void togglePrinter() {
        config.printerEnabled = !config.printerEnabled;
        saveConfig();
        notifyPlayer("Printer: " + (config.printerEnabled ? "BẬT (ON)" : "TẮT (OFF)"));
    }

    public static void setOriginAtPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (placement != null && client.player != null) {
            BlockPos pos = client.player.getBlockPos();
            placement.setOrigin(pos);
            PRINTER.reset();
        }
    }

    public static void unloadSchematic() {
        placement = null;
        PRINTER.reset();
    }

    public static String loadSchematicFile(Path path) {
        try {
            SchematicData data = SchematicLoader.load(path);
            MinecraftClient client = MinecraftClient.getInstance();
            BlockPos origin = client.player != null ? client.player.getBlockPos() : BlockPos.ORIGIN;
            placement = new SchematicPlacement(data, origin);
            PRINTER.reset();
            return null;
        } catch (Exception e) {
            LOGGER.error("Failed to load schematic {}", path, e);
            return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        }
    }

    public static void notifyPlayer(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.literal("[MonoPrinter] " + message), true);
        }
    }
}
