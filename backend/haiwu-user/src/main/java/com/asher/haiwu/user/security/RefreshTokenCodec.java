package com.asher.haiwu.user.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * refresh token 的生成与摘要（API接口文档.md §2.1）。
 *
 * <p>形态：不透明随机串 {@code "hw." + base64url(256 bit 随机)}，服务端只在
 * {@code USER_TOKEN.refresh_token_hash} 存 {@code SHA-256(token)} 的 hex——摘要即凭据，
 * 明文只在签发响应里出现一次（§1.10）。
 *
 * <p>{@code hw.} 前缀同时是网关的判别依据：拿 {@code hw.} 开头的串去调 access 校验会被网关
 * 直接拒为 401（{@code AuthGlobalFilter}），拿 JWT 去 refresh 则判 {@code 1105}。
 */
public final class RefreshTokenCodec {

    public static final String PREFIX = "hw.";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private RefreshTokenCodec() {
    }

    /** 生成新的不透明 refresh token（明文，仅此一次可见）。 */
    public static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256(明文) 的 hex，小写，落库与查库都用它。 */
    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            char[] hex = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int b = digest[i] & 0xFF;
                hex[i * 2] = HEX[b >>> 4];
                hex[i * 2 + 1] = HEX[b & 0x0F];
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    /** 验证码同样只存摘要（Redis {@code verify:code:*} 的 {@code hash} 字段），比对用同一套 hex。 */
    public static String codeHash(String code) {
        return hash(code);
    }
}
