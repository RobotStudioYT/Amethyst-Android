package dev.ruby.replay.mixin;

import dev.ruby.replay.Recorder;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void rubyTick(CallbackInfo info) {
        Recorder.tick((Minecraft) (Object) this);
        dev.ruby.replay.Player.tick((Minecraft) (Object) this);
    }
}
