package com.example.backend.controller;

import com.example.backend.entity.MemberLoanInterestRateRequest;
import com.example.backend.entity.Vazhvathram;
import com.example.backend.repository.MemberLoanInterestRateRequestRepository;
import com.example.backend.repository.VazhvathramRepository;
import com.example.backend.entity.LoanInterestRate;
import com.example.backend.repository.LoanInterestRateRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/loan-interest-rates")
@CrossOrigin(origins = "http://localhost:5173")
public class LoanInterestRateController {

        private final LoanInterestRateRepository repository;
    private final MemberLoanInterestRateRequestRepository requests;
    private final VazhvathramRepository groups;

    public LoanInterestRateController(
            LoanInterestRateRepository repository,
            MemberLoanInterestRateRequestRepository requests,
            VazhvathramRepository groups) {
        this.repository = repository;
        this.requests = requests;
        this.groups = groups;
    }

    private static double num(String value) {
        try { return Double.parseDouble(String.valueOf(value).trim()); }
        catch (Exception e) { return -1; }
    }

    private boolean hasApprovedRequest(String vazhvathramCode) {
        String code = String.valueOf(vazhvathramCode).trim();
        String name = groups.findAll().stream()
                .filter(g -> code.equalsIgnoreCase(String.valueOf(g.getVazhvathramCode()).trim()))
                .map(g -> String.valueOf(g.getVazhvathramName()).trim().toLowerCase())
                .findFirst().orElse("");
        if (name.isEmpty()) return false;
        return requests.findAll().stream().anyMatch(r ->
                r.isApproved()
                && "Request for Change".equalsIgnoreCase(String.valueOf(r.getOption()).trim())
                && String.valueOf(r.getGroupName()).trim().toLowerCase().endsWith(name));
    }

    public LoanInterestRateController(
            LoanInterestRateRepository repository) {
        this.repository = repository;
    }

    // GET ALL
    @GetMapping
    public List<LoanInterestRate> getAll() {
        return repository.findAll();
    }

    // GET BY ID
    @GetMapping("/{id}")
    public ResponseEntity<LoanInterestRate> getById(
            @PathVariable Long id) {

        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // ADD
    @PostMapping
    public ResponseEntity<?> create(
            @RequestBody LoanInterestRate loanInterestRate) {
        if (num(loanInterestRate.getAnnualRate()) < 18) {
            return ResponseEntity.badRequest().body("Interest rate cannot be below 18%.");
        }
        return ResponseEntity.ok(repository.save(loanInterestRate));
    }

    // UPDATE
    @PutMapping("/{id}")
    public ResponseEntity<?> update(
            @PathVariable Long id,
            @RequestBody LoanInterestRate updated) {
        return repository.findById(id)
                .<ResponseEntity<?>>map(existing -> {
                    if (num(updated.getAnnualRate()) < 18) {
                        return ResponseEntity.badRequest().body("Interest rate cannot be below 18%.");
                    }
                    boolean rateChanged = num(updated.getAnnualRate()) != num(existing.getAnnualRate());
                    if (rateChanged && !hasApprovedRequest(existing.getVazhvathramCode())) {
                        return ResponseEntity.badRequest().body(
                                "This group's interest rate can be changed only after the CFO approves the request (Others > ReqMemLnIntRateChange).");
                    }
                    existing.setVazhvathramCode(updated.getVazhvathramCode());
                    existing.setSubLedger(updated.getSubLedger());
                    existing.setAnnualRate(updated.getAnnualRate());
                    existing.setDateChange(updated.getDateChange());
                    return ResponseEntity.ok(repository.save(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }
    // DELETE
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable Long id) {

        if (!repository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }

        repository.deleteById(id);

        return ResponseEntity.noContent().build();
    }
}
