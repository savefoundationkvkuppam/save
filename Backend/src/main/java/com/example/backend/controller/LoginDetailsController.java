package com.example.backend.controller;

import com.example.backend.TokenService;
import com.example.backend.entity.AuditLog;
import com.example.backend.entity.LoginDetails;
import com.example.backend.repository.AuditLogRepository;
import com.example.backend.repository.LoginDetailsRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/login-details")
@CrossOrigin(origins = "*")
public class LoginDetailsController {
    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final int MAX_FAILS = 5;
    private static final long LOCK_MS = 5 * 60 * 1000L;

    private final LoginDetailsRepository repository;
    private final AuditLogRepository auditRepository;
    private final Map<String, long[]> fails = new ConcurrentHashMap<>(); // {failCount, lockedUntilMillis}

    private final TokenService tokens;
    public LoginDetailsController(LoginDetailsRepository repository, AuditLogRepository auditRepository,TokenService tokens) {
        this.repository = repository;
        this.auditRepository = auditRepository;
        this.token = tokens;
    }

    private static boolean isBcrypt(String s) {
        return s != null && s.matches("^\\$2[aby]?\\$\\d\\d\\$.{53}$");
    }

    @GetMapping
    public List<LoginDetails> getAllLoginDetails() {
        return repository.findAll();
    }

    @PostMapping
    public LoginDetails saveLoginDetails(@RequestBody LoginDetails loginDetails) {
        String p = loginDetails.getPassword();
        if (p != null && !p.isBlank() && !isBcrypt(p)) {
            loginDetails.setPassword(ENCODER.encode(p));
        }
        return repository.save(loginDetails);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        String id = request.getUserId() == null ? "" : request.getUserId().trim();
        String raw = request.getPassword() == null ? "" : request.getPassword();

        long[] f = fails.get(id);
        if (f != null && f[1] > System.currentTimeMillis()) {
            audit("LOGIN_BLOCKED", id, 429);
            return ResponseEntity.status(429).body("Too many wrong attempts. Try again in 5 minutes.");
        }

        Optional<LoginDetails> found = repository.findFirstByUserId(id);
        if (found.isEmpty() || !passwordMatches(found.get(), raw)) {
            long[] state = fails.computeIfAbsent(id, k -> new long[2]);
            state[0]++;
            if (state[0] >= MAX_FAILS) {
                state[1] = System.currentTimeMillis() + LOCK_MS;
                state[0] = 0;
            }
            audit("LOGIN_FAILED", id, 401);
            return ResponseEntity.status(401).body("Invalid UserID or Password");
        }

        fails.remove(id);
        audit("LOGIN", id, 200);
        LoginDetails user = found.get();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("token", tokens.issue(user.getUserId(), user.getRole()));
        body.put("user", user);
        return ResponseEntity.ok(body);
    }

    private boolean passwordMatches(LoginDetails user, String raw) {
        String stored = user.getPassword();
        if (stored == null || raw.isEmpty()) return false;
        if (isBcrypt(stored)) return ENCODER.matches(raw, stored);
        boolean same = MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), raw.getBytes(StandardCharsets.UTF_8));
        if (same) {                                   // old plain-text password: upgrade it now
            user.setPassword(ENCODER.encode(raw));
            repository.save(user);
        }
        return same;
    }

    private void audit(String action, String userId, int status) {
        try {
            auditRepository.save(AuditLog.of(userId, action, "/api/login-details/login", status, ""));
        } catch (Exception ignored) {
        }
    }

    public static class LoginRequest {
        private String userId;
        private String password;

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }
}
