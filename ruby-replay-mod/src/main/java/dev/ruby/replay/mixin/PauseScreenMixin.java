package dev.ruby.replay.mixin;

import dev.ruby.replay.Recorder;
import dev.ruby.replay.Style;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    private PauseScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void rubyButton(CallbackInfo info) {
        if (dev.ruby.replay.Player.editorHidden()) {
            addRenderableWidget(Button.builder(Component.literal("Show editor"), b -> dev.ruby.replay.Player.unhide())
                    .bounds(4, 4, 100, 20).build());
        }
        if (Recorder.available()) {
            addRenderableWidget(Button.builder(Component.literal("Ruby Replay"), button -> Recorder.toggle())
                    .bounds(4, 4, 150, 20).build());
            addRenderableWidget(Button.builder(Component.literal("\ud83c\udfa4 Mic"), button -> Recorder.pickMic())
                    .bounds(158, 4, 56, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Stop and save"), button -> {
                Recorder.finish();
                minecraft.setScreen(null);
            }).bounds(4, 28, 150, 20).build());
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void rubyStyle(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo info) {
        if (Recorder.available()) Style.button(graphics, 4, 4, 150, 20, Recorder.label());
    }
}
