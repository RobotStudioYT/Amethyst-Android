package net.kdt.pojavlaunch.ruby;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.widget.*;

import java.util.*;

/** Asks for quality, frame rate, microphone and destination, then records the screen to MP4. */
public final class VideoExport {
    private static final int FILE = 7301, SCREEN = 7302;
    private static Intent options;
    private static boolean replay;
    public static java.io.File folder;

    /** The replay reached its end: save the file and make a sound. */
    public static void finish(Activity a, java.io.File done) {
        java.util.List<String> lines = null;
        try {
            lines = java.nio.file.Files.readAllLines(done.toPath());
        } catch (java.io.IOException ignored) {
        }
        done.delete();
        ((net.kdt.pojavlaunch.MainActivity) a).rubyControls(true);
        if (!VideoService.running) return;
        a.stopService(new Intent(a, VideoService.class));
        android.net.Uri video = options.getParcelableExtra("uri");
        java.util.List<String> voice = lines;
        // Wait for the recorder to close the video
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                () -> Voice.addTo(a.getApplicationContext(), video, voice), 2000);
        android.media.Ringtone tone = android.media.RingtoneManager.getRingtone(a,
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION));
        if (tone != null) tone.play();
        Toast.makeText(a, "Export finished", Toast.LENGTH_LONG).show();
    }

    public static void toggle(Activity a) {
        toggle(a, false);
    }

    public static void toggle(Activity a, boolean fromReplay) {
        replay = fromReplay;
        if (VideoService.running) {
            ((net.kdt.pojavlaunch.MainActivity) a).rubyControls(true);
            a.stopService(new Intent(a, VideoService.class));
            Toast.makeText(a, "Video saved", Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        Spinner quality = spinner(a, box, "Quality", Arrays.asList("720p", "1080p", "480p"));
        Spinner fps = spinner(a, box, "FPS", Arrays.asList("30", "60"));
        List<String> names = new ArrayList<>(Collections.singletonList("Off"));
        List<Integer> ids = new ArrayList<>(Collections.singletonList(-1));
        names.add("Default microphone");
        ids.add(0);
        if (Build.VERSION.SDK_INT >= 23) {
            for (AudioDeviceInfo d : ((AudioManager) a.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                names.add(d.getProductName() + " (" + d.getId() + ")");
                ids.add(d.getId());
            }
        }
        Spinner mic = spinner(a, box, "Microphone", names);
        new AlertDialog.Builder(a).setTitle("Export video").setView(box).setPositiveButton("Choose where to save", (d, w) -> {
            int device = ids.get(mic.getSelectedItemPosition());
            if (device >= 0 && Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, FILE);
                Toast.makeText(a, "Allow the microphone, then try again", Toast.LENGTH_LONG).show();
                return;
            }
            options = new Intent(a, VideoService.class)
                    .putExtra("height", Integer.parseInt(quality.getSelectedItem().toString().replace("p", "")))
                    .putExtra("fps", Integer.parseInt(fps.getSelectedItem().toString()))
                    .putExtra("mic", device);
            a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("video/mp4").putExtra(Intent.EXTRA_TITLE, "ruby-" + System.currentTimeMillis() + ".mp4"), FILE);
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static Spinner spinner(Context c, LinearLayout box, String label, List<String> items) {
        TextView text = new TextView(c);
        text.setText(label);
        Spinner s = new Spinner(c);
        s.setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item, items));
        box.addView(text);
        box.addView(s);
        return s;
    }

    public static void result(Activity a, int request, int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null || options == null) return;
        if (request == FILE) {
            options.putExtra("uri", data.getData());
            a.startActivityForResult(((MediaProjectionManager) a.getSystemService(Context.MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), SCREEN);
        } else if (request == SCREEN) {
            options.putExtra("code", result).putExtra("data", data);
            if (replay) {
                // Rewind first; capture starts once the replay is on screen again
                signal("ruby-export-started");
            } else start(a);
        }
    }

    private static void start(Activity a) {
        if (Build.VERSION.SDK_INT >= 26) a.startForegroundService(options);
        else a.startService(options);
    }

    private static void signal(String name) {
        try {
            if (folder != null) new java.io.File(folder, name).createNewFile();
        } catch (java.io.IOException ignored) {
        }
    }

    /** The replay is loaded and paused: hide the touch controls, capture, then let it play. */
    public static void ready(net.kdt.pojavlaunch.MainActivity a) {
        a.rubyControls(false);
        start(a);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> signal("ruby-export-go"), 1500);
    }

}
