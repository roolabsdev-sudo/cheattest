package com.example.cheattest;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

public class CheatScreen extends Screen {
    private static final String[] CATEGORIES = {"Movement", "Combat", "World", "Player", "Packet", "Visual"};
    private static final int COL_W = 118, ROW_H = 20;

    public CheatScreen() { super(Text.literal("AntiCheat Tester")); }

    private static Text label(Module m) {
        return Text.literal(m.name).formatted(m.enabled ? Formatting.GREEN : Formatting.RED);
    }

    private static Text valueText(Module m) {
        return Text.literal(String.format("%.2f", m.value).replaceAll("\\.?0+$", ""));
    }

    @Override
    protected void init() {
        int startX = (width - COL_W * CATEGORIES.length) / 2 + 2;
        for (int c = 0; c < CATEGORIES.length; c++) {
            int x = startX + c * COL_W;
            int y = 40;
            for (Module m : ModuleManager.MODULES) {
                if (!m.category.equals(CATEGORIES[c])) continue;
                ButtonWidget toggle = ButtonWidget.builder(label(m), b -> {
                    m.toggle();
                    b.setMessage(label(m));
                }).dimensions(x, y, 60, 18).tooltip(Tooltip.of(Text.literal(m.description))).build();
                addDrawableChild(toggle);

                if (m.hasValue) {
                    ButtonWidget val = ButtonWidget.builder(valueText(m), b -> {})
                            .dimensions(x + 74, y, 28, 18)
                            .tooltip(Tooltip.of(Text.literal(m.valueName))).build();
                    val.active = false;
                    addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
                        m.value = Math.max(m.min, Math.round((m.value - m.step) * 1000) / 1000.0);
                        val.setMessage(valueText(m));
                    }).dimensions(x + 62, y, 12, 18).build());
                    addDrawableChild(val);
                    addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
                        m.value = Math.min(m.max, Math.round((m.value + m.step) * 1000) / 1000.0);
                        val.setMessage(valueText(m));
                    }).dimensions(x + 104, y, 12, 18).build());
                }
                y += ROW_H;
            }
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Disable all"), b -> {
            for (Module m : ModuleManager.MODULES) if (m.enabled) m.toggle();
            clearChildren();
            init();
        }).dimensions(width / 2 - 40, height - 28, 80, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Click to toggle - hover for info - Right Shift to close").formatted(Formatting.GRAY),
                width / 2, 22, 0xFFFFFF);
        int startX = (width - COL_W * CATEGORIES.length) / 2 + 2;
        for (int c = 0; c < CATEGORIES.length; c++) {
            ctx.drawTextWithShadow(textRenderer, Text.literal(CATEGORIES[c]).formatted(Formatting.YELLOW),
                    startX + c * COL_W, 32, 0xFFFFFF);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean shouldPause() { return false; }
}
