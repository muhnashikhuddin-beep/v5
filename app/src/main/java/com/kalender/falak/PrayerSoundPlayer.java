package com.kalender.falak;

import android.content.Context;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;

public class PrayerSoundPlayer {

    private static final String SOUNDS_DIR = "custom_sounds";
    private static MediaPlayer activePlayer = null;

    public static File getSoundsDir(Context context) {
        File dir = new File(context.getFilesDir(), SOUNDS_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static String listCustomTonesJson(Context context) {
        JSONArray arr = new JSONArray();
        try {
            File dir = getSoundsDir(context);
            File[] files = dir.listFiles();
            if (files != null) {
                Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File f : files) {
                    if (f.isFile() && f.length() > 0) {
                        JSONObject o = new JSONObject();
                        o.put("id", "custom:" + f.getName());
                        o.put("fileName", f.getName());
                        o.put("label", f.getName());
                        arr.put(o);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return arr.toString();
    }

    public static String importToneFromUri(Context context, Uri uri) {
        if (uri == null) return null;
        try {
            String rawName = null;
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) rawName = cursor.getString(idx);
                }
            } catch (Exception ignored) {
            }
            if (rawName == null || rawName.trim().isEmpty()) {
                rawName = "nada_" + System.currentTimeMillis() + ".mp3";
            }
            String safeName = rawName.replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
            if (safeName.isEmpty()) safeName = "nada_" + System.currentTimeMillis() + ".mp3";
            if (!safeName.contains(".")) safeName = safeName + ".mp3";

            File out = new File(getSoundsDir(context), safeName);
            try (InputStream is = context.getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(out)) {
                if (is == null) return null;
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) {
                    fos.write(buf, 0, n);
                }
                fos.flush();
            }
            return safeName;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean deleteCustomTone(Context context, String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) return false;
        try {
            String clean = new File(fileName).getName();
            File f = new File(getSoundsDir(context), clean);
            return f.exists() && f.delete();
        } catch (Exception e) {
            return false;
        }
    }

    public static synchronized void stop() {
        if (activePlayer != null) {
            try {
                if (activePlayer.isPlaying()) activePlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                activePlayer.release();
            } catch (Exception ignored) {
            }
            activePlayer = null;
        }
    }

    private static void vibrateBrief(Context context) {
        try {
            Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(600);
            }
        } catch (Exception ignored) {
        }
    }

    public static synchronized void playTone(Context context, String toneId, boolean isPreview) {
        stop();
        if ("silent".equals(toneId)) {
            if (!isPreview) vibrateBrief(context);
            return;
        }

        try {
            MediaPlayer mp = new MediaPlayer();
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            mp.setAudioAttributes(attrs);

            boolean sourceSet = false;
            if (toneId != null && toneId.startsWith("custom:")) {
                String clean = new File(toneId.substring(7)).getName();
                File f = new File(getSoundsDir(context), clean);
                if (f.exists() && f.isFile() && f.length() > 0) {
                    mp.setDataSource(f.getAbsolutePath());
                    sourceSet = true;
                }
            }

            if (!sourceSet) {
                Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                if (uri != null) {
                    mp.setDataSource(context.getApplicationContext(), uri);
                    sourceSet = true;
                }
            }

            if (!sourceSet) {
                mp.release();
                if (!isPreview) vibrateBrief(context);
                return;
            }

            mp.setLooping(false);
            mp.setOnCompletionListener(player -> stop());
            mp.setOnErrorListener((player, what, extra) -> {
                stop();
                return true;
            });
            mp.prepare();
            mp.start();
            activePlayer = mp;
        } catch (Exception e) {
            stop();
            if (!isPreview) vibrateBrief(context);
        }
    }
}
