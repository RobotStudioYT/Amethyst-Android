package dev.ruby.replay;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.util.Mth;
import java.nio.ByteBuffer;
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
import java.util.zip.GZIPOutputStream;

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
    private static File source;
    private static Screen back;
    private static boolean paused, hidden, exporting, waitingForApp, announced;
    private static float speed = 1;
    private static boolean voicing;
    private static int voiceExpected;
    private static int cutFrom = -1, restartAt = -1, wait, sample;
    private static List<Entry> samples = new ArrayList<>();
    private static float[] cursor;
    private static final List<int[]> cuts = new ArrayList<>();

    static void start(Minecraft game, File file, Screen parent) {
        if (Recorder.available()) Recorder.finish(); // a recording still open has an unfinished voice file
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
        if (!file.equals(source)) {
            cutFrom = -1;
        }
        source = file;
        back = parent;
        paused = false;
        hidden = exporting;
        loadCuts();
        entries = list;
        samples = list.stream().filter(e -> e.type == 1).toList();
        sample = 0;
        cursor = null;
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
        if (restartAt >= 0 && entries == null && --wait <= 0) {
            start(game, source, back);
            time = restartAt;
            restartAt = -1;
        }
        if (entries == null) return;
        // The app is now capturing the screen: play once from the beginning
        if (new File(game.gameDirectory, "ruby-export-started").delete()) {
            exporting = true;
            waitingForApp = true;
            announced = false;
            restartAt = 0;
            wait = 10;
            exit();
            return;
        }
        channel.runPendingTasks();
        channel.outboundMessages().clear(); // nobody is listening
        if (!channel.isOpen() || (ticks > 0 && game.level == null)) {
            stop();
            return;
        }
        if (!paused && !waitingForApp) time = game.level == null ? time + 50 : Math.max(time, Math.min(time + (int) (50 * speed), total()));
        for (int[] cut : cuts) if (game.level != null && time >= cut[0] && time < cut[1]) time = cut[1];
        // Before the world exists, packets go in as fast as the client accepts them
        int before = next;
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
            } else if (e.type == 5) {
                ByteBuffer b = ByteBuffer.wrap(e.data);
                cursor = new float[]{b.getFloat(), b.getFloat()};
            } else if (e.type == 4) {
                live = e.data[0] == 1;
            } else {
                screen = e.data;
            }
            next++;
        }
        LocalPlayer player = game.player;
        // Catching up after a jump would play every recorded sound at once
        if (next - before > 150 || ticks < 20) game.getSoundManager().stop();
        if (game.level == null || player == null || pose == null) return;
        ticks++;
        if (game.screen == null && !hidden && ticks > 20) game.setScreen(new EditorScreen());
        // The viewer is the recorded player: first person, with the game's own HUD
        try {
            if (inventory != null) readInventory(game);
            if (screen != null) readScreen(game);
        } catch (Exception e) {
            LoggerFactory.getLogger("RubyReplay").error("Could not show the recorded inventory", e);
            inventory = screen = null;
        }
        pose = poseAt(time);
        if (pose == null) return;
        double[] from = last == null ? pose : last;
        place(player, from);
        player.setOldPosAndRot();
        place(player, pose);
        player.setDeltaMovement(Vec3.ZERO);
        player.calculateEntityAnimation(false);
        last = pose;
        player.getInventory().setSelectedSlot(selected);
        game.options.setCameraType(CameraType.values()[camera]);
        boolean swinging = (flags & 1) != 0;
        if (swinging && !swung) player.swing(InteractionHand.MAIN_HAND);
        swung = swinging;
        voice(!paused && !waitingForApp && !exporting && speed == 1 && time < total());
        if (waitingForApp) {
            try {
                if (!announced && ticks > 40) announced = new File(game.gameDirectory, "ruby-export-ready").createNewFile();
                if (new File(game.gameDirectory, "ruby-export-go").delete()) waitingForApp = false;
            } catch (IOException ignored) {
            }
        }
        if (exporting && !waitingForApp && ticks > 40 && next >= entries.size() && time >= total()) {
            exporting = false;
            StringBuilder done = new StringBuilder(source.getPath() + ".m4a");
            int kept = 0;
            for (int[] cut : cuts.stream().sorted((a, b) -> a[0] - b[0]).toList()) {
                if (cut[0] > kept) done.append('\n').append(voiceAt(kept)).append(' ').append(voiceAt(cut[0]));
                kept = Math.max(kept, cut[1]);
            }
            done.append('\n').append(voiceAt(kept)).append(' ').append(voiceAt(total()));
            Recorder.command("ruby-export-done", done.toString());
        }
        if (!exporting && next >= entries.size() && ticks < 1000000) {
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
        if (own && !(game.screen instanceof InventoryScreen) && !(game.screen instanceof net.minecraft.client.gui.screens.PauseScreen)) game.setScreen(new InventoryScreen(player));
        boolean creative = title.equals("ruby:creative");
        if (creative && !(game.screen instanceof CreativeModeInventoryScreen))
            game.setScreen(new CreativeModeInventoryScreen(player, player.connection.enabledFeatures(), false));
        boolean container = creative || own || (shown && player.containerMenu != player.inventoryMenu);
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
            AbstractContainerMenu menu = creative ? ((CreativeModeInventoryScreen) game.screen).getMenu() : player.containerMenu;
            if (i < menu.slots.size()) menu.getSlot(i).set(stack);
        }
        player.containerMenu.setCarried(ItemStack.OPTIONAL_STREAM_CODEC.decode(in));
    }

    /** Position in the voice file, which was only recorded while recording was not paused. */
    private static int voiceAt(int at) {
        int sum = 0, since = entries.stream().anyMatch(e -> e.type == 4) ? -1 : 0;
        for (Entry e : entries) {
            if (e.type != 4 || e.time > at) continue;
            if (e.data[0] == 1) since = e.time;
            else if (since >= 0) {
                sum += e.time - since;
                since = -1;
            }
        }
        return since >= 0 ? sum + at - since : sum;
    }

    private static void voice(boolean play) {
        boolean jumped = play && voicing && Math.abs(time - voiceExpected) > 600;
        if (play != voicing || jumped) {
            Recorder.command("ruby-voice", play ? "play\n" + source.getPath() + ".m4a\n" + voiceAt(time) : "stop");
        }
        voicing = play;
        voiceExpected = time + 50;
    }

    private static void stop() {
        if (voicing) Recorder.command("ruby-voice", "stop");
        voicing = false;
        entries = null;
        Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        channel.close();
        channel = null;
    }

    static int time() { return time; }
    static int total() { return entries == null || entries.isEmpty() ? 1 : Math.max(1, entries.get(entries.size() - 1).time); }
    static boolean paused() { return paused; }
    static float speed() { return speed; }
    static int cutFrom() { return cutFrom; }
    static List<int[]> cuts() { return cuts; }
    static void playPause() { paused = !paused; }
    static void nextSpeed() { speed = speed >= 4 ? 0.5f : speed * 2; }
    private static File cutFile() {
        return new File(source.getPath() + ".cuts");
    }

    private static void loadCuts() {
        cuts.clear();
        try {
            for (String line : Files.readAllLines(cutFile().toPath())) {
                String[] part = line.split(" ");
                cuts.add(new int[]{Integer.parseInt(part[0]), Integer.parseInt(part[1])});
            }
        } catch (IOException | RuntimeException none) {
            // no cuts yet
        }
    }

    private static void storeCuts() {
        try {
            Files.write(cutFile().toPath(), cuts.stream().map(c -> c[0] + " " + c[1]).toList());
        } catch (IOException e) {
            say("Could not keep the cut");
        }
    }

    static void undoCut() {
        cutFrom = -1;
        if (!cuts.isEmpty()) cuts.remove(cuts.size() - 1);
        storeCuts();
    }

    static void cutStart() {
        cutFrom = time;
        say("Cut starts at " + time / 1000 + "s. Move forward, then press Cut ]");
    }

    private static void say(String text) {
        if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.displayClientMessage(Component.literal(text), false);
    }

    static void cutEnd() {
        if (cutFrom < 0 || time <= cutFrom) {
            say("Press [ In first, then move forward");
            return;
        }
        say("Part removed");
        cuts.add(new int[]{cutFrom, time});
        cutFrom = -1;
        storeCuts();
    }

    /** Forward jumps in place; going back reloads the world, which cannot run backwards. */
    static void seek(int target) {
        target = Math.max(0, Math.min(target, total()));
        if (target >= time) {
            time = target;
            return;
        }
        restartAt = target;
        wait = 10;
        exit();
    }

    static void exit() {
        if (restartAt < 0) exporting = waitingForApp = false;
        stop();
        Minecraft.getInstance().disconnect(new TitleScreen(), false);
    }

    /** Hides the editor and asks the app to open its MP4 and microphone window. */
    static void export() {
        try {
            new File(Minecraft.getInstance().gameDirectory, "ruby-export").createNewFile();
            hide();
        } catch (IOException e) {
            say("Could not start the export");
        }
    }

    static void hide() {
        hidden = true;
        Minecraft.getInstance().setScreen(null);
    }

    public static boolean editorHidden() {
        return entries != null && hidden;
    }

    public static void unhide() {
        hidden = false;
        Minecraft.getInstance().setScreen(null);
    }

    public static boolean crouching() {
        return entries != null && (flags & 2) != 0;
    }

    /** The recorded mouse pointer, and the item it carries, over an inventory or chest. */
    public static void drawCursor(GuiGraphics graphics) {
        Minecraft game = Minecraft.getInstance();
        if (entries == null || cursor == null || game.player == null) return;
        int x = (int) (cursor[0] * graphics.guiWidth()), y = (int) (cursor[1] * graphics.guiHeight());
        ItemStack carried = game.player.containerMenu.getCarried();
        if (!carried.isEmpty()) graphics.renderItem(carried, x - 8, y - 8);
        for (int row = 0; row < 9; row++) {
            graphics.fill(x, y + row, x + 2 + row * 2 / 3, y + row + 1, 0xFF000000);
            graphics.fill(x + 1, y + row, x + 1 + row * 2 / 3, y + row + 1, 0xFFFFFFFF);
        }
    }

    /** Position between the recorded samples, so movement does not stutter when ticks drift. */
    private static double[] poseAt(int at) {
        if (samples.isEmpty()) return null;
        while (sample + 1 < samples.size() && samples.get(sample + 1).time <= at) sample++;
        double[] a = read(samples.get(sample).data);
        if (sample + 1 >= samples.size()) return a;
        int from = samples.get(sample).time, to = samples.get(sample + 1).time;
        if (to <= from || to - from > 250) return a;
        double[] b = read(samples.get(sample + 1).data);
        double part = Math.max(0, Math.min(1, (at - from) / (double) (to - from)));
        if (Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]) + Math.abs(b[2] - a[2]) > 8) return a; // teleport
        for (int i = 0; i < 5; i++) {
            double step = b[i] - a[i];
            if (i == 3) step = Mth.wrapDegrees(step);
            a[i] += step * part;
        }
        return a;
    }

    private static double[] read(byte[] data) {
        ByteBuffer b = ByteBuffer.wrap(data);
        return new double[]{b.getDouble(), b.getDouble(), b.getDouble(), b.getFloat(), b.getFloat()};
    }

    /** Keeps all world data and marks the cut parts so playback skips them. */
    static boolean save() {
        File copy = new File(source.getParentFile(), source.getName().replace(".rubyreplay", "") + "-cut" + System.currentTimeMillis() % 100000 + ".rubyreplay");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(copy.toPath()))))) {
            out.writeUTF("RUBYREPLAY");
            out.writeInt(1);
            boolean original = entries.stream().noneMatch(e -> e.type == 4), written = false;
            write(out, 0, 4, new byte[]{0});
            for (Entry e : entries) {
                if (e.type == 4) original = e.data[0] == 1;
                boolean show = original && cuts.stream().noneMatch(c -> e.time >= c[0] && e.time < c[1]);
                if (show != written) write(out, e.time, 4, new byte[]{(byte) (show ? 1 : 0)});
                written = show;
                if (e.type != 4) write(out, e.time, e.type, e.data);
            }
            say("Saved a new copy in your replays");
            return true;
        } catch (IOException e) {
            say("Could not save");
            LoggerFactory.getLogger("RubyReplay").error("Could not save the edit", e);
            return false;
        }
    }

    private static void write(DataOutputStream out, int at, int type, byte[] data) throws IOException {
        out.writeInt(at);
        out.writeByte(type);
        out.writeInt(data.length);
        out.write(data);
    }
}
