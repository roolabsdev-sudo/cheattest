package com.example.cheattest;

import net.minecraft.client.MinecraftClient;

public abstract class Module {
    public final String name, category, description;
    public boolean enabled;
    public boolean hasValue;
    public String valueName = "";
    public double value, defaultValue, min, max, step;

    protected Module(String name, String category, String description) {
        this.name = name;
        this.category = category;
        this.description = description;
    }

    public Module withValue(String valueName, double def, double min, double max, double step) {
        this.hasValue = true;
        this.valueName = valueName;
        this.value = def;
        this.defaultValue = def;
        this.min = min;
        this.max = max;
        this.step = step;
        return this;
    }

    public void toggle() {
        enabled = !enabled;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        if (enabled) onEnable(mc); else onDisable(mc);
    }

    public void onEnable(MinecraftClient mc) {}
    public void onDisable(MinecraftClient mc) {}
    public void onTick(MinecraftClient mc) {}
}
