package com.example;

import android.annotation.SuppressLint;
import android.graphics.Color;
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
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {

  private static final String GAME_ASSET_URL = "file:///android_asset/center.html";
  private static final String BRIDGE_NAME = "AndroidBridge";
  private static final int PEARL_BG_COLOR = Color.parseColor("#F4F8FD");

  private WebView gameWebView;
  private FrameLayout adContainer;
  private AdView adView;
  private ExecutorService adsInitExecutor;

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
            return !GAME_ASSET_URL.equals(url);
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
    String adUnitId = BuildConfig.ADMOB_BANNER_AD_UNIT_ID;
    if (adUnitId == null || adUnitId.trim().isEmpty()) {
      adContainer.setVisibility(View.GONE);
      return;
    }

    adContainer.setVisibility(View.VISIBLE);
    adsInitExecutor = Executors.newSingleThreadExecutor();
    adsInitExecutor.execute(
        () ->
            MobileAds.initialize(
                getApplicationContext(),
                initializationStatus ->
                    runOnUiThread(
                        () -> {
                          if (!isFinishing() && !isDestroyed() && adContainer != null) {
                            adContainer.post(this::loadAdaptiveBanner);
                          }
                        })));
  }

  private void loadAdaptiveBanner() {
    if (isFinishing() || isDestroyed() || adContainer == null || adView != null) {
      return;
    }
    String adUnitId = BuildConfig.ADMOB_BANNER_AD_UNIT_ID;
    if (adUnitId == null || adUnitId.trim().isEmpty()) {
      adContainer.setVisibility(View.GONE);
      return;
    }

    AdSize bannerSize = getAdaptiveBannerAdSize();
    int bannerHeightPx = bannerSize.getHeightInPixels(this);

    adView = new AdView(this);
    adView.setAdUnitId(adUnitId.trim());
    adView.setAdSize(bannerSize);

    // Reserve the banner's exact measured height so it cannot overlap the game WebView.
    ViewGroup.LayoutParams containerParams = adContainer.getLayoutParams();
    containerParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
    containerParams.height = bannerHeightPx;
    adContainer.setLayoutParams(containerParams);

    adContainer.removeAllViews();
    FrameLayout.LayoutParams bannerParams =
        new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            bannerHeightPx,
            Gravity.CENTER);
    adContainer.addView(adView, bannerParams);
    adView.loadAd(new AdRequest.Builder().build());
  }

  private AdSize getAdaptiveBannerAdSize() {
    int adWidthPixels = adContainer != null ? adContainer.getWidth() : 0;
    if (adWidthPixels <= 0) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        WindowMetrics windowMetrics = getWindowManager().getCurrentWindowMetrics();
        adWidthPixels = windowMetrics.getBounds().width();
      } else {
        DisplayMetrics outMetrics = getResources().getDisplayMetrics();
        adWidthPixels = outMetrics.widthPixels;
      }
    }
    float density = getResources().getDisplayMetrics().density;
    int adWidthDp = Math.max(1, (int) (adWidthPixels / (density > 0f ? density : 1f)));
    return AdSize.getLargeAnchoredAdaptiveBannerAdSize(this, adWidthDp);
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
    if (adsInitExecutor != null) {
      adsInitExecutor.shutdownNow();
      adsInitExecutor = null;
    }
    if (adView != null) {
      adView.destroy();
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
