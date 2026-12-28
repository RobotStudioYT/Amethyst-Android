package dev.ruby.replay;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Plays a recording through an in-memory connection, seen through the recorded player’s eyes. */
public final class Player {
    private record Entry(int time, int type, byte[] data) {}

    private static List<Entry> entries;
    private static EmbeddedChannel channel;
    private static int next, time, selected, ticks;
    private static boolean loggedIn;
    private static double[] pose, last;
    private static byte[] inventory, screen;
    private static int flags;
    private static boolean swung, live;
    private static int camera;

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
        pose = last = null;
        inventory = screen = null;
        flags = 0;
        swung = false;
        camera = 0;
        live = list.stream().noneMatch(e -> e.type == 4); // older recordings have no marks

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
        if (!channel.isOpen() || (ticks > 0 && game.level == null)) {
            stop();
            return;
        }
        time += 50;
        // Before the world exists, packets go in as fast as the client accepts them
        for (int fed = 0; next < entries.size() && fed < 2000; fed++) {
            Entry e = entries.get(next);
            if (game.level != null) {
                if (!live) time = Math.max(time, e.time); // skip what was not recorded
                else if (e.time > time) break;
            }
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
                    flags = in.available() > 0 ? in.readByte() : 0; // not in older recordings
                    camera = in.available() > 0 ? in.readByte() : 0;
                } catch (IOException ignored) {
                }
            } else if (e.type == 2) {
                inventory = e.data;
            } else if (e.type == 4) {
                live = e.data[0] == 1;
            } else {
                screen = e.data;
            }
            next++;
        }
        LocalPlayer player = game.player;
        if (game.level == null || player == null || pose == null) return;
        ticks++;
        // The viewer is the recorded player: first person, with the game's own HUD
        try {
            if (inventory != null) readInventory(game);
            if (screen != null) readScreen(game);
        } catch (Exception e) {
            LoggerFactory.getLogger("RubyReplay").error("Could not show the recorded inventory", e);
            inventory = screen = null;
        }
        double[] from = last == null ? pose : last;
        place(player, from);
        player.setOldPosAndRot();
        place(player, pose);
        player.setDeltaMovement(Vec3.ZERO);
        player.calculateEntityAnimation(false);
        last = pose;
        player.getInventory().setSelectedSlot(selected);
        player.setPose((flags & 2) != 0 ? Pose.CROUCHING : Pose.STANDING);
        game.options.setCameraType(CameraType.values()[camera]);
        boolean swinging = (flags & 1) != 0;
        if (swinging && !swung) player.swing(InteractionHand.MAIN_HAND);
        swung = swinging;
        if (next >= entries.size() && ticks < 1000000) {
            ticks = 1000000;
            player.displayClientMessage(Component.literal("Ruby Replay: end of recording"), false);
        }
    }

    private static void place(LocalPlayer player, double[] at) {
        player.setPos(at[0], at[1], at[2]);
        player.setYRot((float) at[3]);
        player.setXRot((float) at[4]);
        player.setYHeadRot((float) at[3]);
        player.setYBodyRot((float) at[3]);
    }

    private static void readInventory(Minecraft game) {
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(inventory), game.level.registryAccess());
        int size = in.readVarInt();
        for (int i = 0; i < size; i++) game.player.getInventory().setItem(i, ItemStack.OPTIONAL_STREAM_CODEC.decode(in));
        inventory = null;
    }

    /** Containers open from the server's own packets; this fills them, opens the inventory and closes both. */
    private static void readScreen(Minecraft game) {
        RegistryFriendlyByteBuf in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(screen), game.level.registryAccess());
        screen = null;
        LocalPlayer player = game.player;
        boolean shown = in.readBoolean();
        String title = shown ? in.readUtf() : "";
        boolean own = shown && title.equals(Component.translatable("container.crafting").getString())
                && player.containerMenu == player.inventoryMenu;
        if (own && !(game.screen instanceof InventoryScreen)) game.setScreen(new InventoryScreen(player));
        boolean container = own || (shown && player.containerMenu != player.inventoryMenu);
        if (!container) {
            if (game.screen instanceof AbstractContainerScreen<?>) {
                game.setScreen(null);
                player.containerMenu = player.inventoryMenu;
            }
            return;
        }
        int size = in.readVarInt();
        for (int i = 0; i < size; i++) {
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(in);
            if (i < player.containerMenu.slots.size()) player.containerMenu.getSlot(i).set(stack);
        }
        player.containerMenu.setCarried(ItemStack.OPTIONAL_STREAM_CODEC.decode(in));
    }

    private static void stop() {
        entries = null;
        Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        channel.close();
        channel = null;
    }
}
