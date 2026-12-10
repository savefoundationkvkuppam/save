package com.example.backend.controller;

import com.example.backend.entity.SubLedger;
import com.example.backend.repository.SubLedgerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/sub-ledgers")
@CrossOrigin
public class SubLedgerController {

    private final SubLedgerRepository repository;

    public SubLedgerController(SubLedgerRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<SubLedger> getAll() {
        return repository.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubLedger create(@RequestBody SubLedger subLedger) {
        if (subLedger.getGlCode() == null || subLedger.getGlCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GL Code is required");
        }
        if (subLedger.getSlCode() == null || subLedger.getSlCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SL Code is required");
        }
        if (subLedger.getSlName() == null || subLedger.getSlName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "SL Name is required");
        }
        if (repository.existsBySlCode(subLedger.getSlCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SL Code already exists");
        }
        return repository.save(subLedger);
    }
}
