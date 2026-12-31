package net.kdt.pojavlaunch.ruby;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.*;

/** Voice over for Ruby Replay: records beside the replay, plays it back and adds it to exports. */
public final class Voice {
    private static MediaRecorder recorder;
    private static String recordingTo;
    private static MediaPlayer player;

    private static List<String> take(File file) {
        if (!file.isFile()) return null;
        try {
            List<String> lines = Files.readAllLines(file.toPath());
            return file.delete() && !lines.isEmpty() ? lines : null;
        } catch (IOException e) {
            return null;
        }
    }

    public static void poll(Activity a, String folder) {
        try {
            List<String> mic = take(new File(folder, "ruby-mic"));
            if (mic != null) {
                String what = mic.get(0);
                if (what.equals("pick")) pick(a);
                else if (what.equals("start")) start(a, mic.get(1));
                else if (what.equals("stop")) stopRecording();
                else if (recorder != null && Build.VERSION.SDK_INT >= 24) {
                    if (what.equals("pause")) recorder.pause();
                    else recorder.resume();
                }
            }
            List<String> voice = take(new File(folder, "ruby-voice"));
            if (voice != null) {
                if (voice.get(0).equals("play")) stopRecording();
                if (player != null) player.release();
                player = null;
                if (voice.get(0).equals("play") && new File(voice.get(1)).isFile()) {
                    player = new MediaPlayer();
                    player.setDataSource(voice.get(1));
                    try {
                        player.prepare();
                    } catch (IOException broken) {
                        throw new IOException("the voice file is empty or unfinished (" + new File(voice.get(1)).length() / 1024 + " KB). Record again");
                    }
                    player.seekTo(Integer.parseInt(voice.get(2)));
                    player.start();
                }
            }
        } catch (Exception e) {
            Toast.makeText(a, "Microphone: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** -1 is off, 0 the default microphone, else a device id. */
    private static void pick(Activity a) {
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7303);
            Toast.makeText(a, "Allow the microphone, then press Mic again", Toast.LENGTH_LONG).show();
            return;
        }
        List<String> names = new ArrayList<>(Arrays.asList("Off", "Default microphone"));
        List<Integer> ids = new ArrayList<>(Arrays.asList(-1, 0));
        if (Build.VERSION.SDK_INT >= 23) {
            for (AudioDeviceInfo d : ((AudioManager) a.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                names.add(d.getProductName() + " (" + d.getId() + ")");
                ids.add(d.getId());
            }
        }
        new AlertDialog.Builder(a).setTitle("Microphone").setItems(names.toArray(new String[0]), (dialog, i) -> {
            a.getSharedPreferences("ruby_extra", 0).edit().putInt("mic", ids.get(i)).apply();
            Toast.makeText(a, "Microphone: " + names.get(i), Toast.LENGTH_SHORT).show();
        }).show();
    }

    private static void start(Activity a, String path) throws Exception {
        stopRecording();
        int device = a.getSharedPreferences("ruby_extra", 0).getInt("mic", -1);
        if (device < 0) return;
        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioSamplingRate(44100);
        recorder.setAudioEncodingBitRate(128000);
        recorder.setOutputFile(path);
        recorder.prepare();
        if (device > 0 && Build.VERSION.SDK_INT >= 28) {
            for (AudioDeviceInfo d : ((AudioManager) a.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_INPUTS))
                if (d.getId() == device) recorder.setPreferredDevice(d);
        }
        recorder.start();
        recordingTo = path;
        Toast.makeText(a, "Microphone is recording", Toast.LENGTH_SHORT).show();
    }

    private static void stopRecording() {
        if (recorder == null) return;
        try {
            recorder.stop();
        } catch (RuntimeException nothing) {
            if (recordingTo != null) new File(recordingTo).delete();
            android.util.Log.e("Ruby", "The microphone captured nothing", nothing);
        }
        recorder.release();
        recorder = null;
    }

    /** Puts the voice file into the finished video, skipping the parts that were cut. */
    static void addTo(Context c, Uri video, List<String> lines) {
        if (video == null || lines == null || !new File(lines.get(0)).isFile()) return;
        new Thread(() -> {
            File temp = new File(c.getCacheDir(), "ruby-voice.mp4");
            try (android.os.ParcelFileDescriptor in = c.getContentResolver().openFileDescriptor(video, "r")) {
                MediaExtractor picture = new MediaExtractor(), sound = new MediaExtractor();
                picture.setDataSource(in.getFileDescriptor());
                sound.setDataSource(lines.get(0));
                MediaMuxer muxer = new MediaMuxer(temp.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                int from = 0;
                for (int i = 0; i < picture.getTrackCount(); i++)
                    if (picture.getTrackFormat(i).getString(MediaFormat.KEY_MIME).startsWith("video/")) from = i;
                picture.selectTrack(from);
                sound.selectTrack(0);
                int videoTrack = muxer.addTrack(picture.getTrackFormat(from)), audioTrack = muxer.addTrack(sound.getTrackFormat(0));
                muxer.start();
                ByteBuffer buffer = ByteBuffer.allocate(8 << 20);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                for (int size; (size = picture.readSampleData(buffer, 0)) >= 0; picture.advance()) {
                    info.set(0, size, picture.getSampleTime(), (picture.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                    muxer.writeSampleData(videoTrack, buffer, info);
                }
                long at = 1550000, last = 0; // the replay starts this long after capture
                for (String line : lines.subList(1, lines.size())) {
                    String[] part = line.split(" ");
                    long start = Long.parseLong(part[0]) * 1000, end = Long.parseLong(part[1]) * 1000;
                    sound.seekTo(start, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                    for (int size; (size = sound.readSampleData(buffer, 0)) >= 0 && sound.getSampleTime() < end; sound.advance()) {
                        last = Math.max(last + 1, at + Math.max(0, sound.getSampleTime() - start));
                        info.set(0, size, last, MediaCodec.BUFFER_FLAG_KEY_FRAME);
                        muxer.writeSampleData(audioTrack, buffer, info);
                    }
                    at += Math.max(0, end - start);
                }
                muxer.stop();
                muxer.release();
                picture.release();
                sound.release();
                try (OutputStream out = c.getContentResolver().openOutputStream(video, "wt")) {
                    Files.copy(temp.toPath(), out);
                }
            } catch (Exception e) {
                android.util.Log.e("Ruby", "Could not add the voice", e);
            } finally {
                temp.delete();
            }
        }).start();
    }
}
