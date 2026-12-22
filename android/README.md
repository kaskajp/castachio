# Castachio for Google TV

Private preview for Android TV and Google TV, API 26 or newer. Keep the receiver on a trusted LAN. Its discovery services run while the activity is visible. There is no public Android release.

## License and source

Copyright © 2026 Jonas Raneryd Imaizumi. Castachio for Google TV is licensed under the [GNU General Public License version 3](LICENSE) (GPL-3.0-only), without warranty. See the [app notice](app/src/main/assets/Castachio.txt) and [third-party notices](distribution/assets/THIRD-PARTY-NOTICES.txt). Separately licensed components retain their own terms. This license applies to the Android app. The website and Play marketing materials are outside the app source kit.

## Try it

1. Install the debug APK on a Google TV device and open Castachio. Wait for **Ready for AirPlay**.
2. Connect an iPhone or iPad to the same network. Select Castachio from AirPlay in the sending app. Start with a personal video in Photos or a local audio track.
3. Enter the code on the sending device if prompted. For direct media, check the host on the TV and press OK to allow playback. Press Back to reject or disconnect. A second Back on the ready screen leaves the receiver.

Direct media URLs can arrive without a PIN exchange. The player waits for TV confirmation before opening each one. The receiver accepts HTTP and HTTPS sources, including local network media. The native runtime may include media addresses in device logs. Use non-sensitive test files and avoid sharing raw logs.

Press OK while ready to read the privacy policy and bundled notices. The policy is also available at [castachio.com/privacy/](https://castachio.com/privacy/). During direct playback use OK or Play/Pause to toggle playback and Left or Right to seek. Control mirroring and native audio from the sender.

## Build and install

Use JDK 21, Python 3.10+, curl, Perl, make, tar, Android SDK platform and build tools 36, NDK 28.2.13676358, Android SDK CMake 3.22.1 and the Gradle wrapper in this directory. The first build needs internet access to GitHub and Maven repositories.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug testDebugUnitTest lintDebug
"$ANDROID_HOME/platform-tools/adb" -s "$TV_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
```

Set `TV_SERIAL` to the authorized TV serial shown by `adb devices`. The app ID is `nu.fourz.castachio`. The build packages arm64-v8a, armeabi-v7a and x86_64.

## Implementation and distribution

[AirPlayer v0.3.0](https://github.com/seancheung/airplayer/releases/tag/v0.3.0) provides the UxPlay-based receiver, JNI bridge and audio and video renderers. [The source revision](https://github.com/seancheung/airplayer/tree/374f2545fbb0927c566921e76a03c68827dc93a1) supports direct URLs as well as native audio and video frames. [Android AirPlay Server](https://github.com/jqssun/android-airplay-server) was another candidate. AirPlayer's explicit direct URL support made it a better fit for testing video independently of mirroring.

Gradle calls `build-native.py` to verify the source archives and compile the receiver for each ABI. The Android Gradle project selects only the required renderer and bridge adapters. The upstream app UI and services are excluded. Castachio owns the foreground session, DNS-SD registration, metadata, TV controls and Media3 player. DRM-protected media is unsupported.

Run `./gradlew testReleaseUnitTest lintRelease assembleRelease bundleRelease` for a release build. Gradle uses the local upload key only when both `~/.config/castachio/upload.p12` and `~/.config/castachio/upload.password` exist. Otherwise release outputs are unsigned. The PKCS12 alias is `castachio-upload`. Keep both files private and back them up securely outside the checkout. Never put signing credentials in build arguments or source archives. Verify the signed bundle against the upload certificate before handing it to Play.

See [distribution checks](distribution/README.md) for native alignment, licenses and the matching source archive, and the [submission kit](play/README.md) for listing assets, app access and outstanding checks. All builds and source archives remain private pending distribution approval.

## Verification

The Google TV Android 14 ARM64 emulator ran splits generated from the release bundle and signed locally with the debug key. A synthetic sender on the host used a persistent HTTP connection to port 7000 through ADB forwarding. Tests used local generated content and a media server forwarded to the emulator. These exercise the direct player separately from iOS pairing and mirroring.

To check the failure path, approve an HTTP 404 media fixture, wait for Playback Unavailable, then have the sender request playback status and disconnect. Confirm that the same receiver accepts a new clip. Also allow a short valid clip to end without a stop command. Both paths must return to Ready for AirPlay without a delayed player callback crashing the activity.

An earlier private preview played iPhone video on BenQTK001 after the pairing and audio scheduling fixes. Repeat on the current build with iPhone and iPad. Record device and OS versions, source apps, APK digest and time from sender selection to first frame.

- Check discovery, code entry and audible playback through the native music route.
- Check Photos video with sound, lip sync, portrait aspect ratio, pause and seek, and a silent clip. Record direct playback separately from screen mirroring.
- Stop with the sender and with the remote. Switch senders and interrupt Wi-Fi. Check that the name appears only once after recovery.
