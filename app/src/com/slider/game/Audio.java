package com.slider.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;

import java.util.Random;

/** Move clacks, win chime and the looping background music, with on/off settings. */
final class Audio {
    private static final float MUSIC_VOLUME = 0.35f;

    private final Context ctx;
    private final SharedPreferences prefs;
    private final SoundPool pool;
    private final int[] clacks = new int[3];
    private final int winId;
    private final Random rnd = new Random();
    private MediaPlayer music;
    private boolean resumed;

    Audio(Context c, SharedPreferences prefs) {
        ctx = c.getApplicationContext();
        this.prefs = prefs;
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build();
        clacks[0] = pool.load(ctx, R.raw.clack1, 1);
        clacks[1] = pool.load(ctx, R.raw.clack2, 1);
        clacks[2] = pool.load(ctx, R.raw.clack3, 1);
        winId = pool.load(ctx, R.raw.win, 1);
    }

    boolean sfxOn() { return prefs.getBoolean("sfx", true); }
    boolean musicOn() { return prefs.getBoolean("music", true); }

    void setSfx(boolean on) { prefs.edit().putBoolean("sfx", on).apply(); }

    void setMusic(boolean on) {
        prefs.edit().putBoolean("music", on).apply();
        if (on) startMusic(); else pauseMusic();
    }

    /** Domino-like clack; longer slides sound a bit heavier. */
    void move(int cells) {
        if (!sfxOn()) return;
        float vol = Math.min(1f, 0.75f + 0.1f * cells);
        float rate = 0.94f + rnd.nextFloat() * 0.14f;
        pool.play(clacks[rnd.nextInt(clacks.length)], vol, vol, 1, 0, rate);
    }

    void win() {
        if (sfxOn()) pool.play(winId, 0.9f, 0.9f, 2, 0, 1f);
    }

    void onResume() {
        resumed = true;
        if (musicOn()) startMusic();
    }

    void onPause() {
        resumed = false;
        pauseMusic();
    }

    private void startMusic() {
        if (!resumed) return;
        if (music == null) {
            music = MediaPlayer.create(ctx, R.raw.music);
            if (music == null) return;
            music.setLooping(true);
            music.setVolume(MUSIC_VOLUME, MUSIC_VOLUME);
        }
        if (!music.isPlaying()) music.start();
    }

    private void pauseMusic() {
        if (music != null && music.isPlaying()) music.pause();
    }

    void release() {
        pool.release();
        if (music != null) { music.release(); music = null; }
    }
}
