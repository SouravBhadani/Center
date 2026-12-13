package com.example

import android.content.Context
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Center`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Center", appName)
  }

  @Test
  fun `game storage bridge saves and loads progress and high scores`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bridge = GameStorageBridge(context)

    val progressJson = """{"state":{"turn":2,"moveCount":5}}"""
    assertTrue(bridge.saveGameProgress(progressJson))
    assertEquals(progressJson, bridge.loadGameProgress())

    val scoresJson = """{"p1Wins":3,"p2Wins":1,"bestWinMoves":18}"""
    assertTrue(bridge.saveHighScores(scoresJson))
    assertEquals(scoresJson, bridge.loadHighScores())

    val settingsJson = """{"theme":"green","mode":"computer"}"""
    assertTrue(bridge.saveSettings(settingsJson))
    assertEquals(settingsJson, bridge.loadSettings())

    assertTrue(bridge.saveItem("custom_stat", "42"))
    assertEquals("42", bridge.getItem("custom_stat"))
    bridge.removeItem("custom_stat")
    assertEquals("", bridge.getItem("custom_stat"))

    assertFalse(bridge.saveItem("../bad/key", "value"))
    assertFalse(bridge.saveGameProgress(null))

    bridge.clearGameProgress()
    assertEquals("", bridge.loadGameProgress())
  }

  @Test
  fun `main activity configures full screen webview with dom storage and center asset`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()

    val webView = activity.findViewById<WebView>(R.id.game_webview)
    assertNotNull(webView)
    assertTrue(webView.isVerticalScrollBarEnabled)
    assertTrue(webView.settings.javaScriptEnabled)
    assertTrue(webView.settings.domStorageEnabled)
    assertTrue(webView.settings.databaseEnabled)
    assertFalse(webView.settings.allowFileAccess)
    assertFalse(webView.settings.allowFileAccessFromFileURLs)
    assertFalse(webView.settings.allowUniversalAccessFromFileURLs)

    val shadowWebView = Shadows.shadowOf(webView)
    assertEquals("file:///android_asset/center.html", shadowWebView.lastLoadedUrl)
  }
}
