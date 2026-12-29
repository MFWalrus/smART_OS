package com.smartos.launcher.terminal

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** Optional Termux RUN_COMMAND bridge. Caller must ask for confirmation for every command. */
object TermuxBridge {
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    fun run(context: Context, words: List<String>, workingDirectory: String = "~"): String {
        if (words.isEmpty()) return "No executable specified."
        if (!TerminalCore.validWorkingDirectory(workingDirectory)) return "Working directory must be ~ or a folder beneath it without .. segments."
        if (context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED)
            return "Termux execution permission is not granted. Open Android app permissions and grant Run commands in Termux, and enable allow-external-apps in Termux."
        val resultIntent = Intent(context, TermuxResultReceiver::class.java)
        val flags = PendingIntent.FLAG_ONE_SHOT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val callback = PendingIntent.getBroadcast(context, (System.currentTimeMillis() and 0x7fffffff).toInt(), resultIntent, flags)
        val request = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/${words.first()}")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", words.drop(1).toTypedArray())
            // Omit the extra for the default home directory; Termux documents ~/ expansion, not bare ~.
            if (workingDirectory != "~") putExtra("com.termux.RUN_COMMAND_WORKDIR", workingDirectory)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", callback)
        }
        return try {
            if (context.startService(request) == null) "Termux service unavailable. Open Termux directly."
            else "Request sent to Termux. Waiting for completion; output may be delayed or unavailable."
        } catch (e: Exception) { "Could not start Termux service: ${e.javaClass.simpleName}. Open Termux directly." }
    }
}

/** Explicit, non-exported receiver; only a Termux-held one-shot PendingIntent can deliver results. */
class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = intent.getBundleExtra("result")
        val message = if (result == null) "Termux returned no result bundle." else buildString {
            val stdout = result.getString("stdout").orEmpty()
            val stderr = result.getString("stderr").orEmpty()
            if (stdout.isNotBlank()) append(stdout.takeLast(10000))
            if (stderr.isNotBlank()) append("\nSTDERR: ").append(stderr.takeLast(10000))
            if (result.containsKey("exitCode")) append("\nExit code: ").append(result.getInt("exitCode"))
            if (result.getString("errmsg").orEmpty().isNotBlank()) append("\nTermux: ").append(result.getString("errmsg"))
        }.ifBlank { "Termux returned an empty result." }
        TermuxResults.events.tryEmit(message)
    }
}
object TermuxResults { val events = MutableSharedFlow<String>(extraBufferCapacity = 8) }
