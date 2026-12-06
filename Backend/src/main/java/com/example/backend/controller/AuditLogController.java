package com.example.backend.controller;

import com.example.backend.entity.AuditLog;
import com.example.backend.repository.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
@CrossOrigin(origins = "http://localhost:5173")
public class AuditLogController {
    private final AuditLogRepository repository;

    public AuditLogController(AuditLogRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<AuditLog> latest(@RequestParam(defaultValue = "200") int limit) {
        int n = Math.max(1, Math.min(limit, 1000));
        return repository.findAll(PageRequest.of(0, n, Sort.by(Sort.Direction.DESC, "id"))).getContent();
    }
}
