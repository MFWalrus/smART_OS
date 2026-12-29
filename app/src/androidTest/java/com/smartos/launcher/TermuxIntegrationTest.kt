package com.smartos.launcher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartos.launcher.terminal.TermuxBridge
import com.smartos.launcher.terminal.TermuxResults
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TermuxIntegrationTest {
    @Test fun runsAuthorizedCommandAndReceivesOutput() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue(context.packageManager.getLaunchIntentForPackage("com.termux") != null)
        val output = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(60000) { TermuxResults.events.first() } }
        val status = TermuxBridge.run(context, listOf("bash", "-c", "pwd"), "~")
        assertTrue(status, status.startsWith("Request sent to Termux"))
        val result = output.await()
        assertTrue(result, result.contains("com.termux/files/home"))
        assertTrue(result, result.contains("Exit code: 0"))
    }
}
