package dev.ruby.replay.mixin;

import dev.ruby.replay.Player;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = {"isShiftKeyDown", "isCrouching"}, at = @At("HEAD"), cancellable = true)
    private void rubyCrouch(CallbackInfoReturnable<Boolean> result) {
        if (Player.crouching()) result.setReturnValue(true);
    }
}
