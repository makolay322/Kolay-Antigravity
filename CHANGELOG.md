# Değişiklik Günlüğü

## 1.3.1
- Açılışta `setContentView()` öncesinde pencere/inset denetleyicisi çağrısından kaynaklanabilen çökme giderildi (`prepareWindow` + ekleme sonrası `applySystemBars`).
- `WindowInsetsController`, inset dinleyicisi, çoklu pencere (`openPopupWindow`), `WebView` kurtarma, düğme `RippleDrawable` maskesi ve güncelleme diyaloğu için yaşam döngüsü korumaları eklendi.
- Tanıtım banner (`banner.svg`) sağ kenar boşluğu dengelendi.

## 1.3.0
- 3 tema (`Takımyıldız`, `Sıcak gece`, `Kağıt atlas`) uyumlu, dış çizgisiz (stroke-free) yeni adaptive ikon, `monochrome` simge ve modern SVG görseller eklendi.
- Bildirim/durum çubuğu gizli gerçek tam ekran modu, çentik (`displayCutout`), klavye (`ime`) ve HTML5 video tam ekran desteği eklendi.
- Tema uyumlu hata/popup üst çubuğu, çoklu dosya yükleme ve indirme desteği eklendi.

## 1.2.0
- Resmi neon logo, GitHub Releases açılış güncelleyicisi (SHA-256 + ECDSA P-256) ve temiz açık kaynak düzeni yayınlandı.
