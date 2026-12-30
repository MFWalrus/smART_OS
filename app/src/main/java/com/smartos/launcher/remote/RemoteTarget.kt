package com.smartos.launcher.remote

import java.net.URI
import java.util.Locale

/** Validates a remote-client link without accepting embedded credentials. */
object RemoteTarget {
    fun validate(raw: String): String {
        val value = raw.trim()
        require(value.length in 1..2048) { "Enter a remote address." }
        val uri = try { URI(value) } catch (_: Exception) { throw IllegalArgumentException("Enter a valid remote address.") }
        require(uri.scheme?.lowercase(Locale.ROOT) in setOf("ssh", "rdp", "vnc")) { "Use an ssh://, rdp://, or vnc:// address." }
        require(!uri.host.isNullOrBlank()) { "Include a host name or IP address." }
        require(uri.userInfo == null && uri.rawQuery == null && uri.rawFragment == null) { "Enter credentials in the remote client, not in the address." }
        require(uri.port == -1 || uri.port in 1..65535) { "Port must be between 1 and 65535." }
        val encoded = uri.toASCIIString()
        return uri.scheme.lowercase(Locale.ROOT) + encoded.substring(uri.scheme.length)
    }
}
