> [!IMPORTANT]
> **This repository is archived.** No further updates will be published.
> The **last compatible release** is **[`v1.3.2`](https://github.com/makolay322/Kolay-Antigravity/releases/tag/v1.3.2)** (Android 7.0+ / API 24+). For active Kolay projects, see **[Kolay Projects](https://github.com/makolay322/makolay322)**.

<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Antigravity" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Antigravity/releases/tag/v1.3.2"><img alt="Final release v1.3.2" src="https://img.shields.io/badge/final%20release-v1.3.2-D97757"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Archived" src="https://img.shields.io/badge/status-archived-6B7280">
</p>

# Kolay Antigravity *(Archived)*

A lightweight, zero-dependency fullscreen Android WebView client that opened [antigravity.google.com Remote Control](https://antigravity.google.com/remote/view/remote-control) directly without browser chrome.

## Last Compatible Release

- **Final release:** **[`v1.3.2`](https://github.com/makolay322/Kolay-Antigravity/releases/tag/v1.3.2)** (`Antigravity.apk`, Android 7.0+ / API 24+, ~53 KB)
- Existing release artifacts remain downloadable for archival use, but the app is no longer maintained or included in the active Kolay Hub catalog.

## Historical Features

| Feature | Description |
|---|---|
| **Direct Remote Control** | Opened `/remote/view/remote-control` directly on launch for immediate access to running Remote Control instances. |
| **Fullscreen & cutout support** | Edge-to-edge layout with hidden status bar and display cutout handling while preserving keyboard, 3-button navigation, and HTML5 fullscreen video. |
| **Theme-aware native surfaces** | Followed light and dark system themes with a themed error screen, adaptive monochrome icon, and slim top progress bar. |
| **Session, file & download support** | Handled Google sign-in popups in a compact overlay and supported multi-file uploads plus `http(s)` / `data:` / `blob:` downloads. |
| **Zero-dependency build** | Compiled directly with the Android SDK (`aapt2`/`javac`) — no Gradle dependencies or background services. |
| **Signed release verification (historical)** | In `v1.3.2`, verified release `manifest.json` SHA-256, ECDSA P-256 signature, and signing certificate before installing via `PackageInstaller`. |

## Security & Privacy

- Contains **no secret keys, local server addresses, or personal data**; browser sessions stay strictly inside the on-device WebView.
- Enforces HTTPS only (`MIXED_CONTENT_NEVER_ALLOW`) and validates download hosts.
- Minimal permissions in `v1.3.2`: `INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES`, and `POST_NOTIFICATIONS`.

## Build from Source (Archival)

Requires `ANDROID_HOME` (`platforms/android-34`, `build-tools/34.0.0`) and JDK 17:

```bash
./build.sh
```

Set `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE`, and `KEY_ALIAS` for signed output.

## License

[MIT](LICENSE)

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Antigravity" width="84"><br><sub>Kolay Antigravity (Archived · Final release v1.3.2) · <a href="LICENSE">MIT License</a></sub></p>
