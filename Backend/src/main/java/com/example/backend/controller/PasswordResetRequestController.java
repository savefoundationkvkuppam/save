package com.example.backend.controller;

import com.example.backend.entity.LoginDetails;
import com.example.backend.entity.PasswordResetRequest;
import com.example.backend.repository.LoginDetailsRepository;
import com.example.backend.repository.PasswordResetRequestRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/password-reset-requests")
@CrossOrigin(origins = "*")
public class PasswordResetRequestController {
    private static final String SAME_REPLY =
            "If this User ID exists, an administrator has been told. They will give you a temporary password.";

    private final PasswordResetRequestRepository requests;
    private final LoginDetailsRepository users;

    public PasswordResetRequestController(PasswordResetRequestRepository requests, LoginDetailsRepository users) {
        this.requests = requests;
        this.users = users;
    }

    /** Open to everyone (no login). Always gives the same reply so User IDs cannot be guessed. */
    @PostMapping("/request")
    public ResponseEntity<String> request(@RequestBody Map<String, String> body) {
        String id = body.getOrDefault("userId", "").trim();
        String note = body.getOrDefault("note", "").trim();
        if (note.length() > 200) note = note.substring(0, 200);
        if (!id.isEmpty() && !requests.existsByUserIdAndStatus(id, "PENDING")) {
            Optional<LoginDetails> user = users.findFirstByUserId(id);
            if (user.isPresent()) {
                PasswordResetRequest r = new PasswordResetRequest();
                r.setUserId(id);
                r.setLoginId(user.get().getId());
                r.setRequestedAt(LocalDateTime.now().toString());
                r.setStatus("PENDING");
                r.setNote(note);
                requests.save(r);
            }
        }
        return ResponseEntity.ok(SAME_REPLY);
    }

    /** Administrators only (see AuthPolicy). */
    @GetMapping
    public List<PasswordResetRequest> pending() {
        return requests.findByStatusOrderByIdDesc("PENDING");
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<?> complete(@PathVariable Long id) {
        return requests.findById(id).map(r -> {
            r.setStatus("DONE");
            requests.save(r);
            return ResponseEntity.ok("Done.");
        }).orElse(ResponseEntity.status(404).body("Request not found."));
    }
}
