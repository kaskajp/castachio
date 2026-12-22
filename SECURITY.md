# Security

## Report a vulnerability

Please email [g@4z.nu](mailto:g@4z.nu) with “Castachio security” in the subject. Keep suspected vulnerabilities out of public issues and pull requests.

Include the app version or commit, Android version, expected behavior, observed impact and steps to reproduce using your own devices and non-sensitive media. Omit pairing codes, private keys, signed media links, personal addresses and raw device logs. Reports for the latest preview and main are most useful.

## Using the receiver

Use a trusted local network. Keep the receiver off the public internet. Discovery and plain HTTP traffic are unencrypted. Direct playback requests can arrive without a pairing code. Only approve a host you recognize after starting playback yourself. Redirects and playlists may contact other hosts. Leaving Castachio stops the receiver.

See the [privacy policy](https://castachio.com/privacy/) for what stays on the TV and what media hosts may receive.

## Building safely

Build untrusted changes in an isolated environment with no access to signing keys or other credentials. Use the wrapper and pinned source archives described in the [build guide](android/README.md). Only sign releases from reviewed source.
