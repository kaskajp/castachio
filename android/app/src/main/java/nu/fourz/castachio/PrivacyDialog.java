package nu.fourz.castachio;

import android.app.Activity;
import android.app.AlertDialog;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

final class PrivacyDialog {
    private final Activity activity;
    private AlertDialog dialog;

    PrivacyDialog(Activity activity) {
        this.activity = activity;
    }

    void show() {
        dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.privacy)
                .setMessage(R.string.policy)
                .setNeutralButton(R.string.licenses, (view, which) -> licenses())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    void dismiss() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    private void licenses() {
        List<String> files = new ArrayList<>(List.of("Castachio.txt", "AirPlayer-GPL-3.0.txt",
                "THIRD-PARTY-NOTICES.txt",
                "jetbrains-mono-LICENSE.txt", "space-grotesk-LICENSE.txt"));
        try {
            for (String file : activity.getAssets().list("LICENSES")) files.add("LICENSES/" + file);
        } catch (IOException error) {
            unavailable(error);
            return;
        }
        dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.licenses)
                .setItems(files.toArray(new String[0]), (view, index) -> read(files.get(index)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void read(String path) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                activity.getAssets().open(path), StandardCharsets.UTF_8))) {
            dialog = new AlertDialog.Builder(activity)
                    .setTitle(path)
                    .setMessage(reader.lines().collect(Collectors.joining("\n")))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        } catch (IOException error) {
            unavailable(error);
        }
    }

    private void unavailable(IOException error) {
        Log.e("Castachio", "Cannot read packaged notices", error);
        dialog = new AlertDialog.Builder(activity)
                .setMessage(R.string.license_error)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
