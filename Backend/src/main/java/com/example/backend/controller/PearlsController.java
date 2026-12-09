package com.example.backend.controller;

import com.example.backend.PearlsService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static com.example.backend.ReportUtil.parseDate;

@RestController
@RequestMapping("/api/pearls")
public class PearlsController {
    private final PearlsService service;

    public PearlsController(PearlsService service) {
        this.service = service;
    }

    /** /api/pearls?level=Cluster&cluster=X&vazhvathram=Y&from=2025-04-01&asOn=2025-07-31 */
    @GetMapping
    public PearlsService.Output pearls(@RequestParam(defaultValue = "Federation") String level,
                                       @RequestParam(required = false) String cluster,
                                       @RequestParam(required = false) String vazhvathram,
                                       @RequestParam String from,
                                       @RequestParam String asOn) {
        LocalDate start = parseDate(from), end = parseDate(asOn);
        if (start == null || end == null || end.isBefore(start))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from and asOn must be dates like 2025-04-01, with asOn after from");
        return service.pearls(level, cluster, vazhvathram, start, end);
    }
}
