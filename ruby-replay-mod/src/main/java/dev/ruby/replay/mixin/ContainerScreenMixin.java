package dev.ruby.replay.mixin;

import dev.ruby.replay.Player;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void rubyCursor(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo info) {
        Player.drawCursor(graphics);
    }
}
