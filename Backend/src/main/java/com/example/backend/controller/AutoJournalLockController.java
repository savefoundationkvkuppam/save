package com.example.backend.controller;

import com.example.backend.entity.AutoJournalLock;
import com.example.backend.repository.AutoJournalLockRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auto-journal-locks")
@CrossOrigin(origins = "http://localhost:5173")
public class AutoJournalLockController {
    private final AutoJournalLockRepository repository;
    private final com.example.backend.AutoJournalService autoJournal;

    public AutoJournalLockController(AutoJournalLockRepository repository,
                                     com.example.backend.AutoJournalService autoJournal) {
        this.repository = repository;
        this.autoJournal = autoJournal;
    }

    @GetMapping
    public List<AutoJournalLock> getAll() {
        return repository.findAll();
    }

    @GetMapping("/status")
    public ResponseEntity<AutoJournalLock> getStatus(
            @RequestParam String vazhvathramCode,
            @RequestParam String month,
            @RequestParam(required = false) String clusterName) {
        java.util.Optional<AutoJournalLock> found = isBlank(clusterName)
                ? repository.findByVazhvathramCodeAndMonth(vazhvathramCode, month)
                : repository.findByVazhvathramCodeAndClusterNameAndMonth(vazhvathramCode, clusterName.trim(), month);
        return found.filter(AutoJournalLock::isLocked)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/month")
    public List<AutoJournalLock> byMonth(@RequestParam String month) {
        return repository.findByMonth(month);
    }

    @PostMapping("/lock")
    public ResponseEntity<?> lock(@RequestBody Map<String, String> request) {
        String code = request.get("vazhvathramCode");
        String month = request.get("month");
        String password = request.get("password");

        if (isBlank(code) || isBlank(month) || isBlank(password)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Vazhvathram code, month and password are required"));
        }

        String clusterName = request.get("clusterName");
        AutoJournalLock lock = (isBlank(clusterName)
                ? repository.findByVazhvathramCodeAndMonth(code, month)
                : repository.findByVazhvathramCodeAndClusterNameAndMonth(code, clusterName.trim(), month))
                .orElseGet(AutoJournalLock::new);

        int year;
        Map<String, Object> posted;
        try {
            year = Integer.parseInt(String.valueOf(request.get("year")).trim());
            posted = autoJournal.post(code, month, year);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Month and year are required"));
        }

        lock.setVazhvathramCode(code);
        lock.setClusterName(isBlank(clusterName) ? null : clusterName.trim());
        lock.setMonth(month);
        lock.setYear(String.valueOf(year));
        lock.setPasswordHash(sha256(password));
        lock.setLocked(true);

        AutoJournalLock saved = repository.save(lock);
        saved.setSummary(String.valueOf(posted.get("message")));
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> request) {

        if (!repository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }

        AutoJournalLock lock = repository.findById(id).orElseThrow();
        String password = request == null ? null : request.get("password");

        if (isBlank(password) || !sha256(password).equals(lock.getPasswordHash())) {
            return ResponseEntity.status(403).body(Map.of("error", "Invalid password"));
        }

        try {
            if (lock.getYear() != null && !lock.getYear().isBlank()) {
                autoJournal.remove(lock.getVazhvathramCode(), lock.getMonth(), Integer.parseInt(lock.getYear().trim()));
            }
        } catch (IllegalArgumentException ignored) {
        }
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : hash) {
                result.append(String.format("%02x", b));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
