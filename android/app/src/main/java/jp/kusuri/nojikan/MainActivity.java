package jp.kusuri.nojikan;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        NotificationHelper.createChannel(this);
        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new AlarmBridge(this), "AndroidAlarms");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript("if(window.refreshReminderStatus)window.refreshReminderStatus();if(window.syncNativeAlarms)window.syncNativeAlarms();", null);
            }
        });
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.postDelayed(() -> webView.evaluateJavascript(
                    "if(window.refreshReminderStatus)window.refreshReminderStatus();if(window.syncNativeAlarms)window.syncNativeAlarms();", null), 250);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    private static class AlarmBridge {
        private final MainActivity activity;

        AlarmBridge(MainActivity activity) { this.activity = activity; }

        @JavascriptInterface
        public void sync(String payload) { AlarmScheduler.sync(activity.getApplicationContext(), payload); }

        @JavascriptInterface
        public boolean hasNotificationPermission() {
            return Build.VERSION.SDK_INT < 33 || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public boolean hasExactAlarmAccess() {
            if (Build.VERSION.SDK_INT < 31) return true;
            AlarmManager manager = (AlarmManager) activity.getSystemService(ALARM_SERVICE);
            return manager != null && manager.canScheduleExactAlarms();
        }

        @JavascriptInterface
        public void requestNotificationPermission() {
            activity.runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 301);
                }
            });
        }

        @JavascriptInterface
        public void requestExactAlarmAccess() {
            activity.runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 31 && !hasExactAlarmAccess()) {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + activity.getPackageName()));
                    activity.startActivity(intent);
                }
            });
        }
    }
}

