package dev.ruby.replay;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Toolbar and clickable timeline along the top, leaving the game's HUD untouched. */
public class EditorScreen extends Screen {
    private static final int PARTS = 50;
    private int column, left, size;

    EditorScreen() {
        super(Component.literal("Ruby Editor"));
    }

    @Override
    protected void init() {
        column = 0;
        size = Math.min(width - 16, 440);
        left = (width - size) / 2;
        tool("\u00ab10s", () -> Player.seek(Player.time() - 10000));
        tool(Player.paused() ? "\u25b6" : "II", Player::playPause);
        tool("10s\u00bb", () -> Player.seek(Player.time() + 10000));
        tool("x" + Player.speed(), Player::nextSpeed);
        tool("[ In", Player::cutStart);
        tool("Cut ]", Player::cutEnd);
        tool("Save", Player::save);
        tool("Hide", Player::hide);
        tool("Exit", Player::exit);
        // Buttons under the timeline drawing: tap anywhere on it to jump there
        for (int i = 0; i < PARTS; i++) {
            int at = i, x = left + size * i / PARTS, w = left + size * (i + 1) / PARTS - x;
            addRenderableWidget(Button.builder(Component.empty(), b -> Player.seek((int) ((long) Player.total() * at / PARTS)))
                    .bounds(x, 30, w, 20).build());
        }
    }

    private void tool(String label, Runnable action) {
        int w = size / 9;
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            action.run();
            if (minecraft.screen == this) rebuildWidgets();
        }).bounds(left + w * column++, 6, w - 2, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(left - 4, 2, left + size + 4, 64, 0xE6141216);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int total = Player.total(), now = Math.min(Player.time(), total);
        graphics.fill(left, 30, left + size, 50, 0xFF1F1B22);
        graphics.fill(left, 34, left + size, 46, 0xFF7A1430);
        graphics.fill(left, 34, x(now), 46, 0xFFE0184A);
        for (int[] cut : Player.cuts()) graphics.fill(x(cut[0]), 34, x(cut[1]), 46, 0xFF4A4A4A);
        for (int second = 0; second * 1000 <= total; second += 5) graphics.fill(x(second * 1000), 30, x(second * 1000) + 1, 33, 0xFF9A949C);
        if (Player.cutFrom() >= 0) graphics.fill(x(Player.cutFrom()), 30, x(Player.cutFrom()) + 2, 50, 0xFFFFD23F);
        graphics.fill(x(now) - 1, 28, x(now) + 1, 50, 0xFFFFFFFF);
        graphics.fill(x(now) - 3, 28, x(now) + 3, 32, 0xFFFF3B3B);
        graphics.drawString(font, clock(now) + " / " + clock(total) + "   cuts: " + Player.cuts().size(), left, 53, 0xFFFFFFFF);
    }

    private int x(int time) {
        return left + (int) ((long) size * time / Player.total());
    }

    private static String clock(int ms) {
        return String.format("%02d:%02d", ms / 60000, ms / 1000 % 60);
    }
}
