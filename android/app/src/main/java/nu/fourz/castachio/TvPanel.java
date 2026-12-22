package nu.fourz.castachio;

import android.app.Activity;
import android.graphics.Matrix;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

final class TvPanel {
    private final CinemaLights lights;
    private final View panel;
    private final View logo;
    private final TextView label;
    private final TextView pairingCode;
    private final TextView title;
    private final TextView instructions;
    private final TextView hint;
    private final View accept;
    private final View privacy;
    private final PrivacyDialog policy;
    private String receiverName = "";
    private int state;

    TvPanel(Activity activity) {
        lights = activity.findViewById(R.id.lights);
        ImageView scene = activity.findViewById(R.id.scene);
        scene.addOnLayoutChangeListener((view, left, top, right, bottom, l, t, r, b) -> {
            if (right - left == r - l && bottom - top == b - t) return;
            cropScene(scene, right - left, bottom - top);
        });
        panel = activity.findViewById(R.id.panel);
        logo = activity.findViewById(R.id.logo);
        label = activity.findViewById(R.id.status);
        pairingCode = activity.findViewById(R.id.pairing_code);
        title = activity.findViewById(R.id.title);
        instructions = activity.findViewById(R.id.instructions);
        hint = activity.findViewById(R.id.hint);
        accept = activity.findViewById(R.id.accept);
        privacy = activity.findViewById(R.id.privacy);
        policy = new PrivacyDialog(activity);
        privacy.setOnClickListener(view -> policy.show());
    }

    private void cropScene(ImageView scene, int width, int height) {
        float imageWidth = scene.getDrawable().getIntrinsicWidth();
        float imageHeight = scene.getDrawable().getIntrinsicHeight();
        float scale = Math.max(width / imageWidth, height / imageHeight);
        Matrix crop = new Matrix();
        crop.setScale(scale, scale);
        crop.postTranslate((width - imageWidth * scale) * 0.9f, (height - imageHeight * scale) / 2);
        scene.setImageMatrix(crop);
        lights.align(crop);
    }

    void pauseMotion() {
        policy.dismiss();
        lights.setVisibility(View.INVISIBLE);
    }

    boolean inSession() {
        return state == R.string.pin || state == R.string.connected || state == R.string.loading
                || state == R.string.audio || state == R.string.error || state == R.string.request;
    }

    void starting() {
        receiverName = "";
        show(R.string.starting, "", "");
    }

    void offline() {
        show(R.string.offline, "", text(R.string.offline_hint));
    }

    void unavailable() {
        show(R.string.unavailable, "", text(R.string.retry_hint));
    }

    void available(String name) {
        receiverName = name.isEmpty() ? text(R.string.app_name) : name;
        if (!inSession()) idle();
    }

    void idle() {
        if (receiverName.isEmpty()) {
            starting();
            return;
        }
        show(R.string.ready, "", panel.getContext().getString(R.string.ready_hint, receiverName));
    }

    void connected() {
        if (!inSession() || state == R.string.error) show(R.string.connected, "", text(R.string.connected_hint));
    }

    void pin(String code) {
        if (!code.isEmpty()) {
            show(R.string.pin, code, text(R.string.pin_hint));
            return;
        }
        if (state == R.string.pin) show(R.string.connected, "", text(R.string.connected_hint));
    }

    void audio(String track, String artist) {
        show(R.string.audio, track.isEmpty() ? text(R.string.audio_fallback) : track, artist);
    }

    void loading() {
        show(R.string.loading, "", "");
    }

    void requestPlayback(String host, Runnable confirm) {
        show(R.string.request, "", panel.getContext().getString(R.string.request_hint, host));
        accept.setOnClickListener(view -> confirm.run());
        accept.setVisibility(View.VISIBLE);
        accept.requestFocus();
    }

    void video() {
        state = R.string.connected;
        pauseMotion();
        panel.setVisibility(View.GONE);
    }

    void error(String message) {
        show(R.string.error, "", message.isEmpty() ? text(R.string.unsupported) : message);
    }

    private String text(int resource) {
        return panel.getContext().getString(resource);
    }

    private void show(int status, String heading, String detail) {
        state = status;
        if (inSession()) policy.dismiss();
        boolean showPrivacy = status == R.string.ready || status == R.string.offline;
        privacy.setVisibility(showPrivacy ? View.VISIBLE : View.GONE);
        if (showPrivacy) privacy.requestFocus();
        lights.setVisibility(inSession() ? View.INVISIBLE : View.VISIBLE);
        accept.setVisibility(View.GONE);
        accept.setOnClickListener(null);
        label.setText(status);
        logo.setVisibility(heading.isEmpty() ? View.VISIBLE : View.GONE);
        boolean pairing = status == R.string.pin;
        pairingCode.setText(pairing ? heading : "");
        pairingCode.setVisibility(pairing ? View.VISIBLE : View.GONE);
        title.setText(pairing ? "" : heading);
        title.setVisibility(pairing || heading.isEmpty() ? View.GONE : View.VISIBLE);
        instructions.setText(detail);
        hint.setText(inSession() ? R.string.disconnect_hint : R.string.network_hint);
        panel.setVisibility(View.VISIBLE);
    }
}
