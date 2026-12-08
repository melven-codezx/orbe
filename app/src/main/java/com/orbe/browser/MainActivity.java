package com.orbe.browser;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.app.ActivityManager;
import android.os.StatFs;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewDatabase;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.orbe.browser.ui.OrbeAction;
import com.orbe.browser.ui.OrbeFab;
import com.orbe.browser.ui.OrbeSwitch;

import java.io.File;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orbe — janela enxuta para o Google.
 * Google em tela cheia + botão flutuante que abre a central de comando
 * (modo desktop, limpeza de cache animada e retorno ao Google).
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://www.google.com/";
    private static final String PREFS = "orbe_prefs";
    private static final String K_DESKTOP = "desktop_mode";
    private static final String K_DARK_THEME = "dark_theme";
    private static final String K_FAB_X = "fab_x";
    private static final String K_FAB_Y = "fab_y";
    private static final String K_DOWNLOAD_IDS = "download_ids";
    private static final int REQ_FILE_CHOOSER = 1002;

    private static final String DESKTOP_CSS_JS =
            "(function(){try{if(window.__orbeDesk)return;window.__orbeDesk=1;"
                    + "var m=document.querySelector('meta[name=viewport]');"
                    + "if(!m){m=document.createElement('meta');m.setAttribute('name','viewport');"
                    + "(document.head||document.documentElement).appendChild(m);}"
                    + "m.setAttribute('content','width=1280');"
                    + "var s=document.createElement('style');"
                    + "s.textContent='html,body{min-width:1280px!important;}';"
                    + "(document.head||document.documentElement).appendChild(s);}catch(e){}})();";

    private WebView webView;
    private View root, scrim, panel, progressBar;
    private View uiLayer;
    private OrbeFab fab;
    private OrbeSwitch switchDesktop, switchDarkTheme;
    private View rowDesktop, rowTheme, rowStatus, panelDivider;
    private ImageView iconDesktop, iconTheme;
    private OrbeAction btnClear, btnHome, btnCopyLink, btnDownloads;
    private ImageView btnClose, btnReload;
    private TextView title, subtitle, lblDesktop, lblDesktopDesc, lblTheme, lblThemeDesc,
            lblStatusTitle, lblStatusDesc;

    private SharedPreferences prefs;
    private boolean desktopMode;
    private boolean darkTheme;
    private boolean panelOpen;
    private ValueCallback<Uri[]> filePathCallback;
    private WebChromeClient.FileChooserParams pendingFileChooserParams;
    private ValueAnimator progressAnim;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        bindViews();
        styleTypography();
        setupWebView();
        setupPanel();
        setupFab();
        setupInsets();

        desktopMode = prefs.getBoolean(K_DESKTOP, false);
        switchDesktop.setChecked(desktopMode, false, false);
        applyDesktopMode(desktopMode, false);

        darkTheme = prefs.getBoolean(K_DARK_THEME, false);
        switchDarkTheme.setChecked(darkTheme, false, false);
        applyTheme(darkTheme);

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            String url = urlFromIntent(getIntent());
            webView.loadUrl(url != null ? url : HOME_URL);
        }
    }

    private void bindViews() {
        root = findViewById(R.id.root);
        webView = findViewById(R.id.webView);
        progressBar = findViewById(R.id.progressBar);
        scrim = findViewById(R.id.scrim);
        uiLayer = findViewById(R.id.uiLayer);
        panel = findViewById(R.id.panel);
        fab = findViewById(R.id.fab);
        switchDesktop = findViewById(R.id.switchDesktop);
        switchDarkTheme = findViewById(R.id.switchDarkTheme);
        rowDesktop = findViewById(R.id.rowDesktop);
        rowTheme = findViewById(R.id.rowTheme);
        rowStatus = findViewById(R.id.rowStatus);
        panelDivider = findViewById(R.id.panelDivider);
        iconDesktop = findViewById(R.id.iconDesktop);
        iconTheme = findViewById(R.id.iconTheme);
        btnClear = findViewById(R.id.btnClear);
        btnHome = findViewById(R.id.btnHome);
        btnCopyLink = findViewById(R.id.btnCopyLink);
        btnDownloads = findViewById(R.id.btnDownloads);
        btnClose = findViewById(R.id.btnClose);
        btnReload = findViewById(R.id.btnReload);
        title = findViewById(R.id.title);
        subtitle = findViewById(R.id.subtitle);
        lblDesktop = findViewById(R.id.lblDesktop);
        lblDesktopDesc = findViewById(R.id.lblDesktopDesc);
        lblTheme = findViewById(R.id.lblTheme);
        lblThemeDesc = findViewById(R.id.lblThemeDesc);
        lblStatusTitle = findViewById(R.id.lblStatusTitle);
        lblStatusDesc = findViewById(R.id.lblStatusDesc);
    }

    private void styleTypography() {
        title.setTypeface(Ui.font(this, true));
        subtitle.setTypeface(Ui.font(this, true));
        lblDesktop.setTypeface(Ui.font(this, true));
        lblDesktopDesc.setTypeface(Ui.font(this, false));
        lblTheme.setTypeface(Ui.font(this, true));
        lblThemeDesc.setTypeface(Ui.font(this, false));
        lblStatusTitle.setTypeface(Ui.font(this, true));
        lblStatusDesc.setTypeface(Ui.font(this, false));

        btnClear.setup(getString(R.string.clear_cache), R.drawable.ic_broom, OrbeAction.STYLE_PRIMARY);
        btnHome.setup(getString(R.string.back_to_google), R.drawable.ic_home, OrbeAction.STYLE_GHOST);
        btnCopyLink.setup(getString(R.string.copy_link), R.drawable.ic_copy, OrbeAction.STYLE_GHOST);
        btnDownloads.setup(getString(R.string.open_downloads), R.drawable.ic_downloads, OrbeAction.STYLE_GHOST);
    }

    private void setupInsets() {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = insets.getSystemWindowInsetBottom();
            int top = insets.getSystemWindowInsetTop();
            if (uiLayer.getPaddingBottom() != bottom) {
                uiLayer.setPadding(0, 0, 0, bottom);
            }
            if (webView.getPaddingTop() != top) {
                webView.setPadding(0, top, 0, 0);
            }
            return insets;
        });
    }

    // ------------------------------------------------------------------ WebView

    private void setupWebView() {
        webView.setBackgroundColor(Color.WHITE);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(null);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                animateProgress(8);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                animateProgress(100);
                if (desktopMode) view.evaluateJavascript(DESKTOP_CSS_JS, null);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        android.webkit.WebResourceError error) {
                if (request.isForMainFrame() && !isOnline()) {
                    toast(getString(R.string.offline));
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                animateProgress(newProgress);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams chooserParams) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                pendingFileChooserParams = chooserParams;
                launchFileChooser(chooserParams);
                return true;
            }
        });
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                startDownload(url, userAgent, contentDisposition, mimeType));
    }

    /** Links especiais (tel:, mailto:, whatsapp:, intent:) vão para o app certo. */
    private boolean handleUrl(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme() == null ? "http" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("http") || scheme.equals("https")) {
            return false;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {
            toast("Não foi possível abrir este link.");
        }
        return true;
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception e) {
            return true;
        }
    }

    private void animateProgress(int progress) {
        if (progressBar == null || root.getWidth() == 0) return;
        if (progressAnim != null) progressAnim.cancel();
        ViewGroup.LayoutParams lp = progressBar.getLayoutParams();
        int target = (int) (root.getWidth() * Math.min(100, Math.max(0, progress)) / 100f);
        if (progress >= 100) {
            progressBar.setVisibility(View.VISIBLE);
            progressAnim = ValueAnimator.ofInt(lp.width, root.getWidth());
            progressAnim.setDuration(220);
            progressAnim.addUpdateListener(a -> {
                progressBar.getLayoutParams().width = (int) a.getAnimatedValue();
                progressBar.requestLayout();
            });
            progressAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    progressBar.setVisibility(View.INVISIBLE);
                    progressBar.getLayoutParams().width = 0;
                    progressBar.requestLayout();
                }
            });
        } else {
            progressBar.setVisibility(View.VISIBLE);
            progressAnim = ValueAnimator.ofInt(lp.width, target);
            progressAnim.setDuration(180);
            progressAnim.addUpdateListener(a -> {
                progressBar.getLayoutParams().width = (int) a.getAnimatedValue();
                progressBar.requestLayout();
            });
        }
        progressAnim.start();
    }

    // --------------------------------------------------------------- aparência

    /** Atualiza a interface do Orbe; o conteúdo dos sites mantém o tema do próprio site. */
    private void applyTheme(boolean dark) {
        darkTheme = dark;
        int surfaceColor = getColor(dark ? R.color.orbe_dark_surface : R.color.orbe_surface);
        int panelColor = getColor(dark ? R.color.orbe_dark_panel : R.color.orbe_card);
        int chipColor = getColor(dark ? R.color.orbe_dark_chip : R.color.orbe_ghost);
        int inkColor = getColor(dark ? R.color.orbe_dark_ink : R.color.orbe_ink);
        int secondaryColor = getColor(dark ? R.color.orbe_dark_ink_soft : R.color.orbe_ink_soft);
        int borderColor = getColor(dark ? R.color.orbe_dark_border : R.color.orbe_border_light);
        int iconBackgroundColor = getColor(dark ? R.color.orbe_dark_icon : R.color.orbe_ghost);
        int dividerColor = getColor(dark ? R.color.orbe_dark_divider : R.color.orbe_border_light);

        root.setBackgroundColor(surfaceColor);
        webView.setBackgroundColor(surfaceColor);
        panel.setBackground(roundedBackground(panelColor, 28f, borderColor, 1f));
        rowDesktop.setBackground(roundedBackground(chipColor, 999f, 0, 0f));
        rowTheme.setBackground(roundedBackground(chipColor, 999f, 0, 0f));
        rowStatus.setBackground(roundedBackground(chipColor, 999f, 0, 0f));
        panelDivider.setBackgroundColor(dividerColor);

        title.setTextColor(inkColor);
        subtitle.setTextColor(secondaryColor);
        lblDesktop.setTextColor(inkColor);
        lblDesktopDesc.setTextColor(secondaryColor);
        lblTheme.setTextColor(inkColor);
        lblThemeDesc.setTextColor(secondaryColor);
        lblStatusTitle.setTextColor(inkColor);

        btnReload.setBackgroundTintList(ColorStateList.valueOf(iconBackgroundColor));
        btnClose.setBackgroundTintList(ColorStateList.valueOf(iconBackgroundColor));
        btnReload.setImageTintList(ColorStateList.valueOf(inkColor));
        btnClose.setImageTintList(ColorStateList.valueOf(inkColor));
        iconDesktop.setImageTintList(ColorStateList.valueOf(inkColor));
        iconTheme.setImageTintList(ColorStateList.valueOf(inkColor));

        switchDesktop.setDarkTheme(dark);
        switchDarkTheme.setDarkTheme(dark);
        btnClear.setThemeColors(chipColor, inkColor);
        btnHome.setThemeColors(chipColor, inkColor);
        btnCopyLink.setThemeColors(chipColor, inkColor);
        btnDownloads.setThemeColors(chipColor, inkColor);

        getWindow().setStatusBarColor(surfaceColor);
        getWindow().setNavigationBarColor(surfaceColor);
        View decor = getWindow().getDecorView();
        int systemUi = decor.getSystemUiVisibility();
        if (dark) {
            systemUi &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            systemUi |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (dark) {
                systemUi &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                systemUi |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        decor.setSystemUiVisibility(systemUi);
        refreshDeviceStatus();
    }

    private GradientDrawable roundedBackground(int color, float radiusDp, int strokeColor, float strokeWidthDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(Ui.dp(this, radiusDp));
        if (strokeWidthDp > 0f) {
            drawable.setStroke(Math.max(1, Math.round(Ui.dp(this, strokeWidthDp))), strokeColor);
        }
        return drawable;
    }

    // ------------------------------------------------------------- modo desktop

    private String desktopUserAgent() {
        String def = WebSettings.getDefaultUserAgent(this);
        String chrome = "Chrome/126.0.0.0";
        Matcher m = Pattern.compile("Chrome/[0-9.]+").matcher(def);
        if (m.find()) chrome = m.group();
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                + chrome + " Safari/537.36";
    }

    private void applyDesktopMode(boolean on, boolean reload) {
        desktopMode = on;
        WebSettings s = webView.getSettings();
        if (on) {
            s.setUserAgentString(desktopUserAgent());
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(false);
            s.setSupportZoom(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
        } else {
            s.setUserAgentString(null);
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(true);
            s.setSupportZoom(true);
            s.setBuiltInZoomControls(false);
            s.setDisplayZoomControls(false);
        }
        prefs.edit().putBoolean(K_DESKTOP, on).apply();
        if (reload) {
            webView.reload();
        }
    }

    // -------------------------------------------------------------------- painel

    private void setupPanel() {
        switchDarkTheme.setOnChangeListener(checked -> {
            prefs.edit().putBoolean(K_DARK_THEME, checked).apply();
            applyTheme(checked);
            toast(getString(checked ? R.string.dark_theme_on_toast : R.string.dark_theme_off_toast));
        });

        switchDesktop.setOnChangeListener(checked -> {
            applyDesktopMode(checked, true);
            toast(checked ? getString(R.string.desktop_on_toast) : getString(R.string.desktop_off_toast));
        });

        btnCopyLink.setOnClickListener(v -> copyCurrentLink());
        btnDownloads.setOnClickListener(v -> {
            closePanel();
            startActivity(new Intent(MainActivity.this, DownloadsActivity.class));
        });

        btnClear.setOnClickListener(v -> clearEverything());

        btnHome.setOnClickListener(v -> {
            closePanel();
            if (!HOME_URL.equals(webView.getUrl())) {
                webView.loadUrl(HOME_URL);
            } else {
                webView.reload();
            }
            fab.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        });

        btnClose.setOnClickListener(v -> closePanel());
        btnReload.setOnClickListener(v -> {
            webView.reload();
            closePanel();
        });
        scrim.setOnClickListener(v -> closePanel());
    }

    private void openPanel() {
        if (panelOpen) {
            closePanel();
            return;
        }
        panelOpen = true;
        switchDesktop.setChecked(desktopMode, false, false);
        switchDarkTheme.setChecked(darkTheme, false, false);
        refreshDeviceStatus();
        panel.setVisibility(View.VISIBLE);
        scrim.setVisibility(View.VISIBLE);

        panel.setAlpha(0f);
        panel.setScaleX(0.92f);
        panel.setScaleY(0.92f);
        panel.setTranslationY(Ui.dp(this, 26));
        panel.animate()
                .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(300)
                .setInterpolator(new OvershootInterpolator(1.1f))
                .start();

        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(220).start();
        fab.setOpen(true);
    }

    private void closePanel() {
        if (!panelOpen) return;
        panelOpen = false;
        panel.animate()
                .alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(Ui.dp(this, 18))
                .setDuration(190)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> panel.setVisibility(View.GONE))
                .start();
        scrim.animate().alpha(0f).setDuration(190)
                .withEndAction(() -> scrim.setVisibility(View.GONE)).start();
        fab.setOpen(false);
    }

    // ---------------------------------------------------------------- file chooser

    private void launchFileChooser(WebChromeClient.FileChooserParams params) {
        try {
            Intent chooser = buildFileChooserIntent(params, getString(R.string.choose_file));
            startActivityForResult(chooser, REQ_FILE_CHOOSER);
        } catch (ActivityNotFoundException | SecurityException e) {
            finishFileChooser(null);
            toast(getString(R.string.file_picker_unavailable));
        } catch (Exception e) {
            finishFileChooser(null);
            toast(getString(R.string.file_picker_unavailable));
        }
    }

    static Intent buildFileChooserIntent(WebChromeClient.FileChooserParams params,
                                         CharSequence fallbackTitle) {
        Intent picker = params.createIntent();
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        String[] acceptedTypes = normalizeAcceptTypes(params.getAcceptTypes());
        if (acceptedTypes.length > 0) {
            picker.setType(acceptedTypes.length == 1 ? acceptedTypes[0] : "*/*");
            if (acceptedTypes.length > 1) picker.putExtra(Intent.EXTRA_MIME_TYPES, acceptedTypes);
        } else {
            picker.setType("*/*");
        }
        boolean allowMultiple = params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple);
        CharSequence chooserTitle = params.getTitle();
        if (chooserTitle == null || chooserTitle.length() == 0) chooserTitle = fallbackTitle;
        return Intent.createChooser(picker, chooserTitle);
    }

    static String[] normalizeAcceptTypes(String[] rawTypes) {
        if (rawTypes == null || rawTypes.length == 0) return new String[0];
        LinkedHashSet<String> types = new LinkedHashSet<>();
        for (String raw : rawTypes) {
            if (raw == null) continue;
            String[] parts = raw.split(",");
            for (String part : parts) {
                String type = part.trim().toLowerCase(Locale.ROOT);
                if (type.isEmpty() || "*".equals(type) || "*/*".equals(type)) continue;
                if (type.startsWith(".")) {
                    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(type.substring(1));
                    if (mime != null) types.add(mime);
                } else if (type.matches("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+*-]+")) {
                    types.add(type);
                }
            }
        }
        return types.toArray(new String[0]);
    }

    private void finishFileChooser(Uri[] result) {
        ValueCallback<Uri[]> callback = filePathCallback;
        filePathCallback = null;
        pendingFileChooserParams = null;
        if (callback != null) callback.onReceiveValue(result);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER) {
            Uri[] result = null;
            WebChromeClient.FileChooserParams params = pendingFileChooserParams;
            if (resultCode == RESULT_OK && params != null) {
                try {
                    result = params.parseResult(resultCode, data);
                } catch (Exception ignored) {
                }
                if (result != null) {
                    List<Uri> safeUris = new ArrayList<>();
                    for (Uri uri : result) {
                        if (uri != null && "content".equalsIgnoreCase(uri.getScheme())
                                && !safeUris.contains(uri)) safeUris.add(uri);
                    }
                    result = safeUris.isEmpty() ? null : safeUris.toArray(new Uri[0]);
                }
            }
            finishFileChooser(result);
        }
    }

    // -------------------------------------------------------------- links/downloads

    private void copyCurrentLink() {
        String currentUrl = webView == null ? null : webView.getUrl();
        Uri uri = currentUrl == null ? null : Uri.parse(currentUrl);
        String scheme = uri == null ? "" : String.valueOf(uri.getScheme()).toLowerCase(Locale.ROOT);
        if (currentUrl == null || !("http".equals(scheme) || "https".equals(scheme))) {
            toast(getString(R.string.no_link_to_copy));
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            toast(getString(R.string.no_link_to_copy));
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), currentUrl));
        closePanel();
        toast(getString(R.string.link_copied));
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (url == null) {
            toast(getString(R.string.download_link_unsupported));
            return;
        }
        Uri uri;
        try {
            uri = Uri.parse(url);
        } catch (Exception e) {
            toast(getString(R.string.download_link_unsupported));
            return;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!("http".equals(scheme) || "https".equals(scheme))) {
            toast(getString(R.string.download_link_unsupported));
            return;
        }

        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) {
            toast(getString(R.string.download_start_error));
            return;
        }

        String guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType);
        String fileName = uniqueDownloadFilename(sanitizeDownloadFilename(guessedName));
        try {
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(fileName);
            request.setDescription(getString(R.string.download_description));
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (mimeType != null && !mimeType.trim().isEmpty()) {
                request.setMimeType(mimeType);
            }
            String effectiveUserAgent = userAgent;
            if (effectiveUserAgent == null || effectiveUserAgent.trim().isEmpty()) {
                effectiveUserAgent = webView.getSettings().getUserAgentString();
            }
            if (effectiveUserAgent != null && !effectiveUserAgent.isEmpty()) {
                request.addRequestHeader("User-Agent", effectiveUserAgent);
            }
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null && !cookie.isEmpty()) {
                request.addRequestHeader("Cookie", cookie);
            }
            String referer = webView.getUrl();
            if (referer != null && (referer.startsWith("http://") || referer.startsWith("https://"))) {
                request.addRequestHeader("Referer", referer);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            } else {
                request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, fileName);
            }
            long downloadId = manager.enqueue(request);
            if (downloadId <= 0L) {
                toast(getString(R.string.download_start_error));
                return;
            }
            rememberDownload(downloadId);
            toast(getString(R.string.download_started, fileName));
        } catch (Exception e) {
            toast(getString(R.string.download_start_error));
        }
    }

    private void rememberDownload(long downloadId) {
        Set<String> currentIds = prefs.getStringSet(K_DOWNLOAD_IDS, null);
        Set<String> updatedIds = currentIds == null ? new HashSet<>() : new HashSet<>(currentIds);
        updatedIds.add(Long.toString(downloadId));
        prefs.edit().putStringSet(K_DOWNLOAD_IDS, updatedIds).apply();
    }

    private String sanitizeDownloadFilename(String candidate) {
        if (candidate == null) candidate = "";
        StringBuilder safe = new StringBuilder(candidate.length());
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            boolean unsafe = c < 32 || c == 127 || c == '/' || c == '\\' || c == ':'
                    || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|';
            safe.append(unsafe ? '_' : c);
        }
        String result = safe.toString().trim();
        if (result.isEmpty() || ".".equals(result) || "..".equals(result)) {
            result = "orbe-download-" + System.currentTimeMillis();
        }
        return result;
    }

    @SuppressWarnings("deprecation")
    private String uniqueDownloadFilename(String fileName) {
        File directory = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                : getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (directory == null || !new File(directory, fileName).exists()) return fileName;

        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot) : "";
        for (int index = 2; index < 10000; index++) {
            String candidate = stem + " (" + index + ")" + extension;
            if (!new File(directory, candidate).exists()) return candidate;
        }
        return stem + "-" + System.currentTimeMillis() + extension;
    }

    // ------------------------------------------------------------------ limpeza

    private void clearEverything() {
        if (btnClear.isBusy()) return;
        btnClear.setBusy(true);
        btnClear.setLabelText(getString(R.string.clearing));

        final long start = android.os.SystemClock.elapsedRealtime();

        // operações rápidas do WebView (thread principal)
        try {
            webView.clearCache(true);
            webView.clearHistory();
            webView.clearFormData();
            webView.clearSslPreferences();
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            WebStorage.getInstance().deleteAllData();
            WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword();
        } catch (Exception ignored) {
        }

        // I/O de disco em thread de fundo — evita ANR em telemóveis lentos
        new Thread(() -> {
            try {
                deleteTree(getCacheDir());
                deleteTree(getExternalCacheDir());
                deleteTree(getCodeCacheDir());
            } catch (Exception ignored) {
            }
            long elapsed = android.os.SystemClock.elapsedRealtime() - start;
            long wait = Math.max(0, 950 - elapsed);
            handler.postDelayed(() -> {
                btnClear.setDone();
                btnClear.setLabelText(getString(R.string.cache_cleared));
                toast(getString(R.string.cache_cleared_toast));
                refreshDeviceStatus();
                handler.postDelayed(() -> {
                    btnClear.reset(getString(R.string.clear_cache));
                    webView.reload();
                }, 1400);
            }, wait);
        }, "orbe-cleaner").start();
    }

    private void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    // -------------------------------------------------- estado do telemóvel

    /** Mostra RAM livre e espaço em disco — ajuda a diagnosticar travamentos. */
    private void refreshDeviceStatus() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);

            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            long diskFree = stat.getAvailableBytes();
            long ramFree = mi.availMem;
            long ramTotal = mi.totalMem;

            long mb = 1024L * 1024L;
            boolean critical = mi.lowMemory || ramFree < 260 * mb || diskFree < 2L * 1024 * mb;
            boolean warn = ramFree < 520 * mb || diskFree < 6L * 1024 * mb;

            int color = critical ? 0xFFEF4444 : warn ? 0xFFF59E0B : 0xFF12B981;

            StringBuilder sb = new StringBuilder();
            sb.append("RAM livre ").append(human(ramFree))
                    .append(" de ").append(human(ramTotal))
                    .append(" · Disco livre ").append(human(diskFree));
            if (critical) {
                sb.append("\n⚠ Muita pressão de memória — reinicie o telemóvel");
            } else if (warn) {
                sb.append("\nPouco livre — limpe ficheiros ou desinstale apps");
            }
            lblStatusDesc.setText(sb.toString());
            lblStatusDesc.setTextColor(color);
        } catch (Exception e) {
            lblStatusDesc.setText("—");
        }
    }

    private String human(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.1f GB", bytes / (double) (1024L * 1024L * 1024L));
        }
        return String.format(Locale.ROOT, "%d MB", bytes / (1024L * 1024L));
    }

    // ---------------------------------------------------------------------- FAB

    private void setupFab() {
        OrbeFab.Listener listener = new OrbeFab.Listener() {
            @Override
            public void onTap() {
                if (panelOpen) closePanel();
                else openPanel();
            }

            @Override
            public void onLongPressAction() {
                closePanel();
                webView.loadUrl(HOME_URL);
                toast("Voltando ao Google…");
            }

            @Override
            public void onMoved() {
                prefs.edit()
                        .putFloat(K_FAB_X, fab.getX())
                        .putFloat(K_FAB_Y, fab.getY())
                        .apply();
            }
        };
        fab.setListener(listener);
        fab.restorePosition(prefs.getFloat(K_FAB_X, -1f), prefs.getFloat(K_FAB_Y, -1f));
    }

    // ------------------------------------------------------------------- extras

    private String urlFromIntent(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            String s = intent.getData().toString();
            if (s.startsWith("http")) return s;
        }
        return null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String url = urlFromIntent(intent);
        if (url != null) {
            webView.loadUrl(url);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (panelOpen) {
            closePanel();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        finishFileChooser(null);
        handler.removeCallbacksAndMessages(null);
        if (webView != null) {
            webView.setWebChromeClient(null);
            webView.setWebViewClient(null);
            webView.destroy();
        }
        super.onDestroy();
    }

    /** Em pressão de memória, liberta o que o WebView conseguir. */
    @Override
    @SuppressWarnings("deprecation")
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW && webView != null) {
            try {
                webView.freeMemory();
            } catch (Throwable ignored) {
            }
        }
    }
}
