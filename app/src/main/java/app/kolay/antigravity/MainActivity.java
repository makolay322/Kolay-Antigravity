package app.kolay.antigravity;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Base64;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fullscreen chromeless WebView opening Antigravity Remote Control instances directly. */
@SuppressLint("SetJavaScriptEnabled")
public final class MainActivity extends Activity {
    private static final String START_URL = "https://antigravity.google.com/remote/view/remote-control";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_NOTIF_PERM = 1002;
    private static final long BACK_EXIT_WINDOW_MS = 2000L;
    private static final int MAX_DATA_DOWNLOAD_BYTES = 25 << 20;

    private static final Pattern CD_RFC5987 = Pattern.compile(
            "filename\\*\\s*=\\s*([^']*)'[^']*'([^;]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CD_PLAIN = Pattern.compile(
            "filename\\s*=\\s*\"([^\"]*)\"|filename\\s*=\\s*([^;]+)", Pattern.CASE_INSENSITIVE);

    private FrameLayout root;
    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout errorOverlay;
    private TextView errorTitle;
    private TextView errorMsg;
    private TextView retryBtn;
    private TextView homeBtn;

    private LinearLayout popupContainer;
    private LinearLayout popupHeader;
    private TextView popupTitle;
    private TextView popupHost;
    private TextView popupCloseBtn;
    private View popupDivider;
    private ProgressBar popupProgress;
    private FrameLayout popupBody;
    private LinearLayout popupErrorBox;
    private TextView popupErrorTitle;
    private TextView popupErrorMsg;
    private TextView popupRetryBtn;
    private TextView popupErrCloseBtn;
    private WebView popupWebView;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private ValueCallback<Uri[]> fileCallback;
    private boolean nightMode;
    private int cutTop;
    private long lastBackPressMs;
    private String lastUrl = START_URL;
    private String lastPopupUrl = "";
    static volatile boolean foreground;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        nightMode = isNight(getResources().getConfiguration());
        prepareWindow();

        root = new FrameLayout(this);
        root.setBackgroundColor(bgColor());

