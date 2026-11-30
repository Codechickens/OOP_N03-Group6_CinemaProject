package utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
    @Test
    void hashesAreSaltedAndVerifiable() {
        String first = PasswordHasher.hash("secret123");
        String second = PasswordHasher.hash("secret123");

        assertNotEquals("secret123", first);
        assertNotEquals(first, second, "each hash must use a fresh salt");
        assertTrue(first.startsWith("PBKDF2$120000$"));
        assertTrue(PasswordHasher.verify(first, "secret123"));
        assertTrue(PasswordHasher.verify(second, "secret123"));
        assertFalse(PasswordHasher.verify(first, "wrong"));
    }

    @Test
    void legacyPlaintextPasswordsStillWork() {
        assertTrue(PasswordHasher.verify("admin123", "admin123"));
        assertFalse(PasswordHasher.verify("admin123", "wrong"));
        assertFalse(PasswordHasher.verify(null, "anything"));
        assertFalse(PasswordHasher.verify("PBKDF2$broken", "anything"));
    }
}
