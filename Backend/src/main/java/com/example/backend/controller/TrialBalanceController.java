package com.example.backend.controller;

import com.example.backend.PearlsService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static com.example.backend.ReportUtil.parseDate;

@RestController
@RequestMapping("/api/trial-balance")
public class TrialBalanceController {
    private final PearlsService service;

    public TrialBalanceController(PearlsService service) {
        this.service = service;
    }

    /** /api/trial-balance?level=Vazhvathram&cluster=X&vazhvathram=Y&from=2025-04-01&to=2025-07-31 */
    @GetMapping
    public List<PearlsService.TbRow> trialBalance(@RequestParam(defaultValue = "Federation") String level,
                                                  @RequestParam(required = false) String cluster,
                                                  @RequestParam(required = false) String vazhvathram,
                                                  @RequestParam String from,
                                                  @RequestParam String to) {
        LocalDate start = parseDate(from), end = parseDate(to);
        if (start == null || end == null || end.isBefore(start))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "To date must be on or after From date");
        return service.trialBalance(level, cluster, vazhvathram, start, end);
    }
}
