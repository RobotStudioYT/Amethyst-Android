package dev.ruby.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** The ruby button with a camera, painted over a plain button. */
public final class Style {
    public static void button(GuiGraphics graphics, int x, int y, int w, int h, String label) {
        graphics.fill(x, y, x + w, y + h, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFE0184A);
        int top = y + h / 2 - 4;
        graphics.fill(x + 6, top, x + 16, top + 8, 0xFFFFFFFF);
        graphics.fill(x + 16, top + 2, x + 18, top + 6, 0xFFFFFFFF);
        graphics.fill(x + 18, top + 1, x + 20, top + 7, 0xFFFFFFFF);
        graphics.fill(x + 9, top + 2, x + 13, top + 6, 0xFF9E1233);
        graphics.drawString(Minecraft.getInstance().font, label, x + 25, y + h / 2 - 4, 0xFFFFFFFF);
    }
}
