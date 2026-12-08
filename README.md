<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Antigravity" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Antigravity/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/makolay322/Kolay-Antigravity?label=latest%20release&color=D97757"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Single APK" src="https://img.shields.io/badge/size-~53%20KB-B6A4FF">
  <img alt="ECDSA signed updates" src="https://img.shields.io/badge/updates-ECDSA%20signed-4C6FD9">
</p>

<p align="center">
  <a href="#-features">Features</a> ·
  <a href="#-installation">Install</a> ·
  <a href="#%EF%B8%8F-how-it-works">How it works</a> ·
  <a href="#-security">Security</a> ·
  <a href="#-build-from-source">Build</a>
</p>

> **Antigravity** is a lightweight Android client that opens the [antigravity.google.com Remote Control](https://antigravity.google.com/remote/view/remote-control) instance list directly in a fullscreen WebView with no address bar.
> On launch, it checks GitHub Releases for new versions, **verifies the ECDSA P-256 signature**, and updates itself.

<p align="center"><a href="https://github.com/makolay322/Kolay-Antigravity/releases/latest"><b>⬇ Download Antigravity.apk</b></a></p>

## ✨ Features

| Feature | Description |
|---|---|
| **Direct Remote Control** | Opens directly to `/remote/view/remote-control` on launch so you can select and use running Remote Control instances right away. |
| **True fullscreen & notch support** | Edge-to-edge view with hidden status bar and display cutout support; preserves keyboard, 3-button navigation, and HTML5 fullscreen video. |
| **Theme-aware native surfaces** | Follows light (**Kağıt atlas** / Paper Atlas) and dark (**Takımyıldız** / Constellation) system themes live; provides a themed error screen, adaptive monochrome icon, and slim top loading bar. |
| **Session, file, and download support** | Handles Google sign-in popups in a compact overlay with a title bar; supports multi-file uploads and `http(s)` / `data:` / `blob:` downloads. |
| **Self-update on launch** | Checks `manifest.json` on each launch (every 5 min); updates via `PackageInstaller` with user confirmation after SHA-256 + ECDSA P-256 signature + certificate verification. |
| **Ultra-lightweight build** | Compiled with the pure Android SDK—no external libraries, Gradle dependencies, or background services. |

## 📲 Installation

1. Download and install **`Antigravity.apk`** from [Releases](https://github.com/makolay322/Kolay-Antigravity/releases/latest).
2. On your first update, if Android prompts, enable **“Allow from this source”** once.
3. Subsequent versions are downloaded automatically on app launch, verified cryptographically, and installed via the update prompt.

> [!TIP]
> This repository contains **no secret keys, local server addresses, or personal data**. Your session and Google sign-in stay strictly inside the WebView on your phone.

## ⚙️ How it works

```
 push to main (code) ──► GitHub Actions (release.yml) ──► Release vX: Antigravity.apk + manifest.json
                 build · sign with keystore ·                 │  (SHA-256 + ECDSA P-256 signature)
                 ECDSA update signature                       ▼
 Phone: launch ──► check manifest.json (5 min) ──► download & verify ──► install via PackageInstaller
```

## 🔒 Security

- **Verified update chain:** Every release requires a SHA-256 digest, an ECDSA P-256 signature verified against the embedded public key, and matching APK package/version/certificate.
- **HTTPS only:** Non-`https://` mixed content (`MIXED_CONTENT_NEVER_ALLOW`) and unexpected download hosts are rejected.
- **Minimal permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES`, and `POST_NOTIFICATIONS` for update alerts.

## 🛠 Build from source

Requires `ANDROID_HOME` (Android SDK `platforms/android-34` and `build-tools/34.0.0`) and JDK 17:

```bash
./build.sh
```

For signed output, `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE`, and `KEY_ALIAS` can be set.

## 📄 License

[MIT](LICENSE)

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Antigravity" width="84"><br><sub>Antigravity · MIT License · <a href="LICENSE">LICENSE</a></sub></p>
