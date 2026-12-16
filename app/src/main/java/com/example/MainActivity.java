package com.example;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.view.ViewParent;
import android.view.WindowMetrics;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.startapp.sdk.ads.banner.Banner;
import com.startapp.sdk.adsbase.StartAppAd;
import com.startapp.sdk.adsbase.StartAppSDK;

public class MainActivity extends ComponentActivity {

  private static final String GAME_ASSET_URL = "file:///android_asset/center.html";
  private static final String BRIDGE_NAME = "AndroidBridge";
  private static final int PEARL_BG_COLOR = Color.parseColor("#F4F8FD");
  private static final String STARTIO_APP_ID = "211629955";

  private WebView gameWebView;
  private FrameLayout adContainer;
  private Banner adView;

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
    adContainer = findViewById(R.id.ad_container);

    ViewCompat.setOnApplyWindowInsetsListener(
        rootContainer,
        (view, windowInsets) -> {
          Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
          view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
          return WindowInsetsCompat.CONSUMED;
        });

    configureWebView(gameWebView);
    initializeBannerAds();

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
    settings.setAllowFileAccess(false);
    settings.setAllowFileAccessFromFileURLs(false);
    settings.setAllowUniversalAccessFromFileURLs(false);
    settings.setUseWideViewPort(true);
    settings.setSupportZoom(false);
    settings.setBuiltInZoomControls(false);
    settings.setDisplayZoomControls(false);
    settings.setCacheMode(WebSettings.LOAD_DEFAULT);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      settings.setSafeBrowsingEnabled(false);
    }

    webView.addJavascriptInterface(new GameStorageBridge(this), BRIDGE_NAME);

    webView.setWebChromeClient(new WebChromeClient());
    webView.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl() != null ? request.getUrl().toString() : "";
            if (GAME_ASSET_URL.equals(url)) {
              return false;
            }
            if (url.startsWith("https://games.skyr.space/")) {
              MainActivity.this.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            }
            return true;
          }

          @Override
          public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (view != gameWebView) {
              return false;
            }
            ViewParent parent = view.getParent();
            if (parent instanceof ViewGroup) {
              ((ViewGroup) parent).removeView(view);
            }
            view.destroy();
            gameWebView = null;
            if (!isFinishing() && !isDestroyed()) {
              recreate();
            }
            return true;
          }
        });
  }

  private void initializeBannerAds() {
    if (adContainer == null) {
      return;
    }

    // Production release: request live Start.io ads.
    StartAppSDK.setTestAdsEnabled(false);
    StartAppSDK.initParams(getApplicationContext(), STARTIO_APP_ID)
        .setReturnAdsEnabled(false)
        .setCallback(
            new Runnable() {
              @Override
              public void run() {
                runOnUiThread(
                    () -> {
                      if (!isFinishing() && !isDestroyed() && adContainer != null) {
                        loadStartIoBanner();
                      }
                    });
              }
            })
        .init();

    // Center uses banner ads only; do not show splash or return ads.
    StartAppAd.disableSplash();
  }

  private void loadStartIoBanner() {
    if (isFinishing() || isDestroyed() || adContainer == null || adView != null) {
      return;
    }

    adView = new Banner(this);
    adView.setBackgroundColor(PEARL_BG_COLOR);

    adContainer.removeAllViews();
    adContainer.setVisibility(View.VISIBLE);
    FrameLayout.LayoutParams bannerParams =
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER);
    adContainer.addView(adView, bannerParams);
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
    if (gameWebView != null) {
      gameWebView.onResume();
    }
  }

  @Override
  protected void onPause() {
    if (gameWebView != null) {
      gameWebView.onPause();
    }
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    if (adView != null) {
      adView = null;
    }
    if (adContainer != null) {
      adContainer.removeAllViews();
      adContainer = null;
    }
    if (gameWebView != null) {
      gameWebView.removeJavascriptInterface(BRIDGE_NAME);
      gameWebView.stopLoading();
      ViewParent parent = gameWebView.getParent();
      if (parent instanceof ViewGroup) {
        ((ViewGroup) parent).removeView(gameWebView);
      }
      gameWebView.destroy();
      gameWebView = null;
    }
    super.onDestroy();
  }
}
