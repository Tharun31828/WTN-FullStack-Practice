package com.hms.laboratory;

import com.hms.laboratory.LabDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/lab")
@RequiredArgsConstructor
public class LabController {
    private final LabService labService;

    @GetMapping("/tests")
    public List<LabTestDto> listTests() {
        return labService.listTests();
    }

    @PostMapping("/tests")
    @PreAuthorize("hasAnyRole('ADMIN','LAB_TECH')")
    public ResponseEntity<LabTestDto> createTest(@Valid @RequestBody LabTestRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(labService.createTest(req));
    }

    @GetMapping("/orders")
    public List<LabOrderDto> listOrders(@RequestParam(required = false) String patientId,
                                        @RequestParam(required = false) String status) {
        return labService.listOrders(patientId, status);
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','NURSE','LAB_TECH','RECEPTIONIST')")
    public ResponseEntity<LabOrderDto> createOrder(@Valid @RequestBody CreateLabOrderRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(labService.createOrder(req));
    }

    @PatchMapping("/orders/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','LAB_TECH','DOCTOR')")
    public LabOrderDto updateOrder(@PathVariable String id, @RequestBody UpdateLabOrderRequest req) {
        return labService.updateOrder(id, req);
    }

    @PostMapping(value = "/orders/{id}/report", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','LAB_TECH','DOCTOR')")
    public LabOrderDto uploadReport(@PathVariable String id,
                                    @RequestParam("file") MultipartFile file,
                                    @RequestParam(required = false) String resultValue,
                                    @RequestParam(required = false) String resultNotes,
                                    @RequestParam(defaultValue = "false") boolean abnormalFlag,
                                    @RequestParam(defaultValue = "true") boolean markVerified) {
        return labService.uploadResultReport(id, file, resultValue, resultNotes, abnormalFlag, markVerified);
    }
}
