package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.entity.User;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Issues and verifies HMAC-SHA256 signed bearer tokens with an expiration timestamp. */
@Service
public class TokenService {

    private static final String HMAC_ALG = "HmacSHA256";
    private final byte[] secretBytes;
    private final long ttlSeconds;

    public TokenService(
            @Value("${app.auth.secret}") String secret,
            @Value("${app.auth.token-ttl-seconds:86400}") long ttlSeconds) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("app.auth.secret must not be blank");
        }
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(User user) {
        long exp = Instant.now().getEpochSecond() + ttlSeconds;
        String payload = user.getId() + ":" + user.getRole().name() + ":" + exp;
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sigB64 = sign(payloadB64);
        return payloadB64 + "." + sigB64;
    }

    public long verifyAndExtractUserId(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.unauthorized("Invalid or expired token");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            throw ApiException.unauthorized("Invalid or expired token");
        }
        String payloadB64 = parts[0];
        String expectedSig = sign(payloadB64);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[1].getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("Invalid or expired token");
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
            String[] fields = payload.split(":", 3);
            if (fields.length != 3) {
                throw ApiException.unauthorized("Invalid or expired token");
            }
            long id = Long.parseLong(fields[0]);
            long exp = Long.parseLong(fields[2]);
            if (Instant.now().getEpochSecond() > exp) {
                throw ApiException.unauthorized("Invalid or expired token");
            }
            return id;
        } catch (IllegalArgumentException e) {
            throw ApiException.unauthorized("Invalid or expired token");
        }
    }

    private String sign(String payloadB64) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] sig = mac.doFinal(payloadB64.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute HMAC signature", e);
        }
    }
}
