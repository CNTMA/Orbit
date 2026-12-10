package dev.orbitvisual.gui;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

interface ModuleSettings {
    float height();
    default ColorSetting color() { return null; }
    default void advance(float seconds) {}
    void draw(OrbitGraphics g, float x, float y, float mouseX, float mouseY);
    boolean click(float x, float y, boolean select);
    default boolean drag(float x, float y) { return false; }
    default boolean release() { return false; }
    default void blur() {}
    default boolean keyPressed(KeyEvent event) { return false; }
    default boolean charTyped(CharacterEvent event) { return color() != null && color().charTyped(event); }
    default boolean capturesInput() { return color() != null && color().capturesInput(); }
}
