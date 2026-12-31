package dev.ruby.replay;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;

/**
 * File: gzip of "RUBYREPLAY", int version, then records of
 * int milliseconds, byte type, int length, data.
 */
public final class Recorder {
    private static final Logger LOG = LoggerFactory.getLogger("RubyReplay");
    private static final int PACKET = 0, PLAYER = 1, INVENTORY = 2, SCREEN = 3, MARK = 4, CURSOR = 5;

    private static DataOutputStream out;
    private static Channel channel;
    private static Path file;
    private static long began;
    private static byte[] inventory, screen;
    private static boolean used, live;

    public static synchronized void start(Channel connection) {
        close();
        try {
            Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("replays");
            Files.createDirectories(folder);
            String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
            file = folder.resolve(name + ".rubyreplay");
            out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file))));
            out.writeUTF("RUBYREPLAY");
            out.writeInt(1);
        } catch (IOException e) {
            LOG.error("Could not start recording", e);
            close();
            return;
        }
        channel = connection;
        began = System.currentTimeMillis();
        inventory = screen = null;
        used = live = false;
        // Raw packets, after decompression and before decoding
        ChannelInboundHandlerAdapter tap = new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
                if (message instanceof ByteBuf data) write(context.channel(), PACKET, ByteBufUtil.getBytes(data));
                else if (message instanceof BundlePacket<?> bundle) bundle.subPackets().forEach(part -> encode(context.channel(), part));
                else if (message instanceof Packet<?> packet) encode(context.channel(), packet);
                super.channelRead(context, message);
            }
        };
        if (connection.pipeline().get("splitter") != null) connection.pipeline().addAfter("splitter", "ruby_tap", tap);
        else connection.pipeline().addBefore("packet_handler", "ruby_tap", tap);
    }

    private static ProtocolInfo<?> protocol;

    public static void protocol(Channel connection, ProtocolInfo<?> next) {
        if (connection == channel) protocol = next;
    }

    @SuppressWarnings("unchecked")
    private static void encode(Channel from, Packet<?> packet) {
        if (protocol == null) return;
        ByteBuf buffer = Unpooled.buffer();
        try {
            ((StreamCodec<ByteBuf, Packet<?>>) (Object) protocol.codec()).encode(buffer, packet);
            write(from, PACKET, ByteBufUtil.getBytes(buffer));
        } catch (Exception e) {
            LOG.warn("Packet not recorded: {}", packet.type(), e);
        } finally {
            buffer.release();
        }
    }

    public static synchronized void stop(Channel connection) {
        if (connection == channel) close();
    }

    private static synchronized void write(Channel from, int type, byte[] data) {
        if (out == null || from != channel) return;
        try {
            out.writeInt((int) (System.currentTimeMillis() - began));
            out.writeByte(type);
            out.writeInt(data.length);
            out.write(data);
        } catch (IOException e) {
            LOG.error("Recording stopped", e);
            close();
        }
    }

    private static void close() {
        if (used && out != null) command("ruby-mic", "stop");
        if (out != null) {
            try {
                out.close();
                // Server list pings connect too: keep only files where the player got into the world
                if (!used) Files.deleteIfExists(file);
            } catch (IOException e) {
                LOG.error("Could not finish the recording", e);
            }
        }
        out = null;
        channel = null;
    }

    /** A message to the Android app, which owns the microphone and the audio player. */
    static void command(String name, String text) {
        try {
            Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve(name), text);
        } catch (IOException e) {
            LOG.warn("Could not reach the app", e);
        }
    }

    public static void pickMic() {
        command("ruby-mic", "pick");
    }

    /** True while connected to a server with the recorder attached. */
    public static boolean available() {
        return out != null;
    }

    public static String label() {
        return live ? "Pause recording" : used ? "Resume recording" : "START RECORDING";
    }

    /** The world is captured from the start; these marks say which parts the replay shows. */
    public static synchronized void toggle() {
        if (out == null) return;
        live = !live;
        command("ruby-mic", !used ? "start\n" + file + ".m4a" : live ? "resume" : "pause");
        used = true;
        write(channel, MARK, new byte[]{(byte) (live ? 1 : 0)});
    }

    /** Ends the recording and writes the file, without leaving the server. */
    public static synchronized void finish() {
        close();
        Minecraft game = Minecraft.getInstance();
        if (game.player != null) game.player.displayClientMessage(Component.literal("Ruby Replay: saved"), false);
    }

    /** What the server does not send back: own movement, hotbar, inventory and open screens. */
    public static synchronized void tick(Minecraft game) {
        LocalPlayer player = game.player;
        if (out == null || player == null || game.level == null) return;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream data = new DataOutputStream(bytes);
            data.writeDouble(player.getX());
            data.writeDouble(player.getY());
            data.writeDouble(player.getZ());
            data.writeFloat(player.getYRot());
            data.writeFloat(player.getXRot());
            data.writeByte(player.getInventory().getSelectedSlot());
            data.writeByte((player.swinging ? 1 : 0) | (player.isCrouching() ? 2 : 0));
            data.writeByte(game.options.getCameraType().ordinal());
            write(channel, PLAYER, bytes.toByteArray());
            if (game.screen != null) {
                bytes.reset();
                data.writeFloat((float) (game.mouseHandler.xpos() / game.getWindow().getScreenWidth()));
                data.writeFloat((float) (game.mouseHandler.ypos() / game.getWindow().getScreenHeight()));
                write(channel, CURSOR, bytes.toByteArray());
            }

            RegistryFriendlyByteBuf items = new RegistryFriendlyByteBuf(Unpooled.buffer(), game.level.registryAccess());
            int size = player.getInventory().getContainerSize();
            items.writeVarInt(size);
            for (int i = 0; i < size; i++) ItemStack.OPTIONAL_STREAM_CODEC.encode(items, player.getInventory().getItem(i));
            byte[] now = ByteBufUtil.getBytes(items);
            if (!Arrays.equals(now, inventory)) write(channel, INVENTORY, inventory = now);

            items.clear();
            items.writeBoolean(game.screen != null);
            if (game.screen != null) {
                // The creative inventory has its own menu, separate from the player's
                boolean creative = game.screen instanceof CreativeModeInventoryScreen;
                AbstractContainerMenu menu = creative ? ((CreativeModeInventoryScreen) game.screen).getMenu() : player.containerMenu;
                items.writeUtf(creative ? "ruby:creative" : game.screen.getTitle().getString());
                items.writeVarInt(menu.slots.size());
                for (Slot slot : menu.slots) ItemStack.OPTIONAL_STREAM_CODEC.encode(items, slot.getItem());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(items, menu.getCarried());
            }
            now = ByteBufUtil.getBytes(items);
            items.release();
            if (!Arrays.equals(now, screen)) write(channel, SCREEN, screen = now);
        } catch (Exception e) {
            LOG.error("Could not record this tick", e);
        }
    }
}
