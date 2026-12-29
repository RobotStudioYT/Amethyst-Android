package dev.ruby.replay.mixin;

import dev.ruby.replay.Recorder;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "channelActive", at = @At("TAIL"))
    private void rubyStart(ChannelHandlerContext context, CallbackInfo info) {
        // Singleplayer connections have no "splitter": nothing is serialised there
        if (((Connection) (Object) this).getReceiving() == PacketFlow.CLIENTBOUND && (context.pipeline().get("splitter") != null
                || context.channel() instanceof io.netty.channel.local.LocalChannel)
                && !(context.channel() instanceof io.netty.channel.embedded.EmbeddedChannel)) {
            Recorder.start(context.channel());
        }
    }

    @org.spongepowered.asm.mixin.Shadow
    private io.netty.channel.Channel channel;

    @Inject(method = "setupInboundProtocol", at = @At("HEAD"))
    private void rubyProtocol(net.minecraft.network.ProtocolInfo<?> protocol, net.minecraft.network.PacketListener listener, CallbackInfo info) {
        Recorder.protocol(channel, protocol);
    }

    @Inject(method = "channelInactive", at = @At("HEAD"))
    private void rubyStop(ChannelHandlerContext context, CallbackInfo info) {
        Recorder.stop(context.channel());
    }
}
