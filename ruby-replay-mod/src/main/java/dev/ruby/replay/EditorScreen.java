package dev.ruby.replay;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The editing bar drawn over the running replay. */
public class EditorScreen extends Screen {
    EditorScreen() {
        super(Component.literal("Ruby Editor"));
    }

    @Override
    protected void init() {
        for (Button button : Player.controls()) addRenderableWidget(button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // the replay stays fully visible
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        Player.timeline(graphics, font, width);
    }
}
