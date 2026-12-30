package com.hms.analytics;

import com.hms.analytics.AnalyticsService.CustomReport;
import com.hms.analytics.AnalyticsService.DashboardOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','DOCTOR','RECEPTIONIST','PHARMACIST','LAB_TECH','NURSE')")
public class AnalyticsController {
    private final AnalyticsService analyticsService;

    @GetMapping("/overview")
    public DashboardOverview overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String doctorId) {
        return analyticsService.getOverview(start, end, departmentId, doctorId);
    }

    @GetMapping("/reports/{type}")
    public CustomReport customReport(
            @PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String doctorId) {
        return analyticsService.generateCustomReport(type, start, end, departmentId, doctorId);
    }

    @GetMapping("/reports/{type}/export")
    public ResponseEntity<String> exportCsv(
            @PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String doctorId) {
        CustomReport report = analyticsService.generateCustomReport(type, start, end, departmentId, doctorId);
        String csv = analyticsService.toCsv(report);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + report.type().toLowerCase() + ".csv\"")
                .body(csv);
    }
}
