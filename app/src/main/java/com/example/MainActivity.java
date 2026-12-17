package com.example;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.view.ViewParent;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.JavascriptInterface;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

public class MainActivity extends ComponentActivity {

  private static final String GAME_ASSET_URL = "file:///android_asset/center.html";
  private static final String BRIDGE_NAME = "AndroidBridge";
  private static final int PEARL_BG_COLOR = Color.parseColor("#F4F8FD");
  private static final String PRODUCTION_BANNER_ID = "ca-app-pub-8111639853717428/6063097344";
  private static final String TEST_BANNER_ID = "ca-app-pub-3940256099942544/9214589741";

  private WebView gameWebView;
  private FrameLayout adContainer;
  private AdView adView;
  private ConsentInformation consentInformation;
  private boolean adsInitializationStarted = false;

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
    initializeConsentAndAds();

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
      settings.setSafeBrowsingEnabled(true);
    }

    webView.addJavascriptInterface(new GameStorageBridge(this), BRIDGE_NAME);
    webView.addJavascriptInterface(new BuildInfoBridge(), "CenterBuild");
    webView.addJavascriptInterface(new PrivacyBridge(), "CenterPrivacy");

    webView.setWebChromeClient(new WebChromeClient());
    webView.setWebViewClient(
        new WebViewClient() {
          @Override
          public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            updatePrivacyOptionsEntryPoint();
          }

          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl() != null ? request.getUrl().toString() : "";
            if (GAME_ASSET_URL.equals(url)) {
              return false;
            }
            if (url.startsWith("https://center.games.skyr.space/") || url.startsWith("https://games.skyr.space/")) {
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

  /** Exposes build type so developer-only HTML tools never appear in release APKs. */
  private static final class BuildInfoBridge {
    @JavascriptInterface
    public boolean isDebugBuild() {
      return BuildConfig.DEBUG;
    }
  }

  private void initializeConsentAndAds() {
    consentInformation = UserMessagingPlatform.getConsentInformation(this);
    ConsentRequestParameters parameters = new ConsentRequestParameters.Builder().build();
    consentInformation.requestConsentInfoUpdate(
        this,
        parameters,
        () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(
            this,
            formError -> {
              updatePrivacyOptionsEntryPoint();
              if (consentInformation.canRequestAds()) initializeMobileAds();
            }),
        requestError -> {
          updatePrivacyOptionsEntryPoint();
          if (consentInformation.canRequestAds()) initializeMobileAds();
        });
  }

  private void initializeMobileAds() {
    if (adContainer == null || adsInitializationStarted) return;
    adsInitializationStarted = true;
    new Thread(
        () -> MobileAds.initialize(
            getApplicationContext(),
            initializationStatus -> runOnUiThread(() -> loadAdMobBanner())))
        .start();
  }

  private void updatePrivacyOptionsEntryPoint() {
    if (gameWebView == null) return;
    gameWebView.post(() -> gameWebView.evaluateJavascript(
        "(function(){var b=document.getElementById('privacyOptionsBtn');if(b&&window.CenterPrivacy){b.hidden=!window.CenterPrivacy.isPrivacyOptionsRequired();}})();",
        null));
  }

  private final class PrivacyBridge {
    @JavascriptInterface
    public boolean isPrivacyOptionsRequired() {
      return consentInformation != null
          && consentInformation.getPrivacyOptionsRequirementStatus()
              == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    @JavascriptInterface
    public void showPrivacyOptions() {
      runOnUiThread(() -> {
        if (consentInformation != null && !isFinishing() && !isDestroyed()) {
          UserMessagingPlatform.showPrivacyOptionsForm(
              MainActivity.this,
              formError -> updatePrivacyOptionsEntryPoint());
        }
      });
    }
  }

  private void loadAdMobBanner() {
    if (isFinishing() || isDestroyed() || adContainer == null || adView != null) {
      return;
    }

    adView = new AdView(this);
    adView.setAdUnitId(BuildConfig.DEBUG ? TEST_BANNER_ID : PRODUCTION_BANNER_ID);
    adView.setBackgroundColor(PEARL_BG_COLOR);
    adView.setAdListener(
        new AdListener() {
          @Override
          public void onAdLoaded() {
            if (!isFinishing() && !isDestroyed() && adContainer != null) {
              adContainer.setVisibility(View.VISIBLE);
            }
          }

          @Override
          public void onAdFailedToLoad(LoadAdError error) {
            if (adContainer != null) {
              adContainer.setVisibility(View.GONE);
            }
            android.util.Log.w("CenterAds", "AdMob banner failed to load: " + error.getMessage());
          }
        });

    adContainer.removeAllViews();
    adContainer.setVisibility(View.GONE);
    adContainer.post(
        () -> {
          if (isFinishing() || isDestroyed() || adContainer == null || adView == null) {
            return;
          }
          float density = getResources().getDisplayMetrics().density;
          View rootContainer = findViewById(R.id.root_container);
          int widthPixels =
              rootContainer.getWidth() - rootContainer.getPaddingLeft() - rootContainer.getPaddingRight();
          if (widthPixels <= 0) {
            widthPixels = getResources().getDisplayMetrics().widthPixels;
          }
          int adWidthDp = Math.max(1, (int) (widthPixels / density));
          adView.setAdSize(
              AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this, adWidthDp));
          adContainer.addView(
              adView,
              new FrameLayout.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.WRAP_CONTENT,
                  Gravity.CENTER));
          adView.loadAd(new AdRequest.Builder().build());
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
    if (gameWebView != null) {
      gameWebView.onResume();
    }
    if (adView != null) {
      adView.resume();
    }
  }

  @Override
  protected void onPause() {
    if (gameWebView != null) {
      gameWebView.onPause();
    }
    if (adView != null) {
      adView.pause();
    }
    super.onPause();
  }

  @Override
  protected void onDestroy() {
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
      gameWebView.removeJavascriptInterface("CenterBuild");
      gameWebView.removeJavascriptInterface("CenterPrivacy");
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
