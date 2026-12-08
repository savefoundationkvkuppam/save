package com.example.backend.controller;

import com.example.backend.LoanService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static com.example.backend.ReportUtil.parseDate;

@RestController
@RequestMapping("/api/loans")
@CrossOrigin(origins = "http://localhost:5173")
public class LoanController {
    private final LoanService service;

    public LoanController(LoanService service) {
        this.service = service;
    }

    /** /api/loans/overview?asOn=2026-12-06&overdueOnly=true */
    @GetMapping("/overview")
    public List<LoanService.LoanRow> overview(@RequestParam(required = false) String asOn,
                                              @RequestParam(defaultValue = "false") boolean overdueOnly) {
        LocalDate date = LocalDate.now();
        if (asOn != null && !asOn.isBlank()) {
            date = parseDate(asOn);
            if (date == null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "asOn must be a date like 2026-12-06");
        }
        return service.overview(date, overdueOnly);
    }
    
    /** /api/loans/ledger?memberCode=M001&loanType=Housing%20Loan */
    @GetMapping("/ledger")
    public List<LoanService.LedgerLine> ledger(@RequestParam String memberCode, @RequestParam String loanType) {
        return service.ledger(memberCode, loanType);
    }
}
