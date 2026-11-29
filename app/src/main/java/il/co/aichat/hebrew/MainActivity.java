package il.co.aichat.hebrew;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.ValueCallback;
import android.content.Intent;
import android.net.Uri;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri> uploadMessage;
    private static final int FILE_CHOOSER_RESULT = 17;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LOW_PROFILE);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadsImagesAutomatically(true);
        s.setDefaultTextEncodingName("UTF-8");
        if (android.os.Build.VERSION.SDK_INT >= 16) {
            try { s.setAllowFileAccessFromFileURLs(true); } catch (Exception ignored) {}
            try { s.setAllowUniversalAccessFromFileURLs(true); } catch (Exception ignored) {}
        }
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            public void openFileChooser(ValueCallback<Uri> callback) { chooseFile(callback); }
            public void openFileChooser(ValueCallback<Uri> callback, String acceptType) { chooseFile(callback); }
            public void openFileChooser(ValueCallback<Uri> callback, String acceptType, String capture) { chooseFile(callback); }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/www/index.html");
    }
    private void chooseFile(ValueCallback<Uri> callback) {
        if (uploadMessage != null) uploadMessage.onReceiveValue(null);
        uploadMessage = callback;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try { startActivityForResult(Intent.createChooser(intent, "בחירת קובץ"), FILE_CHOOSER_RESULT); }
        catch (Exception e) { uploadMessage = null; callback.onReceiveValue(null); }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_RESULT && uploadMessage != null) {
            Uri result = resultCode == RESULT_OK && data != null ? data.getData() : null;
            uploadMessage.onReceiveValue(result);
            uploadMessage = null;
        }
    }
    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}