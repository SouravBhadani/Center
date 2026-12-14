package com.example;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends ComponentActivity {

  private static final String GAME_ASSET_URL = "file:///android_asset/center.html";
  private static final String BRIDGE_NAME = "AndroidBridge";
  private static final int PEARL_BG_COLOR = Color.parseColor("#F4F8FD");

  private WebView gameWebView;
  private AdView adView;
  private static final String TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/9214589741";
  private static final String CENTER_BANNER_AD_UNIT_ID = "ca-app-pub-8111639853717428/6063097344";

  @SuppressLint("SetJavaScriptEnabled")
  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    EdgeToEdge.enable(
        this,
        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT));
    setContentView(R.layout.activity_main);

    View rootContainer = findViewById(R.id.root_container);
    gameWebView = findViewById(R.id.game_webview);
    adView = findViewById(R.id.ad_view);

    MobileAds.initialize(this, initializationStatus -> {});
    int adWidth = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
    adView.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this, adWidth));
    adView.setAdUnitId(BuildConfig.DEBUG ? TEST_BANNER_AD_UNIT_ID : CENTER_BANNER_AD_UNIT_ID);
    adView.loadAd(new AdRequest.Builder().build());

    ViewCompat.setOnApplyWindowInsetsListener(
        rootContainer,
        (view, windowInsets) -> {
          Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
          view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
          return WindowInsetsCompat.CONSUMED;
        });

    configureWebView(gameWebView);

    if (savedInstanceState != null) {
      gameWebView.restoreState(savedInstanceState);
    } else {
      gameWebView.loadUrl(GAME_ASSET_URL);
    }

    getOnBackPressedDispatcher()
        .addCallback(
            this,
            new OnBackPressedCallback(true) {
              @Override
              public void handleOnBackPressed() {
                if (gameWebView != null && gameWebView.canGoBack()) {
                  gameWebView.goBack();
                } else {
                  setEnabled(false);
                  getOnBackPressedDispatcher().onBackPressed();
                }
              }
            });
  }

  @SuppressLint("SetJavaScriptEnabled")
  private void configureWebView(WebView webView) {
    webView.setBackgroundColor(PEARL_BG_COLOR);
    webView.setVerticalScrollBarEnabled(true);
    webView.setHorizontalScrollBarEnabled(false);
    webView.setScrollbarFadingEnabled(true);
    webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);

    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setDatabaseEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setAllowFileAccessFromFileURLs(false);
    settings.setAllowUniversalAccessFromFileURLs(false);
    settings.setUseWideViewPort(true);
    settings.setSupportZoom(false);
    settings.setBuiltInZoomControls(false);
    settings.setDisplayZoomControls(false);
    settings.setCacheMode(WebSettings.LOAD_DEFAULT);

    webView.addJavascriptInterface(new GameStorageBridge(this), BRIDGE_NAME);

    webView.setWebChromeClient(new WebChromeClient());
    webView.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl() != null ? request.getUrl().toString() : "";
            return !GAME_ASSET_URL.equals(url);
          }

          @SuppressWarnings("deprecation")
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return !GAME_ASSET_URL.equals(url);
          }
        });
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    if (gameWebView != null) {
      gameWebView.saveState(outState);
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (adView != null) {
      adView.resume();
    }
    if (gameWebView != null) {
      gameWebView.onResume();
    }
  }

  @Override
  protected void onPause() {
    if (adView != null) {
      adView.pause();
    }
    if (gameWebView != null) {
      gameWebView.onPause();
    }
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    if (adView != null) {
      adView.destroy();
      adView = null;
    }
    if (gameWebView != null) {
      gameWebView.removeJavascriptInterface(BRIDGE_NAME);
      gameWebView.stopLoading();
      gameWebView.destroy();
      gameWebView = null;
    }
    super.onDestroy();
  }
}
