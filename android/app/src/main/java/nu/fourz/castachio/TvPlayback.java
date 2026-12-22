package nu.fourz.castachio;

import android.app.Activity;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.io.IOException;

import static nu.fourz.castachio.Receiver.Status;

@androidx.annotation.OptIn(markerClass = UnstableApi.class)
final class TvPlayback implements Receiver.Playback, AutoCloseable, Player.Listener {
    private static final Status IDLE = new Status(-1, 0, false, false);
    private static final Status FINISHED = new Status(0, -1, false, false);
    private static final long UPDATE_INTERVAL_MS = 250;
    private static final int START_BUFFER_MS = 500;
    private static final int MS_PER_SECOND = 1000;
    private static final int PAIRING_TIMEOUT_MS = 120 * MS_PER_SECOND;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final TvPanel panel;
    private final Runnable expirePairing;
    private final SurfaceView movie;
    private final SurfaceView decoder;
    private final Runnable tick = this::sample;
    private volatile Status snapshot = IDLE;
    private ExoPlayer player;
    private boolean closed;

    TvPlayback(Activity activity, TvPanel panel, Runnable expirePairing) {
        this.panel = panel;
        this.expirePairing = expirePairing;
        decoder = activity.findViewById(R.id.decoder);
        movie = activity.findViewById(R.id.movie);
    }

    @Override public Status status() {
        return snapshot;
    }

    @Override public void connected() {
        dispatch(panel::connected);
    }

    @Override public void pin(String code) {
        dispatch(() -> {
            main.removeCallbacks(expirePairing);
            panel.pin(code);
            if (!code.isEmpty()) main.postDelayed(expirePairing, PAIRING_TIMEOUT_MS);
        });
    }

    @Override public void audio(String title, String artist) {
        dispatch(() -> {
            if (player != null) return;
            decoder.setKeepScreenOn(false);
            panel.audio(title, artist);
        });
    }

    @Override public void video(int width, int height) {
        dispatch(() -> {
            if (player != null) return;
            decoder.setKeepScreenOn(true);
            fit(decoder, new FrameSize(width, height), 1f);
            panel.video();
        });
    }

    @Override public void play(String url, double startSeconds) {
        dispatch(() -> requestPlayback(Uri.parse(url), startSeconds));
    }

    private void requestPlayback(Uri uri, double seconds) {
        if (!new MediaLocation(uri.toString()).supported()) {
            reset(FINISHED);
            panel.error("");
            return;
        }
        reset(IDLE);
        // A direct URL can arrive without a pairing challenge.
        panel.requestPlayback(uri.getHost(), () -> startMovie(uri, seconds));
    }

    private void startMovie(Uri uri, double seconds) {
        if (closed) return;
        panel.loading();
        decoder.setVisibility(View.INVISIBLE);
        movie.setVisibility(View.VISIBLE);
        ResolvingDataSource.Factory http = new ResolvingDataSource.Factory(
                new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(false), request -> {
                    if (new MediaLocation(request.uri.toString()).supported()) return request;
                    throw new IOException("Unsupported media URL");
                });
        player = new ExoPlayer.Builder(movie.getContext())
                .setLoadControl(new DefaultLoadControl.Builder()
                        .setBufferDurationsMs(DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                                DefaultLoadControl.DEFAULT_MAX_BUFFER_MS, START_BUFFER_MS,
                                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
                        .build())
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .build();
        player.addListener(this);
        player.setVideoSurfaceView(movie);
        player.setMediaItem(MediaItem.fromUri(uri), milliseconds(seconds));
        player.prepare();
        player.play();
    }

    @Override public void onVideoSizeChanged(VideoSize size) {
        fit(movie, new FrameSize(size.width, size.height), size.pixelWidthHeightRatio);
    }

    private static void fit(SurfaceView view, FrameSize video, float pixelRatio) {
        ViewGroup parent = (ViewGroup) view.getParent();
        FrameSize size = video.fit(parent.getWidth(), parent.getHeight(), pixelRatio);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        if (params.width == size.width() && params.height == size.height()) return;
        params.width = size.width();
        params.height = size.height();
        view.setLayoutParams(params);
    }

    @Override public void onRenderedFirstFrame() {
        panel.video();
    }

    @Override public void onPlaybackStateChanged(int state) {
        if (state == Player.STATE_ENDED) {
            reset(FINISHED);
            panel.idle();
            return;
        }
        if (state == Player.STATE_READY && player.getVideoSize().equals(VideoSize.UNKNOWN)) {
            panel.audio("", "");
        }
    }

    @Override public void onPlayerError(PlaybackException error) {
        Log.w("Castachio", "Player failed with " + error.getErrorCodeName());
        reset(FINISHED);
        panel.error("");
    }

    boolean handleKey(KeyEvent event) {
        if (player == null) return false;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (event.getRepeatCount() == 0) player.setPlayWhenReady(!player.getPlayWhenReady());
            }
            case KeyEvent.KEYCODE_MEDIA_PLAY -> player.play();
            case KeyEvent.KEYCODE_MEDIA_PAUSE -> player.pause();
            case KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> player.seekBack();
            case KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> player.seekForward();
            default -> { return false; }
        }
        return true;
    }

    @Override public void onEvents(Player source, Player.Events events) {
        if (source != player) return;
        movie.setKeepScreenOn(source.isPlaying() && !source.getVideoSize().equals(VideoSize.UNKNOWN));
        sample();
    }

    private void sample() {
        main.removeCallbacks(tick);
        boolean ready = player.getPlaybackState() == Player.STATE_READY;
        double duration = Math.max(0, player.getDuration()) / (double) MS_PER_SECOND;
        double position = player.getCurrentPosition() / (double) MS_PER_SECOND;
        snapshot = new Status(ready ? position : -1, duration, player.isPlaying(), ready);
        if (player.isPlaying()) main.postDelayed(tick, UPDATE_INTERVAL_MS);
    }

    @Override public void pause() {
        dispatch(() -> {
            if (player != null) player.pause();
        });
    }

    @Override public void resume() {
        dispatch(() -> {
            if (player != null) player.play();
        });
    }

    @Override public void seek(double seconds) {
        dispatch(() -> {
            if (player != null) player.seekTo(milliseconds(seconds));
        });
    }

    private static long milliseconds(double seconds) {
        return Math.max(0, Math.round(seconds * MS_PER_SECOND));
    }

    @Override public void stop() {
        dispatch(() -> {
            reset(IDLE);
            panel.idle();
        });
    }

    @Override public void error(String message) {
        dispatch(() -> {
            reset(FINISHED);
            panel.error(message);
        });
    }

    private void reset(Status status) {
        snapshot = status;
        decoder.setKeepScreenOn(false);
        movie.setKeepScreenOn(false);
        if (player == null) return;
        // Media3 can flush pending onEvents callbacks synchronously during listener removal.
        ExoPlayer previous = player;
        player = null;
        main.removeCallbacks(tick);
        previous.removeListener(this);
        previous.release();
        movie.setVisibility(View.GONE);
        decoder.setVisibility(View.VISIBLE);
    }

    private void dispatch(Runnable command) {
        main.post(() -> {
            if (!closed) command.run();
        });
    }

    @Override public void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        reset(IDLE);
    }
}
