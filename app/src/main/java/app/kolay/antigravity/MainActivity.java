package app.kolay.antigravity;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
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

import java.util.Locale;

/** Fullscreen chromeless WebView opening Antigravity Remote Control instances directly. */
@SuppressLint("SetJavaScriptEnabled")
public final class MainActivity extends Activity {
    private static final String START_URL = "https://antigravity.google.com/remote/view/remote-control";
    private static final int REQ_FILE_CHOOSER = 1001;

    private FrameLayout root;
    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout errorOverlay;
    private TextView errorMsg;
    private FrameLayout popupContainer;
    private WebView popupWebView;
    private ValueCallback<Uri[]> fileCallback;
    private boolean nightMode;
    private String lastUrl = START_URL;
    static volatile boolean foreground;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        nightMode = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        root = new FrameLayout(this);
        root.setBackgroundColor(bgColor());

        webView = createPrimaryWebView();
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setIndeterminate(false);
        progressBar.setProgressTintList(ColorStateList.valueOf(accentColor()));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x00000000));
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, new FrameLayout.LayoutParams(-1, Math.max(2, dp(2)), Gravity.TOP));

        errorOverlay = buildErrorOverlay();
        errorOverlay.setVisibility(View.GONE);
        root.addView(errorOverlay, new FrameLayout.LayoutParams(-1, -1));

        popupContainer = new FrameLayout(this);
        popupContainer.setBackgroundColor(bgColor());
        popupContainer.setClickable(true);
        popupContainer.setVisibility(View.GONE);
        root.addView(popupContainer, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
        webView.loadUrl(START_URL);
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
        closePopup();
        destroyWebView(webView);
        webView = null;
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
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
        super.onBackPressed();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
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
                if (isHttpUriString(url)) lastUrl = url;
                hideError();
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) {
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
                if (p >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setProgress(p);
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
        });

        w.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (isHttpUriString(url)) openExternal(Uri.parse(url));
        });
        return w;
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

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);
    }

    private boolean handleNavigation(Uri u, boolean isPopup) {
        if (u == null) return false;
        String sc = u.getScheme();
        String h = u.getHost();
        if ("http".equalsIgnoreCase(sc) || "https".equalsIgnoreCase(sc)) {
            if (h != null && isInternalHost(h)) return false;
        }
        openExternal(u);
        if (isPopup) closePopup();
        return true;
    }

    private boolean openPopupWindow(Message resultMsg) {
        closePopup();
        WebView popup = new WebView(this);
        configureWebView(popup, true);
        popup.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleNavigation(req.getUrl(), true);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                closePopup();
                return true;
            }
        });
        popup.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onCloseWindow(WebView window) {
                closePopup();
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                return launchFileChooser(cb, params);
            }
        });

        popupWebView = popup;
        popupContainer.addView(popup, new FrameLayout.LayoutParams(-1, -1));
        popupContainer.setVisibility(View.VISIBLE);

        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(popup);
        resultMsg.sendToTarget();
        return true;
    }

    private void closePopup() {
        if (popupWebView != null) {
            destroyWebView(popupWebView);
            popupWebView = null;
        }
        if (popupContainer != null) {
            popupContainer.setVisibility(View.GONE);
        }
    }

    private void recoverPrimaryWebView(WebView crashed) {
        destroyWebView(crashed);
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
            startFileChooserForResult(params.createIntent());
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

    private LinearLayout buildErrorOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(bgColor());
        box.setClickable(true);
        int pad = dp(28);
        box.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Bağlantı kurulamadı");
        title.setTextSize(21);
        title.setTextColor(inkColor());
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        errorMsg = new TextView(this);
        errorMsg.setTextSize(14);
        errorMsg.setTextColor(subColor());
        errorMsg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(-1, -2);
        msgLp.topMargin = dp(12);
        box.addView(errorMsg, msgLp);

        TextView retry = makeButton("Yeniden Dene", true);
        retry.setOnClickListener(v -> {
            hideError();
            webView.loadUrl(lastUrl != null ? lastUrl : START_URL);
        });
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(-2, -2);
        retryLp.topMargin = dp(24);
        box.addView(retry, retryLp);

        TextView remoteHome = makeButton("Remote Control", false);
        remoteHome.setOnClickListener(v -> {
            lastUrl = START_URL;
            hideError();
            webView.loadUrl(START_URL);
        });
        LinearLayout.LayoutParams homeLp = new LinearLayout.LayoutParams(-2, -2);
        homeLp.topMargin = dp(12);
        box.addView(remoteHome, homeLp);

        return box;
    }

    private TextView makeButton(String label, boolean primary) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(15);
        btn.setTextColor(primary ? btnInkColor() : inkColor());
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(24), dp(12), dp(24), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        if (primary) {
            bg.setColor(accentColor());
        } else {
            bg.setColor(nightMode ? 0xFF2B2E36 : 0xFFF3F4F6);
            bg.setStroke(Math.max(1, dp(1)), nightMode ? 0xFF3E424D : 0xFFD1D5DB);
        }
        btn.setBackground(bg);
        return btn;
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
        } catch (ActivityNotFoundException ignored) {
            // No external handler installed for this URI.
        }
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

    private int bgColor() { return nightMode ? 0xFF1F1F1F : 0xFFFFFFFF; }
    private int inkColor() { return nightMode ? 0xFFE6EDF3 : 0xFF111827; }
    private int subColor() { return nightMode ? 0xFF9BA3B4 : 0xFF4B5563; }
    private int accentColor() { return nightMode ? 0xFF8AB4F8 : 0xFF1A73E8; }
    private int btnInkColor() { return nightMode ? 0xFF0B0F1A : 0xFFFFFFFF; }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
