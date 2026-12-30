package com.smartos.launcher.remote

import org.junit.Assert.*
import org.junit.Test

class RemoteTargetTest {
    @Test fun acceptsSupportedAddressesWithoutCredentials() {
        assertEquals("ssh://example.local:22", RemoteTarget.validate(" ssh://example.local:22 "))
        assertEquals("vnc://192.168.1.2:5900", RemoteTarget.validate("vnc://192.168.1.2:5900"))
        assertEquals("ssh://example.local", RemoteTarget.validate("SSH://example.local"))
    }
    @Test fun rejectsCredentialsAndUnsupportedAddresses() {
        listOf("ssh://user:secret@example.com", "rdp://host?password=secret", "https://example.com", "ssh:///missing", "ssh://host:99999").forEach {
            assertTrue("Should reject $it", runCatching { RemoteTarget.validate(it) }.isFailure)
        }
    }
}
