package com.example;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.JavascriptInterface;
import java.util.regex.Pattern;

/**
 * JavaScript bridge exposing persistent local storage via Android SharedPreferences
 * for the Center (Nine Men's Morris) HTML5 game.
 */
public class GameStorageBridge {

  private static final String PREFS_NAME = "center_game_storage";
  private static final String KEY_GAME_PROGRESS = "center_game_progress";
  private static final String KEY_HIGH_SCORES = "center_high_scores";
  private static final String KEY_SETTINGS = "center_settings";
  private static final String CUSTOM_KEY_PREFIX = "kv_";
  private static final int MAX_PAYLOAD_LENGTH = 512 * 1024;
  private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9_.-]{1,64}$");

  private final SharedPreferences prefs;

  public GameStorageBridge(Context context) {
    this.prefs = context.getApplicationContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  @JavascriptInterface
  public boolean saveGameProgress(String stateJson) {
    if (!isValidPayload(stateJson)) {
      return false;
    }
    prefs.edit().putString(KEY_GAME_PROGRESS, stateJson).apply();
    return true;
  }

  @JavascriptInterface
  public String loadGameProgress() {
    return prefs.getString(KEY_GAME_PROGRESS, "");
  }

  @JavascriptInterface
  public void clearGameProgress() {
    prefs.edit().remove(KEY_GAME_PROGRESS).apply();
  }

  @JavascriptInterface
  public boolean saveHighScores(String scoresJson) {
    if (!isValidPayload(scoresJson)) {
      return false;
    }
    prefs.edit().putString(KEY_HIGH_SCORES, scoresJson).apply();
    return true;
  }

  @JavascriptInterface
  public String loadHighScores() {
    return prefs.getString(KEY_HIGH_SCORES, "");
  }

  @JavascriptInterface
  public boolean saveSettings(String settingsJson) {
    if (!isValidPayload(settingsJson)) {
      return false;
    }
    prefs.edit().putString(KEY_SETTINGS, settingsJson).apply();
    return true;
  }

  @JavascriptInterface
  public String loadSettings() {
    return prefs.getString(KEY_SETTINGS, "");
  }

  @JavascriptInterface
  public boolean saveItem(String key, String value) {
    if (!isSafeKey(key) || !isValidPayload(value)) {
      return false;
    }
    prefs.edit().putString(CUSTOM_KEY_PREFIX + key, value).apply();
    return true;
  }

  @JavascriptInterface
  public String getItem(String key) {
    if (!isSafeKey(key)) {
      return "";
    }
    return prefs.getString(CUSTOM_KEY_PREFIX + key, "");
  }

  @JavascriptInterface
  public void removeItem(String key) {
    if (!isSafeKey(key)) {
      return;
    }
    prefs.edit().remove(CUSTOM_KEY_PREFIX + key).apply();
  }

  private boolean isSafeKey(String key) {
    return key != null && SAFE_KEY_PATTERN.matcher(key).matches();
  }

  private boolean isValidPayload(String payload) {
    return payload != null && payload.length() <= MAX_PAYLOAD_LENGTH;
  }
}
