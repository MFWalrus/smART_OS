package com.smartos.launcher

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartos.launcher.remote.RemoteScreen
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RemoteScreenTest {
    @get:Rule val compose = createComposeRule()
    @Test fun savesAndRemovesAConnectionWithoutCredentials() {
        val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("remote_connections", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        compose.setContent { MaterialTheme { RemoteScreen() } }
        compose.onNodeWithText("Connection name").performTextInput("Test workstation")
        compose.onNodeWithText("ssh://host, rdp://host, or vnc://host").performTextInput("ssh://192.0.2.1:22")
        compose.onNodeWithText("SAVE CONNECTION").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5000) { runCatching { JSONArray(prefs.getString("targets", "[]")).length() == 1 }.getOrDefault(false) }
        assertEquals("ssh://192.0.2.1:22", JSONArray(prefs.getString("targets", "[]")).getJSONObject(0).getString("uri"))
        compose.onNodeWithText("REMOVE").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5000) { runCatching { JSONArray(prefs.getString("targets", "[]")).length() == 0 }.getOrDefault(false) }
    }
}
