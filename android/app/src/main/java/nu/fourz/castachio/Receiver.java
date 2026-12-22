package nu.fourz.castachio;

import android.view.Surface;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Owns the listening sockets and one sender session while the TV app is visible. */
public interface Receiver extends AutoCloseable {
    record Service(String name, String type, int port, Map<String, String> attributes) {}
    record Status(double positionSeconds, double durationSeconds, boolean playing, boolean ready) {}

    /** Thread-safe commands and playback state shared with the receiver. */
    interface Playback {
        void play(String url, double startSeconds);
        void pause();
        void resume();
        void seek(double seconds);
        void stop();
        Status status();
        void error(String message);
        void audio(String title, String artist);
        void pin(String code);
        void connected();
        void video(int width, int height);
    }

    /** Starts listening and returns only services whose sockets are ready. */
    List<Service> start() throws IOException;
    /** Accepts the local decoder target, or null when the surface has gone away. */
    void setSurface(Surface surface);
    @Override void close();
}