        webView = createPrimaryWebView();
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setIndeterminate(false);
        progressBar.setProgress(12);
        progressBar.setProgressTintList(ColorStateList.valueOf(accentColor()));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x00000000));
        progressBar.setVisibility(View.VISIBLE);
        root.addView(progressBar, new FrameLayout.LayoutParams(-1, Math.max(3, dp(3)), Gravity.TOP));

        errorOverlay = buildErrorOverlay();
        errorOverlay.setVisibility(View.GONE);
        root.addView(errorOverlay, new FrameLayout.LayoutParams(-1, -1));

        popupContainer = buildPopupContainer();
        popupContainer.setVisibility(View.GONE);
        root.addView(popupContainer, new FrameLayout.LayoutParams(-1, -1));

        root.setOnApplyWindowInsetsListener((v, insets) -> handleWindowInsets(insets));
        setContentView(root);
        root.post(() -> {
            applySystemBars();
            requestNotifPermissionOnce();
        });
        applyCutoutTopPadding();

        webView.loadUrl(START_URL);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applySystemBars();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        nightMode = isNight(newConfig);
        applySystemBars();
        applyTheme();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Upd.check(this, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        Upd.clearNotifs(this);
        if (webView != null) webView.onResume();
        if (popupWebView != null) popupWebView.onResume();
    }

    @Override
    protected void onPause() {
        foreground = false;
        CookieManager.getInstance().flush();
        if (popupWebView != null) popupWebView.onPause();
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        customView = null;
        customViewCallback = null;
        closePopup();
        destroyWebView(webView);
        webView = null;
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
            return;
        }
        if (popupWebView != null) {
            if (popupWebView.canGoBack()) {
                popupWebView.goBack();
            } else {
                closePopup();
            }
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBackPressMs > BACK_EXIT_WINDOW_MS) {
            lastBackPressMs = now;
            Toast.makeText(this, "Çıkmak için tekrar geri basın", Toast.LENGTH_SHORT).show();
            return;
        }
        super.onBackPressed();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && fileCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null && clip.getItemCount() > 0) {
                    List<Uri> uris = new ArrayList<>(clip.getItemCount());
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        Uri u = clip.getItemAt(i).getUri();
                        if (u != null) uris.add(u);
                    }
                    if (!uris.isEmpty()) results = uris.toArray(new Uri[0]);
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            if (results == null) {
                results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            }
            fileCallback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    private void requestNotifPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || isFinishing() || isDestroyed()) return;
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences sp = getSharedPreferences("ui", MODE_PRIVATE);
        if (sp.getBoolean("asked_notif", false)) return;
        sp.edit().putBoolean("asked_notif", true).apply();
        try {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        } catch (RuntimeException ignored) {
            // Some OEM ROMs may throw if permission dialog cannot open during teardown.
        }
    }

    private void prepareWindow() {
        Window w = getWindow();
        if (w == null) return;
        try {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);

            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                        ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                w.setAttributes(lp);
            }

            if (Build.VERSION.SDK_INT >= 29) {
                w.setStatusBarContrastEnforced(false);
                w.setNavigationBarContrastEnforced(false);
            }

            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
            }
        } catch (RuntimeException ignored) {
            // Protect against OEM ROM restrictions before decor installation.
        }
    }

    private void applySystemBars() {
        if (isFinishing() || isDestroyed()) return;
        Window w = getWindow();
        if (w == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController ic = w.getInsetsController();
                if (ic != null) {
                    ic.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    if (customView != null) {
                        ic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    } else {
                        ic.show(WindowInsets.Type.navigationBars());
                        ic.hide(WindowInsets.Type.statusBars());
                    }
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(nightMode ? 0 : mask, mask);
                }
            } else {
                configureLegacySystemUi(w);
            }
        } catch (RuntimeException ignored) {
            // Avoid crashes from OEM WindowInsetsController implementations.
        }
    }

    @SuppressWarnings("deprecation")
    private void configureLegacySystemUi(Window w) {
        int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN;
        if (customView != null) {
            flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
        }
        if (!nightMode) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    private WindowInsets handleWindowInsets(WindowInsets insets) {
        if (insets == null || root == null) return insets;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets nav = insets.getInsets(WindowInsets.Type.navigationBars());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
                int left = Math.max(nav.left, cut.left);
                int right = Math.max(nav.right, cut.right);
                int bottom = ime.bottom > 0 ? ime.bottom : (nav.bottom > dp(32) ? nav.bottom : 0);
                cutTop = cut.top;
                applyRootPadding(left, 0, right, bottom);
                applyCutoutTopPadding();
                return WindowInsets.CONSUMED;
            }
            return handleLegacyInsets(insets);
        } catch (RuntimeException e) {
            return insets;
        }
    }

    @SuppressWarnings("deprecation")
    private WindowInsets handleLegacyInsets(WindowInsets insets) {
        int cutLeft = 0;
        int cutRight = 0;
        int cutTopVal = 0;
        if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
            DisplayCutout dc = insets.getDisplayCutout();
            cutLeft = dc.getSafeInsetLeft();
            cutRight = dc.getSafeInsetRight();
            cutTopVal = dc.getSafeInsetTop();
        }
        int left = Math.max(insets.getSystemWindowInsetLeft(), cutLeft);
        int right = Math.max(insets.getSystemWindowInsetRight(), cutRight);
        int bottom = insets.getSystemWindowInsetBottom();
        cutTop = cutTopVal;
        applyRootPadding(left, 0, right, bottom);
        applyCutoutTopPadding();
        return insets.consumeSystemWindowInsets();
    }

    private void applyRootPadding(int left, int top, int right, int bottom) {
        if (root.getPaddingLeft() != left
                || root.getPaddingTop() != top
                || root.getPaddingRight() != right
                || root.getPaddingBottom() != bottom) {
            root.setPadding(left, top, right, bottom);
        }
    }

    private void applyCutoutTopPadding() {
        int topPad = Math.max(cutTop, dp(16));
        if (errorOverlay != null) {
            int pad = dp(28);
            errorOverlay.setPadding(pad, topPad, pad, pad);
        }
        if (popupHeader != null) {
            popupHeader.setPadding(dp(16), topPad, dp(6), dp(8));
        }
    }

    private WebView createPrimaryWebView() {
        WebView w = new WebView(this);
        configureWebView(w, false);

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleNavigation(req.getUrl(), false);
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                if (isFinishing() || isDestroyed()) return;
                if (isHttpUriString(url)) lastUrl = url;
                hideError();
                if (progressBar.getVisibility() != View.VISIBLE) {
                    progressBar.setProgress(12);
                    progressBar.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                if (!isFinishing() && !isDestroyed()) {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (isFinishing() || isDestroyed()) return;
                if (req.isForMainFrame()) {
                    progressBar.setVisibility(View.GONE);
                    CharSequence desc = err != null ? err.getDescription() : null;
                    showError(desc != null && desc.length() > 0 ? desc.toString() : "Bilinmeyen ağ hatası");
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                recoverPrimaryWebView(v);
                return true;
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                if (isFinishing() || isDestroyed()) return;
                if (p >= 100) {
                    progressBar.setProgress(100);
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setProgress(Math.max(p, 10));
                    progressBar.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                return openPopupWindow(resultMsg);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                return launchFileChooser(cb, params);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                showCustomView(view, callback);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }
        });

        w.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                handleDownload(w, url, userAgent, contentDisposition, mimetype));
        return w;
    }

    private void showCustomView(View view, WebChromeClient.CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        customView = view;
        customViewCallback = callback;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view.setBackgroundColor(Color.BLACK);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        applySystemBars();
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
        applySystemBars();
    }

    private void configureWebView(WebView w, boolean isPopup) {
        w.setBackgroundColor(bgColor());
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(!isPopup);

        String ua = s.getUserAgentString();
        if (ua != null) {
            ua = ua.replace("; wv)", ")")
                    .replace("; wv;", ";")
                    .replaceAll("\\s*Version/\\d+\\.\\d+", "");
            s.setUserAgentString(ua);
        }

        w.addJavascriptInterface(new DownloadBridge(), "AntigravityDl");

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);
    }

    private boolean handleNavigation(Uri u, boolean isPopup) {
        if (u == null) return false;
        String sc = u.getScheme();
        if ("about".equalsIgnoreCase(sc) || "about:blank".equalsIgnoreCase(u.toString())) {
            return false;
        }
        String h = u.getHost();
        if ("http".equalsIgnoreCase(sc) || "https".equalsIgnoreCase(sc)) {
            if (h != null && isInternalHost(h)) return false;
        }
        openExternal(u);
        if (isPopup) closePopup();
        return true;
    }

    private LinearLayout buildPopupContainer() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(bgColor());
        container.setClickable(true);

        popupHeader = new LinearLayout(this);
        popupHeader.setOrientation(LinearLayout.HORIZONTAL);
        popupHeader.setGravity(Gravity.CENTER_VERTICAL);
        popupHeader.setBackgroundColor(surfaceColor());

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);

        popupTitle = new TextView(this);
        popupTitle.setText("Oturum");
        popupTitle.setTextSize(14);
        popupTitle.setTypeface(Typeface.DEFAULT_BOLD);
        popupTitle.setTextColor(inkColor());
        popupTitle.setSingleLine(true);
        popupTitle.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(popupTitle);

        popupHost = new TextView(this);
        popupHost.setTextSize(11);
        popupHost.setTextColor(subColor());
        popupHost.setSingleLine(true);
        popupHost.setEllipsize(TextUtils.TruncateAt.END);
        popupHost.setVisibility(View.GONE);
        meta.addView(popupHost);

        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, -2, 1f);
        metaLp.rightMargin = dp(8);
        popupHeader.addView(meta, metaLp);

        popupCloseBtn = new TextView(this);
        popupCloseBtn.setText("✕");
        popupCloseBtn.setTextSize(18);
        popupCloseBtn.setTextColor(inkColor());
        popupCloseBtn.setGravity(Gravity.CENTER);
        popupCloseBtn.setMinimumWidth(dp(48));
        popupCloseBtn.setMinimumHeight(dp(48));
        popupCloseBtn.setContentDescription("Kapat");
        styleIconButton(popupCloseBtn);
        popupCloseBtn.setOnClickListener(v -> closePopup());
        popupHeader.addView(popupCloseBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));

        container.addView(popupHeader, new LinearLayout.LayoutParams(-1, -2));

        popupDivider = new View(this);
        popupDivider.setBackgroundColor(lineColor());
        container.addView(popupDivider, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

        popupProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        popupProgress.setMax(100);
        popupProgress.setIndeterminate(false);
        popupProgress.setProgressTintList(ColorStateList.valueOf(accentColor()));
        popupProgress.setProgressBackgroundTintList(ColorStateList.valueOf(0x00000000));
        popupProgress.setVisibility(View.GONE);
        container.addView(popupProgress, new LinearLayout.LayoutParams(-1, Math.max(2, dp(2))));

        popupBody = new FrameLayout(this);
        popupErrorBox = buildPopupErrorBox();
        popupErrorBox.setVisibility(View.GONE);
        popupBody.addView(popupErrorBox, new FrameLayout.LayoutParams(-1, -1));
        container.addView(popupBody, new LinearLayout.LayoutParams(-1, 0, 1f));

        return container;
    }

    private LinearLayout buildPopupErrorBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(bgColor());
        box.setClickable(true);
        int pad = dp(24);
        box.setPadding(pad, pad, pad, pad);

        popupErrorTitle = new TextView(this);
        popupErrorTitle.setText("Sayfa yüklenemedi");
        popupErrorTitle.setTextSize(19);
        popupErrorTitle.setTypeface(Typeface.DEFAULT_BOLD);
        popupErrorTitle.setTextColor(inkColor());
        popupErrorTitle.setGravity(Gravity.CENTER);
        box.addView(popupErrorTitle);

        popupErrorMsg = new TextView(this);
        popupErrorMsg.setTextSize(14);
        popupErrorMsg.setTextColor(subColor());
        popupErrorMsg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
        msgLp.topMargin = dp(10);
        box.addView(popupErrorMsg, msgLp);

        popupRetryBtn = makeButton("Tekrar dene", true);
        popupRetryBtn.setOnClickListener(v -> {
            popupErrorBox.setVisibility(View.GONE);
            if (popupWebView != null && !lastPopupUrl.isEmpty()) {
                popupWebView.loadUrl(lastPopupUrl);
            }
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(20);
        box.addView(popupRetryBtn, retryLp);

        popupErrCloseBtn = makeButton("Kapat", false);
        popupErrCloseBtn.setOnClickListener(v -> closePopup());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-2, -2);
        closeLp.topMargin = dp(10);
        box.addView(popupErrCloseBtn, closeLp);

        return box;
    }

    private boolean openPopupWindow(Message resultMsg) {
        if (isFinishing() || isDestroyed() || resultMsg == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) {
            closePopup();
            return false;
        }
        closePopup();
        popupTitle.setText("Oturum");
        popupHost.setText("");
        popupHost.setVisibility(View.GONE);
        popupProgress.setProgress(12);
        popupProgress.setVisibility(View.VISIBLE);
        popupErrorBox.setVisibility(View.GONE);
        lastPopupUrl = "";

        WebView popup = new WebView(this);
        configureWebView(popup, true);
        popup.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleNavigation(req.getUrl(), true);
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                if (isFinishing() || isDestroyed()) return;
                popupErrorBox.setVisibility(View.GONE);
                if (isHttpUriString(url)) lastPopupUrl = url;
                updatePopupMeta(v.getTitle(), url);
                if (popupProgress.getVisibility() != View.VISIBLE) {
                    popupProgress.setProgress(12);
                    popupProgress.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                if (isFinishing() || isDestroyed()) return;
                popupProgress.setVisibility(View.GONE);
                updatePopupMeta(v.getTitle(), url);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (isFinishing() || isDestroyed()) return;
                if (req.isForMainFrame()) {
                    popupProgress.setVisibility(View.GONE);
                    CharSequence desc = err != null ? err.getDescription() : null;
                    popupErrorMsg.setText(desc != null && desc.length() > 0 ? desc.toString() : "Bilinmeyen ağ hatası");
                    popupErrorBox.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                closePopup();
                return true;
            }
        });
        popup.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                if (isFinishing() || isDestroyed()) return;
                if (p >= 100) {
                    popupProgress.setProgress(100);
                    popupProgress.setVisibility(View.GONE);
                } else {
                    popupProgress.setProgress(Math.max(p, 10));
                    popupProgress.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onReceivedTitle(WebView v, String title) {
                updatePopupMeta(title, v.getUrl());
            }

            @Override
            public void onCloseWindow(WebView window) {
                closePopup();
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                return launchFileChooser(cb, params);
            }
        });
        popup.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                handleDownload(popup, url, userAgent, contentDisposition, mimetype));

        popupWebView = popup;
        popupBody.addView(popup, 0, new FrameLayout.LayoutParams(-1, -1));
        applyCutoutTopPadding();
        popupContainer.setVisibility(View.VISIBLE);

        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(popup);
        resultMsg.sendToTarget();
        return true;
    }

    private void updatePopupMeta(String title, String url) {
        if (title != null && !title.trim().isEmpty() && !"about:blank".equalsIgnoreCase(title.trim())) {
            popupTitle.setText(title.trim());
        }
        String host = null;
        if (isHttpUriString(url)) {
            host = Uri.parse(url).getHost();
        }
        if (host != null && !host.isEmpty()) {
            popupHost.setText(host);
            popupHost.setVisibility(View.VISIBLE);
        } else {
            popupHost.setVisibility(View.GONE);
        }
    }

    private void closePopup() {
        if (popupWebView != null) {
            destroyWebView(popupWebView);
            popupWebView = null;
        }
        if (popupErrorBox != null) {
            popupErrorBox.setVisibility(View.GONE);
        }
        if (popupContainer != null) {
            popupContainer.setVisibility(View.GONE);
        }
    }

    private void recoverPrimaryWebView(WebView crashed) {
        destroyWebView(crashed);
        if (isFinishing() || isDestroyed() || root == null) {
            webView = null;
            return;
        }
        webView = createPrimaryWebView();
        root.addView(webView, 0, new FrameLayout.LayoutParams(-1, -1));
        webView.loadUrl(lastUrl != null ? lastUrl : START_URL);
    }

    private static void destroyWebView(WebView w) {
        if (w == null) return;
        w.stopLoading();
        ViewGroup parent = (ViewGroup) w.getParent();
        if (parent != null) parent.removeView(w);
        w.destroy();
    }

    private boolean launchFileChooser(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams params) {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
        }
        fileCallback = cb;
        try {
            Intent intent = params.createIntent();
            if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            startFileChooserForResult(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            fileCallback = null;
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private void startFileChooserForResult(Intent intent) {
        startActivityForResult(intent, REQ_FILE_CHOOSER);
    }

    private void handleDownload(WebView v, String url, String userAgent, String contentDisposition, String mimetype) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "İndirme açılamadı", Toast.LENGTH_SHORT).show();
            return;
        }
        if (url.startsWith("data:")) {
            saveDataDownload(url, "", mimetype);
            return;
        }
        if (url.startsWith("blob:")) {
            if (Build.VERSION.SDK_INT < 29) {
                Toast.makeText(this, "Bu sürümde blob indirmesi desteklenmiyor", Toast.LENGTH_SHORT).show();
                return;
            }
            String js = "(function(){fetch(" + JSONObject.quote(url) + ").then(function(r){return r.blob();})"
                    + ".then(function(b){var f=new FileReader();"
                    + "f.onload=function(){AntigravityDl.saveDataUrl(f.result,'',b.type||'');};"
                    + "f.onerror=function(){AntigravityDl.onDownloadError();};"
                    + "f.readAsDataURL(b);})"
                    + ".catch(function(){AntigravityDl.onDownloadError();});})();";
            v.evaluateJavascript(js, null);
            return;
        }
        if (isHttpUriString(url)) {
            String name = guessFilename(url, contentDisposition, mimetype);
            try {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                String cookies = CookieManager.getInstance().getCookie(url);
                if (cookies != null && !cookies.isEmpty()) {
                    req.addRequestHeader("Cookie", cookies);
                }
                if (userAgent != null && !userAgent.isEmpty()) {
                    req.addRequestHeader("User-Agent", userAgent);
                }
                String referer = v.getUrl();
                if (isHttpUriString(referer)) {
                    req.addRequestHeader("Referer", referer);
                }
                if (mimetype != null && !mimetype.isEmpty()) {
                    req.setMimeType(mimetype);
                }
                req.setTitle(name);
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm != null) {
                    dm.enqueue(req);
                    Toast.makeText(this, "İndiriliyor: " + name, Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (RuntimeException ignored) {
                // Fall back to external browser/handler on older APIs without storage permission or restricted requests.
            }
            openExternal(Uri.parse(url));
            return;
        }
        openExternal(Uri.parse(url));
    }

    private void saveDataDownload(String dataUrl, String suggestedName, String fallbackMime) {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, "Bu sürümde veri indirmesi desteklenmiyor", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) throw new IllegalArgumentException("bad data url");
            String meta = dataUrl.substring(5, comma);
            if (!meta.toLowerCase(Locale.US).contains(";base64")) {
                throw new IllegalArgumentException("non-base64 data url");
            }
            String mime = fallbackMime != null ? fallbackMime : "";
            int semi = meta.indexOf(';');
            String parsedMime = (semi >= 0 ? meta.substring(0, semi) : meta).trim();
            if (!parsedMime.isEmpty()) mime = parsedMime;
            if (mime.isEmpty()) mime = "application/octet-stream";

            String payload = dataUrl.substring(comma + 1);
            if ((payload.length() * 3L) / 4L > MAX_DATA_DOWNLOAD_BYTES) {
                throw new IllegalArgumentException("file too large");
            }
            byte[] bytes = Base64.decode(payload, Base64.DEFAULT);
            if (bytes.length > MAX_DATA_DOWNLOAD_BYTES) {
                throw new IllegalArgumentException("file too large");
            }
            String rawName = (suggestedName != null && !suggestedName.trim().isEmpty())
                    ? suggestedName
                    : URLUtil.guessFileName("download", null, mime);
            String cleanName = sanitizeFilename(rawName);

            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("mediastore insert failed");
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("stream null");
                out.write(bytes);
            }
            Toast.makeText(this, "İndirildi: " + cleanName, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "İndirme açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private final class DownloadBridge {
        @JavascriptInterface
        public void saveDataUrl(String dataUrl, String filename, String mime) {
            runOnUiThread(() -> saveDataDownload(dataUrl, filename, mime));
        }

        @JavascriptInterface
        public void onDownloadError() {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "İndirme açılamadı", Toast.LENGTH_SHORT).show());
        }
    }

    private static String guessFilename(String url, String cd, String mime) {
        if (cd != null) {
            Matcher m = CD_RFC5987.matcher(cd);
            if (m.find()) {
                try {
                    String cs = m.group(1).isEmpty() ? "UTF-8" : m.group(1);
                    String decoded = URLDecoder.decode(m.group(2).trim().replace("+", "%2B"), cs);
                    return sanitizeFilename(decoded);
                } catch (Exception ignored) {
                    // Fall through to plain filename header parsing.
                }
            }
            m = CD_PLAIN.matcher(cd);
            if (m.find()) {
                String f = m.group(1) != null ? m.group(1) : m.group(2).trim();
                if (!f.isEmpty()) return sanitizeFilename(f);
            }
        }
        return sanitizeFilename(URLUtil.guessFileName(url, cd, mime));
    }

    private static String sanitizeFilename(String name) {
        if (name == null) return "indirme";
        String clean = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return clean.isEmpty() ? "indirme" : clean;
    }

    private LinearLayout buildErrorOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(bgColor());
        box.setClickable(true);
        int pad = dp(28);
        box.setPadding(pad, Math.max(cutTop, dp(16)), pad, pad);

        errorTitle = new TextView(this);
        errorTitle.setText("Bağlantı kurulamadı");
        errorTitle.setTextSize(21);
        errorTitle.setTypeface(Typeface.DEFAULT_BOLD);
        errorTitle.setTextColor(inkColor());
        errorTitle.setGravity(Gravity.CENTER);
        box.addView(errorTitle);

        errorMsg = new TextView(this);
        errorMsg.setTextSize(14);
        errorMsg.setTextColor(subColor());
        errorMsg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
        msgLp.topMargin = dp(12);
        box.addView(errorMsg, msgLp);

        retryBtn = makeButton("Tekrar dene", true);
        retryBtn.setOnClickListener(v -> {
            hideError();
            webView.loadUrl(lastUrl != null ? lastUrl : START_URL);
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(24);
        box.addView(retryBtn, retryLp);

        homeBtn = makeButton("Ana sayfa", false);
        homeBtn.setOnClickListener(v -> {
            lastUrl = START_URL;
            hideError();
            webView.loadUrl(START_URL);
        });
        LinearLayout.LayoutParams homeLp = new LinearLayout.LayoutParams(-2, -2);
        homeLp.topMargin = dp(12);
        box.addView(homeBtn, homeLp);

        return box;
    }

    private TextView makeButton(String label, boolean primary) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(15);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setMinimumHeight(dp(48));
        btn.setMinimumWidth(dp(180));
        btn.setPadding(dp(24), dp(12), dp(24), dp(12));
        styleButton(btn, primary);
        return btn;
    }

    private void styleButton(TextView btn, boolean primary) {
        btn.setTextColor(primary ? btnInkColor() : inkColor());
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(12));
        if (primary) {
            shape.setColor(accentColor());
        } else {
            shape.setColor(surfaceColor());
            shape.setStroke(Math.max(1, dp(1)), lineStrongColor());
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(12));
        mask.setColor(0xFFFFFFFF);
        int ripple = primary ? 0x33FFFFFF : (nightMode ? 0x2AB6A4FF : 0x20A8481F);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, mask));
    }

    private void styleIconButton(TextView btn) {
        btn.setTextColor(inkColor());
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(24));
        mask.setColor(0xFFFFFFFF);
        int ripple = nightMode ? 0x2AB6A4FF : 0x20A8481F;
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), null, mask));
    }

    private void applyTheme() {
        if (root != null) root.setBackgroundColor(bgColor());
        if (webView != null) webView.setBackgroundColor(bgColor());
        if (progressBar != null) progressBar.setProgressTintList(ColorStateList.valueOf(accentColor()));
        if (errorOverlay != null) errorOverlay.setBackgroundColor(bgColor());
        if (errorTitle != null) errorTitle.setTextColor(inkColor());
        if (errorMsg != null) errorMsg.setTextColor(subColor());
        if (retryBtn != null) styleButton(retryBtn, true);
        if (homeBtn != null) styleButton(homeBtn, false);

        if (popupContainer != null) popupContainer.setBackgroundColor(bgColor());
        if (popupHeader != null) popupHeader.setBackgroundColor(surfaceColor());
        if (popupDivider != null) popupDivider.setBackgroundColor(lineColor());
        if (popupTitle != null) popupTitle.setTextColor(inkColor());
        if (popupHost != null) popupHost.setTextColor(subColor());
        if (popupCloseBtn != null) styleIconButton(popupCloseBtn);
        if (popupProgress != null) popupProgress.setProgressTintList(ColorStateList.valueOf(accentColor()));
        if (popupErrorBox != null) popupErrorBox.setBackgroundColor(bgColor());
        if (popupErrorTitle != null) popupErrorTitle.setTextColor(inkColor());
        if (popupErrorMsg != null) popupErrorMsg.setTextColor(subColor());
        if (popupRetryBtn != null) styleButton(popupRetryBtn, true);
        if (popupErrCloseBtn != null) styleButton(popupErrCloseBtn, false);
        if (popupWebView != null) popupWebView.setBackgroundColor(bgColor());
    }

    private void showError(String msg) {
        errorMsg.setText(msg);
        errorOverlay.setVisibility(View.VISIBLE);
    }

    private void hideError() {
        errorOverlay.setVisibility(View.GONE);
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Bağlantı açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean isNight(Configuration cfg) {
        return (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static boolean isInternalHost(String host) {
        String h = host.toLowerCase(Locale.US);
        return h.equals("antigravity.google")
                || h.endsWith(".antigravity.google")
                || h.equals("google.com")
                || h.endsWith(".google.com")
                || h.equals("accounts.youtube.com")
                || h.equals("googleusercontent.com")
                || h.endsWith(".googleusercontent.com");
    }

    private static boolean isHttpUriString(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    // UI-Kit aligned colors: takimyildiz (dark) & atlas (light)
    private int bgColor() { return nightMode ? 0xFF100E1A : 0xFFF6F1E8; }
    private int surfaceColor() { return nightMode ? 0xFF1C1930 : 0xFFFFFDF8; }
    private int lineColor() { return nightMode ? 0x24C8BEFF : 0x243C2819; }
    private int lineStrongColor() { return nightMode ? 0x42C8BEFF : 0x423C2819; }
    private int inkColor() { return nightMode ? 0xFFECE9FF : 0xFF2A2119; }
    private int subColor() { return nightMode ? 0xFFB7B1D9 : 0xFF5A4F46; }
    private int accentColor() { return nightMode ? 0xFFB6A4FF : 0xFFA8481F; }
    private int btnInkColor() { return nightMode ? 0xFF17132B : 0xFFFFFFFF; }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
