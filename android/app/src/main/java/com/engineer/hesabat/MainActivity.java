package com.engineer.hesabat;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.ServiceWorkerClientCompat;
import androidx.webkit.ServiceWorkerControllerCompat;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewFeature;

import java.io.IOException;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String LOCAL_HOST = "appassets.androidplatform.net";
    private static final int FILE_CHOOSER_REQUEST = 101;
    private static final int CREATE_DOCUMENT_REQUEST = 102;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private byte[] pendingDownloadBytes;
    private String pendingDownloadName;
    private String pendingDownloadMime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(Color.rgb(27, 42, 48));
        getWindow().setNavigationBarColor(Color.rgb(27, 42, 48));

        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        // Route service-worker requests through the packaged assets when supported.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) {
            ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(
                    new ServiceWorkerClientCompat() {
                        @Override
                        public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                            return assetLoader.shouldInterceptRequest(request.getUrl());
                        }
                    }
            );
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(242, 244, 243));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new AndroidFilesBridge(), "AndroidFiles");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // Open WhatsApp and license links outside the local application.
                // Save generated PDF/JSON Blob downloads using Android's file picker.
                String bridgeScript =
                        "(function(){"
                        + "window.open=function(u){if(u){window.location.href=u;}return null;};"
                        + "if(window.__androidDownloadHook)return;window.__androidDownloadHook=true;"
                        + "var originalClick=HTMLAnchorElement.prototype.click;"
                        + "HTMLAnchorElement.prototype.click=function(){var a=this;"
                        + "if(a.download&&a.href&&a.href.indexOf('blob:')===0&&window.AndroidFiles){"
                        + "fetch(a.href).then(function(r){return r.blob();}).then(function(b){"
                        + "var reader=new FileReader();reader.onload=function(){"
                        + "window.AndroidFiles.saveFile(reader.result,a.download,b.type||'application/octet-stream');"
                        + "};reader.readAsDataURL(b);"
                        + "}).catch(function(){alert('تعذر تجهيز الملف للحفظ');});return;}"
                        + "return originalClick.call(a);};})();";
                view.evaluateJavascript(bridgeScript, null);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params
            ) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST);
                    return true;
                } catch (ActivityNotFoundException ex) {
                    filePathCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "تعذر فتح مدير الملفات", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }
        });

        setContentView(webView);
        webView.loadUrl("https://" + LOCAL_HOST + "/assets/www/index.html");
    }

    private boolean handleUrl(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if ("https".equals(scheme) && LOCAL_HOST.equals(uri.getHost())) {
            return false;
        }

        if ("https".equals(scheme) || "tel".equals(scheme) || "mailto".equals(scheme)) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (ActivityNotFoundException ex) {
                Toast.makeText(this, "لا يوجد تطبيق مناسب لفتح هذا الرابط", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        return true;
    }

    private void requestSaveDocument(byte[] bytes, String name, String mimeType) {
        pendingDownloadBytes = bytes;
        pendingDownloadName = (name == null || name.trim().isEmpty()) ? "download" : name;
        pendingDownloadMime = (mimeType == null || mimeType.trim().isEmpty())
                ? "application/octet-stream" : mimeType;

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(pendingDownloadMime);
        intent.putExtra(Intent.EXTRA_TITLE, pendingDownloadName);
        try {
            startActivityForResult(intent, CREATE_DOCUMENT_REQUEST);
        } catch (ActivityNotFoundException ex) {
            pendingDownloadBytes = null;
            Toast.makeText(this, "لا يوجد مدير ملفات لحفظ المستند", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER_REQUEST) {
            if (filePathCallback != null) {
                Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }

        if (requestCode == CREATE_DOCUMENT_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && pendingDownloadBytes != null) {
                try (OutputStream output = getContentResolver().openOutputStream(data.getData())) {
                    if (output == null) {
                        throw new IOException("Unable to open destination");
                    }
                    output.write(pendingDownloadBytes);
                    output.flush();
                    Toast.makeText(this, "تم حفظ الملف بنجاح", Toast.LENGTH_LONG).show();
                } catch (IOException ex) {
                    Toast.makeText(this, "تعذر حفظ الملف", Toast.LENGTH_LONG).show();
                }
            }
            pendingDownloadBytes = null;
            pendingDownloadName = null;
            pendingDownloadMime = null;
        }
    }

    private final class AndroidFilesBridge {
        @JavascriptInterface
        public void saveFile(String dataUrl, String fileName, String mimeType) {
            try {
                if (dataUrl == null) {
                    return;
                }
                int comma = dataUrl.indexOf(',');
                if (comma < 0) {
                    return;
                }
                final byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                runOnUiThread(() -> requestSaveDocument(bytes, fileName, mimeType));
            } catch (IllegalArgumentException ex) {
                runOnUiThread(() ->
                        Toast.makeText(MainActivity.this, "تعذر قراءة الملف", Toast.LENGTH_SHORT).show()
                );
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        pendingDownloadBytes = null;
        super.onDestroy();
    }
}
