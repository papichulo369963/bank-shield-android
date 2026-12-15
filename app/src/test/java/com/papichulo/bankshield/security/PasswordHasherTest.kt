package com.papichulo.bankshield.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun `hash and verify succeeds for matching password`() {
        val hashed = PasswordHasher.hash("MiClaveSegura2026")
        assertTrue(PasswordHasher.verify("MiClaveSegura2026", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun `verify fails for wrong password or empty input`() {
        val hashed = PasswordHasher.hash("MiClaveSegura2026")
        assertFalse(PasswordHasher.verify("ClaveIncorrecta", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PasswordHasher.verify("", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun `hashing identical passwords uses distinct random salts`() {
        val first = PasswordHasher.hash("123456")
        val second = PasswordHasher.hash("123456")
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
    }
}
