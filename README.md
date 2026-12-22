[![Castachio. A pistachio-green projector at a lakeside picnic table screens a train film at dusk.](assets/castachio-share.png)](https://castachio.com/)

# Castachio

Play video or music from an iPhone or iPad on Google TV or Android TV. Castachio runs on the TV or projector and appears in the AirPlay picker while the app is open. No account, ads or analytics.

**[Download the preview](https://castachio.com/)** · [Build from source](android/README.md#build-and-install) · [Privacy](https://castachio.com/privacy/) · [Changelog](CHANGELOG.md)

## First movie night

1. Install the [signed rc4 APK](https://castachio.com/downloads/0.2.0-rc4/castachio-0.2.0-rc4.apk) on a TV running Android 8.0 or later. Open Castachio and wait for **Ready for AirPlay**.
2. Connect your iPhone or iPad to the same trusted network. Open a personal video in Photos, choose AirPlay and select **Castachio**.
3. If asked for a password, enter the code shown on the TV. For a direct playback request, check the host and press **OK** only if you just started playback. **Back** rejects a request or disconnects.

For direct video, press **OK** to pause or resume and **Left** or **Right** to seek. Control audio and screen mirroring from the sender. DRM-protected media is unsupported. Some streaming apps restrict AirPlay.

If the receiver is missing, keep Castachio open and check that the network allows devices to discover each other. Guest Wi-Fi often isolates devices.

## Downloads and source

The [checksums](https://castachio.com/downloads/0.2.0-rc4/SHA256SUMS) cover the preview APK and its [matching source kit](https://castachio.com/downloads/0.2.0-rc4/castachio-0.2.0-rc4-source.zip). The kit includes dependency sources that a normal checkout downloads during the build.

To work on Castachio, follow the [Android build guide](android/README.md) and [contribution guide](CONTRIBUTING.md). Please [report security issues privately](SECURITY.md).

## Credits and license

Castachio uses [AirPlayer](https://github.com/seancheung/airplayer) and [UxPlay](https://github.com/FDH2/UxPlay) for receiving streams, and [AndroidX Media3](https://github.com/androidx/media) for direct playback. See the [third-party notices](android/distribution/assets/THIRD-PARTY-NOTICES.txt) and [distribution guide](android/distribution/README.md).

Copyright © 2026 Jonas Raneryd Imaizumi. Castachio is offered under the [GNU General Public License version 3 only](LICENSE), without warranty. This covers the original code and artwork in this repository to the extent owned by the project. Third-party components and fonts retain their own licenses.

Castachio is an independent project. Apple and Google do not sponsor or endorse it. AirPlay is a trademark of Apple Inc. Google TV and Android TV are trademarks of Google LLC.
