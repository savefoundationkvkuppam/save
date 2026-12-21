package com.example.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import com.example.backend.AuthPolicy;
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
        this.tokens = tokens;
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

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteLogin(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            return ResponseEntity.status(404).body("User not found.");
        }
        repository.deleteById(id);
        auditSimple("LOGIN_DELETED", "id " + id);
        return ResponseEntity.ok("Deleted login " + id + ".");
    }

    private void auditSimple(String action, String detail) {
        try {
            auditRepository.save(AuditLog.of(detail, action, "/api/login-details", 200, ""));
        } catch (Exception ignored) {
        }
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
        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate changedOn;
        try {
            changedOn = java.time.LocalDate.parse(user.getPasswordChangedOn());
        } catch (Exception e) {
            changedOn = today;                       // existing users: their 3 months start now
            user.setPasswordChangedOn(today.toString());
            repository.save(user);
        }
        long passwordAge = java.time.temporal.ChronoUnit.DAYS.between(changedOn, today);
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("passwordExpired", passwordAge >= 90);
        body.put("passwordDaysLeft", Math.max(0, 90 - passwordAge));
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
        private static boolean isAdmin(HttpServletRequest http) {
        Object role = http.getAttribute("authRole");
        return role != null && AuthPolicy.ADMIN_ROLES.contains(role.toString().trim().toLowerCase());
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest request, HttpServletRequest http) {
        Object who = http.getAttribute("authUser");
        if (who == null) {
            return ResponseEntity.status(401).body("Please log in again.");
        }
        String id = request.getUserId() == null ? "" : request.getUserId().trim();
        if (!who.toString().equals(id)) {
            return ResponseEntity.status(403).body("You can only change your own password.");
        }
        String newPassword = request.getNewPassword();
        if (newPassword == null || newPassword.length() < 8) {
            return ResponseEntity.badRequest().body("New password must be at least 8 characters.");
        }
        long[] f = fails.get(id);
        if (f != null && f[1] > System.currentTimeMillis()) {
            return ResponseEntity.status(429).body("Too many wrong attempts. Try again in 5 minutes.");
        }
        Optional<LoginDetails> found = repository.findFirstByUserId(id);
        String oldPassword = request.getOldPassword() == null ? "" : request.getOldPassword();
        if (found.isEmpty() || !passwordMatches(found.get(), oldPassword)) {
            long[] state = fails.computeIfAbsent(id, k -> new long[2]);
            state[0]++;
            if (state[0] >= MAX_FAILS) {
                state[1] = System.currentTimeMillis() + LOCK_MS;
                state[0] = 0;
            }
            audit("PASSWORD_CHANGE_FAILED", id, 401);
            return ResponseEntity.status(401).body("Current password is wrong.");
        }
        if (newPassword.equals(oldPassword)) {
            return ResponseEntity.badRequest().body("New password must be different from the current password.");
        }
        LoginDetails user = found.get();
        user.setPassword(ENCODER.encode(newPassword));
        user.setPasswordChangedOn(java.time.LocalDate.now().toString());
        repository.save(user);
        fails.remove(id);
        audit("PASSWORD_CHANGED", id, 200);
        return ResponseEntity.ok("Password changed.");
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<?> resetPassword(@PathVariable Long id, @RequestBody ResetPasswordRequest request,
                                           HttpServletRequest http) {
        if (!isAdmin(http)) {
            return ResponseEntity.status(403).body("Only an administrator can reset a password.");
        }
        String newPassword = request.getNewPassword();
        if (newPassword == null || newPassword.length() < 8) {
            return ResponseEntity.badRequest().body("New password must be at least 8 characters.");
        }
        Optional<LoginDetails> found = repository.findById(id);
        if (found.isEmpty()) {
            return ResponseEntity.status(404).body("User not found.");
        }
        LoginDetails user = found.get();
        user.setPassword(ENCODER.encode(newPassword));
        repository.save(user);
        user.setPasswordChangedOn(java.time.LocalDate.now().toString());
        repository.save(user);
        fails.remove(user.getUserId() == null ? "" : user.getUserId().trim());
        audit("PASSWORD_RESET", user.getUserId() + " by " + http.getAttribute("authUser"), 200);
        return ResponseEntity.ok("Password reset for " + user.getUserId() + ".");
    }

    public static class ChangePasswordRequest {
        private String userId;
        private String oldPassword;
        private String newPassword;

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }
        public String getOldPassword() { return oldPassword; }
        public void setOldPassword(String oldPassword) { this.oldPassword = oldPassword; }
        public String getNewPassword() { return newPassword; }
        public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
    }

    public static class ResetPasswordRequest {
        private String newPassword;

        public String getNewPassword() { return newPassword; }
        public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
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
