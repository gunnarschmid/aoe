package com.nassoman.aoe.account;

import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Tokens of the links sent by email: confirmation links (UC-028 BR-07) and password reset
 * links (UC-030 BR-03). The token goes into the link; only its hash is stored.
 */
@Component
public class LinkTokens {

    /** 256 random bits per link, URL-safe (at least 128 bits are required). */
    private final StringKeyGenerator generator =
            new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 32);

    /** A new random token for a link. */
    public String newToken() {
        return generator.generateKey();
    }

    /** The SHA-256 hash of a token, as stored in the database (64 hex characters). */
    public String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
