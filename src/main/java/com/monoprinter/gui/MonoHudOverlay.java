package com.monoprinter.gui;

import com.monoprinter.MonoPrinterClient;
import com.monoprinter.config.KeybindAction;
import com.monoprinter.config.MonoConfig;
import com.monoprinter.printer.PrinterEngine;
import com.monoprinter.schematic.SchematicPlacement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Minimalist Black & White top-left HUD widget showing live printer state, progress, and missing items.
 */
public final class MonoHudOverlay {
    private static final int BG = 0xD80A0A0A;
    private static final int BORDER = 0xFFFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    private static final int MUTED = 0xFFA8A8A8;
    private static final int TRACK = 0xFF282828;

    private static SchematicPlacement.BuildStats cachedStats = new SchematicPlacement.BuildStats(0, 0, 0, 0);
    private static long lastStatsUpdateMs = 0L;

    private MonoHudOverlay() {
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        MonoConfig config = MonoPrinterClient.getConfig();
        if (client == null || client.player == null || client.options.hudHidden || config == null || !config.showHud) {
            return;
        }

        SchematicPlacement placement = MonoPrinterClient.getPlacement();
        PrinterEngine printer = MonoPrinterClient.getPrinter();
        if (placement == null && !config.printerEnabled) {
            return;
        }

        long now = System.currentTimeMillis();
        if (placement != null && now - lastStatsUpdateMs > 300L) {
            cachedStats = placement.computeStats(client.world);
            lastStatsUpdateMs = now;
        }

        TextRenderer tr = client.textRenderer;
        int x = 10;
        int y = 10;
        int width = 186;
        String missing = printer.getLastMissingMaterial();
        int height = placement == null ? 36 : (missing.isEmpty() ? 66 : 79);

        context.fill(x, y, x + width, y + height, BG);
        context.drawBorder(x, y, width, height, BORDER);

        context.drawText(tr, "MONO PRINTER", x + 7, y + 7, WHITE, false);
        String badge = config.printerEnabled ? " ON " : " OFF ";
        int badgeW = tr.getWidth(badge) + 4;
        int badgeX = x + width - badgeW - 6;
        if (config.printerEnabled) {
            context.fill(badgeX, y + 5, badgeX + badgeW, y + 17, WHITE);
            context.drawText(tr, badge, badgeX + 2, y + 7, BLACK, false);
        } else {
            context.drawBorder(badgeX, y + 5, badgeW, 12, MUTED);
            context.drawText(tr, badge, badgeX + 2, y + 7, MUTED, false);
        }

        context.fill(x + 6, y + 20, x + width - 6, y + 21, 0xFF333333);

        if (placement == null) {
            String keyName = KeybindAction.formatKeyCode(config.getKeybind(KeybindAction.OPEN_MENU));
            context.drawText(tr, "Chưa chọn file [" + keyName + "]", x + 7, y + 24, MUTED, false);
            return;
        }

        String name = placement.getSchematic().getName();
        if (tr.getWidth(name) > width - 14) {
            name = tr.trimToWidth(name, width - 22) + "...";
        }
        context.drawText(tr, name, x + 7, y + 25, WHITE, false);

        String meta = "Xoay " + placement.getRotationDegrees() + "° | " + placement.getLayerMode().getLabel()
                + (placement.getLayerMode() != SchematicPlacement.LayerMode.ALL ? " Y:" + placement.getCurrentLayer() : "");
        context.drawText(tr, meta, x + 7, y + 36, MUTED, false);

        int barX = x + 7;
        int barY = y + 49;
        int barW = width - 14;
        int barH = 4;
        context.fill(barX, barY, barX + barW, barY + barH, TRACK);
        float pct = Math.max(0f, Math.min(100f, cachedStats.progressPercent()));
        int fillW = Math.round(barW * (pct / 100f));
        if (fillW > 0) {
            context.fill(barX, barY, barX + fillW, barY + barH, WHITE);
        }

        String statText = String.format("%d/%d (%.0f%%)  Sai:%d",
                cachedStats.placed(), cachedStats.total(), pct, cachedStats.wrongState());
        context.drawText(tr, statText, x + 7, y + 55, MUTED, false);

        if (!missing.isEmpty()) {
            String warn = "THIẾU: " + missing;
            if (tr.getWidth(warn) > width - 14) {
                warn = tr.trimToWidth(warn, width - 20) + "...";
            }
            context.fill(x + 6, y + 66, x + width - 6, y + 76, WHITE);
            context.drawText(tr, warn, x + 8, y + 67, BLACK, false);
        }
    }
}
