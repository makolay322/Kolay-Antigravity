package app.kolay.antigravity;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * GitHub Releases self-updater: checks manifest.json on app launch (5-minute cooldown),
 * verifies SHA-256 + ECDSA P-256 signature + APK package/version/signing cert, and installs
 * via PackageInstaller.
 */
final class Upd {
    private Upd() {}

    static final String REPO_BASE = "https://github.com/makolay322/Kolay-Antigravity/";
    static final String MANIFEST_URL = REPO_BASE + "releases/latest/download/manifest.json";
    static final String[] UPDATE_PUBLIC_KEYS = {
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEsXrkjys4iqDOFFdaW3jw9bpUO9I4NfmdvY06/pzFW9KwenCJc47TVEFHJqurbQM2Y5+J8uxROHG8ZYjH8XDFow==",
    };

    static final String ACTION_RESULT = "app.kolay.antigravity.INSTALL_RESULT";
    static final String CH = "upd";
    static final int N_READY = 71;
    static final int N_DONE = 72;
    private static final long LAUNCH_COOLDOWN_MS = 5L * 60 * 1000;
    private static final long OFFER_COOLDOWN_MS = 24L * 60 * 60 * 1000;
    private static final long MAX_APK_BYTES = 50L << 20;

    static boolean trustedHost(String host) {
        return host != null && (host.equals("github.com") || host.endsWith(".githubusercontent.com"));
    }

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("upd", Context.MODE_PRIVATE);
    }

    static void check(final Activity a, final boolean force) {
        final Context c = a.getApplicationContext();
        new Thread(() -> {
            String res = run(c, force);
            if (res == null) return;
            if ("ready".equals(res)) {
                a.runOnUiThread(() -> offer(a, force));
            } else if (force) {
                a.runOnUiThread(() -> Toast.makeText(a, res, Toast.LENGTH_SHORT).show());
            }
        }, "upd").start();
    }

    static synchronized String run(Context c, boolean force) {
        SharedPreferences p = sp(c);
        long now = System.currentTimeMillis();
        if (!force && now - p.getLong("last", 0) < LAUNCH_COOLDOWN_MS) {
            return ready(c) ? "ready" : null;
        }
        try {
            byte[] raw = fetch(MANIFEST_URL, 64 << 10);
            p.edit().putLong("last", now).apply();
            JSONObject mf = new JSONObject(new String(raw, "UTF-8"));
            long vc = mf.getLong("versionCode");
            String vn = mf.optString("versionName", String.valueOf(vc));
            String url = mf.getString("url");
            String sha = mf.getString("sha256").toLowerCase(java.util.Locale.US);
            String sig = mf.getString("signature");
            long size = mf.getLong("size");

            if (!url.startsWith(REPO_BASE + "releases/download/")) {
                throw new SecurityException("Beklenmeyen indirme adresi");
            }
            if (size <= 0 || size > MAX_APK_BYTES) {
                throw new IOException("Geçersiz APK boyutu");
            }
            if (vc <= installed(c)) {
                clear(c);
                return "Güncel (" + installedName(c) + ")";
            }
            if (ready(c) && p.getLong("staged_vc", 0) == vc) {
                return "ready";
            }

            File tmp = new File(c.getCacheDir(), "upd.download");
            try {
                download(url, tmp, size);
                String gotSha = Verify.sha256(tmp);
                if (!gotSha.equalsIgnoreCase(sha)) {
                    throw new SecurityException("SHA-256 uyuşmuyor");
                }
                if (!Verify.signature(tmp, Verify.decodeBase64(sig), UPDATE_PUBLIC_KEYS)) {
                    throw new SecurityException("Güncelleme imzası doğrulanamadı");
                }
                checkArchive(c, tmp, vc);

                File dest = staged(c);
                File parent = dest.getParentFile();
                if (parent != null) parent.mkdirs();
                dest.delete();
                if (!tmp.renameTo(dest)) {
                    copy(tmp, dest);
                }
                p.edit()
                    .putLong("staged_vc", vc)
                    .putString("staged_name", vn)
                    .putString("staged_sha", gotSha)
                    .apply();
                return "ready";
            } finally {
                tmp.delete();
            }
        } catch (Exception e) {
            return "Güncelleme denetlenemedi: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    static void offer(final Activity a, boolean force) {
        if (a.isFinishing() || a.isDestroyed() || !ready(a)) return;
        if (force) {
            installFg(a);
            return;
        }
        SharedPreferences p = sp(a);
        long stagedVc = p.getLong("staged_vc", -1);
        long now = System.currentTimeMillis();
        if (stagedVc <= 0) return;
        if (p.getLong("offered_vc", 0) == stagedVc && now - p.getLong("offered_at", 0) < OFFER_COOLDOWN_MS) {
            return;
        }
        p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", now).apply();
        try {
            new AlertDialog.Builder(a)
                .setTitle("Yeni sürüm hazır")
                .setMessage("Antigravity " + stagedName(a) + " indirildi ve doğrulandı. Şimdi kurulsun mu?")
                .setPositiveButton("Şimdi kur", (d, w) -> installFg(a))
                .setNegativeButton("Sonra", (d, w) -> p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", System.currentTimeMillis()).apply())
                .setOnCancelListener(d -> p.edit().putLong("offered_vc", stagedVc).putLong("offered_at", System.currentTimeMillis()).apply())
                .show();
        } catch (RuntimeException ignored) {
            // Avoid BadTokenException if window tears down concurrently.
        }
    }

    static void installFg(Activity a) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Kurulum için önce 'Bu kaynaktan yüklemeye izin ver' ayarını açın.", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        Toast.makeText(a, "Antigravity güncelleniyor…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                install(a);
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, "Güncelleme kurulamadı: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }, "upd-install").start();
    }

    static synchronized void install(Context ctx) throws Exception {
        Context c = ctx.getApplicationContext();
        File apk = staged(c);
        if (!ready(c)) throw new IOException("İndirilmiş güncelleme yok");
        String wantSha = sp(c).getString("staged_sha", "");
        if (wantSha.isEmpty() || !Verify.sha256(apk).equalsIgnoreCase(wantSha)) {
            clear(c);
            throw new IOException("İndirilen dosya bozulmuş, yeniden indirilecek");
        }

        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo si : pi.getMySessions()) {
            if (!si.isActive()) {
                try { pi.abandonSession(si.getSessionId()); } catch (RuntimeException ignored) {}
            }
        }
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = pi.createSession(params);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream o = s.openWrite("antigravity", 0, apk.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                s.fsync(o);
            }
            Intent cb = new Intent(c, UpdReceiver.class).setAction(ACTION_RESULT).setPackage(c.getPackageName());
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            sp(c).edit().putLong("installing_vc", sp(c).getLong("staged_vc", 0)).apply();
            s.commit(PendingIntent.getBroadcast(c, id, cb, fl).getIntentSender());
        } catch (Exception e) {
            try { pi.abandonSession(id); } catch (Exception ignored) {}
            throw e;
        }
    }

    static void afterUpdate(Context c) {
        long vc = sp(c).getLong("installing_vc", 0);
        sp(c).edit().remove("installing_vc").apply();
        ready(c);
        if (vc > 0 && installed(c) >= vc) {
            notify(c, N_DONE, "Antigravity güncellendi (" + installedName(c) + ")", "Açmak için dokunun.", openApp(c));
        }
    }

    static Intent openApp(Context c) {
        return new Intent(c, MainActivity.class)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @SuppressWarnings("deprecation")
    static void notify(Context c, int nid, String title, String text, Intent target) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CH, "Uygulama güncellemesi", NotificationManager.IMPORTANCE_DEFAULT));
                b = new Notification.Builder(c, CH).setTimeoutAfter(24L * 3600 * 1000);
            } else {
                b = new Notification.Builder(c);
            }
            PendingIntent pi = PendingIntent.getActivity(c, nid, target, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(nid, b.setSmallIcon(R.drawable.ic_stat_app)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build());
        } catch (Exception ignored) {}
    }

    static void clearNotifs(Context c) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.cancel(N_DONE);
                nm.cancel(N_READY);
            }
        } catch (Exception ignored) {}
    }

    static File staged(Context c) {
        return new File(new File(c.getFilesDir(), "upd"), "Antigravity.apk");
    }

    static String stagedName(Context c) {
        return ready(c) ? sp(c).getString("staged_name", "") : "";
    }

    static boolean ready(Context c) {
        long vc = sp(c).getLong("staged_vc", 0);
        if (vc > installed(c) && staged(c).isFile()) return true;
        if (vc != 0 || staged(c).exists()) clear(c);
        return false;
    }

    static void clear(Context c) {
        staged(c).delete();
        sp(c).edit()
            .remove("staged_vc")
            .remove("staged_name")
            .remove("staged_sha")
            .remove("offered_vc")
            .remove("offered_at")
            .apply();
    }

    @SuppressWarnings("deprecation")
    private static void checkArchive(Context c, File apk, long vc) {
        PackageManager pm = c.getPackageManager();
        if (Build.VERSION.SDK_INT >= 28) {
            PackageInfo n = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (n == null || !c.getPackageName().equals(n.packageName)) throw new SecurityException("Paket adı uyuşmuyor");
            if (n.getLongVersionCode() != vc) throw new SecurityException("Sürüm numarası manifest ile uyuşmuyor");
            PackageInfo mine;
            try {
                mine = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            } catch (PackageManager.NameNotFoundException e) {
                throw new SecurityException("Mevcut imza okunamadı");
            }
            if (n.signingInfo == null || mine.signingInfo == null) throw new SecurityException("APK imzası okunamadı");
            for (Signature x : n.signingInfo.getApkContentsSigners()) {
                for (Signature y : mine.signingInfo.getApkContentsSigners()) {
                    if (x.equals(y)) return;
                }
            }
            throw new SecurityException("APK imzası bu uygulamayla aynı değil");
        } else {
            PackageInfo n = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (n == null || !c.getPackageName().equals(n.packageName)) throw new SecurityException("Paket adı uyuşmuyor");
            if (n.versionCode != vc) throw new SecurityException("Sürüm numarası manifest ile uyuşmuyor");
            PackageInfo mine;
            try {
                mine = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
            } catch (PackageManager.NameNotFoundException e) {
                throw new SecurityException("Mevcut imza okunamadı");
            }
            if (n.signatures == null || mine.signatures == null) throw new SecurityException("APK imzası okunamadı");
            for (Signature x : n.signatures) {
                for (Signature y : mine.signatures) {
                    if (x.equals(y)) return;
                }
            }
            throw new SecurityException("APK imzası bu uygulamayla aynı değil");
        }
    }

    @SuppressWarnings("deprecation")
    static long installed(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    static String installedName(Context c) {
        try {
            String n = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return n == null ? "" : n;
        } catch (Exception e) {
            return "";
        }
    }

    private static HttpURLConnection open(String u) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "kolay-antigravity");
        conn.setInstanceFollowRedirects(true);
        return conn;
    }

    private static void requireTrusted(HttpURLConnection c) {
        URL u = c.getURL();
        if (!"https".equals(u.getProtocol()) || !trustedHost(u.getHost())) {
            throw new SecurityException("Güvenilmeyen sunucu: " + u.getHost());
        }
    }

    private static byte[] fetch(String u, int max) throws IOException {
        HttpURLConnection c = open(u);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            requireTrusted(c);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > max) throw new IOException("Yanıt çok büyük");
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    private static void download(String u, File to, long expected) throws IOException {
        HttpURLConnection c = open(u);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            requireTrusted(c);
            long total = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > expected) throw new IOException("Dosya beklenenden büyük");
                    out.write(buf, 0, n);
                }
            }
            if (total != expected) throw new IOException("İndirme eksik");
        } finally {
            c.disconnect();
        }
    }

    private static void copy(File a, File b) throws IOException {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }
}
