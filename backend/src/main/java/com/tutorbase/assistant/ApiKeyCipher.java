package com.tutorbase.assistant;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 老师 API Key 的落库加密：AES-256-GCM，密文格式 {@code [版本号 1B][IV 12B][密文+认证标签]}。
 *
 * <p>密钥由服务端配置的加密口令经 PBKDF2-HMAC-SHA256 派生，不随库泄露；每条记录使用独立随机 IV。
 * 解密失败（口令变更或数据被篡改）统一抛 {@link IllegalStateException}，不向客户端暴露细节。
 */
final class ApiKeyCipher {

    private static final byte FORMAT_VERSION = 1;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int PBKDF2_ITERATIONS = 65_536;
    private static final int KEY_BITS = 256;
    private static final byte[] SALT = "tutorbase-ai-assistant-key-v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec key;

    ApiKeyCipher(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("AI 助教加密口令不能为空");
        }
        this.key = new SecretKeySpec(deriveKey(secret), "AES");
    }

    byte[] encrypt(String plaintext) {
        if (plaintext == null) {
            throw new IllegalArgumentException("待加密内容不能为空");
        }
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[1 + IV_BYTES + sealed.length];
            payload[0] = FORMAT_VERSION;
            System.arraycopy(iv, 0, payload, 1, IV_BYTES);
            System.arraycopy(sealed, 0, payload, 1 + IV_BYTES, sealed.length);
            return payload;
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("API Key 加密失败", exception);
        }
    }

    String decrypt(byte[] payload) {
        if (payload == null || payload.length <= 1 + IV_BYTES || payload[0] != FORMAT_VERSION) {
            throw new IllegalStateException("API Key 密文格式无法识别");
        }
        byte[] iv = Arrays.copyOfRange(payload, 1, 1 + IV_BYTES);
        byte[] sealed = Arrays.copyOfRange(payload, 1 + IV_BYTES, payload.length);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(sealed), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("API Key 解密失败，请重新填写或重置加密配置", exception);
        }
    }

    /** 脱敏展示：保留前缀 3 位与末 4 位，中间用省略号；过短的 Key 完全遮蔽。 */
    static String hint(String apiKey) {
        if (apiKey == null) {
            return null;
        }
        String value = apiKey.strip();
        if (value.length() < 10) {
            return "••••••";
        }
        return value.substring(0, 3) + "…" + value.substring(value.length() - 4);
    }

    private static byte[] deriveKey(String secret) {
        try {
            KeySpec spec = new PBEKeySpec(secret.toCharArray(), SALT, PBKDF2_ITERATIONS, KEY_BITS);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法派生 AI 助教加密密钥", exception);
        }
    }
}