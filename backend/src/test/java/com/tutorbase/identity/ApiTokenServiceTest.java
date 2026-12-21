package com.tutorbase.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ApiTokenServiceTest {

    @Test
    void newTokenUsesPrefixAnd256BitBase64UrlSecret() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            String token = ApiTokenService.newToken();
            assertThat(token).startsWith("tbt_pat_");
            assertThat(token).hasSize("tbt_pat_".length() + 43);
            assertThat(token.substring("tbt_pat_".length())).matches("[A-Za-z0-9_-]{43}");
            assertThat(tokens.add(token)).isTrue();
        }
    }

    @Test
    void hintKeepsPrefixAndLastFourCharactersOnly() {
        String token = "tbt_pat_ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijk9876";
        String hint = ApiTokenService.hintOf(token);
        assertThat(hint).isEqualTo("tbt_pat_ABCD…9876");
        assertThat(hint.length()).isLessThan(token.length());
    }

    @Test
    void hashIsSha256OfUtf8Token() throws Exception {
        String token = "tbt_pat_example";
        byte[] expected = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        assertThat(ApiTokenService.hash(token)).isEqualTo(expected);
        assertThat(HexFormat.of().formatHex(ApiTokenService.hash(token)))
                .isNotEqualTo(HexFormat.of().formatHex(token.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void expiryDefaultsAndLimitsAreBounded() {
        assertThat(ApiTokenService.DEFAULT_EXPIRY_DAYS).isBetween(1, ApiTokenService.MAX_EXPIRY_DAYS);
        assertThat(ApiTokenService.MAX_EXPIRY_DAYS).isEqualTo(90);
    }
}