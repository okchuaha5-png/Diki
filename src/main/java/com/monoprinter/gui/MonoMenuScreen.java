package com.monoprinter.gui;

import com.monoprinter.MonoPrinterClient;
import com.monoprinter.config.KeybindAction;
import com.monoprinter.config.MonoConfig;
import com.monoprinter.schematic.SchematicLoader;
import com.monoprinter.schematic.SchematicPlacement;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Minimalist Black & White (Monochrome) custom menu for MonoPrinter with 3 tabs:
 * 1) SCHEMATIC (browse/load .litematic/.schem/.schematic, origin/nudge, rotate, mirror, layer mode)
 * 2) PRINTER (Easy Place, orientation lock, strict multiplayer, range, delay, blocks/tick, hologram)
 * 3) DAT KEY (interactive keybind editor for every keyboard/mouse shortcut)
 */
public class MonoMenuScreen extends Screen {
    // Pure Monochrome Palette
    private static final int BACKDROP = 0x92000000;
    private static final int PANEL_BG = 0xF50A0A0A;
    private static final int SIDEBAR_BG = 0xFF0E0E0E;
    private static final int CARD_BG = 0xFF141414;
    private static final int CARD_HOVER = 0xFF222222;
    private static final int BORDER_WHITE = 0xFFFFFFFF;
    private static final int BORDER_DIM = 0xFF3A3A3A;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    private static final int TEXT_MUTED = 0xFFA5A5A5;
    private static final int TEXT_DIM = 0xFF6E6E6E;

    private enum Tab {
        SCHEMATIC("SCHEMATIC"),
        PRINTER("PRINTER"),
        KEYBINDS("ĐẶT KEY");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private record SliderSpec(
            String label,
            double min,
            double max,
            double step,
            DoubleSupplier getter,
            DoubleConsumer setter,
            Function<Double, String> formatter
    ) {
    }

    private record ToggleSpec(
            String label,
            String desc,
            Supplier<Boolean> getter,
            Runnable toggler
    ) {
    }

    private Tab activeTab = Tab.SCHEMATIC;
    private List<Path> schematicFiles = new ArrayList<>();
    private int fileScroll = 0;
    private int printerScroll = 0;
    private int keyScroll = 0;

    private KeybindAction listeningAction = null;
    private int draggingSliderIndex = -1;
    private String statusBanner = "";
    private long statusBannerUntil = 0L;

    private final List<SliderSpec> sliders = new ArrayList<>();
    private final List<ToggleSpec> toggles = new ArrayList<>();

    // Cached layout coordinates
    private int panelX, panelY, panelW, panelH;
    private int headerH = 30;
    private int sidebarW = 104;
    private int contentX, contentY, contentW, contentH;

    public MonoMenuScreen() {
        super(Text.literal("MonoPrinter"));
    }

    @Override
    protected void init() {
        super.init();
        refreshFileList();
        buildPrinterSpecs();
        computeLayout();
    }

    private void computeLayout() {
        panelW = Math.min(476, this.width - 20);
        panelH = Math.min(312, this.height - 20);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        contentX = panelX + sidebarW + 10;
        contentY = panelY + headerH + 8;
        contentW = panelW - sidebarW - 20;
        contentH = panelH - headerH - 16;
    }

    private void refreshFileList() {
        Path dir = MonoPrinterClient.getSchematicsDir();
        schematicFiles = SchematicLoader.listSchematicFiles(dir);
        fileScroll = Math.max(0, Math.min(fileScroll, Math.max(0, schematicFiles.size() - 6)));
    }

    private void setBanner(String msg) {
        this.statusBanner = msg;
        this.statusBannerUntil = System.currentTimeMillis() + 3500L;
    }

