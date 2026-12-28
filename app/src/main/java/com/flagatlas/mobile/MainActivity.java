package com.flagatlas.mobile;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME_PATH = "/index.html";
    private static final String HOME_URL = "https://" + HOST + HOME_PATH;
    private static final String SAVE_PREFIX = "/save/";
    private static final String PENDING_FILE = "pending-file";
    private static final int CREATE_FILE = 1;
    private static final Pattern FLAG_IMAGE = Pattern.compile("/flags/[a-z]{2}\\.webp");
    private static final Pattern FLAG_DOWNLOAD = Pattern.compile("flag-([a-z]{2})\\.webp");
    private static final String CONTENT_POLICY = "default-src 'none'; img-src 'self' data:; "
            + "font-src data:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; base-uri 'none'";

    private WebView webView;
    private String pendingFilename;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pendingFilename = state.getString(PENDING_FILE);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(getColor(R.color.surface));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        webView.setWebViewClient(new AtlasClient());

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.surface));
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) configureSystemBars(root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        webView.loadUrl(HOME_URL);
    }

    private void configureSystemBars(FrameLayout root) {
        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            int appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(appearance, appearance);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safeArea = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        webView.evaluateJavascript("(function () { const dialog = document.querySelector('dialog[open]'); "
                + "if (!dialog) return false; dialog.close(); return true; })()", closed -> {
            if ("true".equals(closed) || isFinishing()) return;
            if (webView.canGoBack()) webView.goBack();
            else finish();
        });
    }

    private static boolean isAtlasUrl(Uri uri) {
        return "https".equals(uri.getScheme()) && HOST.equals(uri.getHost())
                && uri.getPort() == -1 && uri.getUserInfo() == null;
    }

    private final class AtlasClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (!isAtlasUrl(url) || !"GET".equals(request.getMethod())) return unavailable(403, "Forbidden");
            String path = url.getPath();
            try {
                if (request.isForMainFrame() && HOME_PATH.equals(path)) {
                    return new WebResourceResponse("text/html", "UTF-8", 200, "OK",
                            Collections.singletonMap("Content-Security-Policy", CONTENT_POLICY),
                            getAssets().open("index.html"));
                }
                if (!request.isForMainFrame() && path != null && FLAG_IMAGE.matcher(path).matches()) {
                    return new WebResourceResponse("image/webp", null, getAssets().open(path.substring(1)));
                }
            } catch (IOException ignored) {
                return unavailable(404, "Not Found");
            }
            return unavailable(404, "Not Found");
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (!request.isForMainFrame()) return true;
            Uri url = request.getUrl();
            String path = url.getPath();
            if (isAtlasUrl(url)) {
                if (HOME_PATH.equals(path)) return false;
                if (request.hasGesture() && path != null && path.startsWith(SAVE_PREFIX)) {
                    beginSaving(path.substring(SAVE_PREFIX.length()));
                }
            } else if (request.hasGesture() && "https".equals(url.getScheme())) {
                openInBrowser(url);
            }
            return true;
        }
    }

    private static WebResourceResponse unavailable(int status, String reason) {
        return new WebResourceResponse("text/plain", "UTF-8", status, reason,
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    private void openInBrowser(Uri url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException ignored) {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void beginSaving(String filename) {
        Download download = Download.fromFilename(filename);
        if (download == null || pendingFilename != null) return;

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(download.mime)
                .putExtra(Intent.EXTRA_TITLE, filename);
        pendingFilename = filename;
        try {
            startActivityForResult(intent, CREATE_FILE);
        } catch (ActivityNotFoundException ignored) {
            pendingFilename = null;
            Toast.makeText(this, R.string.save_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(PENDING_FILE, pendingFilename);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CREATE_FILE) return;
        Download download = Download.fromFilename(pendingFilename);
        pendingFilename = null;
        if (result != RESULT_OK || data == null || data.getData() == null || download == null) return;

        try (InputStream source = getAssets().open(download.asset);
             OutputStream output = getContentResolver().openOutputStream(data.getData(), "w")) {
            if (output == null) throw new IOException("Document provider returned no output stream");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = source.read(buffer)) != -1) output.write(buffer, 0, count);
        } catch (IOException | SecurityException ignored) {
            Toast.makeText(this, R.string.save_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (webView.getParent() instanceof FrameLayout) {
            ((FrameLayout) webView.getParent()).removeView(webView);
        }
        webView.destroy();
        super.onDestroy();
    }

    private static final class Download {
        final String asset;
        final String mime;

        private Download(String asset, String mime) {
            this.asset = asset;
            this.mime = mime;
        }

        static Download fromFilename(String filename) {
            if (filename == null) return null;
            Matcher flag = FLAG_DOWNLOAD.matcher(filename);
            if (flag.matches()) return new Download("flags/" + flag.group(1) + ".webp", "image/webp");
            if ("flag-atlas-country-data.json".equals(filename)) {
                return new Download("downloads/" + filename, "application/json");
            }
            if ("Open-Database-License.txt".equals(filename)) {
                return new Download("downloads/" + filename, "text/plain");
            }
            return null;
        }
    }
}
