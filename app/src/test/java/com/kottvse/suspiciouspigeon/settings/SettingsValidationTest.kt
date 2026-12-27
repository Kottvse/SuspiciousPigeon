package com.kottvse.suspiciouspigeon.settings

import org.junit.Assert.*
import org.junit.Test

class SettingsValidationTest {
    @Test fun normalizesTagsWithoutChangingCase() {
        assertEquals("Тест_123", SettingsValidation.tag("  @Тест_123 "))
        assertEquals("voronov", SettingsValidation.tag("voronov"))
        listOf("", " @ ", "@@name", "a b", "a/b").forEach { assertNull(SettingsValidation.tag(it)) }
    }

    @Test fun phoneIsOptionalAndAllowsFormatting() {
        listOf("", "+7 (900) 123-45-67", "123456789012345").forEach { assertTrue(SettingsValidation.phone(it)) }
        listOf("+++123456", "12345x", "1234567890123456", "----").forEach { assertFalse(SettingsValidation.phone(it)) }
    }

    @Test fun checksServerAddressWithoutContactingIt() {
        listOf("localhost", "my-vpn.example", "192.0.2.1").forEach { assertTrue(SettingsValidation.host(it)) }
        listOf("", ".example", "example.", "a..b", "-abc", "vpn:80", "https://vpn.example",
            "host name", "0.0.0.256", "0.1.2", "a".repeat(64)).forEach { assertFalse(SettingsValidation.host(it)) }
    }

    @Test fun acceptsOnlyPortsInRange() {
        listOf("1", "443", "65535").forEach { assertTrue(SettingsValidation.port(it)) }
        listOf("0", "65536", "", "-1", "+1", "1.1", "abc", "9".repeat(15)).forEach {
            assertFalse(SettingsValidation.port(it))
        }
    }

    @Test fun demoPasswordCanBeChangedAndVerifiedAfterwards() {
        assertTrue(DemoPassword.matches("123456", null))
        assertFalse(DemoPassword.matches("other", null))
        val verifier = DemoPassword.create("новый тест")
        assertTrue(DemoPassword.matches("новый тест", verifier))
        assertFalse(DemoPassword.matches("123456", verifier))
        assertNotEquals(verifier, DemoPassword.create("новый тест"))
    }
}
