package dev.ruby.replay;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

public class ReplayList extends Screen {
    private final Screen parent;
    private int page;

    public ReplayList(Screen parent) {
        super(Component.literal("Ruby Replays"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        File[] files = new File(minecraft.gameDirectory, "replays").listFiles((d, n) -> n.endsWith(".rubyreplay"));
        if (files == null) files = new File[0];
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        int rows = Math.max(1, (height - 70) / 24), pages = Math.max(1, (files.length + rows - 1) / rows);
        page %= pages;
        for (int i = page * rows; i < Math.min(files.length, (page + 1) * rows); i++) {
            File file = files[i];
            String label = file.getName().replace(".rubyreplay", "") + "  (" + file.length() / 1024 + " KB)";
            add(label, width / 2 - 120, 24 + (i - page * rows) * 24, 240, () -> Player.start(minecraft, file, this));
        }
        add("Back", width / 2 - 120, height - 28, 116, () -> minecraft.setScreen(parent));
        add("Next page", width / 2 + 4, height - 28, 116, () -> {
            page++;
            rebuildWidgets();
        });
    }

    private void add(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }
}
