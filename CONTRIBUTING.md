# Contributing to Castachio

Bug reports from real TVs and projectors are especially useful. Include the Castachio version, TV model and OS, sender OS, source app and whether you used audio, direct video or screen mirroring. Describe what you expected and what happened. Use a public or synthetic test clip and remove pairing codes, network addresses, media links and identifiers. Follow [the private reporting guide](SECURITY.md) for security issues.

## Changing the receiver

Start from main and follow the [Android build guide](android/README.md#build-and-install). Use a debug build on a test device. Run these checks from the repository root.

```sh
cd android
./gradlew assembleDebug testDebugUnitTest lintDebug
python3 distribution/verify-package.py app/build/outputs/apk/debug/app-debug.apk
```

Include a regression test when changing playback decisions or state transitions. For changes to discovery, audio or rendering, include the [device checks](android/README.md#verification) you ran and identify anything you could not test. Keep pull requests focused and explain the user-visible effect.

Review the [distribution guide](android/distribution/README.md) before changing any dependency or native build input. Keep generated builds, signing files and local configuration out of Git. Contributions are licensed under [GPL-3.0-only](LICENSE). Include attribution and license information for third-party material.