    private void buildPrinterSpecs() {
        MonoConfig c = MonoPrinterClient.getConfig();
        sliders.clear();
        toggles.clear();

        sliders.add(new SliderSpec(
                "Tầm đặt (Range)", 1.0, 6.0, 0.25,
                () -> c.range, v -> { c.range = v; save(); },
                v -> String.format("%.2f block", v)
        ));
        sliders.add(new SliderSpec(
                "Độ trễ (Delay)", 0.0, 20.0, 1.0,
                () -> c.placeDelayTicks, v -> { c.placeDelayTicks = (int) Math.round(v); save(); },
                v -> ((int) Math.round(v)) + " tick"
        ));
        sliders.add(new SliderSpec(
                "Tốc độ (Blocks/Tick)", 1.0, 8.0, 1.0,
                () -> c.blocksPerTick, v -> { c.blocksPerTick = (int) Math.round(v); save(); },
                v -> ((int) Math.round(v)) + " / tick"
        ));
        sliders.add(new SliderSpec(
                "Tầm hiện Hologram", 8.0, 96.0, 4.0,
                () -> c.renderDistance, v -> { c.renderDistance = (int) Math.round(v); save(); },
                v -> ((int) Math.round(v)) + " block"
        ));
        sliders.add(new SliderSpec(
                "Độ mờ Ghost Block", 0.1, 0.9, 0.05,
                () -> c.ghostAlpha, v -> { c.ghostAlpha = (float) v; save(); },
                v -> Math.round(v * 100) + "%"
        ));

        toggles.add(new ToggleSpec(
                "Easy Place (Vanilla 0% Flag)",
                "Giữ chuột phải đặt chuẩn Vanilla, tự đổi Hotbar & chống flag",
                () -> c.easyPlace, () -> { c.easyPlace = !c.easyPlace; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Khóa hướng block (Lock Dir)",
                "Chặn đặt ngược Piston, Observer, Stairs, Slab, Hopper...",
                () -> c.lockOrientation, () -> { c.lockOrientation = !c.lockOrientation; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Strict Multiplayer (Auto)",
                "Khi tắt Easy Place: Mixin xoay ẩn 1 gói/tick + GCD + Raycast",
                () -> c.strictAntiCheat, () -> { c.strictAntiCheat = !c.strictAntiCheat; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Tự xoay hướng (Auto Rotate)",
                "Tự xoay yaw/pitch đúng hướng cầu thang, piston, observer...",
                () -> c.autoRotate, () -> { c.autoRotate = !c.autoRotate; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Xoay ẩn (Silent Rotate)",
                "Gửi gói tin xoay mà không làm giật màn hình",
                () -> c.silentRotate, () -> { c.silentRotate = !c.silentRotate; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Tự đổi block (Auto Switch)",
                "Tự chọn block trong hotbar và lấy từ túi đồ",
                () -> c.autoSwitch, () -> { c.autoSwitch = !c.autoSwitch; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Tự lấy Creative",
                "Tự lấy block vào hotbar khi ở chế độ Creative",
                () -> c.creativeRefill, () -> { c.creativeRefill = !c.creativeRefill; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Đặt trên không (Air Place)",
                "Đặt block không cần mặt tựa (cho server cho phép)",
                () -> c.airPlace, () -> { c.airPlace = !c.airPlace; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Kiểm tra mặt tựa (Strict)",
                "Chỉ đặt vào mặt nhìn thấy để tránh lỗi anti-cheat",
                () -> c.strictDirection, () -> { c.strictDirection = !c.strictDirection; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Tự chỉnh trạng thái (Fix)",
                "Tự bấm chỉnh delay repeater, comparator, trapdoor",
                () -> c.fixBlockStates, () -> { c.fixBlockStates = !c.fixBlockStates; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Hiện Hologram Ghost",
                "Vẽ mô hình block trong suốt + khung viền trắng",
                () -> c.renderHologram, () -> { c.renderHologram = !c.renderHologram; save(); }
        ));
        toggles.add(new ToggleSpec(
                "Hiện HUD góc màn hình",
                "Thanh trạng thái đen trắng ở góc trên bên trái",
                () -> c.showHud, () -> { c.showHud = !c.showHud; save(); }
        ));
    }

    private void save() {
        MonoPrinterClient.saveConfig();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Pure monochrome dim backdrop (avoids vanilla blur issues and matches B&W theme)
        context.fill(0, 0, this.width, this.height, BACKDROP);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        computeLayout();
        this.renderBackground(context, mouseX, mouseY, delta);

        // Main panel & outer 1px white border
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, PANEL_BG);
        context.drawBorder(panelX, panelY, panelW, panelH, BORDER_WHITE);

        // Header bar
        renderHeader(context, mouseX, mouseY);

        // Left sidebar
        renderSidebar(context, mouseX, mouseY);

        // Content area by active tab
        switch (activeTab) {
            case SCHEMATIC -> renderSchematicTab(context, mouseX, mouseY);
            case PRINTER -> renderPrinterTab(context, mouseX, mouseY);
            case KEYBINDS -> renderKeybindsTab(context, mouseX, mouseY);
        }

        // Transient bottom status banner inside panel
        if (!statusBanner.isEmpty() && System.currentTimeMillis() < statusBannerUntil) {
            int bw = Math.min(contentW, textRenderer.getWidth(statusBanner) + 16);
            int bx = contentX + (contentW - bw) / 2;
            int by = panelY + panelH - 22;
            context.fill(bx, by, bx + bw, by + 16, WHITE);
            drawCenteredSharp(context, statusBanner, bx + bw / 2, by + 4, BLACK);
        }
    }

    private void renderHeader(DrawContext context, int mouseX, int mouseY) {
        MonoConfig config = MonoPrinterClient.getConfig();
        context.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + headerH, 0xFF060606);
        context.fill(panelX + 1, panelY + headerH, panelX + panelW - 1, panelY + headerH + 1, BORDER_WHITE);

        // Monochrome square glyph + title
        context.fill(panelX + 10, panelY + 10, panelX + 18, panelY + 18, WHITE);
        context.fill(panelX + 12, panelY + 12, panelX + 16, panelY + 16, BLACK);
        context.drawText(textRenderer, "MONO PRINTER", panelX + 24, panelY + 11, WHITE, false);
        context.drawText(textRenderer, "1.21.4", panelX + 106, panelY + 11, TEXT_DIM, false);

        // Header Master Printer Toggle Pill
        int toggleW = 94;
        int toggleH = 18;
        int toggleX = panelX + panelW - toggleW - 32;
        int toggleY = panelY + 6;
        boolean hoverToggle = inRect(mouseX, mouseY, toggleX, toggleY, toggleW, toggleH);
        drawMonoToggleButton(
                context,
                toggleX, toggleY, toggleW, toggleH,
                config.printerEnabled ? "PRINTER: ON" : "PRINTER: OFF",
                config.printerEnabled,
                hoverToggle
        );

        // Close [X] button
        int closeX = panelX + panelW - 24;
        int closeY = panelY + 6;
        boolean hoverClose = inRect(mouseX, mouseY, closeX, closeY, 18, 18);
        drawMonoButton(context, closeX, closeY, 18, 18, "X", hoverClose, false);
    }

    private void renderSidebar(DrawContext context, int mouseX, int mouseY) {
        int sx = panelX + 1;
        int sy = panelY + headerH + 1;
        int sh = panelH - headerH - 2;

        context.fill(sx, sy, sx + sidebarW, sy + sh, SIDEBAR_BG);
        context.fill(sx + sidebarW, sy, sx + sidebarW + 1, sy + sh, BORDER_DIM);

        int tabY = sy + 10;
        for (Tab tab : Tab.values()) {
            boolean active = tab == activeTab;
            boolean hovered = inRect(mouseX, mouseY, sx + 8, tabY, sidebarW - 16, 24);
            if (active) {
                context.fill(sx + 8, tabY, sx + sidebarW - 8, tabY + 24, WHITE);
                context.drawText(textRenderer, tab.label, sx + 16, tabY + 8, BLACK, false);
            } else {
                context.fill(sx + 8, tabY, sx + sidebarW - 8, tabY + 24, hovered ? CARD_HOVER : CARD_BG);
                context.drawBorder(sx + 8, tabY, sidebarW - 16, 24, hovered ? BORDER_WHITE : BORDER_DIM);
                context.drawText(textRenderer, tab.label, sx + 16, tabY + 8, WHITE, false);
            }
            tabY += 30;
        }

        // Bottom info card inside sidebar
        int cardY = sy + sh - 58;
        context.fill(sx + 8, cardY, sx + sidebarW - 8, sy + sh - 8, CARD_BG);
        context.drawBorder(sx + 8, cardY, sidebarW - 16, 50, BORDER_DIM);

        SchematicPlacement placement = MonoPrinterClient.getPlacement();
        context.drawText(textRenderer, "TRẠNG THÁI", sx + 13, cardY + 6, TEXT_DIM, false);
        if (placement != null) {
            String shortName = textRenderer.trimToWidth(placement.getSchematic().getName(), sidebarW - 26);
            context.drawText(textRenderer, shortName, sx + 13, cardY + 18, WHITE, false);
            context.drawText(textRenderer, placement.getSchematic().getBlockCount() + " block", sx + 13, cardY + 30, TEXT_MUTED, false);
        } else {
            context.drawText(textRenderer, "Chưa tải file", sx + 13, cardY + 20, TEXT_MUTED, false);
        }
        String menuKey = KeybindAction.formatKeyCode(MonoPrinterClient.getConfig().getKeybind(KeybindAction.OPEN_MENU));
        context.drawText(textRenderer, "Menu: " + menuKey, sx + 13, cardY + 39, TEXT_DIM, false);
    }

    private void renderSchematicTab(DrawContext context, int mouseX, int mouseY) {
        // Top action row: Refresh | Open Folder | Unload
        int btnY = contentY;
        int btnH = 20;
        int b1W = 86;
        int b2W = 104;
        int b3W = 76;

        drawMonoButton(context, contentX, btnY, b1W, btnH, "LÀM MỚI", inRect(mouseX, mouseY, contentX, btnY, b1W, btnH), false);
        drawMonoButton(context, contentX + b1W + 6, btnY, b2W, btnH, "MỞ THƯ MỤC", inRect(mouseX, mouseY, contentX + b1W + 6, btnY, b2W, btnH), false);
        drawMonoButton(context, contentX + b1W + b2W + 12, btnY, b3W, btnH, "GỠ BỎ", inRect(mouseX, mouseY, contentX + b1W + b2W + 12, btnY, b3W, btnH), false);

        // File list box
        int listY = btnY + 26;
        int listH = 112;
        context.fill(contentX, listY, contentX + contentW, listY + listH, CARD_BG);
        context.drawBorder(contentX, listY, contentW, listH, BORDER_DIM);

        if (schematicFiles.isEmpty()) {
            drawCenteredSharp(context, "Chưa có file schematic nào!", contentX + contentW / 2, listY + 36, WHITE);
            drawCenteredSharp(context, "Bỏ file .litematic / .schem / .schematic vào:", contentX + contentW / 2, listY + 52, TEXT_MUTED);
            drawCenteredSharp(context, ".minecraft/schematics/", contentX + contentW / 2, listY + 66, WHITE);
        } else {
            Path dir = MonoPrinterClient.getSchematicsDir();
            SchematicPlacement active = MonoPrinterClient.getPlacement();
            Path activePath = active != null ? active.getSchematic().getSourcePath() : null;

            int rowH = 18;
            int visibleRows = (listH - 4) / rowH;
            int maxScroll = Math.max(0, schematicFiles.size() - visibleRows);
            fileScroll = Math.max(0, Math.min(fileScroll, maxScroll));

            for (int i = 0; i < visibleRows; i++) {
                int idx = fileScroll + i;
                if (idx >= schematicFiles.size()) break;

                Path file = schematicFiles.get(idx);
                int ry = listY + 2 + i * rowH;
                boolean isLoaded = file.equals(activePath);
                boolean hovered = inRect(mouseX, mouseY, contentX + 2, ry, contentW - 4, rowH);

                if (isLoaded) {
                    context.fill(contentX + 2, ry, contentX + contentW - 2, ry + rowH - 1, WHITE);
                } else if (hovered) {
                    context.fill(contentX + 2, ry, contentX + contentW - 2, ry + rowH - 1, CARD_HOVER);
                }

                String rel = dir.relativize(file).toString().replace('\\', '/');
                String trimmed = textRenderer.trimToWidth(rel, contentW - 68);
                context.drawText(textRenderer, trimmed, contentX + 8, ry + 5, isLoaded ? BLACK : WHITE, false);

                String tag = isLoaded ? "ĐANG DÙNG" : "TẢI";
                int tagW = textRenderer.getWidth(tag);
                context.drawText(textRenderer, tag, contentX + contentW - tagW - 8, ry + 5, isLoaded ? BLACK : TEXT_MUTED, false);
            }
        }

        // Placement Controls Card
        int ctrlY = listY + listH + 8;
        int ctrlH = contentY + contentH - ctrlY;
        context.fill(contentX, ctrlY, contentX + contentW, ctrlY + ctrlH, CARD_BG);
        context.drawBorder(contentX, ctrlY, contentW, ctrlH, BORDER_DIM);

        SchematicPlacement placement = MonoPrinterClient.getPlacement();
        if (placement == null) {
            drawCenteredSharp(context, "Bấm vào 1 file ở trên để tải & hiện bản vẽ", contentX + contentW / 2, ctrlY + ctrlH / 2 - 4, TEXT_MUTED);
            return;
        }

        // Row 1: Set Here | Rotate | Mirror | Layer Mode
        int r1Y = ctrlY + 8;
        int cw = (contentW - 28) / 4;
        drawMonoButton(context, contentX + 8, r1Y, cw, 20, "ĐẶT TẠI ĐÂY", inRect(mouseX, mouseY, contentX + 8, r1Y, cw, 20), true);
        drawMonoButton(context, contentX + 12 + cw, r1Y, cw, 20, "XOAY: " + placement.getRotationDegrees() + "°", inRect(mouseX, mouseY, contentX + 12 + cw, r1Y, cw, 20), false);
        drawMonoButton(context, contentX + 16 + cw * 2, r1Y, cw, 20, "LẬT: " + placement.getMirrorLabel(), inRect(mouseX, mouseY, contentX + 16 + cw * 2, r1Y, cw, 20), false);
        drawMonoButton(context, contentX + 20 + cw * 3, r1Y, cw, 20, placement.getLayerMode().getLabel(), inRect(mouseX, mouseY, contentX + 20 + cw * 3, r1Y, cw, 20), false);

        // Row 2: Origin X / Y / Z nudge buttons + Layer Y nudge
        int r2Y = r1Y + 26;
        int groupW = (contentW - 28) / 4;
        drawNudgeControl(context, mouseX, mouseY, contentX + 8, r2Y, groupW, "X:" + placement.getOrigin().getX());
        drawNudgeControl(context, mouseX, mouseY, contentX + 12 + groupW, r2Y, groupW, "Y:" + placement.getOrigin().getY());
        drawNudgeControl(context, mouseX, mouseY, contentX + 16 + groupW * 2, r2Y, groupW, "Z:" + placement.getOrigin().getZ());
        drawNudgeControl(context, mouseX, mouseY, contentX + 20 + groupW * 3, r2Y, groupW, "L:" + placement.getCurrentLayer());

        // Row 3: Dimensions + live stats
        int r3Y = r2Y + 26;
        SchematicPlacement.BuildStats stats = placement.computeStats(client != null ? client.world : null);
        String info = String.format("Kích thước: %dx%dx%d  |  Tiến độ: %d/%d (%.1f%%)  |  Sai: %d",
                placement.getSchematic().getSizeX(),
                placement.getSchematic().getSizeY(),
                placement.getSchematic().getSizeZ(),
                stats.placed(), stats.total(), stats.progressPercent(), stats.wrongState());
        context.drawText(textRenderer, textRenderer.trimToWidth(info, contentW - 16), contentX + 8, r3Y, TEXT_MUTED, false);

        // Monochrome progress bar
        int barY = r3Y + 13;
        int barW = contentW - 16;
        context.fill(contentX + 8, barY, contentX + 8 + barW, barY + 5, 0xFF282828);
        int fillW = Math.round(barW * (Math.max(0f, Math.min(100f, stats.progressPercent())) / 100f));
        if (fillW > 0) {
            context.fill(contentX + 8, barY, contentX + 8 + fillW, barY + 5, WHITE);
        }
    }

    private void drawNudgeControl(DrawContext context, int mouseX, int mouseY, int x, int y, int w, String label) {
        int btnW = 16;
        drawMonoButton(context, x, y, btnW, 18, "-", inRect(mouseX, mouseY, x, y, btnW, 18), false);
        context.fill(x + btnW, y, x + w - btnW, y + 18, 0xFF0C0C0C);
        context.drawBorder(x + btnW, y, w - btnW * 2, 18, BORDER_DIM);
        drawCenteredSharp(context, label, x + w / 2, y + 5, WHITE);
        drawMonoButton(context, x + w - btnW, y, btnW, 18, "+", inRect(mouseX, mouseY, x + w - btnW, y, btnW, 18), false);
    }

    private void renderPrinterTab(DrawContext context, int mouseX, int mouseY) {
        int totalItems = sliders.size() + toggles.size();
        int rowH = 26;
        int visibleRows = Math.max(1, contentH / rowH);
        int maxScroll = Math.max(0, totalItems - visibleRows);
        printerScroll = Math.max(0, Math.min(printerScroll, maxScroll));

        for (int i = 0; i < visibleRows; i++) {
            int idx = printerScroll + i;
            if (idx >= totalItems) break;

            int ry = contentY + i * rowH;
            context.fill(contentX, ry, contentX + contentW, ry + rowH - 3, CARD_BG);
            context.drawBorder(contentX, ry, contentW, rowH - 3, BORDER_DIM);

            if (idx < sliders.size()) {
                SliderSpec s = sliders.get(idx);
                double val = s.getter().getAsDouble();
                context.drawText(textRenderer, s.label(), contentX + 8, ry + 7, WHITE, false);

                String formatted = s.formatter().apply(val);
                int fw = textRenderer.getWidth(formatted);
                context.drawText(textRenderer, formatted, contentX + contentW - fw - 130, ry + 7, TEXT_MUTED, false);

                int barX = contentX + contentW - 122;
                int barY = ry + 9;
                int barW = 112;
                int barH = 5;
                context.fill(barX, barY, barX + barW, barY + barH, 0xFF2D2D2D);
                double ratio = (val - s.min()) / Math.max(0.0001, (s.max() - s.min()));
                ratio = Math.max(0.0, Math.min(1.0, ratio));
                int knobX = barX + (int) Math.round(ratio * barW);
                context.fill(barX, barY, knobX, barY + barH, WHITE);
                context.fill(knobX - 2, barY - 3, knobX + 2, barY + barH + 3, WHITE);
            } else {
                ToggleSpec t = toggles.get(idx - sliders.size());
                boolean on = t.getter().get();
                context.drawText(textRenderer, t.label(), contentX + 8, ry + 3, WHITE, false);
                context.drawText(textRenderer, textRenderer.trimToWidth(t.desc(), contentW - 76), contentX + 8, ry + 13, TEXT_DIM, false);

                int pillW = 48;
                int pillH = 16;
                int pillX = contentX + contentW - pillW - 8;
                int pillY = ry + 3;
                boolean hover = inRect(mouseX, mouseY, pillX, pillY, pillW, pillH);
                drawMonoToggleButton(context, pillX, pillY, pillW, pillH, on ? "ON" : "OFF", on, hover);
            }
        }

        // Scroll indicator bar if scrollable
        if (maxScroll > 0) {
            int barX = contentX + contentW + 3;
            int barH = contentH;
            int thumbH = Math.max(20, (visibleRows * barH) / totalItems);
            int thumbY = contentY + (int) ((barH - thumbH) * ((double) printerScroll / maxScroll));
            context.fill(barX, contentY, barX + 3, contentY + barH, 0xFF222222);
            context.fill(barX, thumbY, barX + 3, thumbY + thumbH, WHITE);
        }
    }

    private void renderKeybindsTab(DrawContext context, int mouseX, int mouseY) {
        MonoConfig config = MonoPrinterClient.getConfig();

        // Instruction banner
        context.fill(contentX, contentY, contentX + contentW, contentY + 22, CARD_BG);
        context.drawBorder(contentX, contentY, contentW, 22, BORDER_DIM);
        String hint = listeningAction != null
                ? ">> NHẤN 1 PHÍM BẤT KỲ HOẶC CHUỘT ĐỂ GÁN (ESC ĐỂ HỦY) <<"
                : "Bấm vào ô phím để đặt key mới. Bấm [X] để xóa key.";
        drawCenteredSharp(context, hint, contentX + contentW / 2, contentY + 7,
                listeningAction != null ? WHITE : TEXT_MUTED);

        KeybindAction[] actions = KeybindAction.values();
        int listY = contentY + 28;
        int listH = contentH - 56;
        int rowH = 24;
        int visibleRows = Math.max(1, listH / rowH);
        int maxScroll = Math.max(0, actions.length - visibleRows);
        keyScroll = Math.max(0, Math.min(keyScroll, maxScroll));

        for (int i = 0; i < visibleRows; i++) {
            int idx = keyScroll + i;
            if (idx >= actions.length) break;

            KeybindAction action = actions[idx];
            int ry = listY + i * rowH;
            boolean isListening = action == listeningAction;

            context.fill(contentX, ry, contentX + contentW, ry + rowH - 3, isListening ? 0xFF1F1F1F : CARD_BG);
            context.drawBorder(contentX, ry, contentW, rowH - 3, isListening ? BORDER_WHITE : BORDER_DIM);

            context.drawText(textRenderer, action.getLabel(), contentX + 8, ry + 7, WHITE, false);

            // Key bind button
            int keyBtnW = 92;
            int clearW = 18;
            int clearX = contentX + contentW - clearW - 6;
            int keyBtnX = clearX - keyBtnW - 4;
            int btnY = ry + 3;
            int btnH = 15;

            String keyText = isListening ? "[ NHẤN PHÍM... ]" : KeybindAction.formatKeyCode(config.getKeybind(action));
            boolean hoverKey = inRect(mouseX, mouseY, keyBtnX, btnY, keyBtnW, btnH);
            drawMonoToggleButton(context, keyBtnX, btnY, keyBtnW, btnH, keyText, isListening, hoverKey);

            boolean hoverClear = inRect(mouseX, mouseY, clearX, btnY, clearW, btnH);
            drawMonoButton(context, clearX, btnY, clearW, btnH, "X", hoverClear, false);
        }

        // Bottom Reset Defaults button
        int footerY = contentY + contentH - 22;
        int resetW = 132;
        drawMonoButton(
                context,
                contentX + contentW - resetW,
                footerY,
                resetW,
                20,
                "ĐẶT LẠI MẶC ĐỊNH",
                inRect(mouseX, mouseY, contentX + contentW - resetW, footerY, resetW, 20),
                false
        );
        context.drawText(textRenderer, "Tự lưu vào config/monoprinter.json", contentX + 4, footerY + 6, TEXT_DIM, false);
    }

    private void drawCenteredSharp(DrawContext context, String text, int centerX, int y, int color) {
        int w = textRenderer.getWidth(text);
        context.drawText(textRenderer, text, centerX - w / 2, y, color, false);
    }

    private void drawMonoButton(DrawContext context, int x, int y, int w, int h, String label, boolean hovered, boolean primary) {
        if (primary) {
            context.fill(x, y, x + w, y + h, hovered ? 0xFFE2E2E2 : WHITE);
            context.drawBorder(x, y, w, h, WHITE);
            drawCenteredSharp(context, label, x + w / 2, y + (h - 8) / 2, BLACK);
        } else {
            context.fill(x, y, x + w, y + h, hovered ? CARD_HOVER : 0xFF0F0F0F);
            context.drawBorder(x, y, w, h, hovered ? BORDER_WHITE : BORDER_DIM);
            drawCenteredSharp(context, label, x + w / 2, y + (h - 8) / 2, WHITE);
        }
    }

    private void drawMonoToggleButton(DrawContext context, int x, int y, int w, int h, String label, boolean active, boolean hovered) {
        if (active) {
            context.fill(x, y, x + w, y + h, hovered ? 0xFFE5E5E5 : WHITE);
            context.drawBorder(x, y, w, h, WHITE);
            drawCenteredSharp(context, label, x + w / 2, y + (h - 8) / 2, BLACK);
        } else {
            context.fill(x, y, x + w, y + h, hovered ? CARD_HOVER : 0xFF0D0D0D);
            context.drawBorder(x, y, w, h, hovered ? BORDER_WHITE : BORDER_DIM);
            drawCenteredSharp(context, label, x + w / 2, y + (h - 8) / 2, WHITE);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // If listening for a keybind, capture non-left mouse buttons (or side buttons) immediately
        if (listeningAction != null) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                MonoPrinterClient.getConfig().setKeybind(listeningAction, KeybindAction.encodeMouseButton(button));
                save();
                MonoPrinterClient.getKeybindManager().suppressBriefly();
                setBanner("Đã gán " + listeningAction.getLabel() + " -> " + KeybindAction.formatKeyCode(KeybindAction.encodeMouseButton(button)));
                listeningAction = null;
                return true;
            }
        }

        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        int mx = (int) mouseX;
        int my = (int) mouseY;

        // Header Master Printer Toggle
        int toggleW = 94;
        int toggleX = panelX + panelW - toggleW - 32;
        if (inRect(mx, my, toggleX, panelY + 6, toggleW, 18)) {
            MonoPrinterClient.togglePrinter();
            return true;
        }

        // Header Close Button
        if (inRect(mx, my, panelX + panelW - 24, panelY + 6, 18, 18)) {
            this.close();
            return true;
        }

        // Sidebar tabs
        int sx = panelX + 1;
        int tabY = panelY + headerH + 11;
        for (Tab tab : Tab.values()) {
            if (inRect(mx, my, sx + 8, tabY, sidebarW - 16, 24)) {
                activeTab = tab;
                listeningAction = null;
                draggingSliderIndex = -1;
                if (tab == Tab.SCHEMATIC) {
                    refreshFileList();
                }
                return true;
            }
            tabY += 30;
        }

        return switch (activeTab) {
            case SCHEMATIC -> handleSchematicClick(mx, my);
            case PRINTER -> handlePrinterClick(mx, my);
            case KEYBINDS -> handleKeybindsClick(mx, my);
        };
    }

    private boolean handleSchematicClick(int mx, int my) {
        int btnY = contentY;
        int b1W = 86, b2W = 104, b3W = 76;

        // Refresh
        if (inRect(mx, my, contentX, btnY, b1W, 20)) {
            refreshFileList();
            setBanner("Đã làm mới danh sách (" + schematicFiles.size() + " file)");
            return true;
        }
        // Open Folder
        if (inRect(mx, my, contentX + b1W + 6, btnY, b2W, 20)) {
            Util.getOperatingSystem().open(MonoPrinterClient.getSchematicsDir().toFile());
            setBanner("Đã mở thư mục schematics");
            return true;
        }
        // Unload
        if (inRect(mx, my, contentX + b1W + b2W + 12, btnY, b3W, 20)) {
            MonoPrinterClient.unloadSchematic();
            setBanner("Đã gỡ bỏ schematic");
            return true;
        }

        // File list selection
        int listY = btnY + 26;
        int listH = 112;
        if (inRect(mx, my, contentX, listY, contentW, listH) && !schematicFiles.isEmpty()) {
            int rowH = 18;
            int rowIndex = (my - (listY + 2)) / rowH;
            int fileIdx = fileScroll + rowIndex;
            if (rowIndex >= 0 && fileIdx >= 0 && fileIdx < schematicFiles.size()) {
                Path selected = schematicFiles.get(fileIdx);
                String err = MonoPrinterClient.loadSchematicFile(selected);
                if (err == null) {
                    setBanner("Đã tải: " + selected.getFileName());
                } else {
                    setBanner("Lỗi: " + err);
                }
                return true;
            }
        }

        // Placement controls
        SchematicPlacement placement = MonoPrinterClient.getPlacement();
        if (placement == null) {
            return false;
        }

        int ctrlY = listY + listH + 8;
        int r1Y = ctrlY + 8;
        int cw = (contentW - 28) / 4;

        if (inRect(mx, my, contentX + 8, r1Y, cw, 20)) {
            MonoPrinterClient.setOriginAtPlayer();
            setBanner("Đã đặt vị trí schematic tại chân bạn");
            return true;
        }
        if (inRect(mx, my, contentX + 12 + cw, r1Y, cw, 20)) {
            placement.rotateClockwise();
            setBanner("Đã xoay " + placement.getRotationDegrees() + "°");
            return true;
        }
        if (inRect(mx, my, contentX + 16 + cw * 2, r1Y, cw, 20)) {
            placement.cycleMirror();
            setBanner("Chế độ lật: " + placement.getMirrorLabel());
            return true;
        }
        if (inRect(mx, my, contentX + 20 + cw * 3, r1Y, cw, 20)) {
            placement.cycleLayerMode();
            setBanner("Chế độ tầng: " + placement.getLayerMode().getLabel());
            return true;
        }

        // Nudge X, Y, Z, Layer
        int r2Y = r1Y + 26;
        int groupW = (contentW - 28) / 4;
        if (checkNudgeClick(mx, my, contentX + 8, r2Y, groupW, () -> placement.nudge(-1, 0, 0), () -> placement.nudge(1, 0, 0))) return true;
        if (checkNudgeClick(mx, my, contentX + 12 + groupW, r2Y, groupW, () -> placement.nudge(0, -1, 0), () -> placement.nudge(0, 1, 0))) return true;
        if (checkNudgeClick(mx, my, contentX + 16 + groupW * 2, r2Y, groupW, () -> placement.nudge(0, 0, -1), () -> placement.nudge(0, 0, 1))) return true;
        if (checkNudgeClick(mx, my, contentX + 20 + groupW * 3, r2Y, groupW, () -> placement.stepLayer(-1), () -> placement.stepLayer(1))) return true;

        return false;
    }

    private boolean checkNudgeClick(int mx, int my, int x, int y, int w, Runnable onMinus, Runnable onPlus) {
        int btnW = 16;
        if (inRect(mx, my, x, y, btnW, 18)) {
            onMinus.run();
            return true;
        }
        if (inRect(mx, my, x + w - btnW, y, btnW, 18)) {
            onPlus.run();
            return true;
        }
        return false;
    }

    private boolean handlePrinterClick(int mx, int my) {
        int totalItems = sliders.size() + toggles.size();
        int rowH = 26;
        int visibleRows = Math.max(1, contentH / rowH);

        for (int i = 0; i < visibleRows; i++) {
            int idx = printerScroll + i;
            if (idx >= totalItems) break;
            int ry = contentY + i * rowH;

            if (idx < sliders.size()) {
                int barX = contentX + contentW - 122;
                int barW = 112;
                if (inRect(mx, my, barX - 4, ry, barW + 8, rowH - 3)) {
                    draggingSliderIndex = idx;
                    updateSliderValue(idx, mx);
                    return true;
                }
            } else {
                if (inRect(mx, my, contentX, ry, contentW, rowH - 3)) {
                    toggles.get(idx - sliders.size()).toggler().run();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleKeybindsClick(int mx, int my) {
        KeybindAction[] actions = KeybindAction.values();
        int listY = contentY + 28;
        int listH = contentH - 56;
        int rowH = 24;
        int visibleRows = Math.max(1, listH / rowH);

        for (int i = 0; i < visibleRows; i++) {
            int idx = keyScroll + i;
            if (idx >= actions.length) break;

            KeybindAction action = actions[idx];
            int ry = listY + i * rowH;
            int keyBtnW = 92;
            int clearW = 18;
            int clearX = contentX + contentW - clearW - 6;
            int keyBtnX = clearX - keyBtnW - 4;
            int btnY = ry + 3;
            int btnH = 15;

            if (inRect(mx, my, keyBtnX, btnY, keyBtnW, btnH)) {
                listeningAction = (listeningAction == action) ? null : action;
                return true;
            }
            if (inRect(mx, my, clearX, btnY, clearW, btnH)) {
                MonoPrinterClient.getConfig().setKeybind(action, KeybindAction.UNBOUND);
                save();
                if (listeningAction == action) {
                    listeningAction = null;
                }
                setBanner("Đã xóa phím cho " + action.getLabel());
                return true;
            }
        }

        // Reset defaults button
        int footerY = contentY + contentH - 22;
        int resetW = 132;
        if (inRect(mx, my, contentX + contentW - resetW, footerY, resetW, 20)) {
            MonoPrinterClient.getConfig().resetKeybinds();
            save();
            listeningAction = null;
            setBanner("Đã đặt lại toàn bộ phím mặc định");
            return true;
        }

        // Clicked elsewhere -> cancel listening
        listeningAction = null;
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingSliderIndex >= 0 && draggingSliderIndex < sliders.size() && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateSliderValue(draggingSliderIndex, (int) mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingSliderIndex = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateSliderValue(int sliderIndex, int mx) {
        SliderSpec s = sliders.get(sliderIndex);
        int barX = contentX + contentW - 122;
        int barW = 112;
        double ratio = Math.max(0.0, Math.min(1.0, (double) (mx - barX) / barW));
        double raw = s.min() + ratio * (s.max() - s.min());
        double stepped = Math.round(raw / s.step()) * s.step();
        double clamped = Math.max(s.min(), Math.min(s.max(), stepped));
        s.setter().accept(clamped);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int dir = verticalAmount > 0 ? -1 : 1;
        switch (activeTab) {
            case SCHEMATIC -> fileScroll = Math.max(0, fileScroll + dir);
            case PRINTER -> printerScroll = Math.max(0, printerScroll + dir);
            case KEYBINDS -> keyScroll = Math.max(0, keyScroll + dir);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listeningAction != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                listeningAction = null;
                setBanner("Đã hủy đặt phím");
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                MonoPrinterClient.getConfig().setKeybind(listeningAction, KeybindAction.UNBOUND);
                save();
                setBanner("Đã xóa phím cho " + listeningAction.getLabel());
                listeningAction = null;
                MonoPrinterClient.getKeybindManager().suppressBriefly();
                return true;
            }
            if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
                MonoPrinterClient.getConfig().setKeybind(listeningAction, keyCode);
                save();
                setBanner("Đã gán " + listeningAction.getLabel() + " -> " + KeybindAction.formatKeyCode(keyCode));
                listeningAction = null;
                MonoPrinterClient.getKeybindManager().suppressBriefly();
                return true;
            }
        }

        // Pressing the menu key again closes the menu cleanly
        int menuKey = MonoPrinterClient.getConfig().getKeybind(KeybindAction.OPEN_MENU);
        if (keyCode != KeybindAction.UNBOUND && keyCode == menuKey) {
            MonoPrinterClient.getKeybindManager().suppressBriefly();
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static boolean inRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
