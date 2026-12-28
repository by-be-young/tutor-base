package com.tutorbase.assistant;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiKeyCipherTest {

    private static final String SECRET = "test-only-encryption-secret";
    private static final String API_KEY = "sk-1234567890abcdef1234567890abcdef";

    @Test
    void encryptsAndDecryptsRoundTrip() {
        ApiKeyCipher cipher = new ApiKeyCipher(SECRET);
        byte[] payload = cipher.encrypt(API_KEY);
        assertNotEquals(API_KEY, new String(payload, StandardCharsets.UTF_8));
        assertEquals(API_KEY, cipher.decrypt(payload));
        assertFalse(new String(payload, StandardCharsets.ISO_8859_1).contains("1234567890"));
    }

    @Test
    void usesRandomIvSoSamePlaintextProducesDifferentCiphertext() {
        ApiKeyCipher cipher = new ApiKeyCipher(SECRET);
        byte[] first = cipher.encrypt(API_KEY);
        byte[] second = cipher.encrypt(API_KEY);
        assertFalse(Arrays.equals(first, second));
        assertEquals(API_KEY, cipher.decrypt(first));
        assertEquals(API_KEY, cipher.decrypt(second));
    }

    @Test
    void rejectsTamperedCiphertext() {
        ApiKeyCipher cipher = new ApiKeyCipher(SECRET);
        byte[] payload = cipher.encrypt(API_KEY);
        payload[payload.length - 1] ^= 0x01;
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(payload));
    }

    @Test
    void rejectsCiphertextEncryptedWithDifferentSecret() {
        byte[] payload = new ApiKeyCipher(SECRET).encrypt(API_KEY);
        ApiKeyCipher other = new ApiKeyCipher("another-secret");
        assertThrows(IllegalStateException.class, () -> other.decrypt(payload));
    }

    @Test
    void rejectsMalformedPayloadAndBlankSecret() {
        ApiKeyCipher cipher = new ApiKeyCipher(SECRET);
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(new byte[] {1, 2}));
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(null));
        assertThrows(IllegalArgumentException.class, () -> new ApiKeyCipher("  "));
    }

    @Test
    void masksApiKeyForDisplay() {
        assertEquals("sk-…cdef", ApiKeyCipher.hint(API_KEY));
        assertEquals("••••••", ApiKeyCipher.hint("short"));
        assertTrue(ApiKeyCipher.hint(null) == null);
        assertTrue(ApiKeyCipher.hint("sk-1234567890").length() < 12);
    }
}