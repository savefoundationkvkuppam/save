package com.example.backend;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

@Component
public class TokenService {
    public record Claims(String userId, String role) {}

    private static final long TTL_SECONDS = 12 * 3600;
    private final byte[] secret;

    public TokenService() {
        String s = System.getenv("AUTH_SECRET");
        if (s == null || s.length() < 16) {
            System.err.println("WARNING: AUTH_SECRET is missing or shorter than 16 characters. Using a temporary secret, "
                    + "so everyone must log in again after every restart.");
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            secret = random;
        } else {
            secret = s.getBytes(StandardCharsets.UTF_8);
        }
    }

    private static String enc(String v) {
        return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8);
    }

    private static String dec(String v) {
        return URLDecoder.decode(v, StandardCharsets.UTF_8);
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot sign token", e);
        }
    }

    public String issue(String userId, String role) {
        return issue(userId, role, Instant.now().getEpochSecond() + TTL_SECONDS);
    }

    String issue(String userId, String role, long expiresAt) {
        String payload = enc(userId) + "|" + enc(role) + "|" + expiresAt;
        String body = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + sign(body);
    }

    public Optional<Claims> verify(String token) {
        try {
            if (token == null) return Optional.empty();
            String[] parts = token.split("\\.");
            if (parts.length != 2) return Optional.empty();
            if (!MessageDigest.isEqual(sign(parts[0]).getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8)))
                return Optional.empty();
            String[] f = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8).split("\\|", -1);
            if (f.length != 3 || Long.parseLong(f[2]) < Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(new Claims(dec(f[0]), dec(f[1])));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
