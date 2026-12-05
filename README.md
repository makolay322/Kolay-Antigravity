<p align="center"><img src="docs/assets/banner.svg" alt="Kolay Antigravity" width="100%"></p>

<p align="center">
  <a href="https://github.com/makolay322/Kolay-Antigravity/releases/latest"><img alt="Son sürüm" src="https://img.shields.io/github/v/release/makolay322/Kolay-Antigravity?label=son%20s%C3%BCr%C3%BCm&color=00C9E0"></a>
  <img alt="Android 7+" src="https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Tek APK" src="https://img.shields.io/badge/boyut-~50%20KB-B86BFF">
  <img alt="Güncelleme imzalı" src="https://img.shields.io/badge/g%C3%BCncelleme-ECDSA%20imzal%C4%B1-FF2BD6">
</p>

<p align="center">
  <a href="#-özellikler">Özellikler</a> ·
  <a href="#-kurulum">Kurulum</a> ·
  <a href="#%EF%B8%8F-nasıl-çalışır">Nasıl çalışır</a> ·
  <a href="#-güvenlik">Güvenlik</a> ·
  <a href="#-kaynaktan-derleme">Derleme</a>
</p>

> **Antigravity**, [antigravity.google.com Remote Control](https://antigravity.google.com/remote/view/remote-control) örnek listesini adres çubuğu olmadan, tam ekran WebView içinde doğrudan açan hafif Android istemcisidir.
> Açılışta GitHub Releases üzerinden yeni sürümü denetler, **ECDSA P-256 imzasını doğrular** ve kendini günceller.

<p align="center"><a href="https://github.com/makolay322/Kolay-Antigravity/releases/latest"><b>⬇ Antigravity.apk'yı indir</b></a></p>

## ✨ Özellikler

| Özellik | Açıklama |
|---|---|
| **Doğrudan Remote Control** | Uygulama açılır açılmaz `/remote/view/remote-control` görünümüne gider; çalışan Remote Control örneklerini seçip kullanmayı sağlar. |
| **Tam ekran ve akış içi** | Tarayıcı adres çubuğu yoktur; ince üst yükleme çubuğu, aydınlık/karanlık tema uyumu, dosya seçici ve indirme desteği içerir. |
| **Oturum kalıcılığı** | WebView çerezleri ve Google oturum pencereleri (popup) uygulama içinde yönetilir; dış bağlantılar sistem tarayıcısına yönlendirilir. |
| **Açılışta kendini güncelleme** | Her açılışta (5 dk aralıkla) `manifest.json` denetlenir; SHA-256 + ECDSA P-256 imza + sertifika kontrolünden sonra kullanıcı onayıyla `PackageInstaller` üzerinden güncellenir. |
| **Ultra hafif yapı** | Harici kütüphane, Gradle bağımlılığı veya arka plan servisi olmadan saf Android SDK ile derlenir. |

## 📲 Kurulum

1. [Releases](https://github.com/makolay322/Kolay-Antigravity/releases/latest) sayfasından **`Antigravity.apk`** dosyasını indirip kurun.
2. İlk kez güncellerken Android isterse **“Bu kaynaktan yüklemeye izin ver”** seçeneğini bir kez açın.
3. Sonraki sürümler uygulama açıldığında otomatik indirilir, imzası doğrulanır ve **Şimdi kur** diyalogu ile yüklenir.

> [!TIP]
> Bu depoda **hiçbir gizli anahtar, yerel sunucu adresi veya kişisel veri** bulunmaz. Oturum ve Google girişi yalnızca telefonunuzdaki WebView içinde kalır.

## ⚙️ Nasıl çalışır

```
 main'e push ──► GitHub Actions (release.yml) ──► Release vX: Antigravity.apk + manifest.json
                 derle · keystore ile imzala ·              │  (SHA-256 + ECDSA P-256 imzası)
                 ECDSA güncelleme imzası                    ▼
 Telefon: açılış ──► manifest.json denetle (5 dk) ──► indir & doğrula ──► PackageInstaller ile kur
```

## 🔒 Güvenlik

- **Doğrulanmış güncelleme zinciri:** Her sürümde SHA-256 özeti, uygulamaya gömülü açık anahtara karşı ECDSA P-256 imzası ve APK paket/sürüm/sertifika eşleşmesi zorunludur.
- **Yalnızca HTTPS:** `https://` dışındaki karma içerik (`MIXED_CONTENT_NEVER_ALLOW`) ve beklenmeyen indirme sunucuları reddedilir.
- **Minimum izinler:** `INTERNET`, `ACCESS_NETWORK_STATE`, `REQUEST_INSTALL_PACKAGES` ve güncelleme bildirimi için `POST_NOTIFICATIONS`.

## 🛠 Kaynaktan derleme

`ANDROID_HOME` ortam değişkeni (Android SDK `platforms/android-34` ve `build-tools/34.0.0`) ve JDK 17 gerekir:

```bash
./build.sh
```

İmzalı çıkış için `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE` ve `KEY_ALIAS` tanımlanabilir.

---

<p align="center"><img src="docs/assets/logo.svg" alt="Kolay Antigravity" width="84"><br><sub>Antigravity · MIT Lisansı · <a href="LICENSE">LICENSE</a></sub></p>
