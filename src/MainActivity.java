package com.paintmixjournal.local;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    private static final String PAGE = "https://journal.invalid/index.html";
    private static final int PHOTO = 1, EXPORT = 2, IMPORT = 3;
    private static final int MAX_BACKUP = 32 * 1024 * 1024;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private WebView view;
    private ValueCallback<Uri[]> photoPicker;
    private byte[] pendingExport;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        view = new WebView(this);
        view.getSettings().setJavaScriptEnabled(true);
        view.getSettings().setDomStorageEnabled(true);
        view.getSettings().setAllowFileAccess(false);

        view.addJavascriptInterface(new BackupBridge(), "Backup");
        view.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                return !PAGE.equals(request.getUrl().toString());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView web, WebResourceRequest request) {
                if (PAGE.equals(request.getUrl().toString())) {
                    try {
                        return new WebResourceResponse("text/html", "UTF-8", getAssets().open("index.html"));
                    } catch (IOException error) {
                        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    }
                }
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }
        });
        view.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView web, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (photoPicker != null) photoPicker.onReceiveValue(null);
                photoPicker = callback;
                Intent intent = document(Intent.ACTION_OPEN_DOCUMENT, "image/*");
                try { startActivityForResult(intent, PHOTO); }
                catch (RuntimeException error) { photoPicker = null; callback.onReceiveValue(null); }
                return true;
            }
        });
        setContentView(view);
        view.loadUrl(PAGE);
    }

    private Intent document(String action, String mime) {
        return new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(mime);
    }

    private final class BackupBridge {
        @JavascriptInterface public boolean write(String raw) {
            byte[] bytes = raw.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BACKUP) return false;
            runOnUiThread(() -> {
                if (pendingExport != null) return;
                pendingExport = bytes;
                try {
                    startActivityForResult(document(Intent.ACTION_CREATE_DOCUMENT, "application/json")
                        .putExtra(Intent.EXTRA_TITLE, "PaintMixJournal-backup.json"), EXPORT);
                } catch (RuntimeException error) {
                    pendingExport = null;
                    message("백업을 저장할 위치를 열 수 없습니다.");
                }
            });
            return true;
        }

        @JavascriptInterface public void read() {
            runOnUiThread(() -> {
                try { startActivityForResult(document(Intent.ACTION_OPEN_DOCUMENT, "application/json"), IMPORT); }
                catch (RuntimeException error) { message("백업 파일 선택기를 열 수 없습니다."); }
            });
        }
    }

    private void send(String method, String value) {
        runOnUiThread(() -> {
            if (!isDestroyed()) view.evaluateJavascript("window." + method + "(" + JSONObject.quote(value) + ")", null);
        });
    }

    private void message(String value) { send("backupResult", value); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (request == PHOTO && photoPicker != null) {
            ValueCallback<Uri[]> callback = photoPicker;
            photoPicker = null;
            callback.onReceiveValue(uri == null ? null : new Uri[] {uri});
        } else if (request == EXPORT) {
            byte[] bytes = pendingExport;
            pendingExport = null;
            if (uri != null && bytes != null) worker.execute(() -> {
                try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                    if (output == null) throw new IOException();
                    output.write(bytes);
                } catch (IOException | RuntimeException error) {
                    message("백업을 저장하지 못했습니다.");
                    return;
                }
                message("백업을 저장했습니다.");
            });
        } else if (request == IMPORT && uri != null) {
            worker.execute(() -> {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IOException();
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    for (int count; (count = input.read(chunk)) != -1;) {
                        if (bytes.size() + count > MAX_BACKUP) throw new IOException();
                        bytes.write(chunk, 0, count);
                    }
                    send("importJournal", bytes.toString("UTF-8"));
                } catch (IOException | RuntimeException error) { message("백업 파일을 읽을 수 없거나 크기가 32MB를 넘습니다."); }
            });
        }
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        view.destroy();
        super.onDestroy();
    }
}
