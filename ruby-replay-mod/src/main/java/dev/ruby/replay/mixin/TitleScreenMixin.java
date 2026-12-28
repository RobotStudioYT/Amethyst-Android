package dev.ruby.replay.mixin;

import dev.ruby.replay.ReplayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    private TitleScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void rubyButton(CallbackInfo info) {
        addRenderableWidget(Button.builder(Component.literal("Ruby Replays"),
                button -> minecraft.setScreen(new ReplayList(this))).bounds(4, 4, 120, 20).build());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void rubyStyle(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo info) {
        dev.ruby.replay.Style.button(graphics, 4, 4, 120, 20, "Ruby Replays");
    }
}
