package nu.fourz.castachio;

import android.app.Activity;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;
import android.window.OnBackInvokedDispatcher;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import nu.fourz.castachio.receiver.AirPlayReceiver;

/** Keeps the receiver available only while its TV screen is visible on a LAN. */
public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final String DEVICE_ID = "deviceId";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Set<Network> networks = new LinkedHashSet<>();
    private ConnectivityManager.NetworkCallback monitor;
    private SurfaceHolder output;
    private Receiver receiver;
    private TvPlayback playback;
    private Announcements announcements;
    private TvPanel panel;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
        panel = new TvPanel(this);
        SurfaceView decoder = findViewById(R.id.decoder);
        output = decoder.getHolder();
        output.addCallback(this);
    }

    @Override protected void onStart() {
        super.onStart();
        panel.offline();
        monitor = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                if (monitor != this || !networks.add(network) || networks.size() > 1) return;
                restart();
            }

            @Override public void onLost(Network network) {
                if (monitor != this || networks.isEmpty()) return;
                boolean active = networks.iterator().next().equals(network);
                networks.remove(network);
                if (!active) return;
                closeAnnouncements();
                restart();
            }
        };
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build();
        getSystemService(ConnectivityManager.class).registerNetworkCallback(request, monitor, main);
    }

    @Override protected void onStop() {
        panel.pauseMotion();
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(monitor);
        monitor = null;
        networks.clear();
        stopReceiver();
        super.onStop();
    }

    @Override protected void onDestroy() {
        output.removeCallback(this);
        worker.shutdown();
        super.onDestroy();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        if (receiver != null) receiver.setSurface(holder.getSurface());
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        if (receiver != null) receiver.setSurface(null);
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (Build.VERSION.SDK_INT < 33 && keyCode == KeyEvent.KEYCODE_BACK && !event.isCanceled()) {
            back();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void back() {
        if (panel.inSession()) {
            restart();
            return;
        }
        finish();
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_STOP && panel.inSession()) {
            restart();
            return true;
        }
        if (playback != null && playback.handleKey(event)) return true;
        if (receiver == null && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER)) {
            restart();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void restart() {
        stopListening();
        if (networks.isEmpty()) {
            closeAnnouncements();
            panel.offline();
            return;
        }
        panel.starting();
        playback = new TvPlayback(this, panel, this::restart);
        receiver = new AirPlayReceiver(getString(R.string.app_name), deviceId(), playback, getFilesDir());
        if (output.getSurface().isValid()) receiver.setSurface(output.getSurface());
        Receiver next = receiver;
        worker.execute(() -> listen(next));
    }

    private void listen(Receiver next) {
        try {
            List<Receiver.Service> services = next.start();
            main.post(() -> publish(next, services));
        } catch (IOException | RuntimeException | UnsatisfiedLinkError error) {
            Log.e("Castachio", "Could not start receiver", error);
            main.post(() -> failed(next));
        }
    }

    private void publish(Receiver next, List<Receiver.Service> services) {
        if (receiver != next) return;
        Network network = networks.iterator().next();
        if (announcements != null && announcements.matches(network, services)) {
            panel.available(announcements.name());
            return;
        }
        closeAnnouncements();
        announcements = new Announcements(getApplicationContext(),
                network, panel::available, () -> failed(receiver));
        announcements.publish(services);
    }

    private void failed(Receiver next) {
        if (receiver != next) return;
        stopReceiver();
        panel.unavailable();
    }

    private void stopReceiver() {
        closeAnnouncements();
        stopListening();
    }

    private void closeAnnouncements() {
        if (announcements != null) announcements.close();
        announcements = null;
    }

    private void stopListening() {
        if (receiver == null) return;
        receiver.setSurface(null);
        worker.execute(receiver::close);
        receiver = null;
        playback.close();
        playback = null;
    }

    private String deviceId() {
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        String existing = preferences.getString(DEVICE_ID, "");
        if (!existing.isEmpty()) return existing;
        byte[] address = new byte[6];
        new SecureRandom().nextBytes(address);
        address[0] = (byte) ((address[0] & 0xFC) | 0x02);
        String id = String.format(Locale.ROOT, "%02X:%02X:%02X:%02X:%02X:%02X",
                address[0], address[1], address[2], address[3], address[4], address[5]);
        preferences.edit().putString(DEVICE_ID, id).apply();
        return id;
    }
}
