package net.kdt.pojavlaunch.ruby;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;

public class VideoService extends Service {
    static boolean running;
    private MediaRecorder recorder;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ParcelFileDescriptor file;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || running) return START_NOT_STICKY;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("ruby_video", "Video export", NotificationManager.IMPORTANCE_LOW));
            Notification note = new Notification.Builder(this, "ruby_video").setContentTitle("Recording video")
                    .setSmallIcon(android.R.drawable.presence_video_online).build();
            if (Build.VERSION.SDK_INT >= 29) {
                int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                if (Build.VERSION.SDK_INT >= 30 && i.getIntExtra("mic", -1) >= 0) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                startForeground(73, note, type);
            } else startForeground(73, note);
        }
        try {
            start(i);
            running = true;
        } catch (Exception e) {
            Toast.makeText(this, "Could not record: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void start(Intent i) throws Exception {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        int height = i.getIntExtra("height", 720), fps = i.getIntExtra("fps", 30), mic = i.getIntExtra("mic", -1);
        int width = Math.round((float) height * m.widthPixels / m.heightPixels / 16) * 16;
        projection = ((MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE))
                .getMediaProjection(i.getIntExtra("code", 0), (Intent) i.getParcelableExtra("data"));
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, new Handler(Looper.getMainLooper()));
        file = getContentResolver().openFileDescriptor((Uri) i.getParcelableExtra("uri"), "rw");
        recorder = new MediaRecorder();
        if (mic >= 0) recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        if (mic >= 0) recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoSize(width, height);
        recorder.setVideoFrameRate(fps);
        recorder.setVideoEncodingBitRate(width * height * fps / 6);
        recorder.setOutputFile(file.getFileDescriptor());
        recorder.prepare();
        if (mic > 0 && Build.VERSION.SDK_INT >= 28) {
            for (AudioDeviceInfo d : ((AudioManager) getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_INPUTS))
                if (d.getId() == mic) recorder.setPreferredDevice(d);
        }
        display = projection.createVirtualDisplay("ruby", width, height, m.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
        recorder.start();
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (recorder != null) recorder.stop();
        } catch (RuntimeException ignored) {
            // nothing was captured
        }
        if (recorder != null) recorder.release();
        if (display != null) display.release();
        if (projection != null) projection.stop();
        try {
            if (file != null) file.close();
        } catch (java.io.IOException ignored) {
        }
        super.onDestroy();
    }
}
