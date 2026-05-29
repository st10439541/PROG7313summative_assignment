package com.spendid.app.util

import org.junit.Assert.*
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun `test password hashing and verification`() {
        val password = "SecurePass123!"
        val salt = PasswordHasher.generateSalt()

        val hash = PasswordHasher.hash(password, salt)

        assertTrue(PasswordHasher.verify(password, salt, hash))
        assertFalse(PasswordHasher.verify("WrongPass", salt, hash))
    }

    @Test
    fun `test salt generation produces unique salts`() {
        val salt1 = PasswordHasher.generateSalt()
        val salt2 = PasswordHasher.generateSalt()

        assertNotEquals(salt1, salt2)
        assertEquals(32, salt1.length) // 16 bytes hex encoded = 32 chars
    }

    @Test
    fun `test same password with different salts produces different hashes`() {
        val password = "TestPassword123"
        val salt1 = PasswordHasher.generateSalt()
        val salt2 = PasswordHasher.generateSalt()

        val hash1 = PasswordHasher.hash(password, salt1)
        val hash2 = PasswordHasher.hash(password, salt2)

        assertNotEquals(hash1, hash2)
    }
}