package com.alamhardware.salah;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Shows time.html (bundled in assets) inside a WebView.
 * The page is served from an https origin so localStorage and the clipboard work normally.
 */
public class MainActivity extends Activity {

    private static final int REQ_SAVE = 1;
    private static final int REQ_PICK = 2;
    private static final int REQ_LOC = 3;
    private static final int REQ_AZAN = 5;
    private static final int REQ_NOTIF = 6;
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/assets/time.html";

    private WebView web;
    private ValueCallback<Uri[]> filePathCallback;
    private String pendingBackup;
    private GeolocationPermissions.Callback geoCallback;
    private String geoOrigin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        web = new WebView(this);
        setContentView(web);
        // Android 15+ draws apps edge to edge. Pad the page so it stays clear of the status and navigation bars.
        web.setBackgroundColor(0xFF0B1C1F);
        web.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(android.view.View v, android.view.WindowInsets in) {
                v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
                return in;
            }
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);   // needed so ticks are saved (localStorage)
        s.setAllowFileAccess(false);
        s.setGeolocationEnabled(true);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                // Google sign-in does not work inside a WebView, so hide the Drive button here.
                view.evaluateJavascript(
                        "(function(){var b=document.getElementById('driveBtn');if(b)b.hidden=true;"
                                + "var s=document.getElementById('driveStatus');"
                                + "if(s)s.textContent='Saved on this phone. Use the backup buttons to move your data.';})();",
                        null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            // The page asks for the phone's location ("Use my current location").
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!HOST.equals(Uri.parse(origin).getHost())) { callback.invoke(origin, false, false); return; }
                if (Build.VERSION.SDK_INT < 23
                        || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    callback.invoke(origin, true, false);
                } else {
                    geoCallback = callback;
                    geoOrigin = origin;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "Choose backup file"), REQ_PICK);
                } catch (Exception e) {
                    filePathCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
                return true;
            }
        });

        // Lets the page's "Download backup" button open Android's Save dialog.
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void saveBackup(final String filename, final String text) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        pendingBackup = text;
                        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("application/json");
                        i.putExtra(Intent.EXTRA_TITLE, filename);
                        try {
                            startActivityForResult(i, REQ_SAVE);
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not open the save dialog. Use Copy backup instead.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }

            // The page sends fresh numbers here so the home-screen widget can show them.
            @JavascriptInterface
            public void updateWidget(final String json) {
                MainActivity.this.getSharedPreferences(SalahWidget.PREFS, MODE_PRIVATE)
                        .edit().putString(SalahWidget.KEY, json).apply();
                SalahWidget.refreshAll(MainActivity.this.getApplicationContext());
                AzanScheduler.schedule(MainActivity.this.getApplicationContext());
            }

            // ----- Azan -----
            // "fajr,dhuhr,..." = prayers with azan switched on
            @JavascriptInterface
            public void setAzan(final String csv) {
                getSharedPreferences(AzanScheduler.PREFS, MODE_PRIVATE).edit().putString(AzanScheduler.KEY_ON, csv).apply();
                AzanScheduler.schedule(getApplicationContext());
                if (csv != null && csv.length() > 0) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (Build.VERSION.SDK_INT >= 33
                                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                            }
                        }
                    });
                }
            }

            // Reminders before the local mosque's jamat: JSON list [{t,n,d}]
            @JavascriptInterface
            public void setJamat(final String json) {
                getSharedPreferences(JamatScheduler.PREFS, MODE_PRIVATE).edit().putString(JamatScheduler.KEY_LIST, json).apply();
                JamatScheduler.schedule(getApplicationContext());
                if (json != null && json.length() > 2) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (Build.VERSION.SDK_INT >= 33
                                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                            }
                        }
                    });
                }
            }

            @JavascriptInterface
            public String azanFile() {
                return getSharedPreferences(AzanScheduler.PREFS, MODE_PRIVATE).getString(AzanScheduler.KEY_FILE, "");
            }

            @JavascriptInterface
            public void azanPlay(final String key) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (Build.VERSION.SDK_INT >= 33
                                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                        }
                        try { AzanScheduler.play(getApplicationContext(), "fajr".equals(key) ? "Fajr" : "Azan", key); } catch (Exception ignored) { }
                    }
                });
            }

            @JavascriptInterface
            public void azanStop() {
                AzanScheduler.stop(getApplicationContext());
            }

            @JavascriptInterface
            public void azanPick() {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("audio/*");
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                        try { startActivityForResult(i, REQ_AZAN); } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "Could not open the file picker", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }

            @JavascriptInterface
            public void azanClear() {
                getSharedPreferences(AzanScheduler.PREFS, MODE_PRIVATE).edit()
                        .remove(AzanScheduler.KEY_URI).remove(AzanScheduler.KEY_FILE).apply();
            }

            // Ticks made on the widget are handed to the page once, then cleared.
            @JavascriptInterface
            public String takePendingTicks() {
                SharedPreferences sp = MainActivity.this.getSharedPreferences(SalahWidget.PREFS, MODE_PRIVATE);
                String pending = sp.getString(SalahWidget.KEY_PENDING, "{}");
                sp.edit().remove(SalahWidget.KEY_PENDING).apply();
                return pending;
            }
        }, "AndroidBridge");

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(HOME);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_PICK) {
            if (filePathCallback == null) return;
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;

        } else if (requestCode == REQ_AZAN) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri u = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
                String label = "Chosen file";
                try (android.database.Cursor c = getContentResolver().query(u, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        int ix = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (ix >= 0) label = c.getString(ix);
                    }
                } catch (Exception ignored) { }
                getSharedPreferences(AzanScheduler.PREFS, MODE_PRIVATE).edit()
                        .putString(AzanScheduler.KEY_URI, u.toString())
                        .putString(AzanScheduler.KEY_FILE, label).apply();
                web.evaluateJavascript("if(window.azanRefresh)azanRefresh();", null);
            }

        } else if (requestCode == REQ_SAVE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingBackup != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    out.write(pendingBackup.getBytes(StandardCharsets.UTF_8));
                    Toast.makeText(this, "Backup saved", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Could not save the backup", Toast.LENGTH_LONG).show();
                }
            }
            pendingBackup = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOC && geoCallback != null) {
            boolean ok = false;
            for (int r : grantResults) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
            geoCallback.invoke(geoOrigin, ok, false);
            geoCallback = null;
            geoOrigin = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Pick up any ticks made on the home-screen widget while the app was closed.
        if (web != null) {
            web.evaluateJavascript("if(window.applyWidgetTicks)applyWidgetTicks();", null);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
