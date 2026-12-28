package dev.ruby.replay;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Plays a recording through an in-memory connection. The viewer is a spectator: a free camera. */
public final class Player {
    private record Entry(int time, int type, byte[] data) {}

    private static List<Entry> entries;
    private static EmbeddedChannel channel;
    private static int next, time, selected, ticks;
    private static boolean loggedIn;
    private static RemotePlayer ghost;
    private static double[] pose;
    private static byte[] inventory, screen;
    private static final ItemStack[] hotbar = new ItemStack[9];
    private static final List<ItemStack> open = new ArrayList<>();
    private static String title;

    static void start(Minecraft game, File file, Screen parent) {
        List<Entry> list = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file.toPath()))))) {
            if (!in.readUTF().equals("RUBYREPLAY") || in.readInt() != 1) return;
            while (true) {
                int at = in.readInt(), type = in.readByte();
                byte[] data = new byte[in.readInt()];
                in.readFully(data);
                list.add(new Entry(at, type, data));
            }
        } catch (EOFException end) {
            // Normal end, or a recording cut short by a crash
        } catch (IOException e) {
            LoggerFactory.getLogger("RubyReplay").error("Could not read " + file, e);
            return;
        }
        entries = list;
        next = time = selected = ticks = 0;
        loggedIn = false;
        ghost = null;
        pose = null;
        inventory = screen = null;
        title = null;
        Arrays.fill(hotbar, ItemStack.EMPTY);
        open.clear();

        Connection connection = new Connection(PacketFlow.CLIENTBOUND);
        channel = new EmbeddedChannel(new ChannelInitializer<Channel>() {
            @Override
            protected void initChannel(Channel c) {
                Connection.configureSerialization(c.pipeline(), PacketFlow.CLIENTBOUND, false, null);
                c.pipeline().addLast("packet_handler", connection);
            }
        });
        connection.initiateServerboundPlayConnection("replay", 25565, new ClientHandshakePacketListenerImpl(
                connection, game, new ServerData("Replay", "replay", ServerData.Type.OTHER), parent,
                false, null, status -> {}, new LevelLoadTracker(), null));
    }

    public static void tick(Minecraft game) {
        if (entries == null) return;
        channel.runPendingTasks();
        channel.outboundMessages().clear(); // nobody is listening
        if (!channel.isOpen() || (ghost != null && game.level == null)) {
            stop();
            return;
        }
        time += 50;
        // Before the world exists, packets go in as fast as the client accepts them
        for (int fed = 0; next < entries.size() && fed < 2000; fed++) {
            Entry e = entries.get(next);
            if (e.time > time && game.level != null) break;
            if (e.type == 0) {
                boolean feed = loggedIn || (e.data.length > 0 && e.data[0] == 2); // login: only "finished"
                if (feed) {
                    loggedIn = true;
                    channel.pipeline().context("splitter").fireChannelRead(Unpooled.wrappedBuffer(e.data));
                    channel.runPendingTasks();
                }
            } else if (e.type == 1) {
                try {
                    DataInputStream in = new DataInputStream(new ByteArrayInputStream(e.data));
                    pose = new double[]{in.readDouble(), in.readDouble(), in.readDouble(), in.readFloat(), in.readFloat()};
                    selected = in.readByte();
                } catch (IOException ignored) {
                }
            } else if (e.type == 2) {
                inventory = e.data;
            } else {
                screen = e.data;
            }
            next++;
        }
        if (game.level == null || game.player == null || game.gameMode == null) return;
        game.gameMode.setLocalMode(GameType.SPECTATOR);
        try {
            if (ghost == null || ghost.level() != game.level || ghost.isRemoved()) {
                ghost = new RemotePlayer(game.level, new GameProfile(UUID.randomUUID(), game.getUser().getName()));
                ghost.setId(-4242);
                game.level.addEntity(ghost);
            }
            if (inventory != null) readInventory(game);
            if (screen != null) readScreen(game);
        } catch (Exception e) {
            LoggerFactory.getLogger("RubyReplay").error("Could not show the recorded player", e);
        }
        if (pose != null) {
            ghost.setOldPosAndRot();
            ghost.setPos(pose[0], pose[1], pose[2]);
            ghost.setYRot((float) pose[3]);
            ghost.setXRot((float) pose[4]);
            ghost.setYHeadRot((float) pose[3]);
            ghost.setYBodyRot((float) pose[3]);
            ghost.getInventory().setSelectedSlot(selected);
            // Put the camera next to the player once
            if (++ticks == 20) game.player.setPos(pose[0], pose[1] + 2, pose[2]);
        }
        if (next >= entries.size() && ticks > 0 && ticks < 1000000) {
            ticks = 1000000;
            game.player.displayClientMessage(Component.literal("Ruby Replay: end of recording"), false);
        }
    }

    private static void readInventory(Minecraft game) {
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(inventory), game.level.registryAccess());
        int size = in.readVarInt();
        for (int i = 0; i < size; i++) {
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(in);
            if (i < 9) {
                hotbar[i] = stack;
                ghost.getInventory().setItem(i, stack);
            }
        }
        inventory = null;
    }

    private static void readScreen(Minecraft game) {
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(screen), game.level.registryAccess());
        open.clear();
        title = null;
        if (in.readBoolean()) {
            title = in.readUtf();
            int size = in.readVarInt();
            for (int i = 0; i < size; i++) open.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(in));
        }
        screen = null;
    }

    private static void stop() {
        entries = null;
        channel.close();
        channel = null;
        ghost = null;
    }

    /** The recorded hotbar, and the recorded screen while one was open. */
    public static void draw(GuiGraphics graphics) {
        Minecraft game = Minecraft.getInstance();
        if (entries == null || ghost == null || game.level == null) return;
        int left = graphics.guiWidth() / 2 - 90, bottom = graphics.guiHeight() - 24;
        for (int i = 0; i < 9; i++) slot(graphics, game, hotbar[i], left + i * 20, bottom, i == selected);
        if (title == null) return;
        int top = 30;
        graphics.drawString(game.font, title, left, top - 12, 0xFFFFFFFF);
        for (int i = 0; i < open.size(); i++) slot(graphics, game, open.get(i), left + i % 9 * 20, top + i / 9 * 20, false);
    }

    private static void slot(GuiGraphics graphics, Minecraft game, ItemStack stack, int x, int y, boolean on) {
        graphics.fill(x, y, x + 19, y + 19, on ? 0xFFE0184A : 0x90000000);
        graphics.renderItem(stack, x + 2, y + 2);
        graphics.renderItemDecorations(game.font, stack, x + 2, y + 2);
    }
}
