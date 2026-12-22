package nu.fourz.castachio;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class Announcements implements AutoCloseable {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Registration> active = new HashSet<>();
    private final NsdManager nsd;
    private final Network network;
    private final WifiManager.MulticastLock multicast;
    private final Consumer<String> ready;
    private final Runnable failed;
    private List<Receiver.Service> published = List.of();
    private int pending;
    private String name = "";

    Announcements(Context context, Network network, Consumer<String> ready, Runnable failed) {
        this.nsd = context.getSystemService(NsdManager.class);
        this.network = network;
        this.multicast = multicastLock(context, network);
        this.ready = ready;
        this.failed = failed;
    }

    private static WifiManager.MulticastLock multicastLock(Context context, Network network) {
        NetworkCapabilities capabilities = context.getSystemService(ConnectivityManager.class)
                .getNetworkCapabilities(network);
        if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return null;
        }
        WifiManager wifi = context.getSystemService(WifiManager.class);
        return wifi.createMulticastLock("Castachio:discovery");
    }

    String name() {
        return name;
    }

    boolean matches(Network current, List<Receiver.Service> services) {
        return pending == 0 && network.equals(current) && published.equals(services);
    }

    void publish(List<Receiver.Service> services) {
        published = services;
        pending = services.size();
        if (pending == 0) {
            failed.run();
            return;
        }
        try {
            if (multicast != null) multicast.acquire();
            for (Receiver.Service service : services) register(service);
        } catch (IllegalArgumentException | SecurityException error) {
            Log.e("Castachio", "Invalid service registration", error);
            failed.run();
        }
    }

    private void register(Receiver.Service service) {
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceType(service.type());
        info.setServiceName(service.name());
        info.setPort(service.port());
        if (Build.VERSION.SDK_INT >= 33) info.setNetwork(network);
        service.attributes().forEach(info::setAttribute);
        Registration listener = new Registration(service.type());
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener);
        active.add(listener);
    }

    @Override public void close() {
        for (Registration listener : active) unregister(listener);
        active.clear();
        if (multicast != null && multicast.isHeld()) multicast.release();
    }

    private void unregister(Registration listener) {
        try {
            nsd.unregisterService(listener);
        } catch (IllegalArgumentException expired) {
            // Android drops failed registrations before dispatching their callbacks.
            Log.w("Castachio", "Registration already expired", expired);
        }
    }

    private final class Registration implements NsdManager.RegistrationListener {
        private final String type;

        Registration(String type) {
            this.type = type;
        }

        @Override public void onRegistrationFailed(NsdServiceInfo info, int error) {
            main.post(() -> {
                if (!active.remove(this)) return;
                Log.e("Castachio", "Discovery registration failed, code " + error);
                failed.run();
            });
        }

        @Override public void onServiceRegistered(NsdServiceInfo info) {
            main.post(() -> {
                if (!active.contains(this)) return;
                if (type.equals("_airplay._tcp")) name = info.getServiceName();
                if (--pending == 0) ready.accept(name);
            });
        }

        @Override public void onUnregistrationFailed(NsdServiceInfo info, int error) {
            Log.w("Castachio", "Discovery unregistration failed, code " + error);
        }

        @Override public void onServiceUnregistered(NsdServiceInfo info) {}
    }
}
