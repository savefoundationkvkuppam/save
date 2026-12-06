package com.example.backend.controller;

import com.example.backend.entity.BankReconciliation;
import com.example.backend.repository.BankReconciliationRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/bank-reconciliations")
@CrossOrigin(origins = "http://localhost:5173")
public class BankReconciliationController {
    private final BankReconciliationRepository repository;

    public BankReconciliationController(BankReconciliationRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<BankReconciliation> getAll() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody BankReconciliation body, HttpServletRequest http) {
        if (body.getBankAccount() == null || body.getBankAccount().isBlank()
                || body.getAsOnDate() == null || body.getAsOnDate().isBlank()) {
            return ResponseEntity.badRequest().body("Bank account and as-on date are required.");
        }
        Object user = http.getAttribute("authUser");
        body.setPreparedBy(user != null ? user.toString() : "");
        body.setCreatedAt(LocalDateTime.now().toString());
        return ResponseEntity.ok(repository.save(body));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!repository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
