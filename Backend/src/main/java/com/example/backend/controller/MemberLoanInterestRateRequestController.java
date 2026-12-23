package com.example.backend.controller;

import com.example.backend.entity.MemberLoanInterestRateRequest;
import com.example.backend.repository.MemberLoanInterestRateRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/member-loan-interest-rate")
@CrossOrigin(origins = "*")
public class MemberLoanInterestRateRequestController {

    private final MemberLoanInterestRateRequestRepository repository;

    public MemberLoanInterestRateRequestController(
            MemberLoanInterestRateRequestRepository repository
    ) {
        this.repository = repository;
    }

    @GetMapping
    public List<MemberLoanInterestRateRequest> getRequests(
            @RequestParam(required = false) String requestedUpto
    ) {
        if (requestedUpto == null || requestedUpto.trim().isEmpty()) {
            return repository.findAll();
        }

        return repository.findByRequestedUptoOrderByGroupNameAsc(
                requestedUpto.trim()
        );
    }

    @GetMapping("/approved")
    public List<MemberLoanInterestRateRequest> getApprovedRequests(
            @RequestParam(required = false) String requestedUpto
    ) {
        if (requestedUpto == null || requestedUpto.trim().isEmpty()) {
            return repository.findAll()
                    .stream()
                    .filter(MemberLoanInterestRateRequest::isApproved)
                    .toList();
        }

        return repository.findByRequestedUptoAndApprovedTrueOrderByGroupNameAsc(
                requestedUpto.trim()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<MemberLoanInterestRateRequest> getById(
            @PathVariable Long id
    ) {
        Optional<MemberLoanInterestRateRequest> record = repository.findById(id);
        return record.map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // A new request always starts as "not approved"
    @PostMapping
    public MemberLoanInterestRateRequest create(
            @RequestBody MemberLoanInterestRateRequest request
    ) {
        request.setApproved(false);
        return repository.save(request);
    }

    // Only the CFO login can change the "approved" tick
    @PutMapping("/{id}")
    public ResponseEntity<MemberLoanInterestRateRequest> update(
            @PathVariable Long id,
            @RequestBody MemberLoanInterestRateRequest updated,
            HttpServletRequest http
    ) {
        return repository.findById(id)
                .map(existing -> {
                    if (updated.isApproved() != existing.isApproved()) {
                        Object role = http.getAttribute("authRole");
                        if (role == null || !"cfo login".equalsIgnoreCase(role.toString().trim())) {
                            return ResponseEntity.status(403).<MemberLoanInterestRateRequest>build();
                        }
                    }
                    existing.setRequestedUpto(updated.getRequestedUpto());
                    existing.setGroupName(updated.getGroupName());
                    existing.setOption(updated.getOption());
                    existing.setApproved(updated.isApproved());
                    return ResponseEntity.ok(repository.save(existing));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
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
